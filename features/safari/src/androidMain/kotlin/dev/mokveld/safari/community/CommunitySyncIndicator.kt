package dev.mokveld.safari.community

import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.features.safari.R
import dev.mokveld.safari.overview.LocalSafariGraph
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@Composable
internal fun CommunitySyncIndicator() {
    val application = LocalContext.current.applicationContext
    val graph = LocalSafariGraph.current
    val flow =
        remember(application, graph) {
            observeCommunitySyncStatus(
                application,
                graph.safariDataSource.communitySync,
                graph.communityAccessRepository,
            )
        }
    val state by flow.collectAsStateWithLifecycle(CommunitySyncStatus())
    var details by rememberSaveable { mutableStateOf(false) }
    SyncStatusAction(state) { details = true }
    if (details) {
        AlertDialog(
            onDismissRequest = { details = false },
            title = { Text(stringResource(R.string.community_sync)) },
            text = { SyncStatusDetails(state) },
            confirmButton = {
                if (state.needsAccess && graph.configuration.developmentMode) {
                    TextButton(
                        onClick = {
                            details = false
                            graph.development?.openCommunityAccess(application)
                        },
                    ) {
                        Text(stringResource(R.string.sync_review_connection))
                    }
                } else if (state.mode != CommunitySyncMode.Unavailable && !state.needsAccess) {
                    TextButton(
                        enabled = state.canSync,
                        onClick = {
                            CommunityTransfers.get(application).request()
                            CommunityJobs.schedule(application, immediate = true)
                        },
                    ) {
                        Text(stringResource(R.string.sync_now))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { details = false }) {
                    Text(stringResource(R.string.sync_close))
                }
            },
        )
    }
}

@Composable
internal fun SyncStatusAction(state: CommunitySyncStatus, onClick: () -> Unit) {
    val title = syncTitle(state)
    val summary =
        if (state.pending > 0)
            stringResource(R.string.sync_status_with_pending, title, pendingText(state.pending))
        else title
    val description = stringResource(R.string.sync_indicator_description, summary)
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Row(
            Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        ) {
            SyncStatusIcon(state.mode)
            if (state.pending > 0)
                Badge(
                    Modifier.clearAndSetSemantics {},
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(if (state.pending > 99) "99+" else state.pending.toString())
                }
        }
    }
}

@Composable
private fun SyncStatusIcon(mode: CommunitySyncMode) {
    val colors = MaterialTheme.colorScheme
    val color =
        when (mode) {
            CommunitySyncMode.Paused,
            CommunitySyncMode.NeedsAccess -> colors.error
            CommunitySyncMode.Retrying,
            CommunitySyncMode.Deferred -> colors.tertiary
            CommunitySyncMode.Loading,
            CommunitySyncMode.Unavailable,
            CommunitySyncMode.Offline -> colors.onSurfaceVariant
            else -> colors.primary
        }
    if (mode == CommunitySyncMode.Syncing) {
        CircularProgressIndicator(
            Modifier.size(22.dp).clearAndSetSemantics {},
            color = color,
            strokeWidth = 2.dp,
        )
    } else {
        val icon =
            when (mode) {
                CommunitySyncMode.Synced -> Icons.Default.CloudDone
                CommunitySyncMode.Waiting -> Icons.Default.CloudUpload
                CommunitySyncMode.Retrying -> Icons.Default.SyncProblem
                CommunitySyncMode.Deferred -> Icons.Default.Schedule
                CommunitySyncMode.NeedsAccess -> Icons.Default.LinkOff
                CommunitySyncMode.Paused -> Icons.Default.Lock
                CommunitySyncMode.Offline,
                CommunitySyncMode.Unavailable -> Icons.Default.CloudOff
                else -> Icons.Default.CloudQueue
            }
        Icon(icon, contentDescription = null, tint = color)
    }
}

@Composable
internal fun SyncStatusDetails(state: CommunitySyncStatus) {
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SyncStatusIcon(state.mode)
            Text(syncTitle(state), style = MaterialTheme.typography.titleSmall)
        }
        Text(
            stringResource(
                when (state.mode) {
                    CommunitySyncMode.Loading -> R.string.sync_loading_description
                    CommunitySyncMode.Unavailable -> R.string.sync_unavailable_description
                    CommunitySyncMode.NeedsAccess -> R.string.sync_access_description
                    CommunitySyncMode.Paused -> R.string.sync_paused_description
                    CommunitySyncMode.Offline -> R.string.sync_offline_description
                    CommunitySyncMode.Deferred -> R.string.sync_deferred_description
                    CommunitySyncMode.Syncing -> R.string.sync_running_description
                    CommunitySyncMode.Retrying -> R.string.sync_retrying_description
                    CommunitySyncMode.Waiting -> R.string.sync_waiting_description
                    CommunitySyncMode.Synced -> R.string.sync_synced_description
                },
            ),
        )
        Text(
            if (state.pending > 0) pendingText(state.pending)
            else stringResource(R.string.sync_no_pending),
        )
        Text(
            state.lastUpdated?.let {
                stringResource(R.string.sync_last_update, relativeSyncTime(it, state.now))
            } ?: stringResource(R.string.sync_never_updated),
            style = MaterialTheme.typography.bodySmall,
        )
        if (state.mode == CommunitySyncMode.Deferred)
            state.retryAt?.let {
                Text(
                    stringResource(
                        R.string.sync_retry_time,
                        relativeSyncTime(it, state.now, future = true),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        state.debugDetails?.let {
            SelectionContainer {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun pendingText(count: Long) =
    pluralStringResource(
        R.plurals.sync_pending,
        count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        count,
    )

@Composable
private fun relativeSyncTime(at: Instant, now: Instant, future: Boolean = false): String =
    if (!future && now - at < 1.minutes) stringResource(R.string.sync_just_now)
    else
        DateUtils.getRelativeTimeSpanString(
                at.toEpochMilliseconds(),
                now.toEpochMilliseconds(),
                DateUtils.MINUTE_IN_MILLIS,
            )
            .toString()

@Composable
private fun syncTitle(state: CommunitySyncStatus) =
    stringResource(
        when (state.mode) {
            CommunitySyncMode.Loading -> R.string.sync_loading
            CommunitySyncMode.Unavailable -> R.string.sync_unavailable
            CommunitySyncMode.NeedsAccess -> R.string.sync_access
            CommunitySyncMode.Paused -> R.string.sync_paused
            CommunitySyncMode.Offline -> R.string.sync_offline
            CommunitySyncMode.Deferred,
            CommunitySyncMode.Retrying -> R.string.sync_retrying
            CommunitySyncMode.Syncing -> R.string.sync_running
            CommunitySyncMode.Waiting ->
                if (state.pending > 0) R.string.sync_waiting else R.string.sync_waiting_update
            CommunitySyncMode.Synced -> R.string.sync_synced
        },
    )
