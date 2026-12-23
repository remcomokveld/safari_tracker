package dev.mokveld.safari.demo

import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.DemoSessionSnapshot
import dev.mokveld.safari.data.local.DemoSnapshot
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class DemoScenario {
    LIVE_GPS,
    BEFORE_DRIVE,
    EMPTY_DRIVE,
    SIGHTINGS_AND_STOPS,
    GPS_GAP,
    FINISHED_DRIVE,
}

/** Isolated demo state; raw GPS is supplied externally only for LIVE_GPS. */
internal class DemoSafariState(private val onChanged: (DemoSnapshot) -> Unit = {}) : SafariState {
    private val active = MutableStateFlow<SafariState.Safari?>(null)
    override val activeSafari = active.asStateFlow()
    private val saved = MutableStateFlow<List<Sighting>>(emptyList())
    override val sightings = saved.asStateFlow()
    override val visibilityWindow = MutableStateFlow<Duration?>(Duration.INFINITE).asStateFlow()
    var scenario: DemoScenario? = null
        private set

    private val appliedOperations = mutableSetOf<String>()
    private var gpsOrigin: Waypoint? = null
    private val latest = MutableStateFlow<Waypoint?>(null)
    val liveWaypoint = latest.asStateFlow()
    private var startingPoint: Waypoint? = null
    val currentWaypoint: Waypoint?
        get() = active.value?.waypoints?.lastOrNull() ?: startingPoint

    fun load(
        scenario: DemoScenario,
        animals: List<Animal>,
        recorded: List<Waypoint>,
        now: Instant,
    ) {
        require(recorded.isNotEmpty()) { "A recorded example route is required" }
        this.scenario = scenario
        appliedOperations.clear()
        gpsOrigin = null
        latest.value = null
        if (scenario == DemoScenario.LIVE_GPS) {
            startingPoint = null
            saved.value = emptyList()
            active.value = null
            publish()
            return
        }
        val original = recorded.sortedBy { it.time }.distinctBy { it.time }
        val offset = now - original.last().time
        val shifted = original.map { it.copy(time = it.time + offset) }
        startingPoint = shifted.first().copy(time = now)
        val route =
            if (scenario == DemoScenario.GPS_GAP && shifted.size > 2) {
                // Omit an interior interval; every remaining GPS position still comes from the
                // asset.
                val duration = shifted.last().time - shifted.first().time
                val gapStart = shifted.first().time + duration * 0.45
                val gapEnd = shifted.first().time + duration * 0.55
                shifted.filterNot { it.time > gapStart && it.time < gapEnd }
            } else shifted
        saved.value =
            if (
                scenario in
                    listOf(
                        DemoScenario.SIGHTINGS_AND_STOPS,
                        DemoScenario.GPS_GAP,
                        DemoScenario.FINISHED_DRIVE,
                    )
            ) {
                // Keep sample observations recent enough for the default map filter, on actual GPS
                // fixes.
                listOf("070" to 70, "007" to 30, "077" to 8)
                    .mapNotNull { (id, minutesAgo) ->
                        val animal = animals.firstOrNull { it.isoId == "ZAF-KNP-MAM-$id" }
                        val target = now - minutesAgo.minutes
                        val point = route.minBy { (it.time - target).absoluteValue }
                        if (animal != null) Sighting(point.time, point.location, animal) else null
                    }
                    .sortedByDescending { it.time }
            } else emptyList()
        active.value =
            when (scenario) {
                DemoScenario.BEFORE_DRIVE,
                DemoScenario.FINISHED_DRIVE -> null
                DemoScenario.EMPTY_DRIVE ->
                    Session(now, listOf(checkNotNull(startingPoint)), emptyList())
                else -> Session(route.first().time, route, saved.value)
            }
        publish()
    }

    override suspend fun start(waypoint: Waypoint) {
        if (active.value == null) {
            active.value = Session(waypoint.time, listOf(waypoint), emptyList())
            publish()
        }
    }

    override fun startFake() = Unit

    override suspend fun isSightingSaved(operationId: String) = operationId in appliedOperations

    override suspend fun addSighting(sighting: Sighting, operationId: String?) {
        if (operationId != null && operationId in appliedOperations) {
            publish()
            return
        }
        val session = checkNotNull(active.value) { "No demo drive is active" }
        saved.value = (saved.value + sighting).sortedByDescending { it.time }
        active.value = Session(session.startedAt, session.waypoints, session.sightings + sighting)
        operationId?.let(appliedOperations::add)
        publish()
    }

    override fun finish() {
        active.value = null
        publish()
    }

    override fun onLocationUpdate(waypoint: Waypoint) {
        if (scenario != DemoScenario.LIVE_GPS) return
        if (
            !waypoint.location.lat.isFinite() ||
                !waypoint.location.long.isFinite() ||
                waypoint.location.lat !in -90.0..90.0 ||
                waypoint.location.long !in -180.0..180.0
        )
            return
        if (latest.value?.time?.let { waypoint.time <= it } == true) return
        val origin = gpsOrigin ?: waypoint.also { gpsOrigin = it }
        val shifted = offsetGps(waypoint, origin)
        latest.value = shifted
        startingPoint = shifted
        active.value?.let { session ->
            if (session.waypoints.lastOrNull()?.time?.let { shifted.time > it } != false) {
                active.value =
                    Session(session.startedAt, session.waypoints + shifted, session.sightings)
            }
        }
        publish()
    }

    fun snapshot(): DemoSnapshot =
        DemoSnapshot(
            scenario = checkNotNull(scenario).name,
            startingPoint = startingPoint,
            active =
                active.value?.let { DemoSessionSnapshot(it.startedAt, it.waypoints, it.sightings) },
            sightings = saved.value,
            appliedOperations = appliedOperations.toList(),
            gpsOrigin = gpsOrigin,
        )

    fun restore(snapshot: DemoSnapshot) {
        scenario = DemoScenario.valueOf(snapshot.scenario)
        startingPoint = snapshot.startingPoint
        gpsOrigin = snapshot.gpsOrigin
        latest.value = snapshot.startingPoint.takeIf { scenario == DemoScenario.LIVE_GPS }
        saved.value = snapshot.sightings
        active.value = snapshot.active?.let { Session(it.startedAt, it.waypoints, it.sightings) }
        appliedOperations.clear()
        appliedOperations.addAll(snapshot.appliedOperations)
    }

    private fun publish() {
        if (scenario != null) onChanged(snapshot())
    }

    private data class Session(
        override val startedAt: Instant,
        override val waypoints: List<Waypoint>,
        override val sightings: List<Sighting>,
        override val finishedAt: Instant? = null,
    ) : SafariState.Safari
}

/** Fixed translation: never re-anchor on a later fix or after process recovery. */
internal fun offsetGps(waypoint: Waypoint, origin: Waypoint): Waypoint {
    val longitudeDelta = ((waypoint.location.long - origin.location.long + 540) % 360) - 180
    return Waypoint(
        waypoint.time,
        (LIVE_GPS_LATITUDE + waypoint.location.lat - origin.location.lat).coerceIn(-90.0, 90.0),
        ((LIVE_GPS_LONGITUDE + longitudeDelta + 540) % 360) - 180,
    )
}

internal const val LIVE_GPS_LATITUDE = -25.005378
internal const val LIVE_GPS_LONGITUDE = 31.60012
