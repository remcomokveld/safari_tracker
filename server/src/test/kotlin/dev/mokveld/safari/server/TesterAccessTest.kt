package dev.mokveld.safari.server

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.CommunityRateLimitedException
import dev.mokveld.safari.community.CommunityUnauthorizedException
import dev.mokveld.safari.community.HttpCommunityTransport
import dev.mokveld.safari.community.PublicSighting
import dev.mokveld.safari.community.retryAfterInstant
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TesterAccessTest {
    @BeforeEach
    fun loadBundledCatalogue() {
        runBlocking { BundledParkCatalogue.load() }
    }

    @TempDir lateinit var directory: Path
    private val token = "a".repeat(43)
    private val second = "b".repeat(43)
    private val entries
        get() =
            listOf(
                TesterCredential("alice", TesterAccess.tokenHash(token)),
                TesterCredential("bob", TesterAccess.tokenHash(second)),
            )

    private val now = Instant.parse("2026-12-18T12:00:00Z")

    @Test
    fun `missing unknown disabled expired and malformed credentials fail closed`() {
        val access =
            TesterAccess.fromCredentials(
                entries,
                object : Clock {
                    override fun now() = now
                },
            )
        assertEquals("alice", access.authenticate(token))
        assertNull(access.authenticate("unknown".repeat(9)))
        assertNull(access.authenticate(""))
        assertNull(
            TesterAccess.fromCredentials(listOf(entries.first().copy(enabled = false)))
                .authenticate(token),
        )
        assertNull(
            TesterAccess.fromCredentials(
                    listOf(entries.first().copy(expiresAt = now)),
                    object : Clock {
                        override fun now() = now
                    },
                )
                .authenticate(token),
        )
        assertThrows(Exception::class.java) {
            TesterAccess.fromFile(directory.resolve("missing.json"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TesterAccess.fromCredentials(listOf(entries.first(), entries.first()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TesterAccess.fromCredentials(listOf(entries.first().copy(tokenSha256 = "bad")))
        }
    }

    @Test
    fun `file revocation and unreadable replacements take effect without restarting`() {
        val file = directory.resolve("testers.json")
        Files.writeString(file, Json.encodeToString(entries))
        val access = TesterAccess.fromFile(file)
        assertEquals("alice", access.authenticate(token))
        TesterTokenCommand.run(arrayOf("revoke-token", "alice", file.toString()))
        assertNull(access.authenticate(token))
        assertEquals("bob", access.authenticate(second))
        Files.writeString(file, "malformed")
        assertNull(access.authenticate(second))
    }

    @Test
    fun `all versioned endpoints require bearer auth while health stays public`() =
        testApplication {
            val store = CommunityStore(directory.resolve("unauthorized.sqlite"))
            application { communityModule(store, access = TesterAccess.fromCredentials(entries)) }
            assertEquals(HttpStatusCode.OK, client.get("/health").status)
            assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/sightings").status)
            assertEquals(
                HttpStatusCode.Unauthorized,
                client.get("/v1/parks/ZAF-KNP/catalogue").status,
            )
            assertEquals(
                HttpStatusCode.Unauthorized,
                client
                    .post("/v1/sightings") {
                        contentType(ContentType.Application.Json)
                        setBody("{}")
                    }
                    .status,
            )
            assertTrue(store.changes(0).items.isEmpty())
            assertEquals(
                HttpStatusCode.OK,
                client.get("/v1/sightings") { bearerAuth(token) }.status,
            )
        }

    @Test
    fun `upload and download limits are separate and scoped to verified tester identity`() =
        testApplication {
            val store = CommunityStore(directory.resolve("limited.sqlite"))
            val limits =
                TesterRateLimits(
                    uploads = RequestLimit(2, 1.hours),
                    downloads = RequestLimit(1, 1.hours),
                )
            application {
                communityModule(
                    store,
                    access = TesterAccess.fromCredentials(entries),
                    limits = limits,
                )
            }
            val value =
                PublicSighting(UUID.randomUUID().toString(), "ZAF-KNP-MAM-077", now, -24.9, 31.5)
            suspend fun publish(bearer: String, payload: PublicSighting = value) =
                client.post("/v1/sightings") {
                    bearerAuth(bearer)
                    contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(payload))
                }
            assertEquals(HttpStatusCode.Created, publish(token).status)
            assertEquals(HttpStatusCode.OK, publish(token).status)
            val rejected = publish(token)
            assertEquals(HttpStatusCode.TooManyRequests, rejected.status)
            assertTrue(checkNotNull(rejected.headers["Retry-After"]).toLong() > 0)
            assertEquals(
                HttpStatusCode.OK,
                client.get("/v1/sightings") { bearerAuth(token) }.status,
            )
            assertEquals(
                HttpStatusCode.TooManyRequests,
                client.get("/v1/sightings") { bearerAuth(token) }.status,
            )
            assertEquals(
                HttpStatusCode.Created,
                publish(second, value.copy(id = UUID.randomUUID().toString())).status,
            )
            assertEquals(
                HttpStatusCode.OK,
                client.get("/v1/sightings") { bearerAuth(second) }.status,
            )
        }

    @Test
    fun `coarse admission limit protects auth work without limiting health`() = testApplication {
        application {
            communityModule(
                CommunityStore(directory.resolve("admission.sqlite")),
                limits = TesterRateLimits(admission = RequestLimit(1, 1.hours)),
            )
        }
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/sightings").status)
        assertEquals(HttpStatusCode.TooManyRequests, client.get("/v1/sightings").status)
        assertEquals(HttpStatusCode.OK, client.get("/health").status)
    }

    @Test
    fun `Retry-After supports delta seconds HTTP dates and malformed fallbacks`() {
        assertEquals(now + 90.seconds, retryAfterInstant("90", now))
        assertEquals(
            Instant.parse("2026-12-19T12:00:00Z"),
            retryAfterInstant("Sat, 19 Dec 2026 12:00:00 GMT", now),
        )
        assertEquals(now + 1.minutes, retryAfterInstant("invalid", now))
        assertEquals(now + 1.minutes, retryAfterInstant(null, now))
        assertEquals(now + 1.seconds, retryAfterInstant("0", now))
        assertEquals(now + 1.seconds, retryAfterInstant("Thu, 17 Dec 2026 12:00:00 GMT", now))
    }

    @Test
    fun `real client surfaces denied access and typed retry deadline`() = runBlocking {
        Assumptions.assumeTrue(System.getenv("COMMUNITY_HTTP_TEST") == "1")
        val limits = TesterRateLimits(downloads = RequestLimit(1, 1.hours))
        LocalCommunityServer(
                directory.resolve("client.sqlite"),
                port = 0,
                access = TesterAccess.fromCredentials(entries),
                limits = limits,
            )
            .use { server ->
                HttpCommunityTransport("http://127.0.0.1:${server.port}").use { anonymous ->
                    try {
                        anonymous.download(0)
                        fail<Unit>("Expected denied access")
                    } catch (_: CommunityUnauthorizedException) {}
                }
                HttpCommunityTransport(
                        "http://127.0.0.1:${server.port}",
                        token,
                        object : Clock {
                            override fun now() = now
                        },
                    )
                    .use { authenticated ->
                        authenticated.download(0)
                        try {
                            authenticated.download(0)
                            fail<Unit>("Expected rate limit")
                        } catch (limited: CommunityRateLimitedException) {
                            assertTrue(limited.retryAt > now)
                        }
                    }
            }
    }
}
