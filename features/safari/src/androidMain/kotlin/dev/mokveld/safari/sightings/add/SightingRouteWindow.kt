package dev.mokveld.safari.sightings.add

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Recent recording context, retaining an older selection if the live drive advances. */
internal class SightingRouteWindow(
    source: RouteTimeline,
    lookback: Duration = 30.minutes,
    selectedTime: Instant? = null,
) {
    private val earliest = source.waypoints.first().time
    val end = source.waypoints.last().time
    val start = maxOf(earliest, minOf(end - lookback, selectedTime ?: end))
    val hasEarlier = start > earliest
    val stops = source.stops.filter { it.end >= start && it.start.time <= end }
    val gaps = source.gaps.filter { (a, b) -> a.time < end && b.time > start }
    val route =
        RouteTimeline(
            listOfNotNull(source.waypointAt(start)) + source.waypoints.filter { it.time >= start },
        )
}
