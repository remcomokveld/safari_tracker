package dev.mokveld.safari.map

import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.sightings.add.RouteTimeline

/** All recorded samples, split only where a recording gap would invent a travelled path. */
internal class DriveTrack(recorded: List<Waypoint>) {
    private val timeline = RouteTimeline(recorded)
    val coordinates = timeline.waypoints.map { it.location.asPoint() }
    val lineJson: String = FeatureCollection.fromFeatures(
        timeline.segments.filter { it.size >= 2 }.map { segment ->
            Feature.fromGeometry(LineString.fromLngLats(segment.map { it.location.asPoint() }))
        }
    ).toJson()
    val latestJson: String = FeatureCollection.fromFeatures(
        listOfNotNull(timeline.waypoints.lastOrNull()?.let { Feature.fromGeometry(it.location.asPoint()) })
    ).toJson()
    val anchorsJson: String = FeatureCollection.fromFeatures(
        (listOfNotNull(timeline.waypoints.firstOrNull(), timeline.waypoints.lastOrNull()) +
            timeline.segments.filter { it.size == 1 }.flatten())
            .distinctBy { it.location }
            .map { Feature.fromGeometry(it.location.asPoint()) }
    ).toJson()
}
