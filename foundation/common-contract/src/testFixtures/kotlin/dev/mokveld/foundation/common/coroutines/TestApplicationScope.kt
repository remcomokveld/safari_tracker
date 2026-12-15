package dev.mokveld.foundation.common.coroutines

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import inc.dna.coroutines.test.TestScope
import kotlinx.coroutines.CoroutineScope

@ApplicationScope
@Inject
@ContributesBinding(AppScope::class, replaces = [ApplicationScopeContributor::class])
class TestApplicationScope(testScope: TestScope) : CoroutineScope by testScope.backgroundScope

