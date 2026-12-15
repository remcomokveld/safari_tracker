package dev.mokveld.safari.map

import androidx.compose.foundation.layout.Box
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
    Box(modifier) {
        val jsonSourceState = rememberGeoJsonSourceState {
            state.currentSafariTrack?.let { data = GeoJSONData(it) }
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
            state.currentSafariTrack?.let { jsonSourceState.data = GeoJSONData(it) }
        }
        val mapViewportState = rememberMapViewportState {
            setCameraOptions {
                center(SafariMapState.CenterOfKruger)
                zoom(state.currentZoom)
            }
        }
        safari.activeSafari
        MapboxMap(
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

        }
    }
}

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

    val safari by safari.activeSafari.collectAsState()
    return remember {
        object : SafariMapState {
            override var followPosition: Boolean by mutableStateOf(true)
            override val currentSafariTrack: LineString? by derivedStateOf {
                safari?.waypoints?.map { it.location.asPoint() }
                    ?.let(LineString::fromLngLats)
            }
            override val center: Point
                get() = currentSafariTrack?.coordinates()?.lastOrNull()
                    ?: SafariMapState.CenterOfKruger

        }
    }
}

@Stable
interface SafariMapState {
    val followPosition: Boolean
    val center: Point get() = CenterOfKruger
    val currentZoom: Double get() = 8.3

    val currentSafariTrack: LineString?

    companion object {
        val CenterOfKruger = Point.fromLngLat(-24.7309059, 31.6501941)
    }
}