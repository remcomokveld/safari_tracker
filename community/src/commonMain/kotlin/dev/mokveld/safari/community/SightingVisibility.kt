package dev.mokveld.safari.community

import kotlin.time.Duration
import kotlin.time.Instant

/** Applies the server's rolling visibility window to any map marker. */
object SightingVisibility {
    fun contains(observedAt: Instant, now: Instant, window: Duration?): Boolean =
        window != null && observedAt <= now && now - observedAt <= window
}
