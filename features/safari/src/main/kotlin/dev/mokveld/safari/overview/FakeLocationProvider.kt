package dev.mokveld.safari.overview

import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.foundation.common.resources.ResourceReader
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.SafariDataSource
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import inc.dna.coroutines.currentDispatchers
import kotlinx.coroutines.CoroutineScope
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
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
class FakeLocationProvider(
    private val resourceReader: ResourceReader,
    private val safariDataSource: SafariDataSource,
    private val dataStoreProvider: DataStoreProvider,
    @ApplicationScope private val scope: CoroutineScope
) {
    private val dataStore = dataStoreProvider.get(Spec)
    val state: StateFlow<FakeState?> = dataStore.data
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val deferredOriginalWaypoints = scope.async { loadOriginalWaypoints() }

    val lastWaypoint: Flow<Waypoint?> = state
        .map { fakeState ->
            if (fakeState != null) {
                deferredOriginalWaypoints.await()
                    .indexOfFirst { it.time + fakeState.offset > fakeState.now }
                    .let { deferredOriginalWaypoints.await().get(it - 1) }
            } else {
                null
            }
        }

    init {
        scope.launch { updateFakeSafari() }
    }

    private suspend fun updateFakeSafari() {
        val originalWaypoints = deferredOriginalWaypoints.await()
        val interval = 100.milliseconds
        while (currentCoroutineContext().isActive) {
            val fakeState = state.filterNotNull().first()
            val allWaypoints = originalWaypoints.map { it.copy(time = it.time + fakeState.offset) }
            var nextIndexToTrack = allWaypoints.indexOfFirst { it.time > fakeState.now }
            while (nextIndexToTrack != allWaypoints.size) {
                dataStore.updateData {
                    it?.copy(now = if (it.isDriving) it.now + (interval * it.speedMultiplier) else it.now)
                }?.let { newState ->
                    val lastTrackedWaypoint = safariDataSource.getLastWaypoint(newState.safariId)
                    val isTrackedUntil = allWaypoints
                        .indexOfFirst { it.location == lastTrackedWaypoint.location }
                        .coerceAtLeast(0)
                    val shouldTrackUntil = allWaypoints.indexOfFirst { it.time > newState.now } - 1
                    if (shouldTrackUntil > isTrackedUntil) {
                        allWaypoints.subList(isTrackedUntil, shouldTrackUntil)
                            .forEach { safariDataSource.addWaypoint(it) }
                    }
                }
                delay(interval)
            }
        }
    }

    private suspend fun loadOriginalWaypoints() = withContext(currentDispatchers().io) {
        FeatureCollection.fromJson(resourceReader.read("waypoints.geojson")).features()
            .orEmpty()
            .map {
                val point = it.geometry() as Point
                Waypoint(
                    time = Instant.parse(it.getStringProperty("time")),
                    lat = point.latitude(),
                    long = point.longitude()
                )
            }
    }

    fun start() {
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
        override val fileName get() = "fakeSafari"
        override val serializer get() = FakeState.serializer()
    }
}