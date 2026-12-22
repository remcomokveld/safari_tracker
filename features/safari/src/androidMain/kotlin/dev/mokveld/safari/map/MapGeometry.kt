package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import kotlinx.serialization.json.*

internal fun pointGeometry(point: Waypoint.Point): JsonObject = buildJsonObject {
    put("type", "Point")
    putJsonArray("coordinates") {
        add(point.long)
        add(point.lat)
    }
}

internal fun lineGeometry(points: List<Waypoint.Point>): JsonObject = buildJsonObject {
    put("type", "LineString")
    putJsonArray("coordinates") {
        points.forEach { point ->
            add(
                buildJsonArray {
                    add(point.long)
                    add(point.lat)
                },
            )
        }
    }
}

internal fun geometryCollection(geometries: List<JsonObject>): String = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        geometries.forEach { geometry ->
            add(
                buildJsonObject {
                    put("type", "Feature")
                    put("geometry", geometry)
                    putJsonObject("properties") {}
                },
            )
        }
    }
}
    .toString()

internal fun outsideParkMask(parkJson: String): String {
    val polygons =
        Json.parseToJsonElement(parkJson)
            .jsonObject
            .getValue("features")
            .jsonArray
            .map { it.jsonObject.getValue("geometry").jsonObject }
            .filter { it["type"]?.jsonPrimitive?.content == "Polygon" }
    val worldWithParkCutouts = buildJsonObject {
        put("type", "Polygon")
        putJsonArray("coordinates") {
            add(
                buildJsonArray {
                    listOf(
                            -180.0 to -85.051129,
                            180.0 to -85.051129,
                            180.0 to 85.051129,
                            -180.0 to 85.051129,
                            -180.0 to -85.051129,
                        )
                        .forEach { (lon, lat) ->
                            add(
                                buildJsonArray {
                                    add(lon)
                                    add(lat)
                                },
                            )
                        }
                },
            )
            polygons.forEach {
                add(JsonArray(it.getValue("coordinates").jsonArray.first().jsonArray.reversed()))
            }
        }
    }
    // Interior holes are outside the park too, matching catalogue point eligibility.
    val interiorHoles =
        polygons
            .flatMap { it.getValue("coordinates").jsonArray.drop(1) }
            .map { hole ->
                buildJsonObject {
                    put("type", "Polygon")
                    put("coordinates", buildJsonArray { add(hole) })
                }
            }
    return geometryCollection(listOf(worldWithParkCutouts) + interiorHoles)
}

/** Use the same catalogue geometry for the scrim, overview fit and zoomed camera bounds. */
internal fun parkMapRegion(parkJson: String): PrototypeMapRegion {
    val points =
        Json.parseToJsonElement(parkJson).jsonObject.getValue("features").jsonArray.flatMap {
            feature ->
            feature.jsonObject
                .getValue("geometry")
                .jsonObject
                .getValue("coordinates")
                .jsonArray
                .flatMap { ring -> ring.jsonArray.map { point -> point.jsonArray } }
        }
    return PrototypeMapRegion(
        "catalogue-park",
        "Park overview",
        points.minOf { it[0].jsonPrimitive.double },
        points.minOf { it[1].jsonPrimitive.double },
        points.maxOf { it[0].jsonPrimitive.double },
        points.maxOf { it[1].jsonPrimitive.double },
        11,
    )
}
