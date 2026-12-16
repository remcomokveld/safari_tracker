package dev.mokveld.safari.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mapbox.maps.extension.compose.MapboxMapComposable
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.compose.LocalSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.mapbox.maps.extension.compose.DisposableMapEffect
import com.mapbox.maps.viewannotation.viewAnnotationOptions
import com.mapbox.maps.ViewAnnotationAnchor
import com.mapbox.maps.ViewAnnotationAnchorConfig
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.icon
import kotlin.time.Duration
import kotlin.time.Instant

@Composable
@MapboxMapComposable
internal fun SightingMapAnnotation(sighting: Sighting, now: State<Instant>, onClick: (Sighting) -> Unit) {
    val click = rememberUpdatedState(onClick)
    // Keep the annotation content identity stable as its clock or selection changes.
    val content: @Composable () -> Unit = remember(sighting) {
        { SightingMarker(sighting, now.value) { click.value(sighting) } }
    }
    val density = LocalDensity.current.density
    val options = remember(sighting.location, density) {
        viewAnnotationOptions {
            annotatedFeature(com.mapbox.maps.AnnotatedFeature(sighting.location.asPoint()))
            allowOverlap(false)
            // Keep the location dot visible when a recent sighting is near the latest fix.
            variableAnchors(listOf(ViewAnnotationAnchorConfig.Builder()
                .anchor(ViewAnnotationAnchor.TOP).offsetY(-20.0 * density).build()))
        }
    }
    val composition = rememberCompositionContext()
    val lifecycleOwner = LocalLifecycleOwner.current
    val savedStateOwner = LocalSavedStateRegistryOwner.current
    DisposableMapEffect(options, lifecycleOwner, savedStateOwner, density, composition) { mapView ->
        // Mapbox measures annotations before attaching them. Supply owners before that
        // first measure; inheriting them from the eventual parent is too late for Compose.
        val view = ComposeView(mapView.context).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(savedStateOwner)
            setParentCompositionContext(composition)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                Box(Modifier.wrapContentSize(unbounded = true).onSizeChanged { size ->
                    mapView.viewAnnotationManager.updateViewAnnotation(this, options.toBuilder()
                        .width(size.width.toDouble()).height(size.height.toDouble()).build())
                }) { content() }
            }
        }
        // Nonzero bootstrap bounds let Mapbox attach the view. The first Compose
        // layout reports the actual size, including font scaling, through onSizeChanged.
        mapView.viewAnnotationManager.addViewAnnotation(view, options.toBuilder()
            .width(48.0 * density).height(64.0 * density).build())
        onDispose {
            mapView.viewAnnotationManager.removeViewAnnotation(view)
            view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            view.disposeComposition()
        }
    }
}

@Composable
internal fun SightingMarker(sighting: Sighting, now: Instant, onClick: () -> Unit) {
    val age = (now - sighting.time).coerceAtLeast(Duration.ZERO)
    val ageText = when {
        age.inWholeMinutes < 1 -> stringResource(R.string.map_now)
        age.inWholeHours < 1 -> stringResource(R.string.map_age_minutes, age.inWholeMinutes)
        age.inWholeDays < 1 -> stringResource(R.string.map_age_hours, age.inWholeHours)
        else -> stringResource(R.string.map_age_days, age.inWholeDays)
    }
    val label = stringResource(R.string.map_marker_description, sighting.animal.commonName, ageText)
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Column(Modifier.widthIn(min = 48.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val icon = sighting.animal.icon
            if (icon == null) Icon(Icons.Default.Pets, contentDescription = null, modifier = Modifier.size(30.dp))
            else Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(30.dp))
            Text(ageText, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SightingDetails(sighting: Sighting, dismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(sighting.animal.commonName, style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.map_personal), style = MaterialTheme.typography.labelMedium)
            val date = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm")
                .withZone(java.time.ZoneId.systemDefault())
                .format(java.time.Instant.ofEpochMilli(sighting.time.toEpochMilliseconds()))
            Text(stringResource(R.string.map_observed, date))
            Text(
                stringResource(R.string.sighting_coordinates, sighting.location.lat, sighting.location.long),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = dismiss) { Text(stringResource(R.string.sighting_close)) }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun SightingMarkersPreview() {
    val now = Instant.parse("2026-12-15T10:00:00Z")
    MaterialTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf("070" to "Leopard", "007" to "African elephant", "077" to "Lion").forEachIndexed { index, (id, name) ->
                SightingMarker(
                    Sighting(Instant.fromEpochMilliseconds(now.toEpochMilliseconds() - (index + 1) * 12 * 60_000L),
                        dev.mokveld.safari.data.Waypoint.Point(-24.99, 31.59),
                        dev.mokveld.safari.data.Animal("ZAF-KNP-MAM-$id", name, "", dev.mokveld.safari.data.Animal.Type.LargeMammal)), now,
                ) {}
            }
        }
    }
}
