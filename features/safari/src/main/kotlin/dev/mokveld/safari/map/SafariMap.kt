package dev.mokveld.safari.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Sighting
import kotlinx.coroutines.delay
import kotlin.time.Clock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import com.mapbox.maps.CameraBoundsOptions
import com.mapbox.maps.CoordinateBounds
import com.mapbox.maps.Style
import com.mapbox.maps.extension.compose.MapEffect
import com.mapbox.maps.extension.compose.MapboxMap
import com.mapbox.maps.extension.compose.animation.viewport.rememberMapViewportState
import com.mapbox.maps.extension.compose.style.DoubleValue
import com.mapbox.maps.extension.compose.style.MapStyle
import com.mapbox.maps.extension.compose.style.layers.generated.FillLayer
import com.mapbox.maps.extension.compose.style.layers.generated.FillLayerState
import com.mapbox.maps.extension.compose.style.layers.generated.LineLayer
import com.mapbox.maps.extension.compose.style.sources.GeoJSONData
import com.mapbox.maps.extension.compose.style.sources.generated.rememberGeoJsonSourceState
import dev.mokveld.safari.data.SafariState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Composable
context(safari: SafariState)
fun SafariMap(
    modifier: Modifier = Modifier,
    state: SafariMapState = rememberSafariMapState()
) {
    var rangeName by rememberSaveable { mutableStateOf(SightingRange.RECENT.name) }
    var selected by remember { mutableStateOf<Sighting?>(null) }
    val now = produceState(Clock.System.now()) {
        while (true) { value = Clock.System.now(); delay(30_000) }
    }
    val sightings = remember(state.sightings, rangeName, now.value) {
        filterSightings(state.sightings, SightingRange.valueOf(rangeName), now.value).distinct()
    }
    Box(modifier) {
        val jsonSourceState = rememberGeoJsonSourceState {
            data = GeoJSONData(state.currentSafariTrack?.toJson() ?: EmptyTrack)
        }
        val krugerOutline = rememberJsonObject("kruger_national_park.json")
        val bounds = remember {
            val coordinates =
                Json.parseToJsonElement(krugerOutline).jsonObject.getValue("features").jsonArray[0]
                    .jsonObject.getValue("geometry").jsonObject.getValue("coordinates").jsonArray[0]
                    .jsonArray
            val extra = 0.1
            CoordinateBounds(
                Point.fromLngLat(
                    coordinates.minOf { it.jsonArray[0].jsonPrimitive.double } - extra,
                    coordinates.minOf { it.jsonArray[1].jsonPrimitive.double } - extra,
                ),
                Point.fromLngLat(
                    coordinates.maxOf { it.jsonArray[0].jsonPrimitive.double } + extra,
                    coordinates.maxOf { it.jsonArray[1].jsonPrimitive.double } + extra,
                )
            )
        }
        LaunchedEffect(state.currentSafariTrack) {
            jsonSourceState.data = GeoJSONData(state.currentSafariTrack?.toJson() ?: EmptyTrack)
        }
        val mapViewportState = rememberMapViewportState {
            setCameraOptions {
                center(state.center)
                zoom(state.currentZoom)
            }
        }
        LaunchedEffect(state.hasActiveSafari, state.sightings.firstOrNull()) {
            mapViewportState.setCameraOptions {
                center(state.sightings.firstOrNull()?.location?.asPoint() ?: state.center)
                zoom(state.currentZoom)
            }
        }
        MapboxMap(
            modifier = Modifier.fillMaxSize(),
            mapViewportState = mapViewportState,
            style = { MapStyle(style = Style.SATELLITE_STREETS) }
        ) {
            FillLayer(
                sourceState = rememberGeoJsonSourceState {
                    data = GeoJSONData(krugerOutline)
                },
                fillLayerState = remember {
                    FillLayerState().apply {
                        fillOpacity = DoubleValue(0.3)
                    }
                }
            )

            MapEffect(Unit) {
                it.mapboxMap.setBounds(
                    CameraBoundsOptions.Builder()
                        .bounds(bounds)
                        .build()
                )
            }

            LineLayer(
                sourceState = jsonSourceState,
                layerId = "safariTrack"
            )

            sightings.forEach { sighting ->
                key(sighting) { SightingMapAnnotation(sighting, now) { selected = it } }
            }
        }
        Surface(modifier = Modifier.align(Alignment.BottomStart).padding(12.dp), shape = androidx.compose.material3.MaterialTheme.shapes.medium) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(stringResource(R.string.map_your_sightings), style = androidx.compose.material3.MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SightingRange.entries.forEach { range ->
                        FilterChip(selected = range.name == rangeName, onClick = { rangeName = range.name }, label = {
                            Text(stringResource(when (range) {
                                SightingRange.RECENT -> R.string.map_last_two_hours
                                SightingRange.TODAY -> R.string.map_today
                                SightingRange.ALL -> R.string.map_all
                            }))
                        })
                    }
                }
                if (sightings.isEmpty()) Text(stringResource(R.string.map_empty), style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
            }
        }
    }
    selected?.let { SightingDetails(it) { selected = null } }
}

private const val EmptyTrack = "{\"type\":\"FeatureCollection\",\"features\":[]}"

@Composable
private fun rememberJsonObject(assetName: String): String {
    val resources = LocalResources.current
    return remember {
        resources.assets.open(assetName).bufferedReader().use { it.readText() }
    }
}

@Composable
context(safari: SafariState)
fun rememberSafariMapState(): SafariMapState {

    val active by safari.activeSafari.collectAsStateWithLifecycle()
    val sightings by safari.sightings.collectAsStateWithLifecycle()
    return remember(active, sightings) {
        object : SafariMapState {
            override val followPosition = false
            override val hasActiveSafari = active != null
            override val sightings = sightings
            override val currentSafariTrack = active?.waypoints?.takeIf { it.size >= 2 }
                ?.map { it.location.asPoint() }?.let(LineString::fromLngLats)
            override val center = active?.waypoints?.lastOrNull()?.location?.asPoint()
                ?: sightings.firstOrNull()?.location?.asPoint() ?: SafariMapState.CenterOfKruger
            override val currentZoom = if (active != null || sightings.isNotEmpty()) 12.5 else 8.3
        }
    }
}

@Stable
interface SafariMapState {
    val sightings: List<Sighting>
    val hasActiveSafari: Boolean
    val followPosition: Boolean
    val center: Point get() = CenterOfKruger
    val currentZoom: Double get() = 8.3

    val currentSafariTrack: LineString?

    companion object {
        val CenterOfKruger = Point.fromLngLat(31.6501941, -24.7309059)
    }
}