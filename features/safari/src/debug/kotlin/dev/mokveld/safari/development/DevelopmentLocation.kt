package dev.mokveld.safari.development

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.overview.SafariGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.time.Clock

fun developmentSafariState(activity: ComponentActivity, normal: SafariState): SafariState {
    val graph = (activity.application as SafariGraph.Owner).safariGraph
    return object : SafariState by normal {
        override suspend fun start(waypoint: Waypoint) {
            // Never reinterpret a pre-existing real drive as a replay.
            if (graph.safariDataSource.hasActiveSafari()) return
            // SQL activation replaces the idle Compose branch and cancels its scope. Finish this
            // bounded durable transition even when that branch is disposed.
            withContext(NonCancellable) {
                graph.experienceRepository.setDevelopmentReplayPending(Clock.System.now())
                try { normal.start(waypoint) }
                catch (failure: Exception) {
                    // A known failed start has no replay intent to recover. Process death leaves it durable.
                    graph.experienceRepository.setDevelopmentReplayPending(null)
                    throw failure
                }
                val session = graph.safariDataSource.getActiveSessionStream().first { it != null }!!
                graph.experienceRepository.setDevelopmentReplayDrive(session.startTime)
                activity.startForegroundService(Intent(activity, DevelopmentReplayService::class.java))
            }
        }
        override fun finish() {
            activity.stopService(Intent(activity, DevelopmentReplayService::class.java))
            normal.finish()
        }
    }
}

fun resumeDevelopmentDrive(activity: ComponentActivity) {
    activity.lifecycleScope.launch {
        val graph = (activity.application as SafariGraph.Owner).safariGraph
        val session = graph.safariDataSource.getActiveSessionStream().first()
        if (session != null) {
            val first = graph.safariDataSource.getWaypoints(session.id).first().firstOrNull()
            if (graph.experienceRepository.recoverDevelopmentReplay(session.startTime, first?.location == developmentIdleWaypoint().location)) {
                activity.startForegroundService(Intent(activity, DevelopmentReplayService::class.java))
            }
        }
    }
}

fun developmentIdleWaypoint(): Waypoint = Waypoint(Clock.System.now(), -25.005378, 31.5948369)

fun stopDevelopmentDrive(context: android.content.Context) {
    context.stopService(Intent(context, DevelopmentReplayService::class.java))
}
