package dev.mokveld.safari.overview

import androidx.compose.runtime.staticCompositionLocalOf
import dev.mokveld.location.SwitchingWaypointProvider
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ExampleRouteDataSource
import dev.zacsweers.metro.GraphExtension

val LocalSafariGraph = staticCompositionLocalOf<SafariGraph> { error("") }

@GraphExtension
interface SafariGraph {
    val safariState: SafariState
    val animalDataSource: AnimalDataSource
    val exampleRouteDataSource: ExampleRouteDataSource

    val waypointsProvider: SwitchingWaypointProvider

    val fakeLocationProvider: FakeLocationProvider

    interface Owner {
        val safariGraph: SafariGraph
    }
}