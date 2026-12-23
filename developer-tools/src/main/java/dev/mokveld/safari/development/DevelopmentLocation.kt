package dev.mokveld.safari.development

import android.app.Activity
import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import dev.mokveld.safari.TesterAccessActivity
import dev.mokveld.safari.configuration.DevelopmentFeatures
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.developertools.BuildConfiguration
import dev.mokveld.safari.overview.SafariGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import kotlin.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun developmentSafariState(activity: ComponentActivity, normal: SafariState): SafariState {
    val graph = (activity.application as SafariGraph.Owner).safariGraph
    return object : SafariState by normal {
        override suspend fun start(waypoint: Waypoint) {
            // Never reinterpret a pre-existing real drive as a replay.
            if (graph.safariDataSource.hasActiveSafari()) return
            // SQL activation replaces the idle Compose branch and cancels its scope. Finish this
            // bounded durable transition even when that branch is disposed.
            withContext(NonCancellable) {
                graph.experienceRepository.setDevelopmentReplayPending(Clock.System.now())
                try {
                    normal.start(waypoint)
                } catch (failure: Exception) {
                    // A known failed start has no replay intent to recover. Process death leaves it
                    // durable.
                    graph.experienceRepository.setDevelopmentReplayPending(null)
                    throw failure
                }
                val session = graph.safariDataSource.getActiveSessionStream().first { it != null }!!
                graph.experienceRepository.setDevelopmentReplayDrive(session.startTime)
                activity.startForegroundService(
                    Intent(activity, DevelopmentReplayService::class.java),
                )
            }
        }

        override fun finish() {
            activity.stopService(Intent(activity, DevelopmentReplayService::class.java))
            normal.finish()
        }
    }
}

private fun resumeDevelopmentDrive(activity: ComponentActivity) {
    activity.lifecycleScope.launch {
        val graph = (activity.application as SafariGraph.Owner).safariGraph
        val session = graph.safariDataSource.getActiveSessionStream().first()
        if (session != null) {
            val first = graph.safariDataSource.getWaypoints(session.id).first().firstOrNull()
            if (
                graph.experienceRepository.recoverDevelopmentReplay(
                    session.startTime,
                    first?.location == developmentIdleWaypoint().location,
                )
            ) {
                // Opening storage can finish after the user backgrounds this activity. Android
                // permits this recovery start only while visible; keep the journal untouched.
                activity.lifecycle.withResumed {
                    if (Build.VERSION.SDK_INT >= 31) {
                        try {
                            activity.startForegroundService(
                                Intent(activity, DevelopmentReplayService::class.java),
                            )
                        } catch (_: ForegroundServiceStartNotAllowedException) {
                            Log.i(
                                "SafariReplay",
                                "Replay recovery deferred until the next visible launch",
                            )
                        }
                    } else
                        activity.startForegroundService(
                            Intent(activity, DevelopmentReplayService::class.java),
                        )
                }
            }
        }
    }
}

fun developmentIdleWaypoint(): Waypoint = Waypoint(Clock.System.now(), -25.005378, 31.5948369)

private fun stopDevelopmentDrive(context: Context) {
    context.stopService(Intent(context, DevelopmentReplayService::class.java))
}

/** Read-only native failure probe; never changes a saved pack or journal. */
private fun developmentLaunchMapStyle(activity: Activity?, styleUrl: String): String =
    if (
        activity?.intent?.getBooleanExtra("dev.mokveld.safari.TEST_FAILED_LAUNCH_STYLE", false) ==
            true
    )
        "file:///android_asset/missing-launch-verification-style.json"
    else styleUrl

@Inject
@ContributesBinding(AppScope::class, binding = binding<DevelopmentFeatures?>())
class AndroidDevelopmentFeatures : DevelopmentFeatures {
    override val communityEndpoint = BuildConfiguration.communityEndpoint

    override fun openCommunityAccess(context: Context) {
        context.startActivity(
            Intent(context, TesterAccessActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    override fun safariState(activity: ComponentActivity, normal: SafariState) =
        developmentSafariState(activity, normal)

    override fun resume(activity: ComponentActivity) = resumeDevelopmentDrive(activity)

    override fun idleWaypoint() = developmentIdleWaypoint()

    override fun stop(context: Context) = stopDevelopmentDrive(context)

    override fun launchMapStyle(activity: Activity?, styleUrl: String) =
        developmentLaunchMapStyle(activity, styleUrl)
}
