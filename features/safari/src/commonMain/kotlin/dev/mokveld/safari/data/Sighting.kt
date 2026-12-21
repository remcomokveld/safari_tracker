package dev.mokveld.safari.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
@Immutable
data class Sighting(
    val time: Instant,
    val location: Waypoint.Point,
    val animal: Animal,
    val id: String? = null,
)
