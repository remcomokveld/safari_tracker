package dev.mokveld.safari.map

import com.maptiler.maptilersdk.offline.MTOfflineError
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MapTilerPackFailureTest {
    @Test
    fun `provider failures retain actionable status without leaking resource URLs`() {
        assertTrue(satellitePackFailure(MTOfflineError.BadResponse(403)).contains("HTTP 403"))
        val key = "private-client-key"
        val failure =
            MTOfflineError.DownloadFailed(
                IllegalStateException("https://example.com/tile?key=$key"),
            )
        assertFalse(satellitePackFailure(failure).contains(key))
        assertFalse(satellitePackFailure(failure).contains("https://"))
    }

    @Test
    fun `planner limits and rate limiting get distinct messages`() {
        assertTrue(
            satellitePackFailure(MTOfflineError.ExceedsMaximumTileCount(1000, 1250))
                .contains("1250"),
        )
        assertTrue(satellitePackFailure(MTOfflineError.RateLimitExceeded()).contains("Retry later"))
    }
}
