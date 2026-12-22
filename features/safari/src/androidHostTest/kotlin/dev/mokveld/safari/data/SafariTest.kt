package dev.mokveld.safari.data

import dev.mokveld.location.DefaultWaypointsProvider
import dev.mokveld.location.WaypointsProvider
import dev.mokveld.safari.TestGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraph
import inc.dna.coroutines.test.runTest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Test

class SafariTest {

    @Test
    fun name() =
        createGraph<TestGraph>().runTest {
            val graph = safari
            graph.safariState.activeSafari.launchIn(scope.backgroundScope)
            scope.runCurrent()
            graph.fakeLocationProvider.start()
            scope.runCurrent()
            graph
            assert(graph.safariState.activeSafari.value != null)
        }
}

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, replaces = [DefaultWaypointsProvider::class])
class FakeWaypointsProvider : WaypointsProvider {
    override val currentWaypoint: StateFlow<Waypoint?>
        get() = TODO("Not yet implemented")
}

fun TestGraph.runTest(block: suspend TestGraph.() -> Unit) {
    val graph = this
    scope.runTest { block(graph) }
}
