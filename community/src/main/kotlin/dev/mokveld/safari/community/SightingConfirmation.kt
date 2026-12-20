package dev.mokveld.safari.community

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
enum class ConfirmationKind {
    @SerialName("seen") Seen,
    @SerialName("not_found") NotFound,
}

@Serializable
data class SightingConfirmation(val id: String, val sightingId: String, val kind: ConfirmationKind, val observedAt: Instant)

@Serializable
data class ConfirmationRecord(
    val id: String, val sequence: Long, val sightingId: String,
    val kind: ConfirmationKind, val observedAt: Instant, val receivedAt: Instant,
)

@Serializable
data class ConfirmationPage(val items: List<ConfirmationRecord>, val nextCursor: Long)

interface ConfirmationTransport {
    suspend fun publishConfirmation(value: SightingConfirmation)
    suspend fun downloadConfirmations(after: Long): ConfirmationPage
}
