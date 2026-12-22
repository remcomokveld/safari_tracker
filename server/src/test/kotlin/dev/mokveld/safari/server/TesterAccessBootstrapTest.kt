package dev.mokveld.safari.server

import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TesterAccessBootstrapTest {
    @TempDir lateinit var directory: Path
    private val token = "c".repeat(43)
    private val entry
        get() = TesterCredential("bootstrap", TesterAccess.tokenHash(token))

    private fun seed() = Json.encodeToString(listOf(entry))

    @Test
    fun `first startup persists complete validated hashes and later startup keeps revocation`() {
        val path = directory.resolve("access/testers.json")
        TesterAccessBootstrap.initialize(path, seed())
        assertEquals("bootstrap", TesterAccess.fromFile(path).authenticate(token))
        assertFalse(Files.readString(path).contains(token))
        TesterTokenCommand.run(arrayOf("revoke-token", "bootstrap", path.toString()))
        val revoked = Files.readString(path)
        TesterAccessBootstrap.initialize(path, seed())
        assertEquals(revoked, Files.readString(path))
        assertNull(TesterAccess.fromFile(path).authenticate(token))
    }

    @Test
    fun `missing malformed and corrupt configuration fail closed without overwriting data`() {
        val path = directory.resolve("access/testers.json")
        TesterAccessBootstrap.initialize(path, null)
        assertFalse(Files.exists(path))
        assertThrows(IllegalArgumentException::class.java) {
            TesterAccessBootstrap.initialize(path, "invalid")
        }
        assertFalse(Files.exists(path))
        Files.createDirectories(path.parent)
        Files.writeString(path, "invalid existing file")
        TesterAccessBootstrap.initialize(path, seed())
        assertEquals("invalid existing file", Files.readString(path))
        assertThrows(Exception::class.java) { TesterAccess.fromFile(path) }
    }

    @Test
    fun `concurrent initializers never overwrite the winning complete snapshot`() {
        val path = directory.resolve("testers.json")
        val executor = Executors.newFixedThreadPool(4)
        try {
            val tasks =
                (1..8).map { index ->
                    Callable {
                        val unique = entry.copy(id = "tester-$index")
                        TesterAccessBootstrap.initialize(path, Json.encodeToString(listOf(unique)))
                    }
                }
            executor.invokeAll(tasks).forEach { it.get() }
            val entries = TesterAccess.read(path)
            assertEquals(1, entries.size)
            assertTrue(entries.single().id.startsWith("tester-"))
            assertNotNull(TesterAccess.fromFile(path).authenticate(token))
        } finally {
            executor.shutdownNow()
        }
    }
}
