package dev.mokveld.safari.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.overview.SafariTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.maplibre.compose.network.ConnectivityMode
import org.maplibre.compose.network.MapConnectivity
import org.maplibre.compose.offline.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MapLibreSatelliteSheet(
    maps: PrototypeSatelliteMaps,
    points: List<Waypoint>,
    close: () -> Unit,
    view: () -> Unit,
    sdkTrial: () -> Unit,
) {
    val state by maps.storage.state.collectAsState()
    val notices by maps.notices.collectAsState()
    val pack =
        (state as? OfflineStorageState.Ready)?.packs?.firstOrNull {
            it.metadata.value?.decodeToString() == PrototypeSatelliteMaps.PackTag
        }
    val progress = pack?.downloadProgress?.collectAsState()?.value
    val healthy = progress as? DownloadProgress.Healthy
    val complete = healthy?.status == DownloadStatus.Complete && pack !in notices
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var offlineOnly by remember {
        mutableStateOf(MapConnectivity.mode == ConnectivityMode.ForceOffline)
    }
    ModalBottomSheet(onDismissRequest = close) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Satellite offline maps", style = MaterialTheme.typography.titleLarge)
            Text(
                "Download the Skukuza sample-drive area for this MapLibre satellite view.",
                style = MaterialTheme.typography.bodySmall,
            )
            SatelliteNativePackStatus(
                when {
                    pack != null && pack in notices -> notices.getValue(pack)
                    progress is DownloadProgress.Error ->
                        "Download interrupted. Check connection and account access, then retry."
                    complete -> "Ready offline · ${healthy!!.completedResourceBytes / 1024} KB"
                    healthy != null ->
                        "${healthy.completedResourceCount}/${healthy.requiredResourceCount} resources · ${healthy.completedResourceBytes / 1024} KB · ${if (healthy.status == DownloadStatus.Downloading) "Downloading" else "Paused"}"
                    state is OfflineStorageState.Loading -> "Opening saved satellite maps…"
                    state is OfflineStorageState.Failed ->
                        "Could not open saved satellite maps. Restart the app to retry."
                    pack != null -> "Reading saved download…"
                    else -> "No satellite download yet"
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (healthy?.status == DownloadStatus.Downloading && pack != null)
                    TextButton(onClick = { maps.storage.pause(pack) }) { Text("Pause") }
                else if (!complete)
                    TextButton(
                        enabled =
                            maps.configured &&
                                points.isNotEmpty() &&
                                state is OfflineStorageState.Ready &&
                                !busy &&
                                !offlineOnly &&
                                pack !in notices,
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    maps.download(points, density)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    error =
                                        "Could not start satellite download. Check connection and account access, then retry."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) {
                        Text(if (pack == null) "Download" else "Resume")
                    }
                if (complete) TextButton(onClick = view) { Text("View drive") }
                if (pack != null)
                    TextButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    maps.storage.delete(pack)
                                    maps.notices.update { it - pack }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    error = "Could not remove this satellite download. Retry."
                                } finally {
                                    busy = false
                                }
                            }
                        },
                    ) {
                        Text("Remove")
                    }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(
                "Hybrid satellite · zoom 0–13 · Latin, Greek and Cyrillic labels. Trial limit 64 MiB or 1,000 tiles.",
                style = MaterialTheme.typography.bodySmall,
            )
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use downloaded maps only", Modifier.weight(1f))
                Switch(
                    checked = offlineOnly,
                    enabled = !busy,
                    onCheckedChange = { checked ->
                        if (!checked) {
                            MapConnectivity.mode = ConnectivityMode.Automatic
                            offlineOnly = false
                        } else {
                            busy = true
                            error = null
                            scope.launch {
                                try {
                                    maps.storage.clearAmbientCache()
                                    MapConnectivity.mode = ConnectivityMode.ForceOffline
                                    offlineOnly = true
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    error = "Could not prepare the offline test. Retry."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                )
            }
            Text(
                "Clears only this satellite view’s temporary cache. Saved downloads stay intact. Reopen the preview to test.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = sdkTrial) { Text("Compare MapTiler SDK pack trial") }
            TextButton(onClick = close, modifier = Modifier.fillMaxWidth()) { Text("Back to map") }
        }
    }
}

@Composable
private fun SatelliteNativePackStatus(status: String) {
    Text(status, style = MaterialTheme.typography.titleMedium)
}

@Preview(showBackground = true, widthDp = 320)
@Composable
private fun SatelliteNativePackStatusPreview() {
    SafariTheme {
        Surface {
            Box(Modifier.padding(16.dp)) {
                SatelliteNativePackStatus("120/300 resources · 14800 KB · Paused")
            }
        }
    }
}
