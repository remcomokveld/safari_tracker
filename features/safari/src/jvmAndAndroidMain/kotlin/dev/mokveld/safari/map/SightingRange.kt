package dev.mokveld.safari.map

import dev.mokveld.safari.data.Sighting
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

internal enum class SightingRange {
    RECENT,
    TODAY,
    ALL,
}

internal fun filterSightings(
    sightings: List<Sighting>,
    range: SightingRange,
    now: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): List<Sighting> {
    val earliest =
        when (range) {
            SightingRange.RECENT -> now - 2.hours
            SightingRange.TODAY -> {
                val day =
                    java.time.Instant.ofEpochMilli(now.toEpochMilliseconds())
                        .atZone(zone)
                        .toLocalDate()
                Instant.fromEpochMilliseconds(day.atStartOfDay(zone).toInstant().toEpochMilli())
            }
            SightingRange.ALL -> return sightings
        }
    return sightings.filter { it.time >= earliest && it.time <= now }
}
