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
    private var now = Instant.fromEpochMilliseconds(0)
    val currentWaypoint: Waypoint
        get() = active.value?.waypoints?.lastOrNull() ?: Waypoint(now, -24.99, 31.59)

    fun load(scenario: DemoScenario, animals: List<Animal>, now: Instant) {
        this.scenario = scenario
        this.now = now
        val route = (0..60).filterNot { scenario == DemoScenario.GPS_GAP && it in 26..34 }.map { minute ->
            // A short drive with two stops; coordinates stay in the Kruger area.
            val progress = when {
                minute <= 12 -> minute.toDouble()
                minute <= 20 -> 12.0
                minute <= 40 -> minute - 8.0
                minute <= 50 -> 32.0
                else -> minute - 18.0
            }
            Waypoint(now - (60 - minute).minutes, -24.99 + progress * 0.0008, 31.59 + progress * 0.001)
        }
        saved.value = if (scenario in listOf(DemoScenario.SIGHTINGS_AND_STOPS, DemoScenario.GPS_GAP, DemoScenario.FINISHED_DRIVE)) {
            listOf("070" to 16, "007" to 45, "077" to 55).mapNotNull { (id, minute) ->
                val animal = animals.firstOrNull { it.isoId == "ZAF-KNP-MAM-$id" }
                val point = route.firstOrNull { it.time == now - (60 - minute).minutes }
                if (animal != null && point != null) Sighting(point.time, point.location, animal) else null
            }
        } else emptyList()
        active.value = when (scenario) {
            DemoScenario.BEFORE_DRIVE, DemoScenario.FINISHED_DRIVE -> null
            DemoScenario.EMPTY_DRIVE -> Session(now, listOf(route.last()), emptyList())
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
