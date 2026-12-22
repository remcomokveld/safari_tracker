package dev.mokveld.location

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.asWayPoint
import dev.mokveld.safari.demo.DemoController
import dev.mokveld.safari.notifications.safariNotification
import dev.mokveld.safari.overview.SafariGraph
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import logcat.logcat

class LocationService : LifecycleService() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var isTracking = false
    private var notificationJob: Job? = null
    val lastKnownLocation = MutableStateFlow<Waypoint?>(null)

    private val locationRequest =
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10.seconds.inWholeMilliseconds)
            .setMinUpdateIntervalMillis(5.seconds.inWholeMilliseconds)
            .setWaitForAccurateLocation(false)
            .build()

    private val locationCallback =
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.maxByOrNull { it.time }?.let(::handleLocation)
            }
        }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START -> startTracking()
            ACTION_STOP -> {
                stopTracking()
                return START_NOT_STICKY
            }
            null -> {
                if (!hasLocationPermission()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                promoteToForeground()
                lifecycleScope.launch {
                    val source = (application as SafariGraph.Owner).safariGraph.safariDataSource
                    val demo = (application as SafariGraph.Owner).safariGraph.demoController
                    demo.restore()
                    if (source.hasActiveSafari() || demo.isRecording.value) startTracking()
                    else stopTracking()
                }
            }
        }

        return START_STICKY
    }

    private fun hasLocationPermission() =
        checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED ||
            checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED

    private fun promoteToForeground() {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            else 0,
        )
    }

    @SuppressLint(
        "MissingPermission",
    ) // Permission checked below; revocation is handled by SecurityException.
    private fun startTracking() {
        if (isTracking) return
        if (!hasLocationPermission()) {
            stopSelf()
            return
        }
        try {
            promoteToForeground()
            isTracking = true
            notificationJob = lifecycleScope.launch {
                val source = (application as SafariGraph.Owner).safariGraph.safariDataSource
                source.getActiveSessionStream().collect { session ->
                    if (isTracking)
                        ServiceCompat.startForeground(
                            this@LocationService,
                            NOTIFICATION_ID,
                            safariNotification(
                                this@LocationService,
                                CHANNEL_ID,
                                replay = false,
                                sessionId = session?.id,
                            ),
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                            else 0,
                        )
                }
            }
            fusedLocationClient
                .requestLocationUpdates(
                    locationRequest,
                    locationCallback,
                    Looper.getMainLooper(),
                )
                .addOnFailureListener { stopTracking() }
            logcat { "Started location tracking" }
        } catch (_: SecurityException) {
            stopTracking()
        }
    }

    private fun handleLocation(location: Location) {
        logcat { location.toString() }
        val waypoint = location.asWayPoint()
        lastKnownLocation.value = waypoint
        val graph = (application as SafariGraph.Owner).safariGraph
        graph.safariState.onLocationUpdate(waypoint)
        lifecycleScope.launch { graph.demoController.onLocationUpdate(waypoint) }
    }

    private fun stopTracking() {
        isTracking = false
        notificationJob?.cancel()
        notificationJob = null

        fusedLocationClient.removeLocationUpdates(locationCallback)
        logcat { "Stopped location tracking" }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        fusedLocationClient.removeLocationUpdates(locationCallback)
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? {
        val result = super.onBind(intent)
        if (intent.action == BIND_ACTION) return LastLocationBinder(lastKnownLocation)
        else return result
    }

    private fun buildNotification() = safariNotification(this, CHANNEL_ID, replay = false)

    private fun createNotificationChannel() {
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "Location tracking",
                NotificationManager.IMPORTANCE_LOW,
            )

        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    class LastLocationBinder(
        val lastKnownLocation: StateFlow<Waypoint?>,
    ) : Binder()

    companion object {
        const val ACTION_START = "com.example.app.action.START_LOCATION"
        const val ACTION_STOP = "com.example.app.action.STOP_LOCATION"
        const val BIND_ACTION = "com.example.app.action.BIND"

        private const val CHANNEL_ID = "location_tracking"
        private const val NOTIFICATION_ID = 1001
    }
}

@AssistedInject
class LocationUpdatesRequester(
    private val safariState: SafariState,
    private val demoController: DemoController,
    @Assisted val activity: ComponentActivity,
) {
    private val s =
        combine(safariState.activeSafari, demoController.isRecording) { real, demo ->
                real != null || demo
            }
            .stateIn(
                activity.lifecycleScope,
                SharingStarted.Eagerly,
                safariState.activeSafari.value != null,
            )
    private val sharedRequester =
        callbackFlow<Nothing> {
                activity.startForegroundService(intent(LocationService.ACTION_START))
                awaitClose {
                    if (!s.value) activity.startService(intent((LocationService.ACTION_STOP)))
                }
            }
            .shareIn(activity.lifecycleScope, SharingStarted.WhileSubscribed())

    private fun intent(action: String) =
        Intent(activity, LocationService::class.java).setAction(action)

    fun requestIn(scope: CoroutineScope) {
        scope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (activity.checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED) {
                    sharedRequester.launchIn(this)
                }
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(activity: ComponentActivity): LocationUpdatesRequester
    }
}
