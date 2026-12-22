package dev.mokveld.safari.sightings.add

import dev.mokveld.safari.data.Waypoint
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RouteTimelineTest {
    private val start = Instant.parse("2026-12-15T08:00:00Z")

    private fun point(minute: Int, lat: Double = -24.0, lon: Double = 31.0) =
        Waypoint(start + minute.minutes, lat, lon)

    @Test
    fun `empty route has no locations stops or segments`() {
        val route = RouteTimeline(emptyList())
        assertNull(route.waypointAt(start))
        assertTrue(route.stops.isEmpty())
        assertTrue(route.segments.isEmpty())
    }

    @Test
    fun `stationary GPS jitter produces a stop after five minutes`() {
        val route = RouteTimeline((0..7).map { point(it, -24.0 + (it % 2) * 0.0001) })
        assertEquals(1, route.stops.size)
        assertEquals(start, route.stops.single().start.time)
        assertEquals(start + 7.minutes, route.stops.single().end)
    }

    @Test
    fun `brief pauses do not become stops`() {
        val route = RouteTimeline((0..4).map { point(it) })
        assertTrue(route.stops.isEmpty())
    }

    @Test
    fun `recording gap never becomes a stop or an interpolated location`() {
        val route = RouteTimeline(listOf(point(0), point(10)))
        assertTrue(route.stops.isEmpty())
        assertEquals(2, route.segments.size)
        assertEquals(1, route.gaps.size)
        assertNull(route.waypointAt(start + 5.minutes))
        assertEquals(point(0), route.waypointAt(start))
        assertEquals(point(10), route.waypointAt(start + 10.minutes))
    }

    @Test
    fun `interpolation links observation time to position`() {
        val route = RouteTimeline(listOf(point(0), point(2, -24.002, 31.004)))
        val selected = checkNotNull(route.waypointAt(start + 1.minutes))
        assertEquals(start + 1.minutes, selected.time)
        assertEquals(-24.001, selected.location.lat, 0.000001)
        assertEquals(31.002, selected.location.long, 0.000001)
        assertNull(route.waypointAt(start - 1.minutes))
        assertNull(route.waypointAt(start + 3.minutes))
    }

    @Test
    fun `slow movement cannot chain nearby points into a long stop`() {
        val route = RouteTimeline((0..10).map { point(it, -24.0 + it * 0.0002) })
        assertTrue(route.stops.isEmpty())
    }

    @Test
    fun `separate stops remain distinct`() {
        val route = RouteTimeline((0..5).map { point(it) } + (6..12).map { point(it, -24.01) })
        assertEquals(2, route.stops.size)
        assertEquals(start + 5.minutes, route.stops.first().end)
        assertEquals(start + 6.minutes, route.stops.last().start.time)
    }

    @Test
    fun `unordered and repeated timestamps normalize before selecting`() {
        val route = RouteTimeline(listOf(point(2), point(0), point(1), point(1)))
        assertEquals(listOf(point(0), point(1), point(2)), route.waypoints)
        assertEquals(point(1), route.waypointAt(start + 1.minutes))
    }

    @Test
    fun `single point route remains selectable without inventing a stop`() {
        val route = RouteTimeline(listOf(point(0)))
        assertEquals(point(0), route.waypointAt(start))
        assertTrue(route.stops.isEmpty())
    }
}
