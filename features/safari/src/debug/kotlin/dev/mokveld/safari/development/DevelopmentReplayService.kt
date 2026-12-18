package dev.mokveld.safari.development

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import dev.mokveld.features.safari.R
import dev.mokveld.safari.overview.SafariGraph
import dev.mokveld.safari.offline.dueReplayPoints
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** Debug-only local route playback. Uses the normal journal, migrations, drafts and publishing rules. */
class DevelopmentReplayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var replay: Job? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("development_replay", "Development route replay", NotificationManager.IMPORTANCE_LOW))
        val open = Intent().setClassName(packageName, "dev.mokveld.safari.MainActivity")
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val notification = NotificationCompat.Builder(this, "development_replay")
            .setSmallIcon(R.drawable.baseline_location_on_24)
            .setContentTitle("Development safari replay")
            .setContentText("Playing the recorded Kruger route at real-time speed")
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setOngoing(true).build()
        ServiceCompat.startForeground(this, 1002, notification,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (replay?.isActive != true) replay = scope.launch {
            val graph = (application as SafariGraph.Owner).safariGraph
            val session = graph.safariDataSource.getActiveSessionStream().first()
            if (session == null) { stopSelf(); return@launch }
            val first = graph.safariDataSource.getWaypoints(session.id).first().firstOrNull()
            if (!graph.experienceRepository.recoverDevelopmentReplay(session.startTime, first?.location == developmentIdleWaypoint().location)) { stopSelf(); return@launch }
            val route = graph.exampleRouteDataSource.loadWaypoints()
            while (isActive) {
                val active = graph.safariDataSource.getActiveSessionStream().first()
                if (active?.id != session.id) break
                val last = graph.safariDataSource.getLastWaypoint(session.id)
                for (point in dueReplayPoints(route, session.startTime, Clock.System.now(), last.time)) {
                    // This is the ordinary SQLite write path, including timestamp deduplication.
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
