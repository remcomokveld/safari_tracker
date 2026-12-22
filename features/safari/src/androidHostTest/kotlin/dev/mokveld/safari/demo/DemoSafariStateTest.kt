package dev.mokveld.safari.demo

import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.runTest
import dev.mokveld.safari.sightings.add.RouteTimeline
import dev.zacsweers.metro.createGraph
import inc.dna.coroutines.test.runTest
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DemoSafariStateTest {
    private val now = Instant.parse("2026-12-15T10:00:00Z")
    private val animals =
        listOf("070", "007", "077").map {
            Animal("ZAF-KNP-MAM-$it", it, "", Animal.Type.LargeMammal)
        }

    private val recorded =
        (0..60).map { minute ->
            val progress =
                when {
                    minute <= 12 -> minute.toDouble()
                    minute <= 20 -> 12.0
                    minute <= 40 -> minute - 8.0
                    minute <= 50 -> 32.0
                    else -> minute - 18.0
                }
            Waypoint(
                now - (60 - minute).minutes,
                -24.99 + progress * 0.0008,
                31.59 + progress * 0.001,
            )
        }

    @Test
    fun `stops scenario supports recording a sighting and finishing without losing it`() = runTest {
        val demo = DemoSafariState()
        demo.load(DemoScenario.SIGHTINGS_AND_STOPS, animals, recorded, now)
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
        demo.load(DemoScenario.GPS_GAP, animals, recorded, now)
        val route = RouteTimeline(checkNotNull(demo.activeSafari.value).waypoints)
        assertEquals(1, route.gaps.size)
        val gap = route.gaps.single()
        assertNull(route.waypointAt(gap.first.time + (gap.second.time - gap.first.time) / 2))
    }

    @Test
    fun `changing scenarios resets temporary edits and does not affect another state`() = runTest {
        val first = DemoSafariState()
        val second = DemoSafariState()
        first.load(DemoScenario.SIGHTINGS_AND_STOPS, animals, recorded, now)
        second.load(DemoScenario.EMPTY_DRIVE, animals, recorded, now)
        first.addSighting(
            Sighting(now, checkNotNull(first.currentWaypoint).location, animals.first()),
        )
        assertTrue(second.sightings.value.isEmpty())
        first.load(DemoScenario.BEFORE_DRIVE, animals, recorded, now)
        assertNull(first.activeSafari.value)
        assertTrue(first.sightings.value.isEmpty())
        first.start(checkNotNull(first.currentWaypoint))
        assertEquals(1, first.activeSafari.value?.waypoints?.size)
    }

    @Test
    fun `finished demo retains sightings without an active drive`() {
        val demo = DemoSafariState()
        demo.load(DemoScenario.FINISHED_DRIVE, animals, recorded, now)
        assertNull(demo.activeSafari.value)
        assertEquals(3, demo.sightings.value.size)
    }

    @Test
    fun `bundled Kruger drive preserves every coordinate and interval in the demo`() =
        createGraph<TestGraph>().runTest {
            val original = safari.exampleRouteDataSource.loadWaypoints()
            assertEquals(5.hours, original.last().time - original.first().time)
            val catalogue = safari.animalDataSource.loadAnimals()
            val demo = DemoSafariState()
            demo.load(DemoScenario.SIGHTINGS_AND_STOPS, catalogue, original, now)
            val route = checkNotNull(demo.activeSafari.value).waypoints
            assertEquals(-25.005378, original.first().location.lat, 0.000001)
            assertEquals(original.map { it.location }, route.map { it.location })
            assertEquals(
                original.zipWithNext().map { (a, b) -> b.time - a.time },
                route.zipWithNext().map { (a, b) -> b.time - a.time },
            )
            assertEquals(now, route.last().time)
            assertEquals(3, demo.sightings.value.size)
            assertTrue(
                demo.sightings.value.all {
                    it.location in original.map { point -> point.location }
                },
            )
            assertTrue(demo.sightings.value.all { it.time >= now - 2.hours && it.time <= now })
        }

    @Test
    fun `demo gap omits original fixes without inventing replacement positions`() {
        val demo = DemoSafariState()
        demo.load(DemoScenario.GPS_GAP, animals, recorded, now)
        val route = checkNotNull(demo.activeSafari.value).waypoints
        assertTrue(route.size < recorded.size)
        assertEquals(recorded.first().location, route.first().location)
        assertEquals(recorded.last().location, route.last().location)
        assertTrue(route.all { it.location in recorded.map { point -> point.location } })
    }

    @Test
    fun `live GPS anchors once and records only newer real movement into demo`() = runTest {
        val demo = DemoSafariState()
        demo.load(DemoScenario.LIVE_GPS, animals, recorded, now)
        assertNull(demo.currentWaypoint)
        assertNull(demo.activeSafari.value)
        val raw = Waypoint(now, 52.0, 5.0)
        demo.onLocationUpdate(raw)
        val anchor = checkNotNull(demo.currentWaypoint)
        assertEquals(LIVE_GPS_LATITUDE, anchor.location.lat, 0.000001)
        assertEquals(LIVE_GPS_LONGITUDE, anchor.location.long, 0.000001)
        demo.start(anchor)
        val moved = Waypoint(now + 1.minutes, 52.001, 5.002)
        demo.onLocationUpdate(moved)
        demo.onLocationUpdate(moved)
        demo.onLocationUpdate(raw)
        val points = checkNotNull(demo.activeSafari.value).waypoints
        assertEquals(2, points.size)
        assertEquals(0.001, points.last().location.lat - anchor.location.lat, 0.000001)
        assertEquals(0.002, points.last().location.long - anchor.location.long, 0.000001)
        assertEquals(moved.time, points.last().time)
        demo.finish()
        demo.onLocationUpdate(Waypoint(now + 2.minutes, 52.002, 5.003))
        assertNull(demo.activeSafari.value)
    }

    @Test
    fun `GPS fixes cannot mutate sample scenarios and switching live GPS reanchors`() {
        val demo = DemoSafariState()
        demo.load(DemoScenario.SIGHTINGS_AND_STOPS, animals, recorded, now)
        val snapshot = demo.snapshot()
        demo.onLocationUpdate(Waypoint(now + 1.minutes, 52.0, 5.0))
        assertEquals(snapshot, demo.snapshot())
        demo.load(DemoScenario.LIVE_GPS, animals, recorded, now)
        demo.onLocationUpdate(Waypoint(now, Double.NaN, 5.0))
        assertNull(demo.currentWaypoint)
        demo.onLocationUpdate(Waypoint(now, 52.0, 5.0))
        demo.load(DemoScenario.LIVE_GPS, animals, recorded, now)
        demo.onLocationUpdate(Waypoint(now + 1.minutes, -33.0, 18.0))
        assertEquals(LIVE_GPS_LATITUDE, checkNotNull(demo.currentWaypoint).location.lat, 0.000001)
    }
}
