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
)
