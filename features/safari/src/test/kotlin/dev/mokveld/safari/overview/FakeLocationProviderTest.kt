package dev.mokveld.safari.overview

import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.runTest
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.seconds

class FakeLocationProviderTest {

    val graph = createGraph<TestGraph>()
    val subject = graph.safari.fakeLocationProvider

    @Test
    fun name() = graph.runTest {
        subject.start()
        val stateIn = subject.lastWaypoint.stateIn(scope.backgroundScope)
        scope.advanceTimeBy(100.seconds)
        assert(stateIn.value != null)
    }
}