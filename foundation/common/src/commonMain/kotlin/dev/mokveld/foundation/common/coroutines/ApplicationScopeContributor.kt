package dev.mokveld.foundation.common.coroutines

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.plus

@ContributesTo(AppScope::class)
interface ApplicationScopeContributor {
    @Provides
    @ApplicationScope
    fun applicationScope(): CoroutineScope = MainScope() + Dispatchers.Default
}
