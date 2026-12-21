package dev.mokveld.safari

import android.content.Context
import androidx.startup.Initializer
import androidx.work.WorkManagerInitializer
import dev.mokveld.safari.community.CommunityJobs
import kotlinx.coroutines.CoroutineScope
import inc.dna.coroutines.dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

/** Starts quiet scheduling after the application graph is available. */
class CommunityJobsInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        val application = context.applicationContext
        CommunityJobs.initialize(application)
        if (!CommunityJobs.enabled(application)) return
        val graph = application.appGraph.safariGraph
        val sync = graph.safariDataSource.communitySync
        val scope = CoroutineScope(SupervisorJob())
        scope.launch(scope.dispatchers.io) { application.appGraph.communityProvisioning.provision(application, graph.communityAccessRepository) }
        scope.launch(scope.dispatchers.io) {
            sync.pendingWork().collect { pending ->
                if (pending.isNotEmpty()) CommunityJobs.schedule(application, immediate = true)
            }
        }
        scope.launch(scope.dispatchers.io) {
            graph.communityAccessRepository.status.map { it.generation }.distinctUntilChanged().collect { generation ->
                if (generation != null) CommunityJobs.schedule(application, immediate = true, replaceExisting = true)
            }
        }

    }

    override fun dependencies(): List<Class<out Initializer<*>>> =
        listOf(AppGraphInitializer::class.java, WorkManagerInitializer::class.java)
}
