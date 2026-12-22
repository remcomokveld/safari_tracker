package dev.mokveld.safari.demo

import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.offline.PreparedSafariState
import inc.dna.coroutines.test.runTest
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PreparedSafariStateTest {
    @Test
    fun `missing maps block new real start while recording and saving always survive map loss`() =
        runTest {
            val time = Instant.parse("2026-12-18T10:00:00Z")
            val point = Waypoint(time, -25.0, 31.6)
            val underlying = DemoSafariState()
            underlying.load(DemoScenario.BEFORE_DRIVE, emptyList(), listOf(point), time)
            var ready = false
            var checks = 0
            val guarded =
                PreparedSafariState(underlying) {
                    checks++
                    ready
                }
            try {
                guarded.start(point)
                fail("New safari must require maps")
            } catch (_: IllegalStateException) {}
            assertNull(underlying.activeSafari.value)
            ready = true
            guarded.start(point)
            ready = false
            guarded.start(point)
            assertEquals(2, checks, "Existing drive bypasses preparation")
            val observation =
                Sighting(time, point.location, Animal("lion", "Lion", "", Animal.Type.LargeMammal))
            guarded.addSighting(observation, "operation")
            assertEquals(listOf(observation), guarded.sightings.value)
            guarded.finish()
            try {
                guarded.start(point)
                fail("Next safari must require preparation again")
            } catch (_: IllegalStateException) {}
            assertNull(guarded.activeSafari.value)
            assertEquals(listOf(observation), guarded.sightings.value)
        }
}
