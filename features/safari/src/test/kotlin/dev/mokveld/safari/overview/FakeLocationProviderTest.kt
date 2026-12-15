package dev.mokveld.safari.overview

import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.runTest
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.advanceTimeBy
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class FakeLocationProviderTest {
    @Test
    fun `replay starts at the first recorded Kruger location`() = createGraph<TestGraph>().runTest {
        val subject = safari.fakeLocationProvider
        val original = safari.exampleRouteDataSource.loadWaypoints().first()
        subject.start()
        scope.runCurrent()
        scope.advanceTimeBy(1.seconds)
        scope.runCurrent()
        assertNotNull(subject.state.value, "Replay should have initialized")
        val waypoint = subject.lastWaypoint.first()
        assertEquals(original.location, waypoint?.location)
    }
}
