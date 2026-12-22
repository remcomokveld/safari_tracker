package dev.mokveld.safari.server

import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class TesterCredential(
    val id: String,
    val tokenSha256: String,
    val enabled: Boolean = true,
    val expiresAt: Instant? = null,
)

data class RequestLimit(val requests: Int, val refillPeriod: Duration) {
    init {
        require(requests > 0 && refillPeriod.isPositive() && refillPeriod.isFinite())
    }
}

data class TesterRateLimits(
    val uploads: RequestLimit = RequestLimit(200, 1.minutes),
    val downloads: RequestLimit = RequestLimit(120, 1.minutes),
    val admission: RequestLimit = RequestLimit(2_000, 1.minutes),
)

/**
 * Only hashes are stored on the server. The file is reread so atomic revocation takes effect
 * immediately.
 */
class TesterAccess
private constructor(private val load: () -> List<TesterCredential>, private val clock: Clock) {
    fun authenticate(token: String): String? {
        if (!token.matches(Regex("[A-Za-z0-9_-]{43,128}"))) return null
        val entries =
            try {
                load()
            } catch (_: Exception) {
                return null
            }
        val supplied =
            MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        var identity: String? = null
        entries.forEach { entry ->
            val expected = entry.tokenSha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            val matches = MessageDigest.isEqual(supplied, expected)
            if (
                matches &&
                    entry.enabled &&
                    (entry.expiresAt == null || clock.now() < entry.expiresAt)
            )
                identity = entry.id
        }
        return identity
    }

    companion object {
        fun tokenHash(token: String): String =
            MessageDigest.getInstance("SHA-256")
                .digest(token.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        fun validate(entries: List<TesterCredential>): List<TesterCredential> {
            require(entries.size <= 1_000)
            require(entries.map { it.id }.distinct().size == entries.size)
            require(entries.map { it.tokenSha256.lowercase() }.distinct().size == entries.size)
            require(
                entries.all {
                    it.id.matches(Regex("[A-Za-z0-9_-]{1,64}")) &&
                        it.tokenSha256.matches(Regex("[a-fA-F0-9]{64}"))
                },
            )
            return entries
        }

        fun read(path: Path): List<TesterCredential> {
            require(Files.size(path) <= 131_072) { "Tester credential file is too large" }
            return validate(Json.decodeFromString<List<TesterCredential>>(Files.readString(path)))
        }

        fun fromFile(path: Path, clock: Clock = Clock.System): TesterAccess {
            read(path) // Missing or malformed configuration fails before the server starts.
            return TesterAccess({ read(path) }, clock)
        }

        fun fromCredentials(
            entries: List<TesterCredential>,
            clock: Clock = Clock.System,
        ): TesterAccess {
            val snapshot = validate(entries).toList()
            return TesterAccess({ snapshot }, clock)
        }

        fun denyAll() = fromCredentials(emptyList())
    }
}
