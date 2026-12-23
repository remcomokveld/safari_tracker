package dev.mokveld.safari.data

import dev.mokveld.foundation.common.datastore.DefaultDataStoreProvider
import dev.mokveld.safari.data.local.DraftPhoto
import dev.mokveld.safari.data.local.ExperienceRepository
import dev.mokveld.safari.data.local.SightingDraft
import dev.mokveld.safari.demo.DemoController
import dev.mokveld.safari.demo.DemoSafariState
import dev.mokveld.safari.demo.DemoScenario
import inc.dna.coroutines.test.runTest
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ExperienceRepositoryTest {
    @TempDir lateinit var directory: File

    private fun repository(scope: CoroutineScope) =
        ExperienceRepository(
            DefaultDataStoreProvider({ spec -> File(directory, "${spec.fileName}.json") }, scope),
            scope,
        )

    @Test
    fun `latest draft edits survive closing and reopening the storage`() = runTest {
        val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
        val first = repository(firstScope)
        val key = "real:drive-start"
        repeat(40) { index ->
            first.saveDraft(
                SightingDraft(key, "operation", "animal-$index", index.toLong(), 30 + index),
            )
        }
        val expected = SightingDraft(key, "operation", "animal-39", 39, 69)
        assertEquals(expected, first.loadDraft(key))
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            assertEquals(expected, repository(secondScope).loadDraft(key))
        } finally {
            secondScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `photo selection and confirmed metadata survive reopening a draft`() = runTest {
        val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
        val draft =
            SightingDraft(
                key = "real:drive",
                operationId = "photo-operation",
                photo =
                    DraftPhoto(SightingPhoto("photo-123", "image/jpeg"), "content://photos/123"),
                photoObservationTime = Instant.parse("2026-12-15T10:00:00Z"),
                photoLocation = Waypoint.Point(-24.99, 31.59),
                photoPlacementConfirmed = true,
            )
        repository(firstScope).apply {
            saveDraft(draft)
            flush()
        }
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            assertEquals(draft, repository(secondScope).loadDraft(draft.key))
        } finally {
            secondScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `real and demo drafts remain separate and stale clears preserve newer work`() = runTest {
        val storeScope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val store = repository(storeScope)
            val real = SightingDraft("real:drive", "new-operation", "lion")
            val demo = SightingDraft("demo:drive", "demo-operation", "leopard")
            store.saveDraft(real)
            store.saveDraft(demo)
            store.clearDraft(real.key, "older-operation")
            assertEquals(real, store.loadDraft(real.key))
            assertEquals(demo, store.loadDraft(demo.key))
            store.clearDraft(real.key, real.operationId)
            assertNull(store.loadDraft(real.key))
            assertEquals(demo, store.loadDraft(demo.key))
        } finally {
            storeScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `demo recovery preserves added sightings original times and finished state`() = runTest {
        val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
        val first = repository(firstScope)
        val time = Instant.parse("2026-12-15T10:00:00Z")
        val animal =
            Animal("ZAF-KNP-MAM-070", "Leopard", "Panthera pardus", Animal.Type.LargeMammal)
        val recorded =
            listOf(Waypoint(time - 2.minutes, -24.0, 31.0), Waypoint(time, -24.01, 31.01))
        val demo = DemoSafariState(first::saveDemo)
        demo.load(DemoScenario.SIGHTINGS_AND_STOPS, listOf(animal), recorded, time)
        val sighting = Sighting(time, recorded.last().location, animal)
        demo.addSighting(sighting, "draft-operation")
        demo.finish()
        val expected = demo.snapshot()
        first.flush()
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val snapshot = checkNotNull(repository(secondScope).loadDemo())
            assertEquals(expected, snapshot)
            val restored = DemoSafariState()
            restored.restore(snapshot)
            assertNull(restored.activeSafari.value)
            assertEquals(demo.sightings.value, restored.sightings.value)
            assertTrue(restored.isSightingSaved("draft-operation"))
        } finally {
            secondScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `live demo GPS origin survives reopening and exit cannot resurrect it`() = runTest {
        val time = Instant.parse("2026-12-15T10:00:00Z")
        val raw = Waypoint(time, 52.0, 5.0)
        val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
        val first = repository(firstScope)
        val controller = DemoController(first)
        controller.restore()
        controller.select(DemoScenario.LIVE_GPS, emptyList(), listOf(raw), time)
        controller.onLocationUpdate(raw)
        controller.state.start(checkNotNull(controller.state.currentWaypoint))
        controller.onLocationUpdate(Waypoint(time + 1.minutes, 52.001, 5.002))
        val expected = controller.state.snapshot()
        first.flush()
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
        try {
            val second = repository(secondScope)
            val recovered = DemoController(second)
            assertEquals(expected, recovered.restore())
            assertTrue(recovered.isRecording.value)
            recovered.onLocationUpdate(Waypoint(time + 2.minutes, 52.002, 5.003))
            val points = checkNotNull(recovered.state.activeSafari.value).waypoints
            assertEquals(3, points.size)
            assertEquals(0.002, points.last().location.lat - points.first().location.lat, 0.000001)
            assertEquals(raw, recovered.state.snapshot().gpsOrigin)
            recovered.exit()
            recovered.onLocationUpdate(Waypoint(time + 3.minutes, 52.003, 5.004))
            assertFalse(recovered.isRecording.value)
            assertNull(second.loadDemo())
        } finally {
            secondScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun `replay anchor survives reopen and draft writes without changing legacy demo storage`() =
        runTest {
            val started = Instant.parse("2026-12-18T10:00:00Z")
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            val first = repository(firstScope)
            first.setDevelopmentReplayDrive(started)
            first.saveDraft(SightingDraft("real:$started", "normal-operation", "lion"))
            first.flush()
            firstScope.coroutineContext.job.cancelAndJoin()
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val reopened = repository(secondScope)
                assertEquals(started, reopened.developmentReplayDrive())
                assertEquals("lion", reopened.loadDraft("real:$started")?.animalId)
                reopened.clearDraft("real:$started", "normal-operation")
                assertEquals(started, reopened.developmentReplayDrive())
                assertNull(reopened.loadDemo())
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun `pending replay start survives process death without converting unrelated existing drives`() =
        runTest {
            val requested = Instant.parse("2026-12-18T10:00:00Z")
            val started = requested + Duration.parse("1s")
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            val first = repository(firstScope)
            first.setDevelopmentReplayPending(requested)
            // Simulate normal SQL commit followed by process death before the completed marker.
            firstScope.coroutineContext.job.cancelAndJoin()
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val recovered = repository(secondScope)
                assertFalse(recovered.recoverDevelopmentReplay(requested - 1.minutes, true))
                assertFalse(recovered.recoverDevelopmentReplay(started, false))
                assertFalse(recovered.recoverDevelopmentReplay(requested + 2.minutes, true))
                assertTrue(recovered.recoverDevelopmentReplay(started, true))
                assertEquals(started, recovered.developmentReplayDrive())
                assertTrue(recovered.recoverDevelopmentReplay(started, true))
                assertFalse(recovered.recoverDevelopmentReplay(started + 1.minutes, true))
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }
}
