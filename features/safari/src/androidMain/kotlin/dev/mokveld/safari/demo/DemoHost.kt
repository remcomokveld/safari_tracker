package dev.mokveld.safari.demo

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ExampleRouteDataSource
import dev.mokveld.safari.map.MapPreviewScreen
import dev.mokveld.safari.overview.LocalSafariGraph
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException

val LocalSightingScope = staticCompositionLocalOf { "real" }
val LocalSafariState =
    staticCompositionLocalOf<SafariState> { error("Safari state is not provided") }
internal val LocalDemoControls = staticCompositionLocalOf<DemoControls?> { null }

internal data class DemoControls(
    val state: DemoSafariState?,
    val choose: () -> Unit,
    val exit: () -> Unit,
)

@Composable
fun DemoHost(
    realState: SafariState,
    animalDataSource: AnimalDataSource,
    exampleRouteDataSource: ExampleRouteDataSource,
    resetNavigation: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (dev.mokveld.safari.overview.LocalSafariGraph.current.configuration.developmentMode) {
        // Debug source replacement uses the NORMAL journal and readiness guard, without scenario
        // UX.
        CompositionLocalProvider(
            LocalSightingScope provides "real",
            LocalSafariState provides realState,
            LocalDemoControls provides null,
        ) {
            content()
        }
        return
    }
    val repository = LocalSafariGraph.current.experienceRepository
    val controller = LocalSafariGraph.current.demoController
    val demo = controller.state
    var restored by remember { mutableStateOf(false) }
    var scenarioName by rememberSaveable { mutableStateOf<String?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var mapPreview by rememberSaveable { mutableStateOf(false) }
    var animals by remember { mutableStateOf<List<Animal>>(emptyList()) }
    var route by remember { mutableStateOf<List<Waypoint>>(emptyList()) }
    var loadFailed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(repository) {
        try {
            val snapshot = controller.restore()
            if (snapshot != null) {
                scenarioName = snapshot.scenario
            } else scenarioName = null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        }
        restored = true
    }
    LaunchedEffect(choosing, scenarioName, attempt, restored) {
        if (!restored) return@LaunchedEffect
        if ((choosing || scenarioName != null) && (animals.isEmpty() || route.isEmpty())) {
            loadFailed = false
            try {
                animals = animalDataSource.loadAnimals()
                route = exampleRouteDataSource.loadWaypoints()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                loadFailed = true
            }
        }
        val scenario = DemoScenario.entries.firstOrNull { it.name == scenarioName }
        if (
            scenario != null &&
                animals.isNotEmpty() &&
                route.isNotEmpty() &&
                demo.scenario != scenario
        ) {
            controller.select(scenario, animals, route, Clock.System.now())
            resetNavigation()
        }
    }
    val enabled = scenarioName != null
    val controls =
        DemoControls(
            state = demo.takeIf { enabled },
            choose = { choosing = true },
            exit = {
                controller.exit()
                scenarioName = null
                choosing = false
                resetNavigation()
            },
        )
    if (!restored) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    CompositionLocalProvider(
        LocalSightingScope provides (if (enabled) "demo" else "real"),
        LocalSafariState provides (if (enabled) demo else realState),
        LocalDemoControls provides controls,
    ) {
        if (mapPreview) MapPreviewScreen { mapPreview = false } else key(scenarioName) { content() }
        if (choosing) {
            AlertDialog(
                onDismissRequest = { choosing = false },
                title = { Text(stringResource(R.string.demo_title)) },
                text = {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.demo_explanation))
                        OutlinedButton(
                            onClick = {
                                choosing = false
                                mapPreview = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Map and offline preview")
                        }
                        when {
                            loadFailed -> {
                                Text(stringResource(R.string.demo_load_failed))
                                TextButton(onClick = { attempt++ }) {
                                    Text(stringResource(R.string.sighting_retry))
                                }
                            }
                            (animals.isEmpty() || route.isEmpty()) ->
                                Text(stringResource(R.string.demo_loading))
                            else ->
                                DemoScenario.entries.forEach { scenario ->
                                    OutlinedButton(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            controller.select(
                                                scenario,
                                                animals,
                                                route,
                                                Clock.System.now(),
                                            )
                                            scenarioName = scenario.name
                                            choosing = false
                                            resetNavigation()
                                        },
                                    ) {
                                        Column(Modifier.fillMaxWidth()) {
                                            Text(
                                                stringResource(scenario.title),
                                                style = MaterialTheme.typography.titleSmall,
                                            )
                                            Text(
                                                stringResource(scenario.description),
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        }
                                    }
                                }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { choosing = false }) {
                        Text(stringResource(R.string.demo_cancel))
                    }
                },
            )
        }
    }
}

@Composable
internal fun DemoModeButton() {
    LocalDemoControls.current?.let { controls ->
        if (controls.state == null)
            FilledTonalButton(onClick = controls.choose) {
                Text(stringResource(R.string.demo_open))
            }
    }
}

@Composable
internal fun DemoModeBanner(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showScenario: Boolean = true,
) {
    val controls = LocalDemoControls.current ?: return
    if (controls.state == null) return
    DemoBannerContent(
        controls.state.scenario,
        controls.choose,
        controls.exit,
        modifier,
        compact,
        showScenario,
    )
}

@Composable
private fun DemoBannerContent(
    scenario: DemoScenario?,
    choose: () -> Unit,
    exit: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showScenario: Boolean = true,
) {
    if (compact) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(if (showScenario) R.string.demo_label else R.string.demo_open) +
                        (scenario?.takeIf { showScenario }?.let { " · " + stringResource(it.title) }
                            ?: ""),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(onClick = choose) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = stringResource(R.string.demo_change),
                    )
                }
                IconButton(onClick = exit) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.demo_exit),
                    )
                }
            }
        }
        return
    }
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.demo_label), style = MaterialTheme.typography.labelMedium)
            scenario?.let {
                Text(stringResource(it.title), style = MaterialTheme.typography.titleSmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = choose) { Text(stringResource(R.string.demo_change)) }
                TextButton(onClick = exit) { Text(stringResource(R.string.demo_exit)) }
            }
        }
    }
}

internal val DemoScenario.title: Int
    get() =
        when (this) {
            DemoScenario.LIVE_GPS -> R.string.demo_live_gps
            DemoScenario.BEFORE_DRIVE -> R.string.demo_before
            DemoScenario.EMPTY_DRIVE -> R.string.demo_empty
            DemoScenario.SIGHTINGS_AND_STOPS -> R.string.demo_stops
            DemoScenario.GPS_GAP -> R.string.demo_gap
            DemoScenario.FINISHED_DRIVE -> R.string.demo_finished
        }
internal val DemoScenario.description: Int
    get() =
        when (this) {
            DemoScenario.LIVE_GPS -> R.string.demo_live_gps_description
            DemoScenario.BEFORE_DRIVE -> R.string.demo_before_description
            DemoScenario.EMPTY_DRIVE -> R.string.demo_empty_description
            DemoScenario.SIGHTINGS_AND_STOPS -> R.string.demo_stops_description
            DemoScenario.GPS_GAP -> R.string.demo_gap_description
            DemoScenario.FINISHED_DRIVE -> R.string.demo_finished_description
        }

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360)
@Composable
private fun DemoModeBannerPreview() {
    MaterialTheme { DemoBannerContent(DemoScenario.GPS_GAP, {}, {}, compact = true) }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 160)
@Composable
private fun ShortWindowDemoBannerPreview() {
    MaterialTheme {
        DemoBannerContent(
            DemoScenario.SIGHTINGS_AND_STOPS,
            {},
            {},
            compact = true,
            showScenario = false,
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 360)
@Composable
private fun LiveGpsDemoBannerPreview() {
    MaterialTheme { DemoBannerContent(DemoScenario.LIVE_GPS, {}, {}, compact = true) }
}
