package dev.mokveld.safari.offline

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import dev.mokveld.features.safari.R
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.contracts.ExperimentalContracts
import kotlin.contracts.contract
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal class OfflineDownloadFailure(message: String, val retryable: Boolean = false) :
    Exception(message)

@OptIn(ExperimentalContracts::class)
internal inline fun downloadCheck(
    condition: Boolean,
    retryable: Boolean = false,
    message: () -> String = { "Map download cannot continue. Open preparation and retry." },
) {
    contract { returns() implies condition }
    if (!condition) throw OfflineDownloadFailure(message(), retryable)
}

/** Observing this coordinator never schedules downloads; only explicit requests enqueue work. */
internal class RequiredMapWork(context: Context) {
    val manager = WorkManager.getInstance(context)
    val infos = manager.getWorkInfosForUniqueWorkFlow(NAME)

    suspend fun request(ids: List<String>) {
        require(ids.isNotEmpty() && ids.all { id -> RequiredMapPlan.sections.any { it.id == id } })
        val request =
            OneTimeWorkRequestBuilder<RequiredMapDownloadWorker>()
                .setInputData(
                    workDataOf(
                        VERSION to RequiredMapPlan.version,
                        SECTIONS to ids.distinct().toTypedArray(),
                    ),
                )
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                )
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30.seconds.inWholeMilliseconds,
                    TimeUnit.MILLISECONDS,
                )
                .addTag(REQUESTED + Clock.System.now().toString())
                .build()
        manager.enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, request).await()
    }

    suspend fun pause() {
        manager.cancelUniqueWork(NAME).await()
    }

    suspend fun hasPending() = infos.first().any { !it.state.isFinished }

    companion object {
        const val NAME = "required-maps-${RequiredMapPlan.version}"
        const val VERSION = "map-plan"
        const val SECTIONS = "requested-sections"
        const val CURRENT = "current-section"
        const val SAVED = "saved-sections"
        const val ERROR = "download-error"
        const val REQUESTED = "required-maps-requested:"

        fun latest(infos: List<WorkInfo>): WorkInfo? =
            infos.firstOrNull { !it.state.isFinished }
                ?: infos.maxByOrNull { info ->
                    info.tags
                        .firstOrNull { it.startsWith(REQUESTED) }
                        ?.removePrefix(REQUESTED)
                        ?.let { runCatching { Instant.parse(it) }.getOrNull() }
                        ?: Instant.DISTANT_PAST
                }
    }
}

internal data class MapDownloadProgress(val currentId: String?, val saved: Int)

internal interface MapDownloadBackend {
    suspend fun execute(ids: List<String>, progress: suspend (MapDownloadProgress) -> Unit)
}

/** A cold worker opens the app-owned native store independently of activity/SafariGraph/GPS. */
class RequiredMapDownloadWorker : CoroutineWorker {
    private val backend: MapDownloadBackend

    constructor(context: Context, parameters: WorkerParameters) : super(context, parameters) {
        backend =
            object : MapDownloadBackend {
                override suspend fun execute(
                    ids: List<String>,
                    progress: suspend (MapDownloadProgress) -> Unit,
                ) {
                    withContext(Dispatchers.Main.immediate) {
                        RequiredOfflineMaps.get(applicationContext).fromBackground(progress)
                    }
                }
            }
    }

    internal constructor(
        context: Context,
        parameters: WorkerParameters,
        backend: MapDownloadBackend,
    ) : super(context, parameters) {
        this.backend = backend
    }

    // WorkManager requests this before doWork on Android versions before 12 when expedited
    // work is implemented by a foreground service. No native map access is needed here.
    override suspend fun getForegroundInfo(): ForegroundInfo =
        foreground(id, MapDownloadProgress(null, 0))

    override suspend fun doWork(): Result {
        if (inputData.getString(RequiredMapWork.VERSION) != RequiredMapPlan.version)
            return Result.failure(
                workDataOf(
                    RequiredMapWork.ERROR to
                        "Map plan changed. Open preparation to request current maps.",
                ),
            )
        val ids = inputData.getStringArray(RequiredMapWork.SECTIONS)?.toList().orEmpty()
        if (ids.isEmpty() || ids.any { id -> RequiredMapPlan.sections.none { it.id == id } })
            return Result.failure(
                workDataOf(
                    RequiredMapWork.ERROR to
                        "Invalid map request. Open preparation and request the listed sections.",
                ),
            )
        return try {
            val finished =
                withTimeoutOrNull(8.minutes) {
                    backend.execute(ids) { progress ->
                        setProgress(
                            workDataOf(
                                RequiredMapWork.CURRENT to progress.currentId,
                                RequiredMapWork.SAVED to progress.saved,
                            ),
                        )
                        if (progress.currentId != null) setForeground(foreground(id, progress))
                    }
                    true
                } ?: false
            if (finished) Result.success() else Result.retry()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: OfflineDownloadFailure) {
            if (failure.retryable) Result.retry()
            else Result.failure(workDataOf(RequiredMapWork.ERROR to failure.message))
        } catch (_: Exception) {
            // Includes Android refusing foreground execution. Backoff/constraints still control
            // the next attempt; this is not a promise of uninterrupted execution.
            Result.retry()
        }
    }

    private fun foreground(workId: UUID, progress: MapDownloadProgress): ForegroundInfo {
        val context = applicationContext
        context
            .getSystemService(NotificationManager::class.java)
            .createNotificationChannel(
                NotificationChannel(
                    "offline_preparation",
                    "Offline map downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        val open =
            Intent()
                .setClassName(context.packageName, "dev.mokveld.safari.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val section = RequiredMapPlan.sections.indexOfFirst { it.id == progress.currentId } + 1
        val notification =
            NotificationCompat.Builder(context, "offline_preparation")
                .setSmallIcon(R.drawable.ic_offline_download)
                .setContentTitle("Preparing Kruger maps")
                .setContentText(
                    if (progress.currentId == null) "Starting map downloads"
                    else "${progress.saved} of 8 saved · Downloading section $section",
                )
                .setProgress(8, progress.saved, progress.currentId == null)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        2,
                        open,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .addAction(
                    0,
                    "Pause all",
                    PendingIntent.getBroadcast(
                        context,
                        3,
                        Intent(context, PauseMapDownloadsReceiver::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
        return if (Build.VERSION.SDK_INT >= 29)
            ForegroundInfo(1003, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(1003, notification)
    }
}

/** Pause changes durable user intent, rather than cancelling just one scheduler entry point. */
class PauseMapDownloadsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            try {
                RequiredOfflineMaps.get(context).pauseAll().join()
            } finally {
                pending.finish()
            }
        }
    }
}
