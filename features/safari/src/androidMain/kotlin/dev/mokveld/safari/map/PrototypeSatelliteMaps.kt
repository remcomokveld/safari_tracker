@file:OptIn(ExperimentalMaplibreComposeApi::class)

package dev.mokveld.safari.map

import android.content.Context
import dev.mokveld.safari.data.Waypoint
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.files.Path
import org.maplibre.compose.ExperimentalMaplibreComposeApi
import org.maplibre.compose.map.createMapRuntime
import org.maplibre.compose.offline.*

/**
 * MapLibre-owned satellite cache and durable packs, separate from vector and MapTiler SDK packs.
 */
internal class PrototypeSatelliteMaps
private constructor(context: Context, private val mapTilerKey: String) {
    val configured = mapTilerKey.isNotBlank()
    val styleUrl = "https://api.maptiler.com/maps/hybrid-v4/style.json?key=${mapTilerKey}"
    val runtime = createMapRuntime {
        val directory =
            File(context.filesDir, "map-preview").apply { check(mkdirs() || isDirectory) }
        cacheFile = Path(File(directory, "satellite.db").absolutePath)
        maximumCacheSizeBytes = 10L * 1024 * 1024
        resourceProvider = SatelliteGlyphSubset
        userAgent = "SafariTracker-SatellitePreview/1.0 (dev.mokveld.safari)"
    }
    val storage = runtime.offlineStorage
    val notices = MutableStateFlow<Map<OfflinePack, String>>(emptyMap())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val creation = Mutex()

    init {
        scope.launch {
            storage.state.collectLatest { state ->
                coroutineScope {
                    (state as? OfflineStorageState.Ready)?.packs.orEmpty().forEach { pack ->
                        launch {
                            pack.downloadProgress.collect { progress ->
                                if (
                                    progress is DownloadProgress.Healthy &&
                                        (progress.completedResourceBytes >= 64L * 1024 * 1024 ||
                                            progress.completedTileCount >= 1000)
                                ) {
                                    storage.pause(pack)
                                    notices.update {
                                        it +
                                            (pack to
                                                "Trial download limit reached. Remove this pack before retrying.")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun download(points: List<Waypoint>, pixelRatio: Float) = creation.withLock {
        check(configured) { "MapTiler key is not configured" }
        val region = prototypeDriveRegion(points)
        val ready = storage.state.first { it !is OfflineStorageState.Loading }
        check(ready is OfflineStorageState.Ready)
        val pack =
            ready.packs.firstOrNull { it.metadata.value?.decodeToString() == PackTag }
                ?: storage.create(
                    OfflinePackDefinition.TilePyramid(
                        styleUrl,
                        region.bounds,
                        pixelRatio,
                        0.0,
                        13.0,
                    ),
                    PackTag.encodeToByteArray(),
                )
        check(pack !in notices.value)
        storage.resume(pack)
    }

    companion object {
        const val PackTag = "safari-map-preview/maplibre-satellite-drive-hybrid-v1"
        private var instance: PrototypeSatelliteMaps? = null

        @Synchronized
        fun get(context: Context, mapTilerKey: String): PrototypeSatelliteMaps =
            instance
                ?: PrototypeSatelliteMaps(context.applicationContext, mapTilerKey).also {
                    instance = it
                }
    }
}
