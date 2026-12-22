package dev.mokveld.safari.overview

import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.configuration.SafariConfiguration
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.ExampleRouteDataSource
import dev.mokveld.safari.data.local.SafariDataSource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Inject
@SingleIn(AppScope::class)
class FakeLocationProvider(
    private val configuration: SafariConfiguration,
    private val exampleRouteDataSource: ExampleRouteDataSource,
    private val safariDataSource: SafariDataSource,
    private val dataStoreProvider: DataStoreProvider,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val dataStore = dataStoreProvider.get(Spec)
    val state: StateFlow<FakeState?> = dataStore.data.stateIn(scope, SharingStarted.Eagerly, null)

    private val deferredOriginalWaypoints = scope.async { loadOriginalWaypoints() }

    val lastWaypoint: Flow<Waypoint?> = state.map { fakeState ->
        if (fakeState != null) {
            val points = deferredOriginalWaypoints.await()
            points.lastOrNull { it.time + fakeState.offset <= fakeState.now } ?: points.first()
        } else {
            null
        }
    }

    private var playback: Job? = null

    init {
        // Keep saved legacy tooling intact, but never run it alongside the default debug service.
        if (!configuration.developmentMode) playback = scope.launch { updateFakeSafari() }
    }

    private suspend fun updateFakeSafari() {
        val originalWaypoints = deferredOriginalWaypoints.await()
        val interval = 100.milliseconds
        while (currentCoroutineContext().isActive) {
            val initial = state.filterNotNull().first()
            val points = originalWaypoints.map { it.copy(time = it.time + initial.offset) }
            val last = safariDataSource.getLastWaypoint(initial.safariId)
            var next = points.indexOfFirst { it.time > last.time }.takeIf { it >= 0 } ?: points.size
            while (next < points.size && currentCoroutineContext().isActive) {
                val current = dataStore.updateData {
                    it?.copy(
                        now = if (it.isDriving) it.now + interval * it.speedMultiplier else it.now,
                    )
                }
                if (current == null || current.safariId != initial.safariId) break
                while (next < points.size && points[next].time <= current.now) {
                    safariDataSource.addWaypoint(points[next])
                    next++
                }
                delay(interval)
            }
            if (next == points.size) {
                dataStore.updateData { it?.copy(isDriving = false) }
                state.first { it == null || it.safariId != initial.safariId }
            }
        }
    }

    private suspend fun loadOriginalWaypoints() = exampleRouteDataSource.loadWaypoints()

    fun start() {
        if (playback?.isActive != true) playback = scope.launch { updateFakeSafari() }
        scope.launch {
            val startedAt = Clock.System.now()
            val firstOriginalWaypoint = deferredOriginalWaypoints.await().first()
            val initialWaypoint = firstOriginalWaypoint.copy(time = startedAt)
            val safariId = safariDataSource.startSafari(initialWaypoint)
            dataStore.updateData {
                FakeState(
                    safariId = safariId,
                    speedMultiplier = 1,
                    isDriving = true,
                    offset = initialWaypoint.time - firstOriginalWaypoint.time,
                    now = startedAt,
                )
            }
        }
    }

    fun togglePlayPause() {
        scope.launch { dataStore.updateData { it?.copy(isDriving = !it.isDriving) } }
    }

    fun increaseMultiplier() {
        scope.launch {
            dataStore.updateData {
                it?.copy(speedMultiplier = (it.speedMultiplier * 2).takeIf { it <= 256 } ?: 1)
            }
        }
    }

    suspend fun reset() {
        dataStore.updateData { null }
    }

    @Serializable
    data class FakeState(
        val safariId: SafariId,
        val speedMultiplier: Int,
        val isDriving: Boolean,
        val offset: Duration,
        val now: Instant,
    )

    object Spec : DataStoreProvider.Spec<FakeState> {
        override val fileName
            get() = "fakeSafari"

        override val serializer
            get() = FakeState.serializer()
    }
}
