package dev.mokveld.safari.overview

import dev.mokveld.foundation.common.datastore.DefaultDataStoreProvider
import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.runTest
import dev.zacsweers.metro.createGraph
import java.io.File
import java.nio.file.Files
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class FakeLocationProviderTest {
    @Test
    fun `replay starts at the first recorded Kruger location`() =
        createGraph<TestGraph>().runTest {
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

    @Test
    fun `saved legacy playback remains intact without modifying a normal debug drive on startup`() =
        createGraph<TestGraph>().runTest {
            val source = safari.safariDataSource
            val original = safari.exampleRouteDataSource.loadWaypoints()
            val now = Clock.System.now()
            source.startSafari(Waypoint(now, original.first().location))
            val session = source.getActiveSessionStream().first()!!
            val directory = Files.createTempDirectory("legacy-replay-test").toFile()
            val provider =
                DefaultDataStoreProvider(
                    { spec -> File(directory, spec.fileName) },
                    scope.backgroundScope,
                )
            val expected =
                FakeLocationProvider.FakeState(
                    session.id,
                    1,
                    true,
                    now - original.first().time,
                    now + Duration.parse("30m"),
                )
            provider.get(FakeLocationProvider.Spec).updateData { expected }
            val restored =
                FakeLocationProvider(
                    configuration(),
                    safari.exampleRouteDataSource,
                    source,
                    provider,
                    scope.backgroundScope,
                )
            restored.state.filterNotNull().first()
            scope.advanceTimeBy(1.seconds)
            scope.runCurrent()
            assertEquals(expected, restored.state.value)
            assertEquals(1, source.getWaypoints(session.id).first().size)
        }
}
