package dev.mokveld.safari.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Polygon
import com.mapbox.geojson.Point
import com.mapbox.maps.EdgeInsets
import com.mapbox.maps.Style
import com.mapbox.maps.CameraBoundsOptions
import com.mapbox.maps.extension.compose.DisposableMapEffect
import com.mapbox.maps.plugin.gestures.gestures
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.style.ColorValue
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.MapStyle
import com.mapbox.maps.extension.compose.style.layers.generated.CircleLayer
import com.mapbox.maps.extension.compose.style.layers.generated.CircleLayerState
import com.mapbox.maps.extension.compose.style.layers.generated.FillLayer
import com.mapbox.maps.extension.compose.style.layers.generated.FillLayerState
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayer
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayerState
import com.mapbox.maps.extension.compose.style.sources.GeoJSONData
import com.mapbox.maps.extension.compose.style.sources.generated.rememberGeoJsonSourceState
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
context(safari: SafariState)
fun SafariMap(
    modifier: Modifier = Modifier,
    state: SafariMapState = rememberSafariMapState(),
) {
    val catalogue = dev.mokveld.safari.overview.currentParkCatalogue()
    var rangeName by rememberSaveable { mutableStateOf(SightingRange.RECENT.name) }
    var selected by remember { mutableStateOf<Sighting?>(null) }
    var fitRequest by remember { mutableIntStateOf(0) }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    val now = produceState(Clock.System.now()) {
        while (true) { value = Clock.System.now(); delay(30_000) }
    }
    val sightings = remember(state.sightings, rangeName, now.value) {
        filterSightings(state.sightings, SightingRange.valueOf(rangeName), now.value).distinct()
    }
    val track = remember(state.currentDriveWaypoints) { DriveTrack(state.currentDriveWaypoints) }
    val routeColor = MaterialTheme.colorScheme.primary
    val routeState = remember(routeColor) { LineLayerState().apply {
        lineColor = ColorValue(routeColor)
        lineWidth = DoubleValue(4.0)
    } }
    // A light casing keeps the complete route legible over satellite imagery in either theme.
    val casingState = remember { LineLayerState().apply {
        lineColor = ColorValue(Color.White)
        lineWidth = DoubleValue(7.0)
    } }
    val anchorState = remember(routeColor) { CircleLayerState().apply {
        circleColor = ColorValue(routeColor)
        circleRadius = DoubleValue(2.0)
        circleOpacity = DoubleValue(0.55)
    } }
    val locationBlue = Color(0xFF1976D2)
    val locationHaloState = remember { CircleLayerState().apply {
        circleColor = ColorValue(locationBlue)
        circleRadius = DoubleValue(20.0)
        circleOpacity = DoubleValue(0.2)
    } }
    val locationState = remember { CircleLayerState().apply {
        circleColor = ColorValue(locationBlue)
        circleRadius = DoubleValue(10.0)
        circleStrokeColor = ColorValue(Color.White)
        circleStrokeWidth = DoubleValue(3.0)
    } }
    Box(modifier.onSizeChanged { mapSize = it }) {
        val routeSource = rememberGeoJsonSourceState { data = GeoJSONData(track.lineJson) }
        val anchorsSource = rememberGeoJsonSourceState { data = GeoJSONData(track.anchorsJson) }
        val locationSource = rememberGeoJsonSourceState { data = GeoJSONData(track.latestJson) }
        LaunchedEffect(track.lineJson, track.anchorsJson, track.latestJson) {
            routeSource.data = GeoJSONData(track.lineJson)
            anchorsSource.data = GeoJSONData(track.anchorsJson)
            locationSource.data = GeoJSONData(track.latestJson)
        }
        val krugerOutline = remember(catalogue) { catalogue.boundary.toString() }
        val parkPolygons = remember(krugerOutline) {
            FeatureCollection.fromJson(krugerOutline).features().orEmpty()
                .mapNotNull { it.geometry() as? Polygon }
        }
        val parkCoordinates = remember(parkPolygons) { parkPolygons.flatMap { it.coordinates().flatten() } }
        val outsideParkMask = remember(parkPolygons) {
            // A world polygon with the park cut out dims the surroundings without
            // tinting the satellite imagery inside the boundary. Keep it below drive layers.
            val world = listOf(
                Point.fromLngLat(-180.0, -85.051129),
                Point.fromLngLat(180.0, -85.051129),
                Point.fromLngLat(180.0, 85.051129),
                Point.fromLngLat(-180.0, 85.051129),
                Point.fromLngLat(-180.0, -85.051129),
            )
            Polygon.fromLngLats(listOf(world) + parkPolygons.map { it.coordinates().first().asReversed() }).toJson()
        }
        val viewport = rememberMapViewportState {
            setCameraOptions { center(state.center); zoom(state.currentZoom) }
        }
        var parkCamera by remember { mutableStateOf<CameraOptions?>(null) }
        LaunchedEffect(mapSize, density, parkCoordinates) {
            if (mapSize.width <= 0 || mapSize.height <= 0) return@LaunchedEffect
            parkCamera = viewport.cameraForCoordinates(
                coordinates = parkCoordinates,
                camera = CameraOptions.Builder().bearing(0.0).pitch(0.0).build(),
                coordinatesPadding = EdgeInsets(
                    minOf(72.0 * density, mapSize.height * 0.18),
                    minOf(32.0 * density, mapSize.width * 0.12),
                    minOf(144.0 * density, mapSize.height * 0.35),
                    minOf(32.0 * density, mapSize.width * 0.12),
                ),
                maxZoom = 15.0,
            )
        }
        // Fit when opening/changing drives, saving a sighting, or explicitly requested.
        // Recalculate overview framing and limits after resizing.
        // New GPS samples update the geometry without continually interrupting map browsing.
        val overviewSize = if (state.driveStartedAt == null) mapSize else IntSize.Zero
        LaunchedEffect(
            state.driveStartedAt,
            state.currentDriveWaypoints.firstOrNull()?.time,
            state.sightings.firstOrNull(),
            mapSize.width > 0 && mapSize.height > 0,
            overviewSize,
            parkCamera,
            density,
            fitRequest,
        ) {
            if (mapSize.width <= 0 || mapSize.height <= 0) return@LaunchedEffect
            if (state.driveStartedAt == null) {
                parkCamera?.let(viewport::setCameraOptions)
                return@LaunchedEffect
            }
            val coordinates = track.coordinates
            if (coordinates.isNotEmpty()) {
                val padding = EdgeInsets(
                    minOf(64.0 * density, mapSize.height * 0.22),
                    minOf(32.0 * density, mapSize.width * 0.12),
                    minOf(144.0 * density, mapSize.height * 0.45),
                    minOf(32.0 * density, mapSize.width * 0.12),
                )
                val camera = viewport.cameraForCoordinates(
                    coordinates = coordinates,
                    camera = CameraOptions.Builder().bearing(0.0).pitch(0.0).build(),
                    coordinatesPadding = padding,
                    maxZoom = 15.0,
                )
                viewport.setCameraOptions(camera)
            } else {
                viewport.setCameraOptions { center(state.center); zoom(state.currentZoom) }
            }
        }
        MapboxMap(
            modifier = Modifier.fillMaxSize(),
            mapViewportState = viewport,
            scaleBar = {},
            compass = {},
            style = { MapStyle(style = Style.SATELLITE_STREETS) },
        ) {
            DisposableMapEffect(parkCamera) { mapView ->
                val camera = parkCamera
                val minimumZoom = camera?.zoom
                if (minimumZoom == null) {
                    onDispose { }
                } else {
                    val west = parkCoordinates.minOf { it.longitude() }
                    val east = parkCoordinates.maxOf { it.longitude() }
                    val south = parkCoordinates.minOf { it.latitude() }
                    val north = parkCoordinates.maxOf { it.latitude() }
                    mapView.mapboxMap.setBounds(CameraBoundsOptions.Builder()
                        .minZoom(minimumZoom).minPitch(0.0).maxPitch(0.0).build())
                    var adjustingCamera = false
                    var lastAtMinimum: Boolean? = null
                    fun constrainOverview() {
                        if (adjustingCamera) return
                        val current = mapView.mapboxMap.cameraState
                        val atMinimum = current.zoom <= minimumZoom + 0.001
                        if (lastAtMinimum != atMinimum) {
                            lastAtMinimum = atMinimum
                            mapView.gestures.updateSettings {
                                scrollEnabled = !atMinimum
                                pinchScrollEnabled = !atMinimum
                                rotateEnabled = false
                                pitchEnabled = false
                            }
                        }
                        val center = if (atMinimum) camera.center else Point.fromLngLat(
                            current.center.longitude().coerceIn(west, east),
                            current.center.latitude().coerceIn(south, north),
                        )
                        if (center != null && (abs(current.center.longitude() - center.longitude()) > 1e-7 ||
                            abs(current.center.latitude() - center.latitude()) > 1e-7)) {
                            // Native camera callbacks may fire synchronously and round coordinates.
                            adjustingCamera = true
                            try {
                                mapView.mapboxMap.setCamera(CameraOptions.Builder().center(center).build())
                            } finally {
                                adjustingCamera = false
                            }
                        }
                    }
                    constrainOverview()
                    val subscription = mapView.mapboxMap.subscribeCameraChanged { constrainOverview() }
                    onDispose { subscription.cancel() }
                }
            }
            FillLayer(
                sourceState = rememberGeoJsonSourceState { data = GeoJSONData(outsideParkMask) },
                layerId = "outside-park-scrim",
                fillLayerState = remember { FillLayerState().apply {
                    fillColor = ColorValue(Color.Black)
                    fillOpacity = DoubleValue(0.4)
                } },
            )
            LineLayer(sourceState = routeSource, layerId = "drive-track-casing", lineLayerState = casingState)
            LineLayer(sourceState = routeSource, layerId = "drive-track", lineLayerState = routeState)
            CircleLayer(sourceState = anchorsSource, layerId = "drive-track-anchors", circleLayerState = anchorState)
            CircleLayer(sourceState = locationSource, layerId = "current-location-halo", circleLayerState = locationHaloState)
            CircleLayer(sourceState = locationSource, layerId = "current-location", circleLayerState = locationState)
            sightings.forEach { sighting ->
                key(sighting) { SightingMapAnnotation(sighting, now) { selected = it } }
            }
        }
        Row(Modifier.align(Alignment.TopStart).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(SightingRange.entries, key = { it.name }) { range ->
                    FilterChip(
                        selected = range.name == rangeName,
                        onClick = { rangeName = range.name },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        label = { Text(stringResource(when (range) {
                            SightingRange.RECENT -> R.string.map_last_two_hours
                            SightingRange.TODAY -> R.string.map_today
                            SightingRange.ALL -> R.string.map_all
                        })) },
                    )
                }
            }
            if (track.coordinates.isNotEmpty()) {
                SmallFloatingActionButton(
                    onClick = { fitRequest++ },
                    modifier = Modifier.padding(end = 16.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                ) { Icon(Icons.Default.ZoomOutMap, contentDescription = stringResource(R.string.map_fit_drive)) }
            }
        }
    }
    selected?.let { SightingDetails(it) { selected = null } }
}

@Composable
context(safari: SafariState)
fun rememberSafariMapState(): SafariMapState {
    val catalogue = dev.mokveld.safari.overview.currentParkCatalogue()
    val active by safari.activeSafari.collectAsStateWithLifecycle()
    val sightings by safari.sightings.collectAsStateWithLifecycle()
    return remember(active, sightings, catalogue) {
        object : SafariMapState {
            override val driveStartedAt = active?.startedAt
            override val sightings = sightings
            override val currentDriveWaypoints = active?.waypoints.orEmpty()
            override val center = active?.waypoints?.lastOrNull()?.location?.asPoint()
                ?: Point.fromLngLat(catalogue.center.longitude, catalogue.center.latitude)
            override val currentZoom = if (active != null) 12.5 else 8.3
        }
    }
}

@Stable
interface SafariMapState {
    val sightings: List<Sighting>
    val driveStartedAt: Instant?
    val currentDriveWaypoints: List<Waypoint>
    val center: Point get() = CenterOfKruger
    val currentZoom: Double get() = 8.3

    companion object {
        val CenterOfKruger: Point get() = dev.mokveld.safari.community.BundledParkCatalogue.value.center.let {
            Point.fromLngLat(it.longitude, it.latitude)
        }
    }
}
