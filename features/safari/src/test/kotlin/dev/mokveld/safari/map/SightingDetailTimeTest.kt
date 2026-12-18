package dev.mokveld.safari.map

import java.time.ZoneId
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SightingDetailTimeTest {
    @Test
    fun `calendar labels use local midnight rather than elapsed hours`() {
        val now = Instant.parse("2026-12-18T22:10:00Z") // 00:10 on the 19th in Kruger.
        val zone = ZoneId.of("Africa/Johannesburg")
        assertEquals(0L, sightingDaysAgo(Instant.parse("2026-12-18T22:01:00Z"), now, zone))
        assertEquals(1L, sightingDaysAgo(Instant.parse("2026-12-18T21:59:00Z"), now, zone))
        assertEquals(2L, sightingDaysAgo(Instant.parse("2026-12-17T21:59:00Z"), now, zone))
    }

    @Test
    fun `yesterday handles daylight saving and future clock skew`() {
        val zone = ZoneId.of("America/New_York")
        val now = Instant.parse("2026-11-02T05:30:00Z")
        assertEquals(1L, sightingDaysAgo(Instant.parse("2026-11-01T04:30:00Z"), now, zone))
        assertEquals(0L, sightingDaysAgo(Instant.parse("2026-11-03T05:30:00Z"), now, zone))
    }
}
