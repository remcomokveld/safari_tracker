package dev.mokveld.safari.transfers

import inc.dna.coroutines.test.runTest
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferExecutionTest {
    @Test
    fun `foreground starts directly and explicit requests bypass retry delay`() = runTest {
        var calls = 0
        val execution =
            TransferExecution(backgroundScope) {
                calls++
                TransferOutcome.Retry
            }
        execution.setForeground(true)
        runCurrent()
        assertEquals(1, calls)
        execution.request()
        runCurrent()
        assertEquals(2, calls)
        execution.setForeground(false)
        advanceTimeBy(60.seconds)
        runCurrent()
        assertEquals(2, calls)
    }

    @Test
    fun `worker and foreground share one attempt and worker cancellation does not stop foreground`() =
        runTest {
            var calls = 0
            var cleaned = false
            val finish = CompletableDeferred<Unit>()
            val execution =
                TransferExecution(backgroundScope) {
                    calls++
                    try {
                        finish.await()
                        TransferOutcome.Complete
                    } finally {
                        cleaned = true
                    }
                }
            execution.setForeground(true)
            runCurrent()
            val worker = launch { execution.fromBackground() }
            runCurrent()
            assertEquals(1, calls)
            worker.cancelAndJoin()
            assertFalse(cleaned)
            finish.complete(Unit)
            runCurrent()
            assertTrue(cleaned)
            assertEquals(TransferOutcome.Complete, execution.state.value.outcome)
            execution.setForeground(false)
        }

    @Test
    fun `leaving foreground retains worker ownership and last owner cancellation awaits cleanup`() =
        runTest {
            var cleaned = false
            val cleanup = CompletableDeferred<Unit>()
            val execution =
                TransferExecution(backgroundScope) {
                    try {
                        awaitCancellation()
                    } finally {
                        withContext(NonCancellable) {
                            cleanup.await()
                            cleaned = true
                        }
                    }
                }
            execution.setForeground(true)
            runCurrent()
            val worker = launch { execution.fromBackground() }
            runCurrent()
            execution.setForeground(false)
            runCurrent()
            assertFalse(cleaned)
            worker.cancel()
            runCurrent()
            assertFalse(worker.isCompleted)
            cleanup.complete(Unit)
            runCurrent()
            worker.join()
            assertTrue(cleaned)
        }

    @Test
    fun `pause cleanup finishes and foreground can resume without another worker`() = runTest {
        var calls = 0
        var cleaned = false
        var requested = true
        val execution =
            TransferExecution(backgroundScope) {
                if (!requested) return@TransferExecution TransferOutcome.Complete
                calls++
                if (calls == 1)
                    try {
                        awaitCancellation()
                    } finally {
                        cleaned = true
                    }
                TransferOutcome.Complete
            }
        execution.setForeground(true)
        runCurrent()
        requested = false
        execution.stop()
        runCurrent()
        assertTrue(cleaned)
        requested = true
        execution.request()
        runCurrent()
        assertEquals(2, calls)
        execution.setForeground(false)
    }

    @Test
    fun `foreground takeover waits for cancelled worker cleanup then starts without retry delay`() =
        runTest {
            var calls = 0
            val cleanup = CompletableDeferred<Unit>()
            val execution =
                TransferExecution(backgroundScope) {
                    calls++
                    if (calls == 1)
                        try {
                            awaitCancellation()
                        } finally {
                            withContext(NonCancellable) { cleanup.await() }
                        }
                    TransferOutcome.Complete
                }
            val worker = launch { execution.fromBackground() }
            runCurrent()
            worker.cancel()
            runCurrent()
            execution.setForeground(true)
            runCurrent()
            assertEquals(1, calls)
            cleanup.complete(Unit)
            runCurrent()
            assertEquals(2, calls)
            worker.join()
            execution.setForeground(false)
        }
}
