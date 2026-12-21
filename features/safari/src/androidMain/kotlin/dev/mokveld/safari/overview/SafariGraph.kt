package dev.mokveld.safari.overview

import androidx.compose.runtime.staticCompositionLocalOf
import dev.mokveld.location.SwitchingWaypointProvider
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ExampleRouteDataSource
import dev.mokveld.safari.data.local.ExperienceRepository
import dev.mokveld.safari.data.local.SafariDataSource
import dev.zacsweers.metro.GraphExtension

val LocalSafariGraph = staticCompositionLocalOf<SafariGraph> { error("") }

@GraphExtension
interface SafariGraph {
    val configuration: dev.mokveld.safari.configuration.SafariConfiguration
    val development: dev.mokveld.safari.configuration.DevelopmentFeatures
    val dataStoreProvider: dev.mokveld.foundation.common.datastore.DataStoreProvider
    val demoController: dev.mokveld.safari.demo.DemoController
    val communityAccessRepository: dev.mokveld.safari.community.CommunityAccessRepository
    val parkCatalogueRepository: dev.mokveld.safari.data.local.ParkCatalogueRepository
    val safariState: SafariState
    val animalDataSource: AnimalDataSource
    val exampleRouteDataSource: ExampleRouteDataSource
    val experienceRepository: ExperienceRepository
    val safariDataSource: SafariDataSource

    val waypointsProvider: SwitchingWaypointProvider

    val fakeLocationProvider: FakeLocationProvider

    interface Owner {
        val safariGraph: SafariGraph
    }
}