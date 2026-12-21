package dev.mokveld.location

import android.annotation.SuppressLint
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.overview.FakeLocationProvider
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@Composable
fun rememberCurrentWayPointAsState(): State<Waypoint?> {
    return LocalSafariGraph.current.waypointsProvider.currentWaypoint.collectAsStateWithLifecycle()
}

@Stable
interface WaypointsProvider {
    val currentWaypoint: StateFlow<Waypoint?>
}

@Inject
@SingleIn(AppScope::class)
class SwitchingWaypointProvider internal constructor(
    fakeLocationProvider: FakeLocationProvider,
    defaultWaypointsProvider: WaypointsProvider,
    @ApplicationScope private val scope: CoroutineScope
) {
    val currentWaypoint: StateFlow<Waypoint?> =
        combine(
            fakeLocationProvider.lastWaypoint,
            defaultWaypointsProvider.currentWaypoint,
            { fake, real -> fake ?: real }
        ).stateIn(scope, SharingStarted.WhileSubscribed(), null)
}


@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultWaypointsProvider(
    context: Application,
    @ApplicationScope scope: CoroutineScope
) : WaypointsProvider {

    @SuppressLint("MissingPermission")
    override val currentWaypoint: StateFlow<Waypoint?> =
        callbackFlow {
            val intent = Intent(context, LocationService::class.java)
                .setAction(LocationService.BIND_ACTION)
            val connection = object : ServiceConnection {
                override fun onServiceConnected(p0: ComponentName?, p1: IBinder?) {
                    trySend(p1 as? LocationService.LastLocationBinder)
                }

                override fun onServiceDisconnected(p0: ComponentName?) {
                    trySend(null)
                }

                override fun onBindingDied(name: ComponentName?) {
                    context.unbindService(this)
                    context.bindService(intent, this, 0)
                }
            }
            context.bindService(intent, connection, 0)
            awaitClose { context.unbindService(connection) }
        }.flatMapLatest { it?.lastKnownLocation ?: flowOf(null) }
            .stateIn(scope, SharingStarted.WhileSubscribed(), null)

}