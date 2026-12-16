package dev.mokveld.safari

import android.app.Application
import kotlinx.coroutines.launch
import androidx.startup.AppInitializer
import dev.mokveld.safari.overview.SafariGraph

class SafariApplication : Application(), SafariGraph.Owner {
    private val syncScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (dev.mokveld.safari.community.CommunityJobs.enabled(this)) {
            dev.mokveld.safari.community.CommunityJobs.schedule(this, immediate = false)
            dev.mokveld.safari.community.CommunityJobs.schedule(this, immediate = true)
            syncScope.launch {
                safariGraph.safariDataSource.communitySync.pendingWork().collect { pending ->
                    if (pending.isNotEmpty()) dev.mokveld.safari.community.CommunityJobs.schedule(this@SafariApplication, immediate = true)
                }
            }
        }
    }

    override val safariGraph: SafariGraph by lazy {
        AppInitializer.getInstance(this)
            .initializeComponent(AppGraphInitializer::class.java).safariGraph
    }
}