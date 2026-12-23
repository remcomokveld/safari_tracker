package dev.mokveld.safari.community

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The rolling window for sightings shown on the community map. */
object SightingVisibility {
    val maxAge = 48.hours

    fun contains(observedAt: Instant, now: Instant): Boolean =
        observedAt >= now - maxAge && observedAt <= now
}
