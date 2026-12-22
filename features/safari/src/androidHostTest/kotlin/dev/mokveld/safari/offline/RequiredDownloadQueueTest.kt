package dev.mokveld.safari.offline

import kotlinx.coroutines.*
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RequiredDownloadQueueTest {
    private data class SavedPack(val identity: Int, var resources: Int, var complete: Boolean)

    private class Storage(val packs: MutableMap<String, SavedPack> = mutableMapOf()) {
        val starts = mutableListOf<String>()
        val pauses = mutableListOf<String>()
        val pending = mutableMapOf<String, CompletableDeferred<Unit>>()
        var nextIdentity = 100
        var fail: String? = null
        var creating: CompletableDeferred<Unit>? = null

        fun queue(scope: CoroutineScope) =
            RequiredDownloadQueue(
                scope,
                completedIds = { packs.filterValues { it.complete }.keys },
                downloadAndAwait = { id ->
                    starts += id
                    withContext(NonCancellable) {
                        creating?.await()
                        packs.getOrPut(id) { SavedPack(nextIdentity++, 0, false) }
                    }
                    currentCoroutineContext().ensureActive()
                    fail?.let { error(it) }
                    val saved = checkNotNull(packs[id])
                    saved.resources = maxOf(saved.resources, 1)
                    val done = CompletableDeferred<Unit>().also { pending[id] = it }
                    done.await()
                    saved.resources = 1800
                    saved.complete = true
                },
                pauseAndAwait = { pauses += it },
            )

        fun complete(id: String) {
            checkNotNull(pending[id]).complete(Unit)
        }
    }

    @Test
    fun `completed packs are skipped partial identity resumes and missing packs start sequentially`() =
        runTest {
            val complete = SavedPack(1, 1800, true)
            val partial = SavedPack(2, 500, false)
            val storage = Storage(mutableMapOf("a" to complete, "b" to partial))
            val queue = storage.queue(backgroundScope)
            assertTrue(queue.start(listOf("a", "b", "b", "c")))
            runCurrent()
            assertEquals(listOf("b"), storage.starts)
            assertSame(partial, storage.packs["b"])
            assertEquals(500, partial.resources)
            storage.complete("b")
            runCurrent()
            assertEquals(listOf("b", "c"), storage.starts)
            assertEquals("c", queue.state.value.currentId)
            storage.complete("c")
            runCurrent()
            assertFalse(queue.state.value.active)
            assertSame(complete, storage.packs["a"])
            assertEquals(setOf("a", "b", "c"), storage.packs.keys)
            assertEquals(listOf("b", "c"), storage.pauses)
        }

    @Test
    fun `repeated bulk and individual taps never create another worker`() = runTest {
        val storage = Storage()
        val queue = storage.queue(backgroundScope)
        queue.start(listOf("a", "b"))
        runCurrent()
        repeat(20) {
            assertFalse(queue.start(listOf("a", "b")))
            assertFalse(queue.start(listOf("c")))
        }
        assertEquals(listOf("a"), storage.starts)
        storage.complete("a")
        runCurrent()
        assertEquals(listOf("a", "b"), storage.starts)
        storage.complete("b")
        runCurrent()
        assertEquals(2, storage.packs.size)
    }

    @Test
    fun `error pauses current work stops advancement and explicit retry retains partial progress`() =
        runTest {
            val partial = SavedPack(7, 600, false)
            val storage =
                Storage(mutableMapOf("a" to partial)).apply { fail = "Not enough storage" }
            val queue = storage.queue(backgroundScope)
            queue.start(listOf("a", "b"))
            runCurrent()
            assertEquals("Not enough storage", queue.state.value.error)
            assertFalse(queue.state.value.active)
            assertEquals(listOf("a"), storage.starts)
            assertEquals(listOf("a"), storage.pauses)
            assertEquals(600, partial.resources)
            storage.fail = null
            assertTrue(queue.start(listOf("a", "b")))
            runCurrent()
            assertNull(queue.state.value.error)
            assertSame(partial, storage.packs["a"])
            storage.complete("a")
            runCurrent()
            storage.complete("b")
            runCurrent()
            assertTrue(storage.packs.values.all { it.complete })
        }

    @Test
    fun `Pause all prevents any next section even if the cancelled section later completes`() =
        runTest {
            val storage = Storage()
            val queue = storage.queue(backgroundScope)
            queue.start(listOf("a", "b"))
            runCurrent()
            queue.pause()
            runCurrent()
            assertTrue(queue.state.value.paused)
            assertFalse(queue.state.value.active)
            storage.complete("a")
            runCurrent()
            assertEquals(listOf("a"), storage.starts)
            assertEquals(listOf("a"), storage.pauses)
            assertFalse(storage.packs.getValue("a").complete)
        }

    @Test
    fun `pause during native creation keeps ownership until created pack can be paused`() =
        runTest {
            val creation = CompletableDeferred<Unit>()
            val storage = Storage().apply { creating = creation }
            val queue = storage.queue(backgroundScope)
            queue.start(listOf("a", "b"))
            runCurrent()
            queue.pause()
            runCurrent()
            assertTrue(queue.state.value.stopping)
            assertTrue(queue.state.value.active)
            assertFalse(queue.start(listOf("a", "b")))
            creation.complete(Unit)
            runCurrent()
            assertFalse(queue.state.value.active)
            assertEquals(listOf("a"), storage.starts)
            assertEquals(listOf("a"), storage.pauses)
            val identity = storage.packs.getValue("a").identity
            storage.creating = null
            queue.start(listOf("a"))
            runCurrent()
            assertEquals(identity, storage.packs.getValue("a").identity)
            storage.complete("a")
            runCurrent()
            assertEquals(1, storage.packs.size)
        }

    @Test
    fun `screen navigation does not cancel the application-owned queue`() = runTest {
        val storage = Storage()
        val queue = storage.queue(backgroundScope)
        val screen = launch {
            queue.start(listOf("a", "b"))
            awaitCancellation()
        }
        runCurrent()
        screen.cancelAndJoin()
        assertTrue(queue.state.value.active)
        storage.complete("a")
        runCurrent()
        assertEquals(listOf("a", "b"), storage.starts)
        storage.complete("b")
        runCurrent()
        assertFalse(queue.state.value.active)
    }

    @Test
    fun `reopening reconstructs remaining work from saved packs without automatic startup`() =
        runTest {
            val owner =
                CoroutineScope(
                    backgroundScope.coroutineContext +
                        SupervisorJob(backgroundScope.coroutineContext[Job]),
                )
            val storage =
                Storage(
                    mutableMapOf("a" to SavedPack(1, 1800, true), "b" to SavedPack(2, 450, false)),
                )
            storage.queue(owner).start(listOf("a", "b", "c"))
            runCurrent()
            owner.cancel()
            runCurrent()
            val reopened = Storage(storage.packs.mapValues { it.value.copy() }.toMutableMap())
            val queue = reopened.queue(backgroundScope)
            runCurrent()
            assertFalse(queue.state.value.active)
            assertTrue(reopened.starts.isEmpty())
            queue.start(listOf("a", "b", "c"))
            runCurrent()
            assertEquals(listOf("b"), reopened.starts)
            assertEquals(2, reopened.packs.getValue("b").identity)
            assertEquals(450, reopened.packs.getValue("b").resources)
            reopened.complete("b")
            runCurrent()
            reopened.complete("c")
            runCurrent()
            assertEquals(listOf("b", "c"), reopened.starts)
            assertEquals(3, reopened.packs.size)
        }
}
