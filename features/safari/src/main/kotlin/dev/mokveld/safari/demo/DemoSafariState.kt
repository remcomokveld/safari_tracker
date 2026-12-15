package dev.mokveld.safari.demo

import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal enum class DemoScenario {
    BEFORE_DRIVE, EMPTY_DRIVE, SIGHTINGS_AND_STOPS, GPS_GAP, FINISHED_DRIVE,
}

/** Deliberately has no database, location-service, or network dependency. */
internal class DemoSafariState : SafariState {
    private val active = MutableStateFlow<SafariState.Safari?>(null)
    override val activeSafari = active.asStateFlow()
    private val saved = MutableStateFlow<List<Sighting>>(emptyList())
    override val sightings = saved.asStateFlow()
    var scenario: DemoScenario? = null
        private set
    private var startingPoint: Waypoint? = null
    val currentWaypoint: Waypoint?
        get() = active.value?.waypoints?.lastOrNull() ?: startingPoint

    fun load(scenario: DemoScenario, animals: List<Animal>, recorded: List<Waypoint>, now: Instant) {
        require(recorded.isNotEmpty()) { "A recorded example route is required" }
        this.scenario = scenario
        val original = recorded.sortedBy { it.time }.distinctBy { it.time }
        val offset = now - original.last().time
        val shifted = original.map { it.copy(time = it.time + offset) }
        startingPoint = shifted.first().copy(time = now)
        val route = if (scenario == DemoScenario.GPS_GAP && shifted.size > 2) {
            // Omit an interior interval; every remaining GPS position still comes from the asset.
            val duration = shifted.last().time - shifted.first().time
            val gapStart = shifted.first().time + duration * 0.45
            val gapEnd = shifted.first().time + duration * 0.55
            shifted.filterNot { it.time > gapStart && it.time < gapEnd }
        } else shifted
        saved.value = if (scenario in listOf(DemoScenario.SIGHTINGS_AND_STOPS, DemoScenario.GPS_GAP, DemoScenario.FINISHED_DRIVE)) {
            // Keep sample observations recent enough for the default map filter, on actual GPS fixes.
            listOf("070" to 70, "007" to 30, "077" to 8).mapNotNull { (id, minutesAgo) ->
                val animal = animals.firstOrNull { it.isoId == "ZAF-KNP-MAM-$id" }
                val target = now - minutesAgo.minutes
                val point = route.minBy { (it.time - target).absoluteValue }
                if (animal != null) Sighting(point.time, point.location, animal) else null
            }.sortedByDescending { it.time }
        } else emptyList()
        active.value = when (scenario) {
            DemoScenario.BEFORE_DRIVE, DemoScenario.FINISHED_DRIVE -> null
            DemoScenario.EMPTY_DRIVE -> Session(now, listOf(checkNotNull(startingPoint)), emptyList())
            else -> Session(route.first().time, route, saved.value)
        }
    }

    override suspend fun start(waypoint: Waypoint) {
        if (active.value == null) active.value = Session(waypoint.time, listOf(waypoint), emptyList())
    }

    override fun startFake() = Unit

    override suspend fun addSighting(sighting: Sighting) {
        val session = checkNotNull(active.value) { "No demo drive is active" }
        saved.value = (saved.value + sighting).sortedByDescending { it.time }
        active.value = Session(session.startedAt, session.waypoints, session.sightings + sighting)
    }

    override fun finish() { active.value = null }
    override fun onLocationUpdate(waypoint: Waypoint) = Unit

    private data class Session(
        override val startedAt: Instant,
        override val waypoints: List<Waypoint>,
        override val sightings: List<Sighting>,
        override val finishedAt: Instant? = null,
    ) : SafariState.Safari
}
