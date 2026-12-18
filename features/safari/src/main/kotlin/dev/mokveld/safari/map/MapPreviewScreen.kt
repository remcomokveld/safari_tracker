package dev.mokveld.safari.map

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalUriHandler
import dev.mokveld.features.safari.R
import org.maplibre.compose.network.MapConnectivity
import org.maplibre.compose.network.ConnectivityMode
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.demo.DemoSafariState
import dev.mokveld.safari.demo.DemoScenario
import dev.mokveld.safari.overview.LocalSafariGraph
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

/** A read-only comparison. Its sample state has no persistence callback or real journal access. */
@Composable
internal fun MapPreviewScreen(close: () -> Unit) {
    BackHandler(onBack = close)
    val graph = LocalSafariGraph.current
    val sample = remember { DemoSafariState() }
    var loaded by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var maplibre by rememberSaveable { mutableStateOf(true) }
    var satellite by rememberSaveable { mutableStateOf(false) }
    var satelliteFailed by remember { mutableStateOf(false) }
    var satelliteRetry by remember { mutableIntStateOf(0) }
    var drive by rememberSaveable { mutableStateOf(false) }
    var satelliteDownloads by rememberSaveable { mutableStateOf(false) }
    var satellitePacks by rememberSaveable { mutableStateOf(false) }
    var offlineSheet by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Sighting?>(null) }
    var fitRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try {
            sample.load(DemoScenario.SIGHTINGS_AND_STOPS, graph.animalDataSource.loadAnimals(),
                graph.exampleRouteDataSource.loadWaypoints(), Clock.System.now())
            loaded = true
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failed = true }
    }
    val session by sample.activeSafari.collectAsState()
    val sightings by sample.sightings.collectAsState()
    val state = remember(session, sightings, drive) {
        object : SafariMapState {
            override val driveStartedAt = session?.startedAt?.takeIf { drive }
            override val currentDriveWaypoints = if (drive) session?.waypoints.orEmpty() else emptyList()
            override val sightings = sightings
        }
    }
    val context = LocalContext.current.applicationContext
    val offline = remember(context) { PrototypeOfflineMaps.get(context) }
    val imagery = remember(context) { PrototypeSatelliteMaps.get(context) }
    val uriHandler = LocalUriHandler.current
    if (satellitePacks) {
        MapTilerPackScreen(session?.waypoints.orEmpty()) { satellitePacks = false }
        return
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Map preview", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = close) { Text("Close") }
        }
        MapPreviewToolbar(maplibre, drive, { maplibre = it; satellite = false }, { drive = it }, satellite) {
            satellite = true; maplibre = true; satelliteFailed = false
            MapConnectivity.mode = ConnectivityMode.Automatic
        }

        Box(Modifier.weight(1f)) {
            when {
                failed -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Could not load the sample drive")
                    TextButton(onClick = { attempt++ }) { Text("Retry") }
                }
                !loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                satellite && !imagery.configured -> Text("Add your MapTiler key to local.properties and rebuild to try satellite.", Modifier.align(Alignment.Center).padding(24.dp))
                satellite -> key(satelliteRetry) {
                    MapLibrePreviewMap(state, imagery.runtime, imagery.styleUrl, fitRequest, { selected = it }, { satelliteFailed = true })
                }
                maplibre -> MapLibrePreviewMap(state, offline.runtime, offline.styleUrl, fitRequest, { selected = it })
                else -> context(sample) { SafariMap(Modifier.fillMaxSize(), state) }
            }
            if (loaded && maplibre && (!satellite || imagery.configured)) {
                FilledTonalButton(onClick = { fitRequest++ }, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    Text(if (drive) "Fit drive" else "Fit park")
                }
            }
        }
        if (satelliteFailed) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Satellite unavailable. Check connection and API-key access.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { satelliteFailed = false; satelliteRetry++ }) { Text("Retry") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (satellite) Image(painterResource(R.drawable.maptiler_logo), "MapTiler",
                Modifier.size(width = 80.dp, height = 48.dp).clickable { uriHandler.openUri("https://www.maptiler.com/") }.padding(end = 8.dp))
            Text(
                text = if (satellite) buildAnnotatedString {
                    withLink(LinkAnnotation.Url("https://www.maptiler.com/copyright/")) { append("© MapTiler") }
                    append(" · ")
                    withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright")) { append("© OpenStreetMap contributors") }
                } else if (maplibre) buildAnnotatedString {
                    withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright")) { append("© OpenStreetMap contributors") }
                    append(" · ")
                    withLink(LinkAnnotation.Url("https://openmaptiles.org/")) { append("© OpenMapTiles") }
                    append(" · ")
                    withLink(LinkAnnotation.Url("https://openfreemap.org/")) { append("OpenFreeMap") }
                } else androidx.compose.ui.text.AnnotatedString("Read-only sample drive"),
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f),
            )
            if (satellite) TextButton(onClick = { satelliteDownloads = true }) { Text("Offline maps") }
            else TextButton(onClick = { offlineSheet = true }) { Text("Offline maps") }
        }
    }
    if (satelliteDownloads) MapLibreSatelliteSheet(imagery, session?.waypoints.orEmpty(),
        close = { satelliteDownloads = false },
        view = { drive = true; fitRequest++; satelliteDownloads = false },
        sdkTrial = { satelliteDownloads = false; satellitePacks = true })
    if (offlineSheet) PrototypeOfflineSheet(offline, session?.waypoints.orEmpty()) { offlineSheet = false }
    selected?.let { SightingDetails(it) { selected = null } }
}

@Composable
internal fun MapPreviewToolbar(maplibre: Boolean, drive: Boolean, engine: (Boolean) -> Unit, view: (Boolean) -> Unit, satellite: Boolean = false, selectSatellite: () -> Unit = {}) {
    LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { FilterChip(selected = maplibre && !satellite, onClick = { engine(true) }, label = { Text("MapLibre") }) }
        item { FilterChip(selected = satellite, onClick = selectSatellite, label = { Text("Satellite") }) }
        item { FilterChip(selected = !maplibre, onClick = { engine(false) }, label = { Text("Mapbox") }) }
        item { FilterChip(selected = !drive, onClick = { view(false) }, label = { Text("Whole park") }) }
        item { FilterChip(selected = drive, onClick = { view(true) }, label = { Text("Sample drive") }) }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 320)
@Composable
private fun MapPreviewToolbarPreview() {
    dev.mokveld.safari.overview.SafariTheme {
        Surface { MapPreviewToolbar(true, true, {}, {}, satellite = true) }
    }
}
