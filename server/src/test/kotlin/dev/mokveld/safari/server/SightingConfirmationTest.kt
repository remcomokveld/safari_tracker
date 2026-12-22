package dev.mokveld.safari.server

import dev.mokveld.safari.community.*
import dev.mokveld.safari.community.BundledParkCatalogue
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import io.ktor.server.testing.testApplication
import java.nio.file.Path
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SightingConfirmationTest {
    @BeforeEach
    fun loadBundledCatalogue() {
        runBlocking { BundledParkCatalogue.load() }
    }

    @TempDir lateinit var directory: Path
    private val now = Instant.parse("2030-01-01T12:00:00.123456789Z")
    private val clock =
        object : Clock {
            override fun now() = now
        }
    private val token = "a".repeat(43)
    private val access
        get() =
            TesterAccess.fromCredentials(
                listOf(TesterCredential("fixture", TesterAccess.tokenHash(token))),
            )

    private fun sighting() =
        PublicSighting(
            UUID.randomUUID().toString(),
            PublicSpecies.ids.first(),
            now - 10.minutes,
            -24.9,
            31.5,
        )

    @Test
    fun `confirmed observations are immutable retry safe and retain original observation times after reopen`() {
        val file = directory.resolve("confirmations.sqlite")
        val store = CommunityStore(file, clock)
        val sighting = sighting()
        store.publish(sighting)
        val seen =
            SightingConfirmation(
                UUID.randomUUID().toString(),
                sighting.id,
                ConfirmationKind.Seen,
                now - 5.minutes,
            )
        assertEquals(
            CommunityStore.ConfirmationPublication.Created,
            store.publishConfirmation(seen, "alice"),
        )
        assertEquals(
            CommunityStore.ConfirmationPublication.Duplicate,
            store.publishConfirmation(seen, "alice"),
        )
        assertEquals(
            CommunityStore.ConfirmationPublication.Conflict,
            store.publishConfirmation(seen.copy(kind = ConfirmationKind.NotFound), "alice"),
        )
        assertEquals(
            CommunityStore.ConfirmationPublication.Conflict,
            store.publishConfirmation(seen, "bob"),
        )
        val laterArrival =
            seen.copy(
                id = UUID.randomUUID().toString(),
                kind = ConfirmationKind.NotFound,
                observedAt = now - 7.minutes,
            )
        store.publishConfirmation(laterArrival, "bob")
        val reopened = CommunityStore(file, clock)
        val first = reopened.confirmationChanges(0, 1)
        assertEquals(seen.observedAt, first.items.single().observedAt)
        assertEquals(now, first.items.single().receivedAt)
        assertEquals(
            laterArrival.observedAt,
            reopened.confirmationChanges(first.nextCursor).items.single().observedAt,
        )
        assertEquals(1, reopened.changes(0).items.size)
    }

    @Test
    fun `unknown sightings impossible times and invalid identities are rejected without polluting the feed`() {
        val store = CommunityStore(directory.resolve("invalid.sqlite"), clock)
        val sighting = sighting()
        val value =
            SightingConfirmation(
                UUID.randomUUID().toString(),
                sighting.id,
                ConfirmationKind.Seen,
                now,
            )
        assertEquals(
            CommunityStore.ConfirmationPublication.UnknownSighting,
            store.publishConfirmation(value, "alice"),
        )
        store.publish(sighting)
        assertThrows(IllegalArgumentException::class.java) {
            store.publishConfirmation(
                value.copy(observedAt = sighting.observedAt - 1.minutes),
                "alice",
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.publishConfirmation(value.copy(observedAt = now + 6.minutes), "alice")
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.publishConfirmation(value.copy(id = "invalid"), "alice")
        }
        assertTrue(store.confirmationChanges(0).items.isEmpty())
    }

    @Test
    fun `confirmation API uses authenticated bounded feeds and idempotent HTTP statuses`() =
        testApplication {
            val store = CommunityStore(directory.resolve("http.sqlite"), clock)
            val parent = sighting()
            store.publish(parent)
            application { communityModule(store, access = access) }
            val value =
                SightingConfirmation(
                    UUID.randomUUID().toString(),
                    parent.id,
                    ConfirmationKind.Seen,
                    now - 1.minutes,
                )
            assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/confirmations").status)
            assertEquals(
                HttpStatusCode.Unauthorized,
                client
                    .post("/v1/confirmations") {
                        contentType(ContentType.Application.Json)
                        setBody(Json.encodeToString(value))
                    }
                    .status,
            )
            suspend fun post(v: SightingConfirmation) =
                client
                    .post("/v1/confirmations") {
                        bearerAuth(token)
                        contentType(ContentType.Application.Json)
                        setBody(Json.encodeToString(v))
                    }
                    .status
            assertEquals(HttpStatusCode.Created, post(value))
            assertEquals(HttpStatusCode.OK, post(value))
            assertEquals(
                HttpStatusCode.Conflict,
                post(value.copy(kind = ConfirmationKind.NotFound)),
            )
            assertEquals(
                HttpStatusCode.NotFound,
                post(
                    value.copy(
                        id = UUID.randomUUID().toString(),
                        sightingId = UUID.randomUUID().toString(),
                    ),
                ),
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                client.get("/v1/confirmations?after=-1") { bearerAuth(token) }.status,
            )
            assertEquals(
                HttpStatusCode.BadRequest,
                client.get("/v1/confirmations?limit=101") { bearerAuth(token) }.status,
            )
            assertEquals(
                HttpStatusCode.Created,
                post(
                    value.copy(id = UUID.randomUUID().toString(), kind = ConfirmationKind.NotFound),
                ),
            )
            val feed = client.get("/v1/confirmations?after=0&limit=100") { bearerAuth(token) }
            assertEquals(HttpStatusCode.OK, feed.status)
            val kinds =
                Json.parseToJsonElement(feed.bodyAsText())
                    .jsonObject
                    .getValue("items")
                    .jsonArray
                    .map { it.jsonObject.getValue("kind").jsonPrimitive.content }
            assertEquals(listOf("Seen", "NotFound"), kinds)
        }

    @Test
    fun `real shared Ktor client exchanges confirmations with the server`() = runBlocking {
        Assumptions.assumeTrue(System.getenv("COMMUNITY_HTTP_TEST") == "1")
        val file = directory.resolve("socket.sqlite")
        val parent = sighting()
        CommunityStore(file)
            .publish(parent.copy(observedAt = Instant.parse("2020-01-01T00:00:00Z")))
        LocalCommunityServer(file, port = 0, access = access).use { server ->
            HttpCommunityTransport("http://127.0.0.1:${server.port}", token).use { transport ->
                val value =
                    SightingConfirmation(
                        UUID.randomUUID().toString(),
                        parent.id,
                        ConfirmationKind.NotFound,
                        Clock.System.now(),
                    )
                transport.publishConfirmation(value)
                transport.publishConfirmation(value)
                val downloaded = transport.downloadConfirmations(0)
                assertEquals(1, downloaded.items.size)
                assertEquals(value.observedAt, downloaded.items.single().observedAt)
                assertEquals(value.kind, downloaded.items.single().kind)
                assertTrue(transport.downloadConfirmations(downloaded.nextCursor).items.isEmpty())
            }
        }
    }
}
