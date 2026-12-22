package dev.mokveld.safari.data

import dev.mokveld.safari.TestGraph
import dev.zacsweers.metro.createGraph
import kotlin.time.Instant
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SightingPersistenceTest {
    @Test
    fun `saving a sighting updates the active safaris stored sightings`() =
        createGraph<TestGraph>().runTest {
            val state = safari.safariState
            safari.fakeLocationProvider.start()
            scope.runCurrent()
            val active = state.activeSafari.filterNotNull().first()
            val waypoint = active.waypoints.first()
            val animal = safari.animalDataSource.loadAnimals().first { it.commonName == "Leopard" }
            val sighting = Sighting(waypoint.time, waypoint.location, animal)

            state.addSighting(sighting)
            val updated = state.activeSafari.first { it?.sightings == listOf(sighting) }
            assertEquals(listOf(sighting), updated?.sightings)
            assertEquals(listOf(sighting), state.sightings.first { it == listOf(sighting) })
            state.finish()
            state.activeSafari.first { it == null }
            assertEquals(null, state.activeSafari.value)
            assertEquals(listOf(sighting), state.sightings.value)
        }

    @Test
    fun `real drive can start and finish twice without creating duplicate active sessions`() =
        createGraph<TestGraph>().runTest {
            val state = safari.safariState
            val point = Waypoint(Instant.parse("2026-12-15T10:00:00Z"), -24.99, 31.59)
            state.start(point)
            state.start(point)
            val active = state.activeSafari.filterNotNull().first()
            assertEquals(listOf(point.location), active.waypoints.map { it.location })
            state.finish()
            state.finish()
            state.activeSafari.first { it == null }
            assertEquals(null, state.activeSafari.value)
        }
}
