package dev.mokveld.foundation.common.coroutines

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import inc.dna.coroutines.test.TestScope

@ContributesTo(AppScope::class)
interface TestScopeBinding {
    @Provides
    @SingleIn(AppScope::class)
    fun testScope(): TestScope = TestScope()
}