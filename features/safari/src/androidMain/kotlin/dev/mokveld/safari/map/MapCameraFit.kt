package dev.mokveld.safari.map

import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import kotlin.math.*
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.spatialk.geojson.Position

internal fun routeMapRegion(points: List<Waypoint.Point>): PrototypeMapRegion {
    require(points.isNotEmpty())
    val west = points.minOf { it.long }.coerceIn(-179.99999, 179.99998)
    val south = points.minOf { it.lat }.coerceIn(-85.0, 84.99998)
    return PrototypeMapRegion(
        "route-fit",
        "Route",
        west,
        south,
        points.maxOf { it.long }.coerceIn(west + 0.00001, 180.0),
        points.maxOf { it.lat }.coerceIn(south + 0.00001, 85.0),
        13,
    )
}

/**
 * Fit in Mercator space, reserving screen space for floating controls without a viewport-bounds
 * constraint.
 */
internal fun fitMapRegion(
    region: PrototypeMapRegion,
    width: Double,
    height: Double,
    topPadding: Double = 56.0,
    bottomPadding: Double = 56.0,
    maxZoom: Double = 16.0,
): CameraPosition {
    val top = topPadding.coerceIn(0.0, height * 0.22)
    val bottom = bottomPadding.coerceIn(0.0, height * 0.4)
    val side = min(32.0, width * 0.12)
    val north = mercatorY(region.north)
    val south = mercatorY(region.south)
    val zoom =
        min(
                log2(
                    (width - 2 * side).coerceAtLeast(1.0) /
                        (512 * ((region.east - region.west) / 360)),
                ),
                log2((height - top - bottom).coerceAtLeast(1.0) / (512 * (south - north))),
            )
            .coerceIn(0.0, maxZoom)
    val centerY = (north + south) / 2 + (bottom - top) / (2 * 512 * 2.0.pow(zoom))
    return CameraPosition(
        center =
            Position(
                longitude = (region.west + region.east) / 2,
                latitude = Math.toDegrees(atan(sinh(PI * (1 - 2 * centerY)))),
            ),
        zoom = zoom,
    )
}

/** Fit the whole selected group, rather than taking a fixed zoom step around its first member. */
internal fun sightingGroupCamera(
    sightings: List<Sighting>,
    width: Double,
    height: Double,
    topPadding: Double,
    bottomPadding: Double,
    minimumZoom: Double,
): CameraPosition? {
    require(sightings.isNotEmpty())
    val points = sightings.map { it.location }
    // Coincident observations remain distinct records, but cannot be separated geographically.
    if (points.distinct().size == 1) return null
    if (width <= 0 || height <= 0) return null
    // Unlike the overview, a selected group must respect the full control/marker insets,
    // including on short screens. Fit in the remaining space, then offset its center.
    val usableHeight = (height - topPadding - bottomPadding - 96.0).coerceAtLeast(1.0)
    val fitted = fitMapRegion(routeMapRegion(points), width, usableHeight, 0.0, 0.0, maxZoom = 16.0)
    val zoom = fitted.zoom.coerceIn(minimumZoom, 16.0)
    val centerY =
        mercatorY(fitted.center.latitude) + (bottomPadding - topPadding) / (2 * 512 * 2.0.pow(zoom))
    return CameraPosition(
        center =
            Position(
                longitude = fitted.center.longitude,
                latitude = Math.toDegrees(atan(sinh(PI * (1 - 2 * centerY)))),
            ),
        zoom = zoom,
    )
}
