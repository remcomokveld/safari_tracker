package dev.mokveld.safari.data

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
data class Waypoint(
    val time: Instant,
    val location: Point,
) {
    constructor(
        time: Instant,
        lat: Double,
        long: Double
    ) : this(time, Point(lat = lat, long = long))

    @Serializable
    data class Point(val lat: Double, val long: Double)
}
