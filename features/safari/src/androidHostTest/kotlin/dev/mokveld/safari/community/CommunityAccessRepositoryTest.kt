package dev.mokveld.safari.community

import androidx.datastore.core.DataStoreFactory
import inc.dna.coroutines.test.runTest
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.IdentityHashMap
import javax.crypto.KeyGenerator
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CommunityAccessRepositoryTest {
    @TempDir lateinit var directory: Path
    private val token = "s".repeat(43)
    private val endpoint = "https://example.com"
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val stores = IdentityHashMap<CoroutineScope, CommunityAccessStore>()

    private fun file(scope: CoroutineScope): CommunityAccessStore =
        stores.getOrPut(scope) {
            DataStoreCommunityAccessStore(
                DataStoreFactory.create(
                    serializer = EncryptedCommunityAccessSerializer { key },
                    scope = CoroutineScope(scope.coroutineContext + Dispatchers.IO),
                    produceFile = { directory.resolve("access.encrypted").toFile() },
                ),
            )
        }

    @Test
    fun `build defaults survive reopen and preserve existing paused credentials`() = runTest {
        val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
        var expected: StoredCommunityAccess? = null
        try {
            val first = CommunityAccessRepository(file(firstScope), firstScope)
            first.configureIfAbsent(endpoint, token)
            val access = checkNotNull(first.current())
            first.pause(access.generation)
            first.defer(access.generation, Instant.parse("2030-01-01T00:00:00Z"))
            expected = first.current()
        } finally {
            firstScope.coroutineContext.job.cancelAndJoin()
        }
        val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val second = CommunityAccessRepository(file(secondScope), secondScope)
            second.configureIfAbsent("https://another.example.com", "r".repeat(43))
            assertEquals(expected, second.current())
        } finally {
            secondScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `credentials and retry deadline survive encrypted storage reopen without plaintext tokens`() =
        runTest {
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            val deadline = Instant.parse("2026-12-19T12:00:00.123456789Z")
            var expected: StoredCommunityAccess? = null
            try {
                val first = CommunityAccessRepository(file(firstScope), firstScope)
                assertNull(first.current())
                first.configure(endpoint, token)
                val access = checkNotNull(first.current())
                first.defer(access.generation, deadline)
                first.defer(access.generation, deadline - Duration.parse("1m"))
                expected = first.current()
                assertEquals(deadline, expected?.retryNotBefore)
                assertFalse(
                    String(
                            Files.readAllBytes(directory.resolve("access.encrypted")),
                            Charsets.ISO_8859_1,
                        )
                        .contains(token),
                )
                assertFalse(expected.toString().contains(token))
                assertFalse(first.status.value.toString().contains(token))
            } finally {
                firstScope.coroutineContext.job.cancelAndJoin()
            }
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                assertEquals(
                    expected,
                    CommunityAccessRepository(file(secondScope), secondScope).current(),
                )
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun `rejected credentials remain paused after reopen and old responses cannot pause replacements`() =
        runTest {
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            var previousGeneration = ""
            try {
                val first = CommunityAccessRepository(file(firstScope), firstScope)
                first.configure(endpoint, token)
                previousGeneration = checkNotNull(first.current()).generation
                first.pause(previousGeneration)
                assertTrue(checkNotNull(first.current()).paused)
            } finally {
                firstScope.coroutineContext.job.cancelAndJoin()
            }
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val second = CommunityAccessRepository(file(secondScope), secondScope)
                assertTrue(checkNotNull(second.current()).paused)
                second.configure(endpoint, "r".repeat(43))
                second.pause(previousGeneration)
                second.defer(previousGeneration, Instant.parse("2030-01-01T00:00:00Z"))
                assertFalse(checkNotNull(second.current()).paused)
                assertNull(checkNotNull(second.current()).retryNotBefore)
                second.clear()
                assertNull(second.current())
                assertNull(file(secondScope).read())
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun `tampered ciphertext fails closed and invalid endpoint does not overwrite saved access`() =
        runTest {
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val first = CommunityAccessRepository(file(firstScope), firstScope)
                first.configure(endpoint, token)
                try {
                    first.configure("http://public.example.com", token)
                    fail<Unit>("Expected HTTPS requirement")
                } catch (_: IllegalArgumentException) {}
                assertEquals(endpoint, checkNotNull(first.current()).endpoint)
            } finally {
                firstScope.coroutineContext.job.cancelAndJoin()
            }
            val path = directory.resolve("access.encrypted")
            val bytes = Files.readAllBytes(path)
            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
            Files.write(path, bytes)
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                assertNull(CommunityAccessRepository(file(secondScope), secondScope).current())
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun `failed credential update leaves the prior committed access usable after reopen`() =
        runTest {
            val scope = CoroutineScope(coroutineContext + SupervisorJob())
            val encrypted = file(scope)
            var failWrites = false
            val store =
                object : CommunityAccessStore {
                    override suspend fun read() = encrypted.read()

                    override suspend fun write(value: StoredCommunityAccess?) {
                        if (failWrites) throw IOException("simulated write failure")
                        encrypted.write(value)
                    }
                }
            try {
                val repository = CommunityAccessRepository(store, scope)
                repository.configure(endpoint, token)
                failWrites = true
                try {
                    repository.configure(endpoint, "t".repeat(43))
                    fail<Unit>("Expected failed durable write")
                } catch (_: IOException) {}
                assertEquals(token, checkNotNull(repository.current()).token)
                assertEquals(token, checkNotNull(file(scope).read()).token)
            } finally {
                scope.coroutineContext.job.cancelAndJoin()
            }
            val reopenedScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                assertEquals(
                    token,
                    checkNotNull(
                            CommunityAccessRepository(file(reopenedScope), reopenedScope).current(),
                        )
                        .token,
                )
            } finally {
                reopenedScope.coroutineContext.job.cancelAndJoin()
            }
        }
}
