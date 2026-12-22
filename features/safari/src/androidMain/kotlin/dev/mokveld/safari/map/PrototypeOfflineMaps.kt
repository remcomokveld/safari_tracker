@file:OptIn(ExperimentalMaplibreComposeApi::class)

package dev.mokveld.safari.map

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.data.Waypoint
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.files.Path
import org.maplibre.compose.ExperimentalMaplibreComposeApi
import org.maplibre.compose.map.MapRuntime
import org.maplibre.compose.map.createMapRuntime
import org.maplibre.compose.network.ConnectivityMode
import org.maplibre.compose.network.MapConnectivity
import org.maplibre.compose.offline.*

/** Dedicated map-preview storage. Does not use the safari journal, drafts, or demo repository. */
internal class PrototypeOfflineMaps private constructor(context: Context) {
    val styleUrl: String =
        File(context.filesDir, "map-preview/liberty-vector-v1.json").let { file ->
            check(file.parentFile!!.mkdirs() || file.parentFile!!.isDirectory)
            context.assets.open("map-preview/liberty-vector-v1.json").use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            Uri.fromFile(file).toString()
        }
    val runtime: MapRuntime = createMapRuntime {
        val directory =
            File(context.filesDir, "map-preview").apply { check(mkdirs() || isDirectory) }
        cacheFile = Path(File(directory, "maps.db").absolutePath)
        userAgent = "SafariTracker-MapPreview/1.0 (dev.mokveld.safari)"
        maximumCacheSizeBytes = 10L * 1024 * 1024
    }
    val storage = runtime.offlineStorage
    val notices = MutableStateFlow<Map<OfflinePack, String>>(emptyMap())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val creation = Mutex()

    init {
        // Keep the provider budget monitor alive even when the sheet or preview closes.
        scope.launch {
            storage.state.collectLatest { state ->
                coroutineScope {
                    (state as? OfflineStorageState.Ready)?.packs.orEmpty().forEach { pack ->
                        launch {
                            pack.downloadProgress.collect { progress ->
                                if (
                                    progress is DownloadProgress.Healthy &&
                                        (progress.completedResourceBytes >= 40L * 1024 * 1024 ||
                                            progress.completedTileCount >= 2800)
                                ) {
                                    storage.pause(pack)
                                    notices.update {
                                        it +
                                            (pack to
                                                "Download stopped at the prototype size limit. Remove this pack before retrying.")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun download(region: PrototypeMapRegion, pixelRatio: Float) = creation.withLock {
        require(region.tileCount() <= 3000) {
            "This area exceeds the provider's per-download tile limit"
        }
        val ready = storage.state.first { it !is OfflineStorageState.Loading }
        check(ready is OfflineStorageState.Ready) { "Map storage is unavailable" }
        val id = "safari-map-preview/${region.id}"
        val pack =
            ready.packs.firstOrNull { it.metadata.value?.decodeToString() == id }
                ?: storage.create(
                    OfflinePackDefinition.TilePyramid(
                        styleUrl,
                        region.bounds,
                        pixelRatio,
                        0.0,
                        region.maxOfflineZoom.toDouble(),
                    ),
                    id.encodeToByteArray(),
                )
        check(pack !in notices.value) { "Remove the size-limited download before retrying" }
        storage.resume(pack)
    }

    companion object {
        private var instance: PrototypeOfflineMaps? = null

        @Synchronized
        fun get(context: Context): PrototypeOfflineMaps =
            instance ?: PrototypeOfflineMaps(context.applicationContext).also { instance = it }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PrototypeOfflineSheet(
    maps: PrototypeOfflineMaps,
    points: List<Waypoint>,
    close: () -> Unit,
) {
    val state by maps.storage.state.collectAsState()
    val notices by maps.notices.collectAsState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var offlineOnly by remember {
        mutableStateOf(MapConnectivity.mode == ConnectivityMode.ForceOffline)
    }
    val regions =
        remember(points) {
            listOfNotNull(
                PrototypePark,
                points.takeIf { it.isNotEmpty() }?.let(::prototypeDriveRegion),
            )
        }
    val packs = (state as? OfflineStorageState.Ready)?.packs.orEmpty()
    ModalBottomSheet(onDismissRequest = close) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Offline map preview", style = MaterialTheme.typography.titleLarge)
            Text(
                "Download on Wi-Fi before testing without signal. The park overview includes roads; the smaller drive area adds more detail.",
                style = MaterialTheme.typography.bodySmall,
            )
            regions.forEach { region ->
                val pack = packs.firstOrNull {
                    it.metadata.value?.decodeToString() == "safari-map-preview/${region.id}"
                }
                val progress = pack?.downloadProgress?.collectAsState()?.value
                val healthy = progress as? DownloadProgress.Healthy
                Column {
                    Text(region.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Zoom 0–${region.maxOfflineZoom} · up to ${region.tileCount()} tiles",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    when {
                        pack != null && notices[pack] != null ->
                            Text(notices.getValue(pack), color = MaterialTheme.colorScheme.error)
                        progress is DownloadProgress.Error ->
                            Text(
                                "Download interrupted. You can retry when connected.",
                                color = MaterialTheme.colorScheme.error,
                            )
                        healthy?.status == DownloadStatus.Complete ->
                            Text("Ready offline · ${healthy.completedResourceBytes / 1024} KB")
                        healthy != null ->
                            Text(
                                "${healthy.completedResourceCount}/${healthy.requiredResourceCount} resources · ${healthy.completedResourceBytes / 1024} KB · ${if (healthy.status == DownloadStatus.Downloading) "Downloading" else "Paused"}",
                            )
                        pack != null -> Text("Reading saved download…")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (healthy?.status == DownloadStatus.Downloading && pack != null) {
                            TextButton(onClick = { maps.storage.pause(pack) }) { Text("Pause") }
                        } else if (healthy?.status != DownloadStatus.Complete) {
                            TextButton(
                                enabled =
                                    state is OfflineStorageState.Ready &&
                                        !busy &&
                                        !offlineOnly &&
                                        pack !in notices,
                                onClick = {
                                    busy = true
                                    error = null
                                    scope.launch {
                                        try {
                                            maps.download(region, density)
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            error =
                                                "Could not start download. Check your connection and try again."
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            ) {
                                Text(if (pack == null) "Download" else "Resume")
                            }
                        }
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
                                            error = "Could not remove this download. Try again."
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            ) {
                                Text("Remove")
                            }
                    }
                }
            }
            if (state is OfflineStorageState.Loading) Text("Opening saved maps…")
            if (state is OfflineStorageState.Failed)
                Text(
                    "Could not open saved maps. Restart the app to retry.",
                    color = MaterialTheme.colorScheme.error,
                )
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use downloaded maps only", Modifier.weight(1f))
                Switch(
                    checked = offlineOnly,
                    enabled = !busy,
                    onCheckedChange = {
                        if (!it) {
                            offlineOnly = false
                            MapConnectivity.mode = ConnectivityMode.Automatic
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
                                    error = "Could not prepare the offline test. Try again."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    },
                )
            }
            Text(
                "This clears only the temporary MapLibre cache and disables its network requests. Saved downloads stay intact. Close and reopen the preview to test them.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = close, modifier = Modifier.fillMaxWidth()) { Text("Back to map") }
        }
    }
}
