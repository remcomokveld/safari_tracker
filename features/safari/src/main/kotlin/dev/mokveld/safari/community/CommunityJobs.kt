package dev.mokveld.safari.community

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.mokveld.safari.overview.SafariGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

object CommunityJobs {
    private const val PERIODIC = "community-sync-periodic"
    private const val IMMEDIATE = "community-sync-immediate"
    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun enabled(context: Context): Boolean = endpoint(context).isNotBlank()
    fun endpoint(context: Context): String = context.getString(dev.mokveld.features.safari.R.string.community_base_url)

    fun initialize(context: Context) {
        if (!enabled(context)) return
        schedule(context, immediate = false)
        schedule(context, immediate = true)
    }

    fun schedule(context: Context, immediate: Boolean) {
        if (!enabled(context)) return
        val manager = WorkManager.getInstance(context)
        if (immediate) {
            val request = OneTimeWorkRequestBuilder<CommunitySyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30.seconds.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build()
            manager.enqueueUniqueWork(IMMEDIATE, ExistingWorkPolicy.KEEP, request)
        } else {
            val request = PeriodicWorkRequestBuilder<CommunitySyncWorker>(15.minutes.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30.seconds.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build()
            manager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** WorkManager owns persistence, constraints, backoff and coroutine cancellation. */
class CommunitySyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!CommunityJobs.enabled(applicationContext)) return@withContext Result.success()
        try {
            val graph = (applicationContext as SafariGraph.Owner).safariGraph
            val sync = graph.safariDataSource.communitySync
            var catalogueFailed = false
            HttpCommunityTransport(CommunityJobs.endpoint(applicationContext)).use { transport ->
                try { graph.parkCatalogueRepository.refresh(transport) }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { catalogueFailed = true }
                sync.sync(transport)
            }
            if (!catalogueFailed && sync.pendingWork().first().isEmpty()) Result.success() else Result.retry()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
