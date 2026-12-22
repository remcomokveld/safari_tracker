package dev.mokveld.safari.data

import androidx.compose.runtime.Immutable
import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Serializable
@Immutable
data class Sighting(
    val time: Instant,
    val location: Waypoint.Point,
    val animal: Animal,
    val id: String? = null,
    val photo: SightingPhoto? = null,
)

/** A local photo attachment. Community metadata never includes this reference. */
@Serializable @Immutable data class SightingPhoto(val id: String, val mimeType: String)
