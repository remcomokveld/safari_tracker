package dev.mokveld.safari.offline

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.community.ParkCatalogue
import dev.mokveld.safari.data.*
import dev.mokveld.safari.map.*
import dev.mokveld.safari.overview.*
import dev.mokveld.safari.sightings.add.*
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.*
import org.maplibre.compose.network.*
import org.maplibre.compose.offline.offlineStorage

/**
 * Debug-only, read-only coverage probe. Never starts a drive, writes a sighting or downloads a
 * pack.
 */
class OfflineCoverageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val maps = RequiredOfflineMaps.get(application)
        val sites =
            listOf(
                Triple("Berg-en-Dal", -25.420, 31.449),
                Triple("Skukuza", -25.005, 31.600),
                Triple("Satara", -24.392, 31.779),
                Triple("Olifants", -24.005, 31.741),
                Triple("Letaba", -23.855, 31.583),
                Triple("Mopani", -23.518, 31.397),
                Triple("Shingwedzi", -23.111, 31.435),
                Triple("Punda Maria", -22.691, 31.017),
                Triple("Crooks Corner", -22.423, 31.311),
            )
        val site = sites[intent.getIntExtra("site", 0).coerceIn(sites.indices)]
        val capture = intent.getBooleanExtra("capture", false)
        setContent {
            val catalogue by
                produceState<ParkCatalogue?>(null) {
                    value = BundledParkCatalogue.load()
                }
            val bundled = catalogue ?: return@setContent
            CompositionLocalProvider(
                LocalSafariGraph provides (application as SafariGraph.Owner).safariGraph,
            ) {
                SafariTheme {
                    val state by maps.state.collectAsState()
                    var isolated by remember { mutableStateOf(false) }
                    LaunchedEffect(maps.resources) {
                        maps.resources?.runtime?.offlineStorage?.clearAmbientCache()
                        MapConnectivity.mode = ConnectivityMode.ForceOffline
                        isolated = true
                    }
                    val observed = state
                    SideEffect {
                        File(cacheDir, "required-map-status.json")
                            .writeText(
                                buildJsonObject {
                                    put("ready", observed.ready)
                                    putJsonArray("packs") {
                                        observed.packs.forEach { p ->
                                            add(
                                                buildJsonObject {
                                                    put("id", p.id)
                                                    put("usable", p.usable)
                                                    put("bytes", p.bytes)
                                                    put("tiles", p.tiles)
                                                    put("resources", p.downloaded)
                                                    put("required", p.required)
                                                    put("matching", p.definitionMatches)
                                                },
                                            )
                                        }
                                    }
                                }
                                    .toString(),
                            )
                    }
                    Surface(Modifier.fillMaxSize()) {
                        Column(
                            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                        ) {
                            Text(
                                "Read-only coverage · ${site.first} · ${if (capture) "capture" else "home"}",
                                Modifier.padding(12.dp),
                            )
                            Text(
                                "Local readiness: ${state.ready} · network disabled, ambient cache cleared",
                                Modifier.padding(horizontal = 12.dp),
                                style = MaterialTheme.typography.labelSmall,
                            )
                            val now = remember { Clock.System.now() }
                            val points = remember {
                                listOf(
                                    Waypoint(
                                        now - 10.seconds,
                                        site.second - 0.0005,
                                        site.third - 0.0005,
                                    ),
                                    Waypoint(now, site.second, site.third),
                                )
                            }
                            if (isolated && maps.resources != null) {
                                if (capture)
                                    SightingRouteMap(
                                        RouteTimeline(points),
                                        points.last(),
                                        height = 300.dp,
                                    )
                                else {
                                    val resources = maps.resources!!
                                    Box(Modifier.weight(1f)) {
                                        ParkMapCanvas(
                                            object : SafariMapState {
                                                override val driveStartedAt = now - 10.seconds
                                                override val currentDriveWaypoints = points
                                                override val sightings = emptyList<Sighting>()
                                            },
                                            resources.runtime,
                                            resources.styleUrl,
                                            0,
                                            {},
                                            parkJson = bundled.boundary.toString(),
                                        )
                                    }
                                    MapAttribution(satellite = false)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
