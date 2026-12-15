package dev.mokveld.safari

import dev.mokveld.safari.overview.SafariGraph
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import inc.dna.coroutines.test.TestScope

@DependencyGraph(scope = AppScope::class)
interface TestGraph {
    val safari: SafariGraph
    val scope: TestScope
}