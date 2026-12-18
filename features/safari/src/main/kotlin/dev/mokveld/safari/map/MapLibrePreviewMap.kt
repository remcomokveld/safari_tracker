package dev.mokveld.safari.map

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.Point
import com.mapbox.geojson.Polygon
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
internal fun MapLibrePreviewMap(state: SafariMapState, runtime: MapRuntime, styleUrl: String, fitRequest: Int, select: (Sighting) -> Unit, onStyleFailure: () -> Unit = {}) {
    val context = LocalContext.current
    val track = remember(state.currentDriveWaypoints) { DriveTrack(state.currentDriveWaypoints) }
    val parkJson = remember { context.assets.open("kruger_national_park.json").bufferedReader().use { it.readText() } }
    val mask = remember(parkJson) {
        val park = FeatureCollection.fromJson(parkJson).features().orEmpty().mapNotNull { it.geometry() as? Polygon }
        val world = listOf(Point.fromLngLat(-180.0, -85.051129), Point.fromLngLat(180.0, -85.051129),
            Point.fromLngLat(180.0, 85.051129), Point.fromLngLat(-180.0, 85.051129), Point.fromLngLat(-180.0, -85.051129))
        Polygon.fromLngLats(listOf(world) + park.map { it.coordinates().first().asReversed() }).toJson()
    }
    val routeColor = Color(0xFF285B40)
    val map = rememberMapState(runtime = runtime, baseStyle = BaseStyle.Uri(styleUrl),
        initialCameraPosition = CameraPosition(center = Position(longitude = 31.46, latitude = -23.93), zoom = 6.0)) {
        val scrim = rememberGeoJsonSource(GeoJsonData.JsonString(mask))
        FillLayer(id = "outside-park", source = scrim) { color = const(Color.Black); opacity = const(0.25f) }
        val route = rememberGeoJsonSource(GeoJsonData.JsonString(track.lineJson))
        LineLayer(id = "track-casing", source = route) { color = const(Color.White); width = const(7.dp) }
        LineLayer(id = "track", source = route) { color = const(routeColor); width = const(4.dp) }
        val latest = rememberGeoJsonSource(GeoJsonData.JsonString(track.latestJson))
        CircleLayer(id = "location-halo", source = latest) { color = const(Color(0x331976D2)); radius = const(20.dp) }
        CircleLayer(id = "location", source = latest) {
            color = const(Color(0xFF1976D2)); radius = const(10.dp); strokeColor = const(Color.White); strokeWidth = const(3.dp)
        }
    }
    val latestFailure by rememberUpdatedState(onStyleFailure)
    LaunchedEffect(map) {
        map.events.collect { event ->
            if (event is org.maplibre.compose.map.MapEvent.StyleLoadFailed) latestFailure()
        }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    val parkCamera = remember(size, density) {
        if (size.width == 0 || size.height == 0) null
        else prototypeFit(PrototypePark, size.width / density.toDouble(), size.height / density.toDouble())
    }
    var markerSizes by remember { mutableStateOf<Map<Sighting, IntSize>>(emptyMap()) }
    val drive = state.currentDriveWaypoints.isNotEmpty()
    LaunchedEffect(size, density, drive, fitRequest) {
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        val park = parkCamera ?: return@LaunchedEffect
        val target = if (drive) prototypeFit(prototypeDriveRegion(state.currentDriveWaypoints), size.width / density.toDouble(), size.height / density.toDouble()) else park
        // Let the resized view apply its new minimum before submitting the fitted camera.
        // Otherwise the previous portrait minimum can clamp a landscape overview fit.
        withFrameNanos { }
        map.moveCamera(target.copy(zoom = maxOf(target.zoom, park.zoom)).toCameraUpdate())
    }
    val current = map.cameraPosition
    val minimum = parkCamera?.zoom ?: 0.0
    val atMinimum = current.zoom <= minimum + 0.001
    LaunchedEffect(current, parkCamera) {
        val park = parkCamera ?: return@LaunchedEffect
        val center = if (atMinimum) park.center else Position(
            longitude = current.center.longitude.coerceIn(PrototypePark.west, PrototypePark.east),
            latitude = current.center.latitude.coerceIn(PrototypePark.south, PrototypePark.north))
        if (abs(current.center.longitude - center.longitude) > 1e-6 || abs(current.center.latitude - center.latitude) > 1e-6) {
            map.moveCamera(CameraUpdate(center = center))
        }
    }
    val viewport = map.viewport
    val visibleSightings = if (!drive || viewport == null) emptyList() else {
        val occupied = mutableListOf<Rect>()
        state.sightings.filter { sighting ->
            val point = viewport.screenLocationFromPosition(Position(longitude = sighting.location.long, latitude = sighting.location.lat)) ?: return@filter false
            val measured = markerSizes[sighting]
            val width = measured?.width?.div(density) ?: 48f
            val height = measured?.height?.div(density) ?: 58f
            val rect = Rect(point.x.value - width / 2 - 4, point.y.value + 16,
                point.x.value + width / 2 + 4, point.y.value + 24 + height)
            val fits = rect.left >= 0 && rect.top >= 0 && rect.right <= size.width / density && rect.bottom <= size.height / density
            (fits && occupied.none { it.overlaps(rect) }).also { if (it) occupied += rect }
        }
    }
    MaplibreMap(
        modifier = Modifier.fillMaxSize().onSizeChanged { size = it }, state = map,
        cameraConstraints = CameraConstraints { minZoom = minimum; maxZoom = 16.0; maxPitch = PitchLimit.Fixed(0.0) },
        gestureOptions = GestureOptions { pan { enabled = !atMinimum }; rotate { enabled = false }; pitch { enabled = false } },
        overlay = {
            visibleSightings.forEach { sighting ->
                key(sighting) {
                    Box(Modifier.placedAt(Position(longitude = sighting.location.long, latitude = sighting.location.lat), Alignment.TopCenter).padding(top = 20.dp).onSizeChanged {
                        if (markerSizes[sighting] != it) markerSizes = markerSizes + (sighting to it)
                    }) {
                        SightingMarker(sighting, Clock.System.now()) { select(sighting) }
                    }
                }
            }
        },
    )
}
