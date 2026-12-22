package dev.mokveld.safari.sightings.add

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.demo.LocalDemoControls
import dev.mokveld.safari.map.*
import dev.mokveld.safari.offline.RequiredOfflineMaps
import org.maplibre.compose.camera.CameraConstraints
import org.maplibre.compose.camera.PitchLimit
import org.maplibre.compose.expression.dsl.const
import org.maplibre.compose.interaction.GestureOptions
import org.maplibre.compose.layer.CircleLayer
import org.maplibre.compose.layer.LineLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.source.GeoJsonData
import org.maplibre.compose.source.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle

@Composable
fun SightingRouteMap(
    timeline: RouteTimeline,
    selected: Waypoint?,
    stops: List<RouteStop> = timeline.stops,
    height: Dp = 200.dp,
) {
    val context = LocalContext.current.applicationContext
    val preparation =
        RequiredOfflineMaps.get(
            LocalContext.current,
        )
    val preparationState by preparation.state.collectAsState()
    val demo = LocalDemoControls.current?.state != null
    val prototype = if (demo) remember(context) { PrototypeOfflineMaps.get(context) } else null
    val resources = preparation.resources
    if (resources == null && !demo) {
        Text(
            if (preparationState.opening) "Opening map…"
            else "Map unavailable. You can still save this sighting.",
            Modifier.fillMaxWidth().height(height),
        )
        return
    }
    val runtime = prototype?.runtime ?: resources!!.runtime
    val styleUrl = prototype?.styleUrl ?: resources!!.styleUrl
    val routeJson =
        remember(timeline) {
            geometryCollection(
                timeline.segments
                    .filter { it.size >= 2 }
                    .map { segment -> lineGeometry(segment.map { it.location }) },
            )
        }
    val stopJson =
        remember(stops) { geometryCollection(stops.map { pointGeometry(it.start.location) }) }
    val selectedJson =
        remember(selected) {
            geometryCollection(listOfNotNull(selected?.let { pointGeometry(it.location) }))
        }
    val color = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.surface
    val map =
        rememberMapState(runtime = runtime, baseStyle = BaseStyle.Uri(styleUrl)) {
            val route = rememberGeoJsonSource(GeoJsonData.JsonString(routeJson))
            val stop = rememberGeoJsonSource(GeoJsonData.JsonString(stopJson))
            val selection = rememberGeoJsonSource(GeoJsonData.JsonString(selectedJson))
            LineLayer(id = "sighting-route", source = route) {
                this.color = const(color)
                width = const(3.dp)
            }
            CircleLayer(id = "sighting-stops", source = stop) {
                radius = const(6.dp)
                this.color = const(background)
                strokeColor = const(color)
                strokeWidth = const(2.dp)
            }
            CircleLayer(id = "sighting-selected", source = selection) {
                radius = const(9.dp)
                this.color = const(color)
                strokeColor = const(background)
                strokeWidth = const(3.dp)
            }
        }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current.density
    LaunchedEffect(timeline.waypoints, size, density) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        val region =
            if (timeline.waypoints.isEmpty()) PrototypePark
            else routeMapRegion(timeline.waypoints.map { it.location })
        withFrameNanos {}
        map.moveCamera(
            fitMapRegion(
                    region,
                    size.width / density.toDouble(),
                    size.height / density.toDouble(),
                    20.0,
                    20.0,
                )
                .toCameraUpdate(),
        )
    }
    val label = stringResource(R.string.sighting_route_map)
    Column(
        Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.medium).semantics {
            contentDescription = label
        },
    ) {
        MaplibreMap(
            Modifier.fillMaxWidth().weight(1f).onSizeChanged { size = it },
            state = map,
            cameraConstraints =
                CameraConstraints {
                    maxZoom = 16.0
                    maxPitch = PitchLimit.Fixed(0.0)
                },
            gestureOptions =
                GestureOptions {
                    rotate { enabled = false }
                    pitch { enabled = false }
                },
            overlay = {},
        )
        MapAttribution(satellite = false)
    }
}
