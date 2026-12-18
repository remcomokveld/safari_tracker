package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import kotlinx.serialization.json.*

internal fun pointGeometry(point: Waypoint.Point): JsonObject = buildJsonObject {
    put("type", "Point")
    putJsonArray("coordinates") { add(point.long); add(point.lat) }
}

internal fun lineGeometry(points: List<Waypoint.Point>): JsonObject = buildJsonObject {
    put("type", "LineString")
    putJsonArray("coordinates") { points.forEach { point -> add(buildJsonArray { add(point.long); add(point.lat) }) } }
}

internal fun geometryCollection(geometries: List<JsonObject>): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") { geometries.forEach { geometry -> add(buildJsonObject {
        put("type", "Feature"); put("geometry", geometry); putJsonObject("properties") { }
    }) } }
}.toString()

internal fun outsideParkMask(parkJson: String): String {
    val polygons = Json.parseToJsonElement(parkJson).jsonObject.getValue("features").jsonArray
        .map { it.jsonObject.getValue("geometry").jsonObject }
        .filter { it["type"]?.jsonPrimitive?.content == "Polygon" }
    return buildJsonObject {
        put("type", "Polygon")
        putJsonArray("coordinates") {
            add(buildJsonArray {
                listOf(-180.0 to -85.051129, 180.0 to -85.051129, 180.0 to 85.051129, -180.0 to 85.051129, -180.0 to -85.051129)
                    .forEach { (lon, lat) -> add(buildJsonArray { add(lon); add(lat) }) }
            })
            polygons.forEach { add(JsonArray(it.getValue("coordinates").jsonArray.first().jsonArray.reversed())) }
        }
    }.toString()
}
