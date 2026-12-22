package dev.mokveld.safari

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleInitializer
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.startup.Initializer
import androidx.work.WorkManagerInitializer
import dev.mokveld.safari.community.CommunityJobs
import dev.mokveld.safari.community.CommunityTransfers
import dev.mokveld.safari.offline.RequiredOfflineMaps
import inc.dna.coroutines.dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Starts quiet scheduling after the application graph is available. */
class CommunityJobsInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        val application = context.applicationContext
        CommunityJobs.initialize(application)
        val transfers = CommunityTransfers.get(application)
        ProcessLifecycleOwner.get()
            .lifecycle
            .addObserver(
                object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) {
                        RequiredOfflineMaps.get(application).setForeground(true)
                        transfers.setForeground(true)
                    }

                    override fun onStop(owner: LifecycleOwner) {
                        RequiredOfflineMaps.get(application).setForeground(false)
                        transfers.setForeground(false)
                    }
                },
            )
        val connectivity = application.getSystemService(ConnectivityManager::class.java)
        connectivity.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    transfers.request()
                    RequiredOfflineMaps.get(application).connectionAvailable()
                }
            },
        )
        if (!CommunityJobs.enabled(application)) return
        val graph = application.appGraph.safariGraph
        val sync = graph.safariDataSource.communitySync
        val scope = CoroutineScope(SupervisorJob())
        scope.launch(scope.dispatchers.io) {
            application.appGraph.communityProvisioning?.provision(
                application,
                graph.communityAccessRepository,
            )
        }
        scope.launch(scope.dispatchers.io) {
            sync.pendingCount().collect { pending ->
                if (pending > 0) {
                    transfers.request()
                    CommunityJobs.schedule(application, immediate = true)
                }
            }
        }
        scope.launch(scope.dispatchers.io) {
            graph.communityAccessRepository.status
                .map { it.generation }
                .distinctUntilChanged()
                .collect { generation ->
                    if (generation != null) {
                        transfers.request()
                        CommunityJobs.schedule(
                            application,
                            immediate = true,
                            replaceExisting = true,
                        )
                    }
                }
        }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> =
        listOf(
            AppGraphInitializer::class.java,
            WorkManagerInitializer::class.java,
            ProcessLifecycleInitializer::class.java,
        )
}
