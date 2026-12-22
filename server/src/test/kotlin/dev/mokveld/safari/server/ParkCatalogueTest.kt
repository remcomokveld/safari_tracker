package dev.mokveld.safari.server

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.GeoPoint
import dev.mokveld.safari.community.HttpCommunityTransport
import dev.mokveld.safari.community.ParkCatalogue
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.nio.file.Path
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ParkCatalogueTest {
    @org.junit.jupiter.api.BeforeEach
    fun loadBundledCatalogue() {
        kotlinx.coroutines.runBlocking { dev.mokveld.safari.community.BundledParkCatalogue.load() }
    }

    private val token = "a".repeat(43)
    private val access
        get() =
            TesterAccess.fromCredentials(
                listOf(TesterCredential("fixture", TesterAccess.tokenHash(token))),
            )

    @TempDir lateinit var directory: Path
    private val baseline
        get() = BundledParkCatalogue.value

    private fun update() =
        baseline.copy(
            revision = 2,
            name = "Updated Kruger name",
            publishedAt = baseline.publishedAt + 1.days,
        )

    @Test
    fun `catalogue endpoint sends versioned ISO snapshot and unchanged revisions are empty`() =
        testApplication {
            val catalogue = update()
            application {
                communityModule(
                    CommunityStore(directory.resolve("catalogue.sqlite")),
                    catalogue,
                    access,
                )
            }
            val authenticated = createClient { defaultRequest { bearerAuth(token) } }
            val path = "/v1/parks/ZAF-KNP/catalogue"
            val response = authenticated.get("$path?afterRevision=1")
            assertEquals(HttpStatusCode.OK, response.status)
            val text = response.bodyAsText()
            assertEquals(catalogue, Json.decodeFromString<ParkCatalogue>(text))
            assertTrue(text.contains(catalogue.publishedAt.toString()))
            val unchanged = authenticated.get("$path?afterRevision=2")
            assertEquals(HttpStatusCode.NoContent, unchanged.status)
            assertTrue(unchanged.bodyAsText().isEmpty())
            assertEquals(
                HttpStatusCode.BadRequest,
                authenticated.get("$path?afterRevision=invalid").status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                authenticated.get("$path?afterRevision=-1").status,
            )
            assertEquals(
                HttpStatusCode.NotFound,
                authenticated.get("/v1/parks/unknown/catalogue").status,
            )
        }

    @Test
    fun `catalogue cannot drop stable species IDs expand public policy or change an existing revision`() {
        val candidate = update()
        assertEquals(candidate, candidate.validate(baseline))
        assertThrows(IllegalArgumentException::class.java) {
            candidate.copy(schemaVersion = 2).validate(baseline)
        }
        assertThrows(IllegalArgumentException::class.java) {
            candidate.copy(revision = 1).validate(baseline)
        }
        assertThrows(IllegalArgumentException::class.java) {
            candidate.copy(species = candidate.species.drop(1)).validate(baseline)
        }
        assertThrows(IllegalArgumentException::class.java) {
            candidate
                .copy(species = candidate.species + candidate.species.first())
                .validate(baseline)
        }
        assertThrows(IllegalArgumentException::class.java) {
            candidate.copy(featuredSpeciesIds = listOf("unknown")).validate(baseline)
        }
        assertThrows(IllegalArgumentException::class.java) {
            candidate
                .copy(publicSpeciesIds = candidate.publicSpeciesIds + "ZAF-KNP-MAM-021")
                .validate(baseline)
        }
        assertThrows(IllegalArgumentException::class.java) {
            candidate
                .copy(publicSpeciesIds = candidate.publicSpeciesIds + "ZAF-KNP-MAM-141")
                .validate(baseline)
        }
    }

    @Test
    fun `eligibility uses actual polygon with holes and includes outer edges`() {
        val boundary =
            Json.parseToJsonElement(
                    """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Polygon","coordinates":[[[0,0],[4,0],[4,4],[0,4],[0,0]],[[1,1],[2,1],[2,2],[1,2],[1,1]]]},"properties":{}}]}""",
                )
                .let { it as kotlinx.serialization.json.JsonObject }
        val catalogue =
            update().copy(boundary = boundary, center = GeoPoint(3.0, 3.0)).validate(baseline)
        assertTrue(catalogue.contains(GeoPoint(3.0, 3.0)))
        assertTrue(catalogue.contains(GeoPoint(0.0, 2.0)))
        assertFalse(catalogue.contains(GeoPoint(1.5, 1.5)))
        assertFalse(catalogue.contains(GeoPoint(5.0, 2.0)))
        assertFalse(
            baseline.contains(GeoPoint(-25.75, 36.0)),
            "Old broad rectangle included locations outside the park",
        )
        val broken =
            Json.parseToJsonElement("""{"type":"FeatureCollection","features":[]}""")
                as kotlinx.serialization.json.JsonObject
        assertThrows(IllegalArgumentException::class.java) {
            catalogue.copy(boundary = broken).validate(baseline)
        }
        val wrongType =
            Json.parseToJsonElement(
                boundary.toString().replace("\"type\":\"Feature\"", "\"type\":\"invalid\""),
            ) as kotlinx.serialization.json.JsonObject
        assertThrows(IllegalArgumentException::class.java) {
            catalogue.copy(boundary = wrongType).validate(baseline)
        }
    }

    @Test
    fun `Ktor catalogue client downloads once and skips unchanged revision`() = runBlocking {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getenv("COMMUNITY_HTTP_TEST") == "1")
        val catalogue = update()
        LocalCommunityServer(
                directory.resolve("socket.sqlite"),
                port = 0,
                catalogue = catalogue,
                access = access,
            )
            .use { server ->
                HttpCommunityTransport("http://127.0.0.1:${server.port}", token).use { transport ->
                    assertEquals(catalogue, transport.downloadCatalogue(1))
                    assertNull(transport.downloadCatalogue(2))
                }
            }
    }
}
