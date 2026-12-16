package dev.mokveld.safari.community

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

/** IDs are catalog identifiers, never names or user supplied visibility. */
object PublicSpecies {
    val ids: Set<String> = setOf(
        "ZAF-KNP-MAM-077", "ZAF-KNP-MAM-070", "ZAF-KNP-MAM-007",
        "ZAF-KNP-MAM-004", "ZAF-KNP-MAM-040", "ZAF-KNP-MAM-011", "ZAF-KNP-MAM-113",
    )
    fun contains(id: String): Boolean = id in ids
}

@Serializable
data class PublicSighting(
    val id: String,
    val speciesId: String,
    val observedAtMillis: Long,
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class CommunityRecord(
    val id: String,
    val sequence: Long,
    val speciesId: String,
    val observedAtMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val receivedAtMillis: Long,
)

@Serializable
data class CommunityPage(val items: List<CommunityRecord>, val nextCursor: Long)

interface CommunityTransport {
    /** Return only after an acknowledgement; an uncertain result must be retried. */
    suspend fun publish(sighting: PublicSighting)
    suspend fun download(after: Long): CommunityPage
}

/** Blocking network calls are confined to the sync job's IO dispatcher. */
class HttpCommunityTransport(private val baseUrl: String) : CommunityTransport {
    init {
        val url = URL(baseUrl)
        require(url.protocol == "https" || (url.protocol == "http" && url.host in setOf("127.0.0.1", "localhost", "10.0.2.2")))
        require(url.userInfo == null && url.query == null && url.ref == null)
    }

    override suspend fun publish(sighting: PublicSighting) {
        require(PublicSpecies.contains(sighting.speciesId))
        request("POST", "", Json.encodeToString(sighting))
    }

    override suspend fun download(after: Long): CommunityPage =
        Json.decodeFromString(request("GET", "?after=$after&limit=100", null))

    private fun request(method: String, suffix: String, body: String?): String {
        val connection = URL("${baseUrl.trimEnd('/')}/v1/sightings$suffix").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            check(connection.responseCode in 200..299) { "Community HTTP ${connection.responseCode}" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally { connection.disconnect() }
    }
}
