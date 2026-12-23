package dev.mokveld.safari.server

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.CommunityPage
import dev.mokveld.safari.community.HttpCommunityTransport
import dev.mokveld.safari.community.PublicSighting
import dev.mokveld.safari.community.PublicSpecies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import java.nio.file.Path
import java.sql.DriverManager
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CommunityServerTest {
    @BeforeEach
    fun loadBundledCatalogue() {
        runBlocking { BundledParkCatalogue.load() }
    }

    private val token = "a".repeat(43)
    private val access
        get() =
            TesterAccess.fromCredentials(
                listOf(TesterCredential("fixture", TesterAccess.tokenHash(token))),
            )

    @TempDir lateinit var directory: Path
    private val observedAt = Instant.parse("2026-12-17T10:00:00.123456789Z")
    private val clock =
        object : Clock {
            override fun now() = observedAt + 1.hours
        }

    private fun sighting() =
        PublicSighting(UUID.randomUUID().toString(), "ZAF-KNP-MAM-077", observedAt, -24.9, 31.5)

    @Test
    fun `catalog accepts exactly seven species and rejects all personal species`() {
        val store = CommunityStore(directory.resolve("species.sqlite"), clock)
        val animals = BundledParkCatalogue.value.species
        val expected =
            setOf(
                "ZAF-KNP-MAM-077",
                "ZAF-KNP-MAM-070",
                "ZAF-KNP-MAM-007",
                "ZAF-KNP-MAM-004",
                "ZAF-KNP-MAM-040",
                "ZAF-KNP-MAM-011",
                "ZAF-KNP-MAM-113",
            )
        assertEquals(expected, PublicSpecies.ids)
        animals.forEach { animal ->
            val id = animal.isoId
            val value = sighting().copy(speciesId = id)
            if (id in expected)
                assertEquals(CommunityStore.Publication.Created, store.publish(value))
            else assertThrows(IllegalArgumentException::class.java) { store.publish(value) }
        }
        assertEquals(7, store.changes(0).items.size)
    }

    @Test
    fun `reopen retries preserve timestamps and late observations download incrementally`() {
        val path = directory.resolve("recovery.sqlite")
        val value = sighting()
        val store = CommunityStore(path, clock)
        assertEquals(CommunityStore.Publication.Created, store.publish(value))
        val first = store.changes(0, 1)
        val receivedAt = first.items.single().receivedAt
        val reopened = CommunityStore(path, clock)
        assertEquals(CommunityStore.Publication.Duplicate, reopened.publish(value))
        assertEquals(
            CommunityStore.Publication.Conflict,
            reopened.publish(value.copy(latitude = 0.0)),
        )
        assertEquals(first, reopened.changes(0, 1))
        assertEquals(observedAt, first.items.single().observedAt)
        assertTrue(receivedAt > observedAt)
        assertTrue(reopened.changes(first.nextCursor).items.isEmpty())
        val late =
            value.copy(
                id = UUID.randomUUID().toString(),
                observedAt = Instant.parse("2020-01-01T00:00:00Z"),
            )
        reopened.publish(late)
        assertTrue(reopened.changes(first.nextCursor).items.isEmpty())
        val recent =
            value.copy(id = UUID.randomUUID().toString(), observedAt = observedAt - 1.hours)
        reopened.publish(recent)
        val second = reopened.changes(first.nextCursor)
        assertEquals(recent.observedAt, second.items.single().observedAt)
        assertTrue(second.nextCursor > first.nextCursor)
        DriverManager.getConnection("jdbc:sqlite:$path").use { connection ->
            connection.createStatement().use { query ->
                query
                    .executeQuery(
                        "SELECT observedAt,receivedAt,typeof(observedAt),typeof(receivedAt) FROM sightings ORDER BY sequence LIMIT 1",
                    )
                    .use { row ->
                        assertTrue(row.next())
                        assertEquals(observedAt.toString(), row.getString(1))
                        assertEquals(receivedAt.toString(), row.getString(2))
                        assertEquals("text", row.getString(3))
                        assertEquals("text", row.getString(4))
                    }
            }
        }
    }

    @Test
    fun `HTTP uses ISO strings and rejects malformed timestamps and visibility flags`() =
        testApplication {
            val store = CommunityStore(directory.resolve("http.sqlite"), clock)
            application { communityModule(store, access = access) }
            val authenticated = createClient { defaultRequest { bearerAuth(token) } }
            val value = sighting()
            val body = Json.encodeToString(value)
            suspend fun publish(text: String) =
                authenticated.post("/v1/sightings") {
                    contentType(ContentType.Application.Json)
                    setBody(text)
                }
            assertEquals(HttpStatusCode.Created, publish(body).status)
            assertEquals(HttpStatusCode.OK, publish(body).status)
            assertEquals(
                HttpStatusCode.Conflict,
                publish(Json.encodeToString(value.copy(latitude = 0.0))).status,
            )
            // Equivalent offsets deserialize to the same Instant and retry the same record.
            assertEquals(
                HttpStatusCode.OK,
                publish(body.replace(observedAt.toString(), "2026-12-17T12:00:00.123456789+02:00"))
                    .status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                publish(body.replace("\"observedAt\":\"$observedAt\"", "\"observedAt\":123"))
                    .status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                publish(body.replace(observedAt.toString(), "2026-12-17")).status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                publish(body.dropLast(1) + ",\"public\":true}").status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                publish(Json.encodeToString(value.copy(speciesId = "ZAF-KNP-MAM-021"))).status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                publish(Json.encodeToString(value.copy(speciesId = "ZAF-KNP-MAM-141"))).status,
            )
            assertEquals(HttpStatusCode.BadRequest, publish(body.replace("31.5", "181.0")).status)
            assertEquals(
                HttpStatusCode.BadRequest,
                authenticated.get("/v1/sightings?after=invalid").status,
            )
            val response = authenticated.get("/v1/sightings?after=0")
            assertEquals(HttpStatusCode.OK, response.status)
            val json = response.bodyAsText()
            val page = Json.decodeFromString<CommunityPage>(json)
            assertEquals(observedAt, page.items.single().observedAt)
            assertTrue(json.contains("\"observedAt\":\"$observedAt\""))
            assertFalse(json.contains("Millis"))
            assertEquals(1, store.changes(0).items.size)
        }

    @Test
    fun `concurrent duplicate requests create one immutable record`() {
        val store = CommunityStore(directory.resolve("concurrent.sqlite"), clock)
        val value = sighting()
        val executor = Executors.newFixedThreadPool(4)
        try {
            val results =
                executor.invokeAll(List(8) { Callable { store.publish(value) } }).map { it.get() }
            assertEquals(1, results.count { it == CommunityStore.Publication.Created })
            assertEquals(7, results.count { it == CommunityStore.Publication.Duplicate })
            assertEquals(1, store.changes(0).items.size)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `real socket client retries against local Ktor server`() = runBlocking {
        Assumptions.assumeTrue(System.getenv("COMMUNITY_HTTP_TEST") == "1")
        LocalCommunityServer(directory.resolve("socket.sqlite"), port = 0, access = access).use {
            server ->
            HttpCommunityTransport("http://127.0.0.1:${server.port}", token).use { transport ->
                val value = sighting().copy(observedAt = Clock.System.now() - 1.hours)
                transport.publish(value)
                transport.publish(value)
                val page = transport.download(0)
                assertEquals(1, page.items.size)
                assertEquals(value.observedAt, page.items.single().observedAt)
                assertTrue(transport.download(page.nextCursor).items.isEmpty())
            }
        }
    }
}
