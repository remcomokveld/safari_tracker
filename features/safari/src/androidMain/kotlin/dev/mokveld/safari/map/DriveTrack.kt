package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.sightings.add.RouteTimeline

/** All recorded samples, split only where a recording gap would invent a travelled path. */
internal class DriveTrack(recorded: List<Waypoint>) {
    private val timeline = RouteTimeline(recorded)
    val coordinates = timeline.waypoints.map { it.location }
    val lineJson =
        geometryCollection(
            timeline.segments
                .filter { it.size >= 2 }
                .map { segment -> lineGeometry(segment.map { it.location }) },
        )
    val latestJson =
        geometryCollection(
            listOfNotNull(timeline.waypoints.lastOrNull()?.let { pointGeometry(it.location) }),
        )
    val anchorsJson =
        geometryCollection(
            (listOfNotNull(timeline.waypoints.firstOrNull(), timeline.waypoints.lastOrNull()) +
                    timeline.segments.filter { it.size == 1 }.flatten())
                .distinctBy { it.location }
                .map { pointGeometry(it.location) },
        )
}
