package dev.mokveld.safari.development

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.notifications.safariNotification
import dev.mokveld.safari.offline.dueReplayPoints
import dev.mokveld.safari.overview.SafariGraph
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/**
 * Debug-only local route playback. Uses the normal journal, migrations, drafts and publishing
 * rules.
 */
class DevelopmentReplayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var replay: Job? = null
    private var replaySessionId: SafariId? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                "development_replay",
                "Development route replay",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val notification =
            safariNotification(
                this,
                "development_replay",
                replay = true,
                sessionId = replaySessionId,
            )
        ServiceCompat.startForeground(
            this,
            1002,
            notification,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        if (replay?.isActive != true)
            replay = scope.launch {
                val graph = (application as SafariGraph.Owner).safariGraph
                val session = graph.safariDataSource.getActiveSessionStream().first()
                if (session == null) {
                    stopSelf()
                    return@launch
                }
                val first = graph.safariDataSource.getWaypoints(session.id).first().firstOrNull()
                if (
                    !graph.experienceRepository.recoverDevelopmentReplay(
                        session.startTime,
                        first?.location == developmentIdleWaypoint().location,
                    )
                ) {
                    stopSelf()
                    return@launch
                }
                // Repeated start commands (including returning from confirmation) retain this
                // action
                // while the existing replay job continues; they must not replace it with a
                // placeholder.
                replaySessionId = session.id
                ServiceCompat.startForeground(
                    this@DevelopmentReplayService,
                    1002,
                    safariNotification(
                        this@DevelopmentReplayService,
                        "development_replay",
                        replay = true,
                        sessionId = session.id,
                    ),
                    if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    else 0,
                )
                val route = graph.exampleRouteDataSource.loadWaypoints()
                while (isActive) {
                    val active = graph.safariDataSource.getActiveSessionStream().first()
                    if (active?.id != session.id) break
                    val last = graph.safariDataSource.getLastWaypoint(session.id)
                    for (point in
                        dueReplayPoints(route, session.startTime, Clock.System.now(), last.time)) {
                        // This is the ordinary SQLite write path, including timestamp
                        // deduplication.
                        graph.safariDataSource.addWaypoint(point)
                    }
                    delay(1.seconds)
                }
                stopSelf()
            }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
