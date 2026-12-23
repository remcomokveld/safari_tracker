package dev.mokveld.safari

import dev.mokveld.foundation.common.datastore.StorageNamespace
import dev.mokveld.safari.configuration.SafariConfiguration
import dev.mokveld.safari.overview.SafariGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Provides
import inc.dna.coroutines.test.TestScope

@DependencyGraph(scope = AppScope::class)
interface TestGraph {
    @Provides fun storageNamespace(): StorageNamespace = StorageNamespace()

    @Provides
    fun configuration(): SafariConfiguration =
        object : SafariConfiguration {
            override val developmentMode = true
            override val mapTilerKey = ""
            override val communityEndpoint = ""
        }

    val safari: SafariGraph
    val scope: TestScope
}
