package dev.mokveld.safari.map

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.features.safari.R
import dev.mokveld.safari.community.*
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.demo.LocalDemoControls
import dev.mokveld.safari.overview.LocalSafariGraph
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SightingConfirmations(sighting: Sighting, now: Instant) {
    if (LocalDemoControls.current != null || sighting.id == null) return
    val graph = LocalSafariGraph.current
    if (graph.configuration.communityEndpoint.isBlank()) return
    val repository = graph.safariDataSource.confirmations
    val identityFlow =
        remember(repository, sighting.id) { repository.publicIdentityFlow(sighting.id) }
    val publicId by identityFlow.collectAsStateWithLifecycle(null)
    val id = publicId ?: return
    val summaryFlow = remember(repository, id) { repository.summary(id) }
    val summary by summaryFlow.collectAsStateWithLifecycle(ConfirmationSummary(null, null, null))
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    ConfirmationDetails(summary, now, saving, failed) { kind ->
        if (!saving) {
            saving = true
            failed = false
            scope.launch {
                try {
                    repository.record(id, kind, Clock.System.now())
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed = true
                } finally {
                    saving = false
                }
            }
        }
    }
}

@Composable
internal fun ConfirmationDetails(
    summary: ConfirmationSummary,
    now: Instant,
    saving: Boolean,
    failed: Boolean,
    report: (ConfirmationKind) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider()
        summary.lastSeen?.let {
            Text(
                stringResource(R.string.confirmation_last_seen, sightingTimeLabel(it, now)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        summary.lastNotFound?.let {
            Text(
                stringResource(R.string.confirmation_last_not_found, sightingTimeLabel(it, now)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                stringResource(R.string.confirmation_uncertain),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        summary.pending?.let {
            val kind =
                stringResource(
                    if (it.kind == ConfirmationKind.Seen) R.string.confirmation_seen_short
                    else R.string.confirmation_not_found_short,
                )
            Text(
                stringResource(
                    R.string.confirmation_pending,
                    kind,
                    sightingTimeLabel(it.observedAt, now),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(R.string.confirmation_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Button(
            onClick = { report(ConfirmationKind.Seen) },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.confirmation_seen))
        }
        OutlinedButton(
            onClick = { report(ConfirmationKind.NotFound) },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.confirmation_not_found))
        }
        if (failed)
            Text(
                stringResource(R.string.confirmation_save_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360)
@Composable
private fun ConfirmationDetailsPreview() {
    val now = Instant.parse("2026-12-19T12:00:00Z")
    dev.mokveld.safari.overview.SafariTheme {
        Column(Modifier.padding(24.dp)) {
            Text("Lion", style = MaterialTheme.typography.titleLarge)
            ConfirmationDetails(ConfirmationSummary(now, null, null), now, false, false) {}
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 320, fontScale = 2f)
@Composable
private fun ConfirmationPendingLargeTextPreview() {
    val now = Instant.parse("2026-12-19T12:00:00Z")
    dev.mokveld.safari.overview.SafariTheme {
        Column(Modifier.padding(24.dp)) {
            ConfirmationDetails(
                ConfirmationSummary(
                    now,
                    now,
                    ConfirmationEvidence(ConfirmationKind.NotFound, now, true),
                ),
                now,
                false,
                false,
            ) {}
        }
    }
}
