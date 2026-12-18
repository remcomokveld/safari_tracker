@file:OptIn(org.maplibre.compose.ExperimentalMaplibreComposeApi::class)

package dev.mokveld.safari.map

import android.content.Context
import dev.mokveld.features.safari.BuildConfig
import java.io.File
import kotlinx.io.files.Path
import org.maplibre.compose.map.createMapRuntime

/** Online satellite trial. Intentionally exposes no offline-pack download operation. */
internal class PrototypeSatelliteMaps private constructor(context: Context) {
    val configured = BuildConfig.MAPTILER_API_KEY.isNotBlank()
    val styleUrl = "https://api.maptiler.com/maps/hybrid-v4/style.json?key=${BuildConfig.MAPTILER_API_KEY}"
    val runtime = createMapRuntime {
        cacheFile = Path(File(context.cacheDir, "map-preview-satellite.db").absolutePath)
        maximumCacheSizeBytes = 10L * 1024 * 1024
        userAgent = "SafariTracker-SatellitePreview/1.0 (dev.mokveld.safari)"
    }
    companion object {
        private var instance: PrototypeSatelliteMaps? = null
        @Synchronized fun get(context: Context): PrototypeSatelliteMaps = instance
            ?: PrototypeSatelliteMaps(context.applicationContext).also { instance = it }
    }
}
