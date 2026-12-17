package dev.mokveld.safari

import android.content.Context
import androidx.startup.Initializer
import androidx.work.WorkManagerInitializer
import dev.mokveld.safari.community.CommunityJobs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Starts quiet scheduling after the application graph is available. */
class CommunityJobsInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        val application = context.applicationContext
        CommunityJobs.initialize(application)
        if (!CommunityJobs.enabled(application)) return
        val sync = application.appGraph.safariGraph.safariDataSource.communitySync
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            sync.pendingWork().collect { pending ->
                if (pending.isNotEmpty()) CommunityJobs.schedule(application, immediate = true)
            }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> =
        listOf(AppGraphInitializer::class.java, WorkManagerInitializer::class.java)
}
