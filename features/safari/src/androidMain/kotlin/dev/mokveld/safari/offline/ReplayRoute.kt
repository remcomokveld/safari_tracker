package dev.mokveld.safari.offline

import dev.mokveld.safari.data.Waypoint
import kotlin.time.Instant

/**
 * Real-time (1×) playback: retain every original interval and the full five-hour observation span.
 */
fun dueReplayPoints(
    route: List<Waypoint>,
    startedAt: Instant,
    now: Instant,
    lastRecorded: Instant,
): List<Waypoint> {
    if (route.isEmpty()) return emptyList()
    return route
        .map { it.copy(time = startedAt + (it.time - route.first().time)) }
        .filter { it.time > lastRecorded && it.time <= now }
}
