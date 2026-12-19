package dev.mokveld.safari.map

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.data.Sighting
import kotlin.math.abs
import kotlin.time.Clock
import org.maplibre.compose.camera.CameraConstraints
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.camera.PitchLimit
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.interaction.GestureOptions
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.FillLayer
import org.maplibre.compose.layer.LineLayer
import org.maplibre.compose.map.MapRuntime
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position

@Composable
internal fun ParkMapCanvas(state: SafariMapState, runtime: MapRuntime, styleUrl: String, fitRequest: Int, select: (Sighting) -> Unit, onStyleFailure: () -> Unit = {}, topOverlay: Float = 0f, bottomOverlay: Float = 0f, now: kotlin.time.Instant = Clock.System.now(), refitOnSighting: Sighting? = null, parkJson: String = dev.mokveld.safari.community.BundledParkCatalogue.value.boundary.toString(), initialContentReady: Boolean = true) {
    val track = remember(state.currentDriveWaypoints) { DriveTrack(state.currentDriveWaypoints) }
    val parkBounds = remember(parkJson) { parkMapRegion(parkJson) }
    val mask = remember(parkJson) { outsideParkMask(parkJson) }
    val routeColor = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val map = rememberMapState(runtime = runtime, baseStyle = BaseStyle.Uri(styleUrl),
        initialCameraPosition = CameraPosition(center = Position(longitude = 31.46, latitude = -23.93), zoom = 6.0)) {
        val scrim = rememberGeoJsonSource(GeoJsonData.JsonString(mask))
        FillLayer(id = "outside-park", source = scrim) { color = const(Color.Black); opacity = const(0.4f) }
        val route = rememberGeoJsonSource(GeoJsonData.JsonString(track.lineJson))
        LineLayer(id = "track-casing", source = route) { color = const(Color.White); width = const(7.dp) }
        LineLayer(id = "track", source = route) { color = const(routeColor); width = const(4.dp) }
        val anchors = rememberGeoJsonSource(GeoJsonData.JsonString(track.anchorsJson))
        CircleLayer(id = "track-anchors", source = anchors) { color = const(routeColor); radius = const(2.dp) }
        val latest = rememberGeoJsonSource(GeoJsonData.JsonString(track.latestJson))
        CircleLayer(id = "location-halo", source = latest) { color = const(Color(0x331976D2)); radius = const(20.dp) }
        CircleLayer(id = "location", source = latest) {
            color = const(Color(0xFF1976D2)); radius = const(10.dp); strokeColor = const(Color.White); strokeWidth = const(3.dp)
        }
    }
    val latestFailure by rememberUpdatedState(onStyleFailure)
    val launchReady = dev.mokveld.safari.startup.LocalLaunchReady.current
    val latestReady by rememberUpdatedState(launchReady)
    val latestContentReady by rememberUpdatedState(initialContentReady)
    val renderGate = remember(map, styleUrl) { dev.mokveld.safari.startup.InitialMapRenderGate { latestReady(dev.mokveld.safari.startup.LaunchReadyReason.InitialMapFull) } }
    var fittedCamera by remember(map, styleUrl) { mutableStateOf<CameraPosition?>(null) }
    LaunchedEffect(map, styleUrl) {
        map.events.collect { event ->
            when (event) {
                is org.maplibre.compose.map.MapEvent.StyleLoadFailed,
                is org.maplibre.compose.map.MapEvent.SourceDataFailed -> {
                    latestFailure()
                    latestReady(dev.mokveld.safari.startup.LaunchReadyReason.MapError)
                }
                is org.maplibre.compose.map.MapEvent.FrameRendered -> {
                    val target = fittedCamera
                    val camera = map.cameraPosition
                    renderGate.frame(
                        full = event.stats.mode == org.maplibre.compose.map.RenderStats.Mode.Full,
                        styleReady = map.style.loadState == org.maplibre.compose.style.StyleLoadState.Ready,
                        contentReady = latestContentReady,
                        cameraMatches = target != null && abs(camera.zoom - target.zoom) < 0.001 &&
                            abs(camera.center.longitude - target.center.longitude) < 0.00001 &&
                            abs(camera.center.latitude - target.center.latitude) < 0.00001,
                    )
                }
                else -> Unit
            }
        }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    val parkCamera = remember(size, density, topOverlay, bottomOverlay, parkBounds) {
        if (size.width == 0 || size.height == 0) null
        else fitMapRegion(parkBounds, size.width / density.toDouble(), size.height / density.toDouble(), if (topOverlay > 0) topOverlay + 8.0 else 56.0, if (bottomOverlay > 0) bottomOverlay + 8.0 else 56.0)
    }
    var markerSizes by remember { mutableStateOf<Map<Sighting, IntSize>>(emptyMap()) }
    val drive = state.currentDriveWaypoints.isNotEmpty()
    LaunchedEffect(size, density, topOverlay, bottomOverlay, parkBounds, drive, state.driveStartedAt, state.currentDriveWaypoints.firstOrNull()?.time, refitOnSighting, fitRequest, initialContentReady, styleUrl) {
        renderGate.fitting()
        fittedCamera = null
        // Readiness gates only the launch overlay. Camera fitting stays usable even when
        // storage recovery or a concurrent start/finish has not settled the initial snapshot.
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        val park = parkCamera ?: return@LaunchedEffect
        val target = if (drive) fitMapRegion(routeMapRegion(track.coordinates), size.width / density.toDouble(), size.height / density.toDouble(), if (topOverlay > 0) topOverlay + 8.0 else 56.0, if (bottomOverlay > 0) bottomOverlay + 8.0 else 56.0, maxZoom = 15.0) else park
        // Let the resized view apply its new minimum before submitting the fitted camera.
        // Otherwise the previous portrait minimum can clamp a landscape overview fit.
        withFrameNanos { }
        val fitted = target.copy(zoom = maxOf(target.zoom, park.zoom))
        map.moveCamera(fitted.toCameraUpdate())
        fittedCamera = CameraPosition(center = fitted.center, zoom = fitted.zoom)
        renderGate.fitted()
    }
    val current = map.cameraPosition
    val minimum = parkCamera?.zoom ?: 0.0
    val atMinimum = current.zoom <= minimum + 0.001
    LaunchedEffect(current, parkCamera) {
        val park = parkCamera ?: return@LaunchedEffect
        val center = if (atMinimum) park.center else Position(
            longitude = current.center.longitude.coerceIn(parkBounds.west, parkBounds.east),
            latitude = current.center.latitude.coerceIn(parkBounds.south, parkBounds.north))
        if (abs(current.center.longitude - center.longitude) > 1e-6 || abs(current.center.latitude - center.latitude) > 1e-6) {
            map.moveCamera(CameraUpdate(center = center))
        }
    }
    val viewport = map.viewport
    val visibleSightings = if (viewport == null) emptyList() else {
        val occupied = mutableListOf<Rect>()
        val latestPosition = track.coordinates.lastOrNull()?.let {
            viewport.screenLocationFromPosition(Position(longitude = it.long, latitude = it.lat))
        }
        val locationRect = latestPosition?.let { Rect(it.x.value - 24, it.y.value - 24, it.x.value + 24, it.y.value + 24) }
        state.sightings.sortedByDescending { it.time }.mapNotNull { sighting ->
            val point = viewport.screenLocationFromPosition(Position(longitude = sighting.location.long, latitude = sighting.location.lat)) ?: return@mapNotNull null
            val measured = markerSizes[sighting]
            val width = measured?.width?.div(density) ?: 48f
            val height = measured?.height?.div(density) ?: 58f
            var offset = 20f
            fun bounds() = Rect(point.x.value - width / 2 - 4, point.y.value + offset - 4,
                point.x.value + width / 2 + 4, point.y.value + offset + height + 4)
            if (locationRect != null && bounds().overlaps(locationRect)) {
                offset = maxOf(offset, locationRect.bottom + 8 - point.y.value)
            }
            val rect = bounds()
            val fits = rect.left >= 0 && rect.top >= topOverlay && rect.right <= size.width / density && rect.bottom <= size.height / density - bottomOverlay
            if (fits && occupied.none { it.overlaps(rect) }) {
                occupied += rect
                sighting to offset
            } else null
        }
    }
    MaplibreMap(
        modifier = Modifier.fillMaxSize().onSizeChanged { size = it }, state = map,
        cameraConstraints = CameraConstraints { minZoom = minimum; maxZoom = 16.0; maxPitch = PitchLimit.Fixed(0.0) },
        gestureOptions = GestureOptions { pan { enabled = !atMinimum }; rotate { enabled = false }; pitch { enabled = false } },
        overlay = {
            visibleSightings.forEach { (sighting, offset) ->
                key(sighting) {
                    Box(Modifier.placedAt(Position(longitude = sighting.location.long, latitude = sighting.location.lat), Alignment.TopCenter).padding(top = offset.dp)) {
                        Box(Modifier.onSizeChanged {
                            if (markerSizes[sighting] != it) markerSizes = markerSizes + (sighting to it)
                        }) {
                            SightingMarker(sighting, now) { select(sighting) }
                        }
                    }
                }
            }
        },
    )
}
