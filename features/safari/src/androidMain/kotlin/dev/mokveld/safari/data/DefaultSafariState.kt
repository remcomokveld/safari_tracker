package dev.mokveld.safari.data

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariSession
import dev.mokveld.safari.overview.FakeLocationProvider
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import logcat.logcat

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultSafariState
@Inject
internal constructor(
    private val dataSource: SafariDataSource,
    private val fakeLocationProvider: FakeLocationProvider,
    @ApplicationScope private val applicationScope: CoroutineScope,
) : SafariState {

    override suspend fun start(waypoint: Waypoint) {
        if (activeSafari.value == null) dataSource.startSafari(waypoint)
    }

    override val sightings =
        dataSource.getAllSightings().stateIn(applicationScope, SharingStarted.Eagerly, emptyList())

    override val mapSightings =
        dataSource.getMapSightings().stateIn(applicationScope, SharingStarted.Eagerly, emptyList())

    override val visibilityWindow =
        dataSource.communitySync
            .visibilityWindow()
            .stateIn(applicationScope, SharingStarted.Eagerly, null)

    override fun startFake() {
        fakeLocationProvider.start()
    }

    override val activeSafari: StateFlow<SafariState.Safari?> =
        dataSource
            .getActiveSessionStream()
            .transformLatest { session ->
                if (session != null) {
                    emitAll(
                        combine(
                            dataSource.getWaypoints(session.id),
                            dataSource.getSightings(session.id),
                        ) { waypoints, sightings ->
                            DefaultSafari(session, waypoints, sightings)
                        },
                    )
                } else {
                    emit(null)
                }
            }
            .onEach { if (it != null) logcat { "Active Safari: waypoints: ${it.waypoints.size}" } }
            .stateIn(applicationScope, SharingStarted.Eagerly, null)

    override suspend fun isSightingSaved(operationId: String) =
        dataSource.isSightingSaved(operationId)

    override suspend fun addSighting(sighting: Sighting, operationId: String?) {
        dataSource.addSighting(sighting, operationId)
    }

    override fun finish() {
        applicationScope.launch {
            fakeLocationProvider.reset()
            dataSource.finishActiveSafari()
        }
    }

    override fun onLocationUpdate(waypoint: Waypoint) {
        logcat { "adding waypoint: $waypoint" }
        if (fakeLocationProvider.state.value == null)
            applicationScope.launch { dataSource.addWaypoint(waypoint) }
        else {
            logcat { "Ignoring real location update because fake is in progress" }
        }
    }

    data class DefaultSafari(
        val session: SafariSession,
        override val waypoints: List<Waypoint>,
        override val sightings: List<Sighting>,
    ) : SafariState.Safari {
        override val startedAt: Instant = session.startTime
        override val finishedAt: Instant? = session.endTime
    }
}

private fun <T> Flow<T>.asSnapshotState(initialValue: T, scope: CoroutineScope): State<T> {
    val snapshotState = mutableStateOf(initialValue)
    onEach { snapshotState.value = it }.launchIn(scope)
    return snapshotState
}

private fun <T> StateFlow<T>.asSnapshotState(scope: CoroutineScope): State<T> =
    asSnapshotState(initialValue = value, scope)
