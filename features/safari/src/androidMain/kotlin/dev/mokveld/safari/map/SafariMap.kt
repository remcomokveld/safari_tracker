package dev.mokveld.safari.map

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.features.safari.R
import dev.mokveld.safari.community.SightingVisibility
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.demo.LocalDemoControls
import dev.mokveld.safari.offline.RequiredOfflineMaps
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.mokveld.safari.overview.SafariTheme
import dev.mokveld.safari.overview.currentParkCatalogue
import dev.mokveld.safari.startup.LaunchReadyReason
import dev.mokveld.safari.startup.LocalLaunchReady
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

@Composable
context(safari: SafariState)
fun SafariMap(
    modifier: Modifier = Modifier,
    state: SafariMapState = rememberSafariMapState(),
    bottomOverlay: Dp = 88.dp,
    prepareMaps: () -> Unit = {},
) {
    val catalogue = currentParkCatalogue()
    var rangeName by rememberSaveable { mutableStateOf(SightingRange.RECENT.name) }
    var species by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var speciesPicker by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Sighting?>(null) }
    var fitRequest by remember { mutableIntStateOf(0) }
    var retry by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    val now by
        produceState(Clock.System.now()) {
            while (true) {
                value = Clock.System.now()
                delay(30_000)
            }
        }
    val window by safari.visibilityWindow.collectAsStateWithLifecycle()
    val sightings =
        remember(state.sightings, rangeName, now, species, window) {
            filterSpecies(
                filterSightings(state.sightings, SightingRange.valueOf(rangeName), now, window),
                species,
            )
        }
    val visible =
        remember(state, sightings) {
            object : SafariMapState by state {
                override val sightings = sightings
            }
        }
    val context = LocalContext.current.applicationContext
    val preparation =
        RequiredOfflineMaps.get(
            LocalContext.current,
        )
    val preparedState by preparation.state.collectAsState()
    val demo = LocalDemoControls.current?.state != null
    val source = LocalSafariGraph.current.safariDataSource
    val initialJournal by
        produceState<InitialJournal?>(null, source, demo) {
            if (!demo)
                value =
                    InitialJournal(
                        source.getActiveSessionStream().first()?.startTime,
                        source.getMapSightings().first(),
                    )
        }
    var initialContentSettled by remember { mutableStateOf(false) }
    val matchesInitialJournal =
        initialJournal?.let {
            it.startedAt == state.driveStartedAt && state.sightings.containsAll(it.sightings)
        } == true
    val contentReady = demo || initialContentSettled || matchesInitialJournal
    LaunchedEffect(matchesInitialJournal) {
        if (matchesInitialJournal) initialContentSettled = true
    }
    val launchReady = LocalLaunchReady.current
    val activity = LocalActivity.current
    LaunchedEffect(preparedState.opening, preparedState.ready, state.driveStartedAt, demo) {
        if (
            !demo && !preparedState.opening && !preparedState.ready && state.driveStartedAt == null
        ) {
            launchReady(LaunchReadyReason.NonMap)
        }
    }
    val mapProblem =
        !demo && state.driveStartedAt != null && !preparedState.opening && !preparedState.ready
    val mapTilerKey = LocalSafariGraph.current.configuration.mapTilerKey
    val satellite =
        if (demo)
            remember(context, mapTilerKey) {
                runCatching { PrototypeSatelliteMaps.get(context, mapTilerKey) }.getOrNull()
            }
        else null
    val vector =
        if (demo)
            remember(context) { runCatching { PrototypeOfflineMaps.get(context) }.getOrNull() }
        else null
    Box(modifier) {
        key(retry) {
            val resources = preparation.resources
            val runtime =
                if (demo) {
                    if (satellite?.configured == true) satellite.runtime else vector?.runtime
                } else resources?.runtime
            val styleUrl =
                if (demo) {
                    if (satellite?.configured == true) satellite.styleUrl else vector?.styleUrl
                } else resources?.styleUrl
            if (runtime != null && styleUrl != null) {
                ParkMapCanvas(
                    visible,
                    runtime,
                    LocalSafariGraph.current.development?.launchMapStyle(activity, styleUrl)
                        ?: styleUrl,
                    fitRequest,
                    { selected = it },
                    { failed = true },
                    topOverlay = if (mapProblem) 112f else 56f,
                    bottomOverlay = bottomOverlay.value,
                    now = now,
                    refitOnSighting =
                        state.personalSightings.firstOrNull {
                            SightingVisibility.contains(it.time, now, window)
                        },
                    parkJson = catalogue.boundary.toString(),
                    initialContentReady = contentReady,
                )
            } else {
                LaunchedEffect(preparedState.opening) {
                    if (!preparedState.opening) launchReady(LaunchReadyReason.MapError)
                }
                Text(
                    if (preparedState.opening) "Opening map…"
                    else "Map storage unavailable. Open Offline maps to retry.",
                    Modifier.align(Alignment.Center).padding(24.dp),
                )
            }
        }
        if (sightings.isEmpty() && species.isNotEmpty()) {
            Surface(
                Modifier.align(Alignment.Center).padding(24.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(
                    Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("No sightings for these filters")
                    TextButton(
                        onClick = {
                            species = emptyList()
                            rangeName = SightingRange.ALL.name
                        },
                    ) {
                        Text("Show all visible sightings")
                    }
                }
            }
        }
        MapFilters(
            rangeName,
            { rangeName = it },
            state.currentDriveWaypoints.isNotEmpty(),
            { fitRequest++ },
            species.size,
            { speciesPicker = true },
            window,
        )
        if (window == null) {
            Text(
                "Connect to load the sighting visibility window",
                Modifier.align(Alignment.Center).padding(24.dp),
            )
        }
        if (mapProblem && !failed) {
            Surface(
                Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                MapPreparationNotice(prepareMaps)
            }
        }
        if (failed)
            Surface(
                Modifier.align(Alignment.TopCenter)
                    .padding(top = 64.dp, start = 16.dp, end = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.map_unavailable),
                        Modifier.weight(1f).padding(8.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    TextButton(
                        onClick = {
                            failed = false
                            retry++
                        },
                    ) {
                        Text(stringResource(R.string.sighting_retry))
                    }
                }
            }
    }
    if (speciesPicker)
        SpeciesPicker(catalogue.species, species, { species = it }, { speciesPicker = false })
    selected
        ?.takeIf { SightingVisibility.contains(it.time, now, window) }
        ?.let {
            SightingDetails(it) { selected = null }
        }
}

private data class InitialJournal(val startedAt: Instant?, val sightings: List<Sighting>)

@Composable
private fun MapFilters(
    rangeName: String,
    select: (String) -> Unit,
    hasDrive: Boolean,
    fit: () -> Unit,
    speciesCount: Int = 0,
    speciesClick: () -> Unit = {},
    window: Duration? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            Modifier.weight(1f).clipToBounds(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SightingRange.entries, key = { it.name }) { range ->
                FilterChip(
                    selected = range.name == rangeName,
                    onClick = { select(range.name) },
                    shape = CircleShape,
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    label = {
                        Text(
                            when (range) {
                                SightingRange.RECENT -> stringResource(R.string.map_last_two_hours)
                                SightingRange.TODAY -> stringResource(R.string.map_today)
                                SightingRange.ALL ->
                                    if (window != null && window.isFinite())
                                        stringResource(R.string.map_window, window.toString())
                                    else stringResource(R.string.map_all)
                            },
                        )
                    },
                )
            }
        }
        FilterChip(
            selected = speciesCount > 0,
            onClick = speciesClick,
            shape = CircleShape,
            colors =
                FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            label = { Text(if (speciesCount == 0) "Species" else "Species ($speciesCount)") },
            modifier = Modifier.padding(end = 8.dp),
        )
        if (hasDrive)
            SmallFloatingActionButton(
                onClick = fit,
                modifier = Modifier.padding(end = 16.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
            ) {
                Icon(Icons.Default.ZoomOutMap, stringResource(R.string.map_fit_drive))
            }
    }
}

@Composable
context(safari: SafariState)
fun rememberSafariMapState(): SafariMapState {
    val active by safari.activeSafari.collectAsStateWithLifecycle()
    val personal by safari.sightings.collectAsStateWithLifecycle()
    val sightings by safari.mapSightings.collectAsStateWithLifecycle()
    return remember(active, sightings, personal) {
        object : SafariMapState {
            override val driveStartedAt = active?.startedAt
            override val sightings = sightings
            override val personalSightings = personal
            override val currentDriveWaypoints = active?.waypoints.orEmpty()
        }
    }
}

@Stable
interface SafariMapState {
    val sightings: List<Sighting>
    val personalSightings: List<Sighting>
        get() = sightings

    val driveStartedAt: Instant?
    val currentDriveWaypoints: List<Waypoint>
}

@Preview(showBackground = true, widthDp = 320)
@Composable
private fun MapFiltersPreview() {
    SafariTheme {
        Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            MapFilters(SightingRange.RECENT.name, {}, true, {})
        }
    }
}

@Composable
private fun MapPreparationNotice(review: () -> Unit) {
    Row(
        Modifier.padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Offline maps incomplete", style = MaterialTheme.typography.labelMedium)
        TextButton(onClick = review) { Text("Review") }
    }
}

@Preview(showBackground = true, widthDp = 320)
@Composable
private fun MapPreparationNoticePreview() {
    SafariTheme { MapPreparationNotice({}) }
}
