package dev.mokveld.safari.offline

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.overview.LocalSafariGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun PreparationScreen(close: () -> Unit, practice: () -> Unit) {
    val launchReady = dev.mokveld.safari.startup.LocalLaunchReady.current
    LaunchedEffect(Unit) { launchReady(dev.mokveld.safari.startup.LaunchReadyReason.NonMap) }
    androidx.activity.compose.BackHandler(onBack = close)
    val maps = RequiredOfflineMaps.get(androidx.compose.ui.platform.LocalContext.current)
    val state by maps.state.collectAsState()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    fun act(action: suspend () -> Unit) {
        busy = true; error = null
        scope.launch {
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (failure: Exception) { error = failure.message ?: "Could not update maps. Check storage and connection, then retry." }
            finally { busy = false }
        }
    }
    PreparationContent(state, busy, error, close, practice,
        download = { act { maps.download(it) } }, pause = maps::pause,
        remove = { removing = it }, retry = { act { maps.retryStorage() } })
    removing?.let { id ->
        AlertDialog(onDismissRequest = { removing = null }, title = { Text("Remove this section?") },
            text = { Text("You’ll need to download it again before starting another real safari. An active drive and saved sightings are kept.") },
            confirmButton = { TextButton(onClick = { removing = null; act { maps.remove(id) } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep maps") } })
    }
}

@Composable
private fun PreparationContent(state: PreparationState, busy: Boolean, error: String?, close: () -> Unit, practice: () -> Unit,
    download: (String) -> Unit, pause: (String) -> Unit, remove: (String) -> Unit, retry: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Prepare Kruger maps", Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = close) { Text("Browse map") }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (state.ready) "Kruger maps are ready" else "Required before your first real safari", style = MaterialTheme.typography.titleMedium)
                Text("Roads, paths, water and place labels throughout Kruger, including camp-scale detail. Satellite is optional and is not part of this preparation.", style = MaterialTheme.typography.bodyMedium)
                Text("Prepare all 8 sections while connected. Each download is started separately and uses less than 50 MB; allow up to 400 MB in total. Keep the app open while downloading. Interrupted sections can be resumed here.", style = MaterialTheme.typography.bodySmall)
                if (state.opening) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("Opening saved maps…") }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error); TextButton(onClick = retry, enabled = !busy) { Text("Retry opening maps") } }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val downloading = state.packs.any { it.downloading }
                RequiredMapPlan.sections.forEach { section ->
                    val pack = state.packs.firstOrNull { it.id == section.id }
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(section.title, style = MaterialTheme.typography.titleSmall)
                            Text(when {
                                pack?.usable == true -> "Saved · ${pack.bytes / 1_000_000} MB"
                                pack?.error != null -> pack.error
                                pack != null -> "${pack.downloaded} / ${if (pack.precise) pack.required.toString() else "…"} resources · ${pack.bytes / 1_000_000} MB · ${if (pack.downloading) "Downloading" else "Paused"}"
                                else -> "Not downloaded"
                            }, style = MaterialTheme.typography.bodySmall, color = if (pack?.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                            if (pack?.downloading == true) LinearProgressIndicator(Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (pack?.downloading == true) TextButton(onClick = { pause(section.id) }) { Text("Pause") }
                                else if (pack?.usable != true) Button(onClick = { download(section.id) }, enabled = !busy && !downloading && !state.opening && state.error == null) {
                                    Text(if (pack == null) "Download section ${RequiredMapPlan.sections.indexOf(section) + 1}" else "Resume section")
                                }
                                if (pack != null) TextButton(onClick = { remove(section.id) }, enabled = !busy && !pack.downloading) { Text("Remove") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (!dev.mokveld.features.safari.BuildConfig.DEBUG) TextButton(onClick = practice, modifier = Modifier.fillMaxWidth()) { Text("Try an isolated practice drive") }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun PreparationPreview() {
    dev.mokveld.safari.overview.SafariTheme { PreparationContent(PreparationState(opening = false, filesHealthy = true), false, null, {}, {}, {}, {}, {}, {}) }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 640, heightDp = 360)
@Composable
private fun PreparationShortPreview() {
    dev.mokveld.safari.overview.SafariTheme { PreparationContent(PreparationState(opening = false, filesHealthy = true), false, "No connection. Resume when connected.", {}, {}, {}, {}, {}, {}) }
}
