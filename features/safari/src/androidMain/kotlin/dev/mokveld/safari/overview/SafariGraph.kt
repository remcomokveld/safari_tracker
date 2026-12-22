package dev.mokveld.safari.overview

import androidx.compose.runtime.staticCompositionLocalOf
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.location.SwitchingWaypointProvider
import dev.mokveld.safari.community.CommunityAccessRepository
import dev.mokveld.safari.configuration.DevelopmentFeatures
import dev.mokveld.safari.configuration.SafariConfiguration
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ExampleRouteDataSource
import dev.mokveld.safari.data.local.ExperienceRepository
import dev.mokveld.safari.data.local.ParkCatalogueRepository
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.demo.DemoController
import dev.zacsweers.metro.GraphExtension
import dev.zacsweers.metro.OptionalBinding

val LocalSafariGraph = staticCompositionLocalOf<SafariGraph> { error("") }

@GraphExtension
interface SafariGraph {
    val configuration: SafariConfiguration
    @OptionalBinding
    val development: DevelopmentFeatures?
        get() = null

    val dataStoreProvider: DataStoreProvider
    val demoController: DemoController
    val communityAccessRepository: CommunityAccessRepository
    val parkCatalogueRepository: ParkCatalogueRepository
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
