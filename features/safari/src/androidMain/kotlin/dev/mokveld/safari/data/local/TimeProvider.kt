package dev.mokveld.safari.data.local

import dev.mokveld.safari.configuration.SafariConfiguration
import dev.mokveld.safari.overview.FakeLocationProvider
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import java.time.Instant as JavaInstant
import kotlin.time.Clock
import kotlin.time.Instant

fun interface TimeProvider {
    fun now(): JavaInstant

    companion object {
        val System = TimeProvider(JavaInstant::now)
    }
}

@ContributesTo(AppScope::class)
interface TimeProviderModule {
    @Provides
    fun provider(
        fakeLocationProvider: FakeLocationProvider,
        configuration: SafariConfiguration,
    ): Clock =
        object : Clock {
            override fun now(): Instant {
                // Default debug playback uses ordinary wall-clock timestamps in the normal journal.
                // A retained legacy fake-state file must not freeze or rewind new session
                // timestamps.
                return if (configuration.developmentMode) Clock.System.now()
                else fakeLocationProvider.state.value?.now ?: Clock.System.now()
            }
        }
}
