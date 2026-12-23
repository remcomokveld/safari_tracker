package dev.mokveld.safari.data

import android.location.Location
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.flow.StateFlow

@Stable
interface SafariState {
    suspend fun start(waypoint: Waypoint)

    fun startFake()

    suspend fun isSightingSaved(operationId: String): Boolean

    suspend fun addSighting(sighting: Sighting, operationId: String? = null)

    fun finish()

    fun onLocationUpdate(waypoint: Waypoint)

    val sightings: StateFlow<List<Sighting>>
    val mapSightings: StateFlow<List<Sighting>>
        get() = sightings

    val visibilityWindow: StateFlow<Duration?>

    val activeSafari: StateFlow<Safari?>

    @Immutable
    interface Safari {
        val startedAt: Instant

        val finishedAt: Instant?

        val waypoints: List<Waypoint>

        val sightings: List<Sighting>
    }
}

fun Location.asWayPoint() =
    Waypoint(Instant.fromEpochMilliseconds(time), Waypoint.Point(latitude, longitude))
