package dev.mokveld.safari.data.local

import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import dev.mokveld.foundation.common.resources.ResourceReader
import dev.mokveld.safari.data.Waypoint
import dev.zacsweers.metro.Inject
import inc.dna.coroutines.currentDispatchers
import kotlinx.coroutines.withContext
import kotlin.time.Instant

/** The bundled, recorded Kruger drive used by demonstrations and route replay. */
@Inject
class ExampleRouteDataSource(private val resourceReader: ResourceReader) {
    suspend fun loadWaypoints(): List<Waypoint> = withContext(currentDispatchers().io) {
        FeatureCollection.fromJson(resourceReader.read("waypoints.geojson")).features().orEmpty()
            .map { feature ->
                val point = feature.geometry() as? Point ?: error("Example route must contain GPS points")
                Waypoint(Instant.parse(feature.getStringProperty("time")), point.latitude(), point.longitude())
            }
            .sortedBy { it.time }
            .distinctBy { it.time }
            .also { require(it.isNotEmpty()) { "Example route is empty" } }
    }
}
