package dev.mokveld.safari.offline

import inc.dna.coroutines.test.runTest
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MapPreparationReadinessTest {
    private fun complete() =
        RequiredMapPlan.sections.map {
            LocalPackStatus(it.id, true, true, true, 1500, 1500, 28_000_000, 1400)
        }

    @Test
    fun `returning home rereads final native completion instead of cached partial status`() =
        runTest {
            var native = complete().map { it.copy(complete = false, downloaded = 1400) }
            val readiness = MapPreparationReadiness({ native }, { true }, { null })
            readiness.refresh()
            assertFalse(readiness.state.value.ready)
            // A native completion has arrived, but the UI's last collected snapshot is still
            // partial.
            native = complete()
            readiness.refresh(deep = true)
            assertTrue(readiness.state.first().ready)
            assertEquals(8, readiness.state.value.packs.count { it.usable })
        }

    @Test
    fun `overlapping initial check cannot overwrite the final ready state`() = runTest {
        var native = emptyList<LocalPackStatus>()
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val readiness =
            MapPreparationReadiness(
                { native },
                {
                    calls++
                    if (calls == 1) {
                        gate.await()
                        false
                    } else true
                },
                { null },
            )
        val initial = launch { readiness.refresh(deep = true) }
        runCurrent()
        native = complete()
        val completion = launch { readiness.refresh() }
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
        initial.join()
        completion.join()
        assertTrue(readiness.state.value.ready)
    }

    @Test
    fun `brief file-check failure after final download retries without another progress event`() =
        runTest {
            var calls = 0
            val readiness = MapPreparationReadiness(::complete, { ++calls > 1 }, { null })
            readiness.refresh(deep = true)
            assertTrue(readiness.state.value.ready)
            assertEquals(2, calls)
        }

    @Test
    fun `damaged files and incomplete packs never qualify despite refresh retries`() = runTest {
        val damaged = MapPreparationReadiness(::complete, { false }, { null })
        damaged.refresh(deep = true)
        assertFalse(damaged.state.value.ready)
        assertNotNull(damaged.state.value.error)
        val missing = MapPreparationReadiness({ complete().dropLast(1) }, { true }, { null })
        missing.refresh(deep = true)
        assertFalse(missing.state.value.ready)
    }

    @Test
    fun `storage failure supersedes an in-flight successful check`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val readiness =
            MapPreparationReadiness(
                ::complete,
                {
                    gate.await()
                    true
                },
                { null },
            )
        val refresh = launch { readiness.refresh() }
        runCurrent()
        readiness.failed("Storage unavailable")
        gate.complete(Unit)
        refresh.join()
        assertFalse(readiness.state.value.ready)
        assertEquals("Storage unavailable", readiness.state.value.error)
    }
}
