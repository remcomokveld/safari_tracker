package dev.mokveld.safari.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.icon
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@Composable
internal fun SightingMarker(sighting: Sighting, now: Instant, onClick: () -> Unit) {
    val age = (now - sighting.time).coerceAtLeast(Duration.ZERO)
    val ageText =
        when {
            age.inWholeMinutes < 1 -> stringResource(R.string.map_now)
            age.inWholeHours < 1 -> stringResource(R.string.map_age_minutes, age.inWholeMinutes)
            age.inWholeDays < 1 -> stringResource(R.string.map_age_hours, age.inWholeHours)
            else -> stringResource(R.string.map_age_days, age.inWholeDays)
        }
    val label = stringResource(R.string.map_marker_description, sighting.animal.commonName, ageText)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Column(
            Modifier.widthIn(min = 48.dp).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val icon = sighting.animal.icon
            if (icon == null)
                Icon(Icons.Default.Pets, contentDescription = null, modifier = Modifier.size(30.dp))
            else
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(30.dp),
                )
            Text(ageText, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SightingDetails(sighting: Sighting, dismiss: () -> Unit) {
    val now by
        produceState(Clock.System.now()) {
            while (true) {
                value = Clock.System.now()
                kotlinx.coroutines.delay(30.seconds)
            }
        }
    val label = sightingTimeLabel(sighting.time, now)
    ModalBottomSheet(onDismissRequest = dismiss) {
        SightingDetailsContent(sighting, label, dismiss) {
            key(sighting.id) { SightingConfirmations(sighting, now) }
        }
    }
}

@Composable
internal fun sightingTimeLabel(time: Instant, now: Instant): String =
    when (val days = sightingDaysAgo(time, now, ZoneId.systemDefault())) {
        0L ->
            DateTimeFormatter.ofPattern("HH:mm")
                .format(java.time.Instant.parse(time.toString()).atZone(ZoneId.systemDefault()))
        1L -> stringResource(R.string.map_yesterday)
        else -> pluralStringResource(R.plurals.map_days_ago, days.toInt(), days.toInt())
    }

internal fun sightingDaysAgo(time: Instant, now: Instant, zone: ZoneId): Long =
    ChronoUnit.DAYS.between(
            java.time.Instant.parse(time.toString()).atZone(zone).toLocalDate(),
            java.time.Instant.parse(now.toString()).atZone(zone).toLocalDate(),
        )
        .coerceAtLeast(0)

@Composable
private fun SightingDetailsContent(
    sighting: Sighting,
    timeLabel: String,
    dismiss: () -> Unit,
    followUp: @Composable () -> Unit = {},
) {
    Column(
        Modifier.fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(sighting.animal.commonName, style = MaterialTheme.typography.titleLarge)
                Text(
                    timeLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = dismiss) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.sighting_close),
                )
            }
        }
        followUp()
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360)
@Composable
private fun SightingDetailsTodayPreview() {
    dev.mokveld.safari.overview.SafariTheme {
        SightingDetailsContent(detailPreviewSighting, "14:35", {})
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 320)
@Composable
private fun SightingDetailsYesterdayPreview() {
    dev.mokveld.safari.overview.SafariTheme {
        SightingDetailsContent(detailPreviewSighting, stringResource(R.string.map_yesterday), {})
    }
}

private val detailPreviewSighting =
    Sighting(
        Instant.parse("2026-12-15T12:35:00Z"),
        dev.mokveld.safari.data.Waypoint.Point(-24.99, 31.59),
        dev.mokveld.safari.data.Animal(
            "ZAF-KNP-MAM-007",
            "African elephant",
            "",
            dev.mokveld.safari.data.Animal.Type.LargeMammal,
        ),
    )

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun SightingMarkersPreview() {
    val now = Instant.parse("2026-12-15T10:00:00Z")
    MaterialTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("070" to "Leopard", "007" to "African elephant", "077" to "Lion")
                .forEachIndexed { index, (id, name) ->
                    SightingMarker(
                        Sighting(
                            Instant.fromEpochMilliseconds(
                                now.toEpochMilliseconds() - (index + 1) * 12 * 60_000L,
                            ),
                            dev.mokveld.safari.data.Waypoint.Point(-24.99, 31.59),
                            dev.mokveld.safari.data.Animal(
                                "ZAF-KNP-MAM-$id",
                                name,
                                "",
                                dev.mokveld.safari.data.Animal.Type.LargeMammal,
                            ),
                        ),
                        now,
                    ) {}
                }
        }
    }
}
