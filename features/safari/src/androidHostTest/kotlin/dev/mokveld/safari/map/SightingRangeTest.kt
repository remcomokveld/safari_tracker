package dev.mokveld.safari.map

import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SightingRangeTest {
    private val now = Instant.parse("2026-12-15T01:00:00Z")

    private fun sighting(time: Instant) =
        Sighting(
            time,
            Waypoint.Point(-24.0, 31.0),
            Animal("lion", "Lion", "", Animal.Type.LargeMammal),
        )

    @Test
    fun `recent uses observation time including its two hour boundary`() {
        val records =
            listOf(
                sighting(now - 3.hours),
                sighting(now - 2.hours),
                sighting(now),
                sighting(now + 1.hours),
            )
        assertEquals(
            listOf(records[1], records[2]),
            filterSightings(records, SightingRange.RECENT, now, 48.hours),
        )
    }

    @Test
    fun `today uses local midnight rather than UTC midnight`() {
        val records =
            listOf(
                sighting(Instant.parse("2026-12-14T21:59:59Z")),
                sighting(Instant.parse("2026-12-14T22:00:00Z")),
                sighting(now),
            )
        assertEquals(
            records.drop(1),
            filterSightings(
                records,
                SightingRange.TODAY,
                now,
                48.hours,
                ZoneId.of("Africa/Johannesburg"),
            ),
        )
    }

    @Test
    fun `all includes only the past 48 hours`() {
        val records =
            listOf(
                sighting(now - 72.hours),
                sighting(now - 48.hours),
                sighting(now),
                sighting(now + 1.hours),
            )
        assertEquals(
            records.subList(1, 3),
            filterSightings(records, SightingRange.ALL, now, 48.hours),
        )
    }
}
