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
import kotlinx.coroutines.flow.combine
import androidx.work.WorkInfo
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
    fun endpoint(context: Context): String = (context.applicationContext as dev.mokveld.safari.overview.SafariGraph.Owner).safariGraph.configuration.communityEndpoint

    internal fun observeWork(context: Context) = WorkManager.getInstance(context).let { manager ->
        combine(manager.getWorkInfosForUniqueWorkFlow(IMMEDIATE), manager.getWorkInfosForUniqueWorkFlow(PERIODIC)) { immediate, periodic ->
            val work = immediate + periodic
            CommunityWorkStatus(
                running = work.any { it.state == WorkInfo.State.RUNNING },
                retrying = work.any { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount > 0 || it.state == WorkInfo.State.FAILED },
                // Periodic work stays enqueued between refreshes; that alone is not a pending sync.
                queued = immediate.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED },
            )
        }
    }

    fun initialize(context: Context) {
        if (!enabled(context)) return
        schedule(context, immediate = false)
        schedule(context, immediate = true)
    }

    fun schedule(context: Context, immediate: Boolean, replaceExisting: Boolean = false) {
        if (!enabled(context)) return
        val manager = WorkManager.getInstance(context)
        if (immediate) {
            val request = OneTimeWorkRequestBuilder<CommunitySyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30.seconds.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                .build()
            manager.enqueueUniqueWork(IMMEDIATE, if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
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
        val graph = (applicationContext as SafariGraph.Owner).safariGraph
        val credentials = graph.communityAccessRepository
        val access = credentials.current() ?: return@withContext Result.success()
        if (access.paused) return@withContext Result.success()
        if (access.retryNotBefore?.let { kotlin.time.Clock.System.now() < it } == true) return@withContext Result.retry()
        try {
            val sync = graph.safariDataSource.communitySync
            var catalogueFailed = false
            HttpCommunityTransport(access.endpoint, access.token).use { transport ->
                try { graph.parkCatalogueRepository.refresh(transport) }
                catch (limited: CommunityRateLimitedException) { throw limited }
                catch (denied: CommunityUnauthorizedException) { throw denied }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (_: Exception) { catalogueFailed = true }
                sync.sync(transport)
            }
            credentials.clearDelay(access.generation)
            if (!catalogueFailed && sync.pendingWork().first().isEmpty()) Result.success() else Result.retry()
        } catch (limited: CommunityRateLimitedException) {
            credentials.defer(access.generation, limited.retryAt)
            Result.retry()
        } catch (denied: CommunityUnauthorizedException) {
            credentials.pause(access.generation)
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
