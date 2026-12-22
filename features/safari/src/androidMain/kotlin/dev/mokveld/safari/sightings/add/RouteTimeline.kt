package dev.mokveld.safari.sightings.add

import dev.mokveld.safari.data.Waypoint
import kotlin.math.*
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A conservative route: never infer a location across a recording gap. */
class RouteTimeline(recorded: List<Waypoint>) {
    val waypoints = recorded.sortedBy { it.time }.distinctBy { it.time }
    val segments: List<List<Waypoint>> = buildList {
        var segment = mutableListOf<Waypoint>()
        waypoints.forEach { point ->
            if (segment.isNotEmpty() && point.time - segment.last().time > MaxRecordingGap) {
                add(segment.toList())
                segment = mutableListOf()
            }
            segment.add(point)
        }
        if (segment.isNotEmpty()) add(segment.toList())
    }
    val gaps = waypoints.zipWithNext().filter { (a, b) -> b.time - a.time > MaxRecordingGap }
    val stops: List<RouteStop> = buildList {
        segments.forEach { segment ->
            var anchor = 0
            for (index in 1..segment.size) {
                if (
                    index == segment.size ||
                        distanceMeters(segment[anchor], segment[index]) > StopRadiusMeters
                ) {
                    val start = segment[anchor]
                    val end = segment[index - 1]
                    if (end.time - start.time >= 5.minutes) add(RouteStop(start, end.time))
                    anchor = index
                }
            }
        }
    }

    fun waypointAt(time: Instant): Waypoint? {
        val index = waypoints.binarySearch { it.time.compareTo(time) }
        if (index >= 0) return waypoints[index]
        val next = -index - 1
        if (next == 0 || next == waypoints.size) return null
        val a = waypoints[next - 1]
        val b = waypoints[next]
        if (b.time - a.time > MaxRecordingGap) return null
        val fraction = (time - a.time) / (b.time - a.time)
        return Waypoint(
            time,
            Waypoint.Point(
                lat = a.location.lat + (b.location.lat - a.location.lat) * fraction,
                long = a.location.long + (b.location.long - a.location.long) * fraction,
            ),
        )
    }

    companion object {
        val MaxRecordingGap = 2.minutes
        const val StopRadiusMeters = 50.0
    }
}

data class RouteStop(val start: Waypoint, val end: Instant)

private fun distanceMeters(a: Waypoint, b: Waypoint): Double {
    val lat1 = Math.toRadians(a.location.lat)
    val lat2 = Math.toRadians(b.location.lat)
    val latDelta = lat2 - lat1
    val lonDelta = Math.toRadians(b.location.long - a.location.long)
    val h = sin(latDelta / 2).pow(2) + cos(lat1) * cos(lat2) * sin(lonDelta / 2).pow(2)
    return 6_371_000 * 2 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}
