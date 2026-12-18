package dev.mokveld.safari.development

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.overview.SafariGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock

fun developmentSafariState(activity: ComponentActivity, normal: SafariState): SafariState {
    val graph = (activity.application as SafariGraph.Owner).safariGraph
    return object : SafariState by normal {
        override suspend fun start(waypoint: Waypoint) {
            // Never reinterpret a pre-existing real drive as a replay.
            if (graph.safariDataSource.hasActiveSafari()) return
            normal.start(waypoint)
            val session = graph.safariDataSource.getActiveSessionStream().first { it != null }!!
            graph.experienceRepository.setDevelopmentReplayDrive(session.startTime)
            activity.startForegroundService(Intent(activity, DevelopmentReplayService::class.java))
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
        if (session != null && graph.experienceRepository.developmentReplayDrive() == session.startTime) {
            activity.startForegroundService(Intent(activity, DevelopmentReplayService::class.java))
        }
    }
}

fun developmentIdleWaypoint(): Waypoint = Waypoint(Clock.System.now(), -25.005378, 31.5948369)
