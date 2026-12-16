package dev.mokveld.safari.community

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import dev.mokveld.safari.overview.SafariGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** No UI dependencies; the application exposes its existing real data source through SafariGraph. */
object CommunityJobs {
    private const val PERIODIC = 7301
    private const val IMMEDIATE = 7302

    fun enabled(context: Context): Boolean = endpoint(context).isNotBlank()
    fun endpoint(context: Context): String = context.getString(dev.mokveld.features.safari.R.string.community_base_url)

    fun schedule(context: Context, immediate: Boolean) {
        if (!enabled(context)) return
        val scheduler = context.getSystemService(JobScheduler::class.java)
        val id = if (immediate) IMMEDIATE else PERIODIC
        if (scheduler.getPendingJob(id) != null) return
        val builder = JobInfo.Builder(id, ComponentName(context, CommunitySyncJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        if (!immediate) builder.setPeriodic(15 * 60_000L)
        scheduler.schedule(builder.build())
    }
}

class CommunitySyncJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: kotlinx.coroutines.Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            var retry = false
            try {
                if (CommunityJobs.enabled(this@CommunitySyncJob)) {
                    val graph = (application as SafariGraph.Owner).safariGraph
                    graph.safariDataSource.communitySync.sync(HttpCommunityTransport(CommunityJobs.endpoint(this@CommunitySyncJob)))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                retry = true
            }
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
