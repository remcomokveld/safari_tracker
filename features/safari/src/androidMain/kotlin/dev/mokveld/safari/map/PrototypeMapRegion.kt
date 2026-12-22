package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import kotlin.math.*
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.spatialk.geojson.BoundingBox
import org.maplibre.spatialk.geojson.Position

internal data class PrototypeMapRegion(
    val id: String,
    val title: String,
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
    val maxOfflineZoom: Int,
) {
    init {
        require(west >= -180 && east <= 180 && west < east)
        require(south >= -85.051129 && north <= 85.051129 && south < north)
        require(maxOfflineZoom in 0..14)
    }

    val bounds
        get() = BoundingBox(west = west, south = south, east = east, north = north)

    // Count every tile intersecting the bounding box, conservatively including boundary tiles.
    fun tileCount(): Int = countTiles(maxOfflineZoom)

    private fun countTiles(maxZoom: Int): Int =
        (0..maxZoom).sumOf { zoom ->
            val n = 2.0.pow(zoom)
            val x0 = floor((west + 180) / 360 * n).toInt()
            val x1 = floor((east + 180) / 360 * n).toInt()
            val y0 = floor(mercatorY(north) * n).toInt()
            val y1 = floor(mercatorY(south) * n).toInt()
            (x1 - x0 + 1) * (y1 - y0 + 1)
        }
}

internal val PrototypePark =
    PrototypeMapRegion(
        "kruger-overview-v1",
        "Kruger overview",
        30.8877657,
        -25.5301585,
        32.033588,
        -22.32839,
        11,
    )

internal fun prototypeDriveRegion(points: List<Waypoint>): PrototypeMapRegion {
    require(points.isNotEmpty())
    return PrototypeMapRegion(
        "kruger-drive-v1",
        "Skukuza sample-drive detail",
        points.minOf { it.location.long } - 0.025,
        points.minOf { it.location.lat } - 0.025,
        points.maxOf { it.location.long } + 0.025,
        points.maxOf { it.location.lat } + 0.025,
        14,
    )
}

internal fun mercatorY(latitude: Double): Double {
    val s = sin(Math.toRadians(latitude.coerceIn(-85.051129, 85.051129)))
    return 0.5 - ln((1 + s) / (1 - s)) / (4 * PI)
}

/** A size-dependent fit independent of the renderer's previous camera constraints. */
internal fun prototypeFit(
    region: PrototypeMapRegion,
    widthDp: Double,
    heightDp: Double,
): CameraPosition {
    val northY = mercatorY(region.north)
    val southY = mercatorY(region.south)
    val width = (widthDp - min(48.0, widthDp * 0.24)).coerceAtLeast(1.0)
    val height = (heightDp - min(112.0, heightDp * 0.44)).coerceAtLeast(1.0)
    val xSpan = ((region.east - region.west) / 360).coerceAtLeast(1e-7)
    val ySpan = (southY - northY).coerceAtLeast(1e-7)
    val latitude = Math.toDegrees(atan(sinh(PI * (1 - 2 * (northY + southY) / 2))))
    return CameraPosition(
        center = Position(longitude = (region.west + region.east) / 2, latitude = latitude),
        zoom = min(log2(width / (512 * xSpan)), log2(height / (512 * ySpan))).coerceIn(0.0, 16.0),
    )
}
