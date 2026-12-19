package dev.mokveld.safari.offline

import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MapDownloadRequestsTest {
    private val ids = RequiredMapPlan.sections.take(2).map { it.id }

    @Test fun `selection and acknowledged Pause survive storage reopen without WorkManager`() = runTest {
        val file = Files.createTempDirectory("map-intent").resolve("request.json").toFile()
        try {
            val first = MapDownloadRequests(file)
            assertFalse(first.current().pending)
            first.request(ids)
            val saved = first.current()
            val reopened = MapDownloadRequests(file)
            assertEquals(saved, reopened.current())
            assertTrue(reopened.current().pending)
            reopened.pause()
            val paused = MapDownloadRequests(file)
            assertTrue(paused.current().paused)
            assertFalse(paused.current().pending)
            paused.request(ids)
            assertTrue(paused.current().pending)
            assertNotEquals(saved.generation, paused.current().generation)
        } finally { file.parentFile.deleteRecursively() }
    }

    @Test fun `old completion cannot consume a replacement request and permanent errors need explicit resume`() = runTest {
        val file = Files.createTempDirectory("map-intent").resolve("request.json").toFile()
        try {
            val store = MapDownloadRequests(file)
            store.request(ids)
            val old = store.current().generation
            store.pause(); store.request(ids.take(1))
            val next = store.current().generation
            store.complete(old)
            assertTrue(store.current().pending)
            store.fail(next, "Free storage")
            val reopened = MapDownloadRequests(file)
            assertFalse(reopened.current().pending)
            assertEquals("Free storage", reopened.current().error)
            reopened.request(ids)
            assertTrue(reopened.current().pending)
            reopened.complete(reopened.current().generation)
            assertFalse(MapDownloadRequests(file).current().pending)
        } finally { file.parentFile.deleteRecursively() }
    }
}
