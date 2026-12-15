package dev.mokveld.safari.demo

import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.sightings.add.RouteTimeline
import inc.dna.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.time.Instant

class DemoSafariStateTest {
    private val now = Instant.parse("2026-12-15T10:00:00Z")
    private val animals = listOf("070", "007", "077").map { Animal("ZAF-KNP-MAM-$it", it, "", Animal.Type.LargeMammal) }

    @Test
    fun `stops scenario supports recording a sighting and finishing without losing it`() = runTest {
        val demo = DemoSafariState()
        demo.load(DemoScenario.SIGHTINGS_AND_STOPS, animals, now)
        val route = RouteTimeline(checkNotNull(demo.activeSafari.value).waypoints)
        assertEquals(2, route.stops.size)
        assertEquals(3, demo.sightings.value.size)
        val point = checkNotNull(route.waypointAt(now))
        val sighting = Sighting(point.time, point.location, animals.first())
        demo.addSighting(sighting)
        demo.finish()
        assertNull(demo.activeSafari.value)
        assertEquals(4, demo.sightings.value.size)
        assertTrue(demo.sightings.value.contains(sighting))
    }

    @Test
    fun `gap scenario has a genuine unselectable recording gap`() {
        val demo = DemoSafariState()
        demo.load(DemoScenario.GPS_GAP, animals, now)
        val route = RouteTimeline(checkNotNull(demo.activeSafari.value).waypoints)
        assertEquals(1, route.gaps.size)
        val gap = route.gaps.single()
        assertNull(route.waypointAt(gap.first.time + (gap.second.time - gap.first.time) / 2))
    }

    @Test
    fun `changing scenarios resets temporary edits and does not affect another state`() = runTest {
        val first = DemoSafariState()
        val second = DemoSafariState()
        first.load(DemoScenario.SIGHTINGS_AND_STOPS, animals, now)
        second.load(DemoScenario.EMPTY_DRIVE, animals, now)
        first.addSighting(Sighting(now, first.currentWaypoint.location, animals.first()))
        assertTrue(second.sightings.value.isEmpty())
        first.load(DemoScenario.BEFORE_DRIVE, animals, now)
        assertNull(first.activeSafari.value)
        assertTrue(first.sightings.value.isEmpty())
        first.start(first.currentWaypoint)
        assertEquals(1, first.activeSafari.value?.waypoints?.size)
    }

    @Test
    fun `finished demo retains sightings without an active drive`() {
        val demo = DemoSafariState()
        demo.load(DemoScenario.FINISHED_DRIVE, animals, now)
        assertNull(demo.activeSafari.value)
        assertEquals(3, demo.sightings.value.size)
    }
}
