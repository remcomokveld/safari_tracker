package dev.mokveld.safari

import dev.mokveld.safari.overview.SafariGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import inc.dna.coroutines.test.TestScope

@DependencyGraph(scope = AppScope::class)
interface TestGraph {
    @dev.zacsweers.metro.Provides
    fun configuration(): dev.mokveld.safari.configuration.SafariConfiguration =
        object : dev.mokveld.safari.configuration.SafariConfiguration {
            override val developmentMode = true
            override val mapTilerKey = ""
            override val communityEndpoint = ""
        }

    val safari: SafariGraph
    val scope: TestScope
}
