package dev.mokveld.safari.startup

import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LaunchSplashGateTest {
    @Test
    fun `early readiness removes a later provider immediately and never re-shows`() = runTest {
        var removed = 0
        val reasons = mutableListOf<LaunchReadyReason>()
        val gate = LaunchSplashGate(backgroundScope, onReleased = reasons::add)
        gate.release(LaunchReadyReason.InitialMapFull)
        gate.attach { removed++ }
        gate.release(LaunchReadyReason.MapError)
        advanceTimeBy(10.seconds)
        assertEquals(1, removed)
        assertEquals(listOf(LaunchReadyReason.InitialMapFull), reasons)
        gate.attach { removed++ }
        assertEquals(2, removed)
    }

    @Test
    fun `full initial frame releases without a minimum delay and cancels the deadline`() = runTest {
        var removed = 0
        val reasons = mutableListOf<LaunchReadyReason>()
        val gate = LaunchSplashGate(backgroundScope, onReleased = reasons::add)
        gate.attach { removed++ }
        runCurrent()
        assertEquals(0, removed)
        gate.release(LaunchReadyReason.InitialMapFull)
        assertEquals(1, removed)
        advanceTimeBy(5.seconds)
        assertEquals(listOf(LaunchReadyReason.InitialMapFull), reasons)
    }

    @Test
    fun `missing callback has a bounded three second deadline`() = runTest {
        var removed = 0
        val reasons = mutableListOf<LaunchReadyReason>()
        val gate = LaunchSplashGate(backgroundScope, onReleased = reasons::add)
        gate.attach { removed++ }
        runCurrent()
        advanceTimeBy(2999)
        assertEquals(0, removed)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, removed)
        assertEquals(listOf(LaunchReadyReason.Deadline), reasons)
    }

    @Test
    fun `non-map error and destruction release immediately`() = runTest {
        for (reason in
            listOf(
                LaunchReadyReason.NonMap,
                LaunchReadyReason.MapError,
                LaunchReadyReason.Destroyed,
            )) {
            var removed = 0
            val gate = LaunchSplashGate(backgroundScope)
            gate.attach { removed++ }
            gate.release(reason)
            assertEquals(1, removed)
        }
    }

    @Test
    fun `partial unstyled unfitted and stale-camera frames never release`() {
        var ready = 0
        val gate = InitialMapRenderGate { ready++ }
        gate.frame(true, true, true, true)
        assertEquals(0, ready)
        gate.fitted()
        gate.frame(false, true, true, true)
        gate.frame(true, false, true, true)
        gate.frame(true, true, false, true)
        gate.frame(true, true, true, false)
        assertEquals(0, ready)
        gate.fitting()
        gate.frame(true, true, true, true)
        assertEquals(0, ready)
        gate.fitted()
        gate.frame(true, true, true, true)
        gate.fitting()
        gate.fitted()
        gate.frame(true, true, true, true)
        assertEquals(1, ready)
    }
}
