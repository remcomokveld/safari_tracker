package dev.mokveld.safari.community

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** IDs are catalog identifiers, never names or user supplied visibility. */
object PublicSpecies {
    val ids: Set<String> =
        setOf(
            "ZAF-KNP-MAM-077",
            "ZAF-KNP-MAM-070",
            "ZAF-KNP-MAM-007",
            "ZAF-KNP-MAM-004",
            "ZAF-KNP-MAM-040",
            "ZAF-KNP-MAM-011",
            "ZAF-KNP-MAM-113",
        )

    fun contains(id: String): Boolean = id in ids
}

@Serializable
data class PublicSighting(
    val id: String,
    val speciesId: String,
    val observedAt: Instant,
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class CommunityRecord(
    val id: String,
    val sequence: Long,
    val speciesId: String,
    val observedAt: Instant,
    val latitude: Double,
    val longitude: Double,
    val receivedAt: Instant,
)

@Serializable
data class CommunityPage(
    val items: List<CommunityRecord>,
    val nextCursor: Long,
    val visibilityWindow: Duration,
)

interface CommunityTransport {
    /** Return only after an acknowledgement; an uncertain result must be retried. */
    suspend fun publish(sighting: PublicSighting)

    suspend fun download(after: Long): CommunityPage
}

/** Shared Ktor client; Instant's standard serializer uses ISO 8601 strings. */
class HttpCommunityTransport(
    private val baseUrl: String,
    private val bearerToken: String? = null,
    private val clock: Clock = Clock.System,
) : CommunityTransport, CatalogueTransport, ConfirmationTransport, AutoCloseable {
    private val endpoint = "${baseUrl.trimEnd('/')}/v1/sightings"

    init {
        validateCommunityEndpoint(baseUrl)
        require(bearerToken == null || bearerToken.matches(Regex("[A-Za-z0-9_-]{43,128}")))
    }

    // Use platform TLS validation, including Android's hostname-aware network security rules.
    private val client =
        HttpClient(communityHttpEngine()) {
            expectSuccess = false
            defaultRequest { bearerToken?.let { bearerAuth(it) } }
            followRedirects = false
            install(ContentNegotiation) { json() }
            install(HttpTimeout) {
                connectTimeoutMillis = 15.seconds.inWholeMilliseconds
                socketTimeoutMillis = 15.seconds.inWholeMilliseconds
                requestTimeoutMillis = 30.seconds.inWholeMilliseconds
            }
        }

    override suspend fun publish(sighting: PublicSighting) {
        require(PublicSpecies.contains(sighting.speciesId))
        checked(
                client.post(endpoint) {
                    contentType(ContentType.Application.Json)
                    setBody(sighting)
                },
            )
            .bodyAsText()
    }

    override suspend fun download(after: Long): CommunityPage =
        checked(
                client.get(endpoint) {
                    url {
                        parameters.append("after", after.toString())
                        parameters.append("limit", "100")
                    }
                },
            )
            .body()

    override suspend fun downloadCatalogue(afterRevision: Long): ParkCatalogue? {
        val response =
            checked(
                client.get("${baseUrl.trimEnd('/')}/v1/parks/ZAF-KNP/catalogue") {
                    url { parameters.append("afterRevision", afterRevision.toString()) }
                },
            )
        if (response.status == HttpStatusCode.NoContent) return null
        val body = response.bodyAsText()
        require(body.length <= 2_000_000) { "Catalogue is too large" }
        return Json.decodeFromString<ParkCatalogue>(body).validate()
    }

    override suspend fun publishConfirmation(value: SightingConfirmation) {
        checked(
                client.post("${baseUrl.trimEnd('/')}/v1/confirmations") {
                    contentType(ContentType.Application.Json)
                    setBody(value)
                },
            )
            .bodyAsText()
    }

    override suspend fun downloadConfirmations(after: Long): ConfirmationPage =
        checked(
                client.get("${baseUrl.trimEnd('/')}/v1/confirmations") {
                    url {
                        parameters.append("after", after.toString())
                        parameters.append("limit", "100")
                    }
                },
            )
            .body()

    private suspend fun checked(response: HttpResponse): HttpResponse {
        when (response.status) {
            HttpStatusCode.Unauthorized,
            HttpStatusCode.Forbidden -> {
                response.bodyAsText()
                throw CommunityUnauthorizedException()
            }
            HttpStatusCode.TooManyRequests -> {
                val retryAt = retryAfterInstant(response.headers["Retry-After"], clock.now())
                response.bodyAsText()
                throw CommunityRateLimitedException(retryAt)
            }
            else ->
                check(response.status.value in 200..299) {
                    "Community HTTP ${response.status.value}"
                }
        }
        return response
    }

    override fun close() = client.close()
}

internal expect fun communityHttpEngine(): HttpClientEngineFactory<*>
