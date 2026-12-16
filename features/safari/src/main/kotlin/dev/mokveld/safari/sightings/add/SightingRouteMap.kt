package dev.mokveld.safari.sightings.add

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import com.mapbox.maps.CameraOptions
import com.mapbox.maps.EdgeInsets
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.mapbox.geojson.Feature
import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.maps.Style
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.style.ColorValue
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.MapStyle
import com.mapbox.maps.extension.compose.style.layers.generated.CircleLayer
import com.mapbox.maps.extension.compose.style.layers.generated.CircleLayerState
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayer
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayerState
import com.mapbox.maps.extension.compose.style.sources.GeoJSONData
import com.mapbox.maps.extension.compose.style.sources.generated.rememberGeoJsonSourceState
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Waypoint
import kotlin.math.log2
import kotlin.math.max

@Composable
internal fun SightingRouteMap(timeline: RouteTimeline, selected: Waypoint?, stops: List<RouteStop> = timeline.stops, height: Dp = 200.dp) {
    val routeJson = remember(timeline) {
        FeatureCollection.fromFeatures(timeline.segments.filter { it.size >= 2 }.map { segment ->
            Feature.fromGeometry(LineString.fromLngLats(segment.map { it.location.asPoint() }))
        }).toJson()
    }
    val stopJson = remember(stops) {
        FeatureCollection.fromFeatures(stops.map { Feature.fromGeometry(it.start.location.asPoint()) }).toJson()
    }
    val selectedJson = remember(selected) {
        FeatureCollection.fromFeatures(listOfNotNull(selected?.let { Feature.fromGeometry(it.location.asPoint()) })).toJson()
    }
    val routeSource = rememberGeoJsonSourceState { data = GeoJSONData(routeJson) }
    val stopSource = rememberGeoJsonSourceState { data = GeoJSONData(stopJson) }
    val selectedSource = rememberGeoJsonSourceState { data = GeoJSONData(selectedJson) }
    LaunchedEffect(routeJson, stopJson, selectedJson) {
        routeSource.data = GeoJSONData(routeJson)
        stopSource.data = GeoJSONData(stopJson)
        selectedSource.data = GeoJSONData(selectedJson)
    }
    val viewport = rememberMapViewportState {
        val points = timeline.waypoints.map { it.location }
        val west = points.minOf { it.long }
        val east = points.maxOf { it.long }
        val south = points.minOf { it.lat }
        val north = points.maxOf { it.lat }
        setCameraOptions {
            center(Point.fromLngLat((west + east) / 2, (south + north) / 2))
            zoom((log2(360 / max(east - west, (north - south) * 2).coerceAtLeast(0.001)) - 2).coerceIn(3.0, 16.0))
        }
    }
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    LaunchedEffect(timeline.waypoints, mapSize, density) {
        if (timeline.waypoints.isNotEmpty() && mapSize.width > 0 && mapSize.height > 0) {
            viewport.setCameraOptions(viewport.cameraForCoordinates(
                coordinates = timeline.waypoints.map { it.location.asPoint() },
                camera = CameraOptions.Builder().bearing(0.0).pitch(0.0).build(),
                coordinatesPadding = EdgeInsets(20.0 * density, 20.0 * density, 20.0 * density, 20.0 * density),
                maxZoom = 16.0,
            ))
        }
    }
    val color = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.surface
    val routeState = remember(color) { LineLayerState().apply { lineColor = ColorValue(color); lineWidth = DoubleValue(3.0) } }
    val stopState = remember(color, background) { CircleLayerState().apply {
        circleRadius = DoubleValue(6.0)
        circleColor = ColorValue(background)
        circleStrokeColor = ColorValue(color)
        circleStrokeWidth = DoubleValue(2.0)
    } }
    val selectedState = remember(color, background) { CircleLayerState().apply {
        circleRadius = DoubleValue(9.0)
        circleColor = ColorValue(color)
        circleStrokeColor = ColorValue(background)
        circleStrokeWidth = DoubleValue(3.0)
    } }
    val label = stringResource(R.string.sighting_route_map)
    MapboxMap(
        modifier = Modifier.fillMaxWidth().height(height).onSizeChanged { mapSize = it }.clip(MaterialTheme.shapes.medium).semantics { contentDescription = label },
        mapViewportState = viewport,
        scaleBar = {},
        style = { MapStyle(style = Style.OUTDOORS) },
    ) {
        LineLayer(sourceState = routeSource, layerId = "sighting-route", lineLayerState = routeState)
        CircleLayer(sourceState = stopSource, layerId = "sighting-stops", circleLayerState = stopState)
        CircleLayer(sourceState = selectedSource, layerId = "sighting-selected", circleLayerState = selectedState)
    }
}
