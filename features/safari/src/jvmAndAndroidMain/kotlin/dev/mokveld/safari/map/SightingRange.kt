package dev.mokveld.safari.map

import dev.mokveld.safari.community.SightingVisibility
import dev.mokveld.safari.data.Sighting
import java.time.Instant as JavaInstant
import java.time.ZoneId
import kotlin.time.Duration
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
    window: Duration?,
    zone: ZoneId = ZoneId.systemDefault(),
): List<Sighting> {
    val earliest =
        when (range) {
            SightingRange.RECENT -> now - 2.hours
            SightingRange.TODAY -> {
                val day =
                    JavaInstant.ofEpochMilli(now.toEpochMilliseconds()).atZone(zone).toLocalDate()
                Instant.fromEpochMilliseconds(day.atStartOfDay(zone).toInstant().toEpochMilli())
            }
            SightingRange.ALL -> null
        }
    return sightings.filter {
        SightingVisibility.contains(it.time, now, window) &&
            (earliest == null || it.time >= earliest)
    }
}
