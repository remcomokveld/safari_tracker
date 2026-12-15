package dev.mokveld.safari.data.local

import dev.mokveld.safari.overview.FakeLocationProvider
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import java.time.Instant
import kotlin.time.Clock

fun interface TimeProvider {
    fun now(): Instant

    companion object {
        val System = TimeProvider(Instant::now)
    }
}

@ContributesTo(AppScope::class)
interface TimeProviderModule {
    @Provides
    fun provider(
        fakeLocationProvider: FakeLocationProvider,
    ): Clock = object : Clock {
        override fun now(): kotlin.time.Instant {
            return fakeLocationProvider.state.value?.now ?: Clock.System.now()
        }
    }
}

