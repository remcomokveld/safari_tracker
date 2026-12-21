package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.spatialk.geojson.Position
import kotlin.math.*

internal fun routeMapRegion(points: List<Waypoint.Point>): PrototypeMapRegion {
    require(points.isNotEmpty())
    val west = points.minOf { it.long }.coerceIn(-179.99999, 179.99998)
    val south = points.minOf { it.lat }.coerceIn(-85.0, 84.99998)
    return PrototypeMapRegion("route-fit", "Route", west, south,
        points.maxOf { it.long }.coerceIn(west + 0.00001, 180.0),
        points.maxOf { it.lat }.coerceIn(south + 0.00001, 85.0), 13)
}

/** Fit in Mercator space, reserving screen space for floating controls without a viewport-bounds constraint. */
internal fun fitMapRegion(region: PrototypeMapRegion, width: Double, height: Double,
    topPadding: Double = 56.0, bottomPadding: Double = 56.0, maxZoom: Double = 16.0): CameraPosition {
    val top = topPadding.coerceIn(0.0, height * 0.22)
    val bottom = bottomPadding.coerceIn(0.0, height * 0.4)
    val side = min(32.0, width * 0.12)
    val north = mercatorY(region.north)
    val south = mercatorY(region.south)
    val zoom = min(log2((width - 2 * side).coerceAtLeast(1.0) / (512 * ((region.east - region.west) / 360))),
        log2((height - top - bottom).coerceAtLeast(1.0) / (512 * (south - north)))).coerceIn(0.0, maxZoom)
    val centerY = (north + south) / 2 + (bottom - top) / (2 * 512 * 2.0.pow(zoom))
    return CameraPosition(center = Position(longitude = (region.west + region.east) / 2,
        latitude = Math.toDegrees(atan(sinh(PI * (1 - 2 * centerY))))), zoom = zoom)
}
