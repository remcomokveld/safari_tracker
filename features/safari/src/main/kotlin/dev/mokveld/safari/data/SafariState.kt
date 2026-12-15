package dev.mokveld.safari.data

import android.location.Location
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Stable
interface SafariState {
    suspend fun start(waypoint: Waypoint)
    fun startFake()
    suspend fun isSightingSaved(operationId: String): Boolean
    suspend fun addSighting(sighting: Sighting, operationId: String? = null)
    fun finish()
    fun onLocationUpdate(waypoint: Waypoint)

    val sightings: StateFlow<List<Sighting>>
    val activeSafari: StateFlow<Safari?>

    @Immutable
    interface Safari {
        val startedAt: Instant

        val finishedAt: Instant?

        val waypoints: List<Waypoint>

        val sightings: List<Sighting>
    }
}

@Serializable
@Immutable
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
    data class Point(val lat: Double, val long: Double) {
        fun asPoint(): com.mapbox.geojson.Point {
            return com.mapbox.geojson.Point.fromLngLat(long, lat)
        }
    }
}

fun Location.asWayPoint() =
    Waypoint(Instant.fromEpochMilliseconds(time), Waypoint.Point(latitude, longitude))

@Serializable
@Immutable
data class Sighting(
    val time: Instant,
    val location: Waypoint.Point,
    val animal: Animal
)
