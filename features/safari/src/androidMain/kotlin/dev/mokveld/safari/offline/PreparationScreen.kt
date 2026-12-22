package dev.mokveld.safari.offline

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.mokveld.safari.overview.SafariTheme
import dev.mokveld.safari.startup.LaunchReadyReason
import dev.mokveld.safari.startup.LocalLaunchReady
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun PreparationScreen(close: () -> Unit, practice: () -> Unit) {
    val launchReady = LocalLaunchReady.current
    LaunchedEffect(Unit) { launchReady(LaunchReadyReason.NonMap) }
    BackHandler(onBack = close)
    val maps = RequiredOfflineMaps.get(LocalContext.current)
    val state by maps.state.collectAsState()
    val downloads by maps.downloads.collectAsState()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val notifications =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) {
            /* Permission denial does not cancel the already durable download request. */
        }
    fun act(action: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error =
                    failure.message
                        ?: "Could not update maps. Check storage and connection, then retry."
            } finally {
                busy = false
            }
        }
    }
    fun requestDownload(id: String? = null) {
        act { if (id == null) maps.downloadAll() else maps.download(id) }
        if (
            Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    PreparationContent(
        state,
        downloads,
        busy,
        error,
        close,
        practice,
        downloadAll = { requestDownload() },
        pauseAll = maps::pauseAll,
        download = { requestDownload(it) },
        pause = maps::pause,
        remove = { removing = it },
        retry = { act { maps.retryStorage() } },
    )
    removing?.let { id ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove this section?") },
            text = {
                Text(
                    "You’ll need to download it again before starting another real safari. An active drive and saved sightings are kept.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        removing = null
                        act { maps.remove(id) }
                    },
                ) {
                    Text("Remove")
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep maps") } },
        )
    }
}

@Composable
private fun PreparationContent(
    state: PreparationState,
    downloads: DownloadQueueState,
    busy: Boolean,
    error: String?,
    close: () -> Unit,
    practice: () -> Unit,
    downloadAll: () -> Unit,
    pauseAll: () -> Unit,
    download: (String) -> Unit,
    pause: (String) -> Unit,
    remove: (String) -> Unit,
    retry: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    "Prepare Kruger maps",
                    Modifier.weight(1f).padding(vertical = 12.dp),
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = close) { Text("Browse map") }
            }
            Column(
                Modifier.weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    if (state.ready) "Kruger maps are ready"
                    else "Required before your first real safari",
                    style = MaterialTheme.typography.titleMedium,
                )
                val nativeDownloading = state.packs.any { it.downloading }
                val downloading = downloads.active || nativeDownloading
                val saved =
                    RequiredMapPlan.sections.count { section ->
                        state.packs.any { it.id == section.id && it.usable }
                    }
                val current =
                    RequiredMapPlan.sections
                        .indexOfFirst { it.id == downloads.currentId }
                        .takeIf { it >= 0 }
                        ?.plus(1)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (downloading) {
                        OutlinedButton(
                            onClick = pauseAll,
                            enabled = !downloads.stopping && !downloads.loading,
                        ) {
                            Text(if (downloads.stopping) "Pausing…" else "Pause all")
                        }
                    } else {
                        Button(
                            onClick = downloadAll,
                            enabled =
                                !busy &&
                                    !state.opening &&
                                    !downloads.loading &&
                                    state.error == null &&
                                    saved < RequiredMapPlan.sections.size,
                        ) {
                            Text(
                                when {
                                    saved == RequiredMapPlan.sections.size -> "All sections saved"
                                    state.packs.isNotEmpty() || downloads.paused -> "Resume all"
                                    else -> "Download all"
                                },
                            )
                        }
                    }
                }
                Text(
                    "$saved of ${RequiredMapPlan.sections.size} sections saved" +
                        when {
                            downloads.stopping -> " · Pausing downloads"
                            downloads.loading -> " · Opening download request"
                            downloads.waiting -> " · Waiting for connection or Android"
                            current != null -> " · Downloading section $current"
                            downloads.paused && saved < RequiredMapPlan.sections.size -> " · Paused"
                            else -> ""
                        },
                    style = MaterialTheme.typography.bodySmall,
                )
                LinearProgressIndicator(
                    progress = { saved.toFloat() / RequiredMapPlan.sections.size },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!state.ready)
                    downloads.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    "Roads, paths, water and place labels throughout Kruger, including camp-scale detail. Satellite is optional and is not part of this preparation.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Download all eight sections, one at a time. Saved sections are kept and interrupted downloads resume. Each section uses less than 50 MB; allow up to 400 MB in total. Downloads can continue in the background; Android may delay them. Pause all stops the request until you choose Resume all.",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.opening) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Opening saved maps…")
                }
                state.error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = retry, enabled = !busy && !downloading) {
                        Text("Retry opening maps")
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                RequiredMapPlan.sections.forEach { section ->
                    val pack =
                        state.packs.firstOrNull { it.id == section.id && it.usable }
                            ?: state.packs.firstOrNull { it.id == section.id }
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(section.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                when {
                                    pack?.usable == true -> "Saved · ${pack.bytes / 1_000_000} MB"
                                    pack?.error != null -> pack.error
                                    pack != null ->
                                        "${pack.downloaded} / ${if (pack.precise) pack.required.toString() else "…"} resources · ${pack.bytes / 1_000_000} MB · ${if (pack.downloading) "Downloading" else "Paused"}"
                                    else -> "Not downloaded"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color =
                                    if (pack?.error != null) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (pack?.downloading == true)
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (pack?.downloading == true)
                                    TextButton(
                                        onClick = { pause(section.id) },
                                        enabled = !downloads.stopping,
                                    ) {
                                        Text(if (downloads.active) "Pause all" else "Pause")
                                    }
                                else if (pack?.usable != true)
                                    Button(
                                        onClick = { download(section.id) },
                                        enabled =
                                            !busy &&
                                                !downloading &&
                                                !downloads.loading &&
                                                !state.opening &&
                                                state.error == null,
                                    ) {
                                        Text(
                                            if (pack == null)
                                                "Download section ${RequiredMapPlan.sections.indexOf(section) + 1}"
                                            else "Resume section",
                                        )
                                    }
                                if (pack != null)
                                    TextButton(
                                        onClick = { remove(section.id) },
                                        enabled = !busy && !downloading && !downloads.loading,
                                    ) {
                                        Text("Remove")
                                    }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (!LocalSafariGraph.current.configuration.developmentMode)
                TextButton(onClick = practice, modifier = Modifier.fillMaxWidth()) {
                    Text("Try an isolated practice drive")
                }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PreparationPreview() {
    SafariTheme {
        PreparationContent(
            PreparationState(opening = false, filesHealthy = true),
            DownloadQueueState(),
            false,
            null,
            {},
            {},
            {},
            {},
            {},
            {},
            {},
            {},
        )
    }
}

@Preview(showBackground = true, widthDp = 640, heightDp = 360)
@Composable
private fun PreparationShortPreview() {
    SafariTheme {
        PreparationContent(
            PreparationState(opening = false, filesHealthy = true),
            DownloadQueueState(paused = true),
            false,
            "No connection. Resume when connected.",
            {},
            {},
            {},
            {},
            {},
            {},
            {},
            {},
        )
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PreparationDownloadingPreview() {
    val saved =
        RequiredMapPlan.sections.take(2).map {
            LocalPackStatus(it.id, true, true, true, 1800, 1800, 27_000_000, 1590)
        }
    val current = RequiredMapPlan.sections[2]
    val partial =
        LocalPackStatus(
            current.id,
            true,
            false,
            true,
            500,
            1800,
            10_000_000,
            400,
            downloading = true,
        )
    SafariTheme {
        PreparationContent(
            PreparationState(opening = false, packs = saved + partial, filesHealthy = true),
            DownloadQueueState(active = true, currentId = current.id),
            false,
            null,
            {},
            {},
            {},
            {},
            {},
            {},
            {},
            {},
        )
    }
}
