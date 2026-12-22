package dev.mokveld.safari.server

import dev.mokveld.safari.community.BundledParkCatalogue
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ServerConfigurationTest {
    @BeforeEach
    fun loadBundledCatalogue() {
        runBlocking { BundledParkCatalogue.load() }
    }

    @TempDir lateinit var directory: Path

    @Test
    fun `local defaults remain loopback and positional arguments override environment`() {
        val local = ServerConfiguration.from(emptyArray(), emptyMap())
        assertEquals("127.0.0.1", local.bindHost)
        assertEquals(8787, local.port)
        assertEquals(Path.of("community.sqlite"), local.database)
        assertNull(local.catalogue)
        val configured =
            ServerConfiguration.from(
                arrayOf("custom.sqlite", "9000", "custom.json"),
                mapOf(
                    "BIND_HOST" to "0.0.0.0",
                    "PORT" to "8080",
                    "DATABASE_PATH" to "/data/community.sqlite",
                    "CATALOGUE_PATH" to "/config/catalogue.json",
                ),
            )
        assertEquals("0.0.0.0", configured.bindHost)
        assertEquals(9000, configured.port)
        assertEquals(Path.of("custom.sqlite"), configured.database)
        assertEquals(Path.of("custom.json"), configured.catalogue)
    }

    @Test
    fun `container environment supplies runtime paths and port without command arguments`() {
        val config =
            ServerConfiguration.from(
                emptyArray(),
                mapOf(
                    "BIND_HOST" to "0.0.0.0",
                    "PORT" to "8080",
                    "DATABASE_PATH" to "/data/community.sqlite",
                    "CATALOGUE_PATH" to "/config/catalogue.json",
                ),
            )
        assertEquals(
            ServerConfiguration(
                "0.0.0.0",
                8080,
                Path.of("/data/community.sqlite"),
                Path.of("/config/catalogue.json"),
            ),
            config,
        )
        assertNull(ServerConfiguration.from(emptyArray(), mapOf("CATALOGUE_PATH" to "")).catalogue)
    }

    @Test
    fun `invalid runtime settings fail before starting the server`() {
        for (port in listOf("0", "65536", "not-a-port", "")) {
            assertThrows(IllegalArgumentException::class.java) {
                ServerConfiguration.from(emptyArray(), mapOf("PORT" to port))
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServerConfiguration.from(emptyArray(), mapOf("BIND_HOST" to ""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServerConfiguration.from(emptyArray(), mapOf("DATABASE_PATH" to ""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ServerConfiguration.from(arrayOf("a", "1", "b", "extra"), emptyMap())
        }
    }

    @Test
    fun `health endpoint is available after initializing an initially missing data directory`() =
        testApplication {
            val store = CommunityStore(directory.resolve("nested/data/community.sqlite"))
            application { communityModule(store) }
            val response = client.get("/health")
            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("ok", response.bodyAsText())
        }
}
