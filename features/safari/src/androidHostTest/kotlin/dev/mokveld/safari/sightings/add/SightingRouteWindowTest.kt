package dev.mokveld.safari.sightings.add

import dev.mokveld.safari.data.Waypoint
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SightingRouteWindowTest {
    private val start = Instant.parse("2026-12-15T10:00:00Z")

    private fun point(minute: Int, lat: Double = -24.0 + minute * 0.001) =
        Waypoint(start + minute.minutes, lat, 31.0)

    @Test
    fun `default window shows only the last thirty minutes`() {
        val window = SightingRouteWindow(RouteTimeline((0..120).map { point(it) }))
        assertEquals(start + 90.minutes, window.start)
        assertEquals(start + 120.minutes, window.end)
        assertEquals(31, window.route.waypoints.size)
        assertTrue(window.hasEarlier)
    }

    @Test
    fun `show earlier extends the window without changing its latest time`() {
        val full = RouteTimeline((0..120).map { point(it) })
        val expanded = SightingRouteWindow(full, 60.minutes, start + 115.minutes)
        assertEquals(start + 60.minutes, expanded.start)
        assertEquals(start + 120.minutes, expanded.end)
        assertEquals(61, expanded.route.waypoints.size)
    }

    @Test
    fun `short drives show all available points`() {
        val window = SightingRouteWindow(RouteTimeline((0..10).map { point(it) }))
        assertEquals(start, window.start)
        assertFalse(window.hasEarlier)
        assertEquals(11, window.route.waypoints.size)
    }

    @Test
    fun `advancing drive does not discard an older selected observation`() {
        val window =
            SightingRouteWindow(
                RouteTimeline((0..120).map { point(it) }),
                selectedTime = start + 80.minutes,
            )
        assertEquals(start + 80.minutes, window.start)
    }

    @Test
    fun `window boundary inside a recording gap does not invent a position`() {
        val window =
            SightingRouteWindow(RouteTimeline(listOf(point(0), point(85), point(95), point(120))))
        assertEquals(start + 90.minutes, window.start)
        assertEquals(start + 95.minutes, window.route.waypoints.first().time)
        assertNull(window.route.waypointAt(window.start))
        assertTrue(window.gaps.isNotEmpty())
    }

    @Test
    fun `overlapping long stop remains highlighted even if it began before the window`() {
        val points = (0..80).map { point(it) } + (81..120).map { point(it, -23.9) }
        val window = SightingRouteWindow(RouteTimeline(points))
        assertTrue(window.stops.any { it.start.time < window.start && it.end >= window.start })
    }
}
