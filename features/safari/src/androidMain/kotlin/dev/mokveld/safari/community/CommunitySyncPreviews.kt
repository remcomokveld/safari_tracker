package dev.mokveld.safari.community

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.overview.HomeHeader
import dev.mokveld.safari.overview.SafariTheme
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val previewNow = Instant.parse("2026-12-19T10:00:00Z")

@Preview(showBackground = true, widthDp = 360, heightDp = 700)
@Composable
private fun SyncStatusHeadersPreview() {
    SafariTheme {
        Column {
            for ((mode, count) in
                listOf(
                    CommunitySyncMode.Synced to 0L,
                    CommunitySyncMode.Syncing to 2L,
                    CommunitySyncMode.Waiting to 5L,
                    CommunitySyncMode.Offline to 12L,
                    CommunitySyncMode.Paused to 1L,
                )) {
                val state =
                    CommunitySyncStatus(mode, count, previewNow - 2.minutes, now = previewNow)
                Text(
                    mode.name,
                    Modifier.padding(start = 16.dp, top = 12.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
                PreviewHeader(state, false)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 640, heightDp = 100, fontScale = 1.3f)
@Composable
private fun SyncStatusCompactPreview() {
    SafariTheme {
        PreviewHeader(CommunitySyncStatus(CommunitySyncMode.Offline, 105, now = previewNow), true)
    }
}

@Preview(showBackground = true, widthDp = 320, heightDp = 140, fontScale = 2f)
@Composable
private fun SyncStatusLargeTextPreview() {
    SafariTheme {
        PreviewHeader(CommunitySyncStatus(CommunitySyncMode.Waiting, 105, now = previewNow), false)
    }
}

@Composable
private fun PreviewHeader(state: CommunitySyncStatus, short: Boolean) {
    HomeHeader("Kruger National Park", short) {
        SyncStatusAction(state) {}
        IconButton(onClick = {}) { Icon(Icons.Default.Download, "Offline maps") }
    }
}

@Preview(showBackground = true, widthDp = 300, heightDp = 340)
@Composable
private fun SyncStatusOfflineDetailsPreview() {
    SafariTheme {
        Surface {
            Box(Modifier.padding(24.dp)) {
                SyncStatusDetails(
                    CommunitySyncStatus(
                        CommunitySyncMode.Offline,
                        2,
                        previewNow - 7.minutes,
                        now = previewNow,
                    ),
                )
            }
        }
    }
}
