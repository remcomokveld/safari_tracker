package dev.mokveld.safari.data.local

import dev.mokveld.foundation.common.resources.ResourceReader
import dev.mokveld.safari.data.Waypoint
import dev.zacsweers.metro.Inject
import inc.dna.coroutines.currentDispatchers
import kotlin.time.Instant
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

/** The bundled, recorded Kruger drive used by demonstrations and route replay. */
@Inject
class ExampleRouteDataSource(private val resourceReader: ResourceReader) {
    suspend fun loadWaypoints(): List<Waypoint> =
        withContext(currentDispatchers().io) {
            parseExampleRoute(resourceReader.read("waypoints.geojson"))
        }
}

/**
 * GeoJSON parsing is independent of the map renderer; recorded coordinates/timestamps are
 * preserved.
 */
internal fun parseExampleRoute(json: String): List<Waypoint> {
    return Json.parseToJsonElement(json)
        .jsonObject["features"]
        ?.jsonArray
        .orEmpty()
        .map { element ->
            val feature = element.jsonObject
            val geometry = feature.getValue("geometry").jsonObject
            require(geometry["type"]?.jsonPrimitive?.content == "Point") {
                "Example route must contain GPS points"
            }
            val coordinate = geometry.getValue("coordinates").jsonArray
            Waypoint(
                Instant.parse(
                    feature
                        .getValue("properties")
                        .jsonObject
                        .getValue("time")
                        .jsonPrimitive
                        .content,
                ),
                coordinate[1].jsonPrimitive.double,
                coordinate[0].jsonPrimitive.double,
            )
        }
        .sortedBy { it.time }
        .distinctBy { it.time }
        .also { require(it.isNotEmpty()) { "Example route is empty" } }
}
