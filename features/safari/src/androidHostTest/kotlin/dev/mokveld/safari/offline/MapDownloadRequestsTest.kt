package dev.mokveld.safari.offline

import dev.mokveld.safari.storage.ReopenableDataStores
import inc.dna.coroutines.test.runTest
import java.io.File
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class MapDownloadRequestsTest {
    @TempDir lateinit var directory: File
    private val ids = RequiredMapPlan.sections.take(2).map { it.id }

    @Test
    fun `selection and acknowledged Pause survive DataStore reopen without WorkManager`() =
        runTest {
            val stores = ReopenableDataStores(directory, coroutineContext)
            fun open() = MapDownloadRequests(stores.provider, stores.scope)
            try {
                val first = open()
                assertFalse(first.current().pending)
                first.request(ids)
                val saved = first.current()
                stores.reopen()
                val reopened = open()
                assertEquals(saved, reopened.current())
                assertTrue(reopened.current().pending)
                reopened.pause()
                stores.reopen()
                val paused = open()
                assertTrue(paused.current().paused)
                assertFalse(paused.current().pending)
                paused.request(ids)
                assertTrue(paused.current().pending)
                assertNotEquals(saved.generation, paused.current().generation)
            } finally {
                stores.close()
            }
        }

    @Test
    fun `old completion cannot consume replacement request and permanent errors need explicit resume`() =
        runTest {
            val stores = ReopenableDataStores(directory, coroutineContext)
            fun open() = MapDownloadRequests(stores.provider, stores.scope)
            try {
                val store = open()
                store.request(ids)
                val old = store.current().generation
                store.pause()
                store.request(ids.take(1))
                val next = store.current().generation
                store.complete(old)
                assertTrue(store.current().pending)
                store.fail(next, "Free storage")
                stores.reopen()
                val reopened = open()
                assertFalse(reopened.current().pending)
                assertEquals("Free storage", reopened.current().error)
                reopened.request(ids)
                assertTrue(reopened.current().pending)
                reopened.complete(reopened.current().generation)
                stores.reopen()
                assertFalse(open().current().pending)
            } finally {
                stores.close()
            }
        }
}
