package dev.mokveld.safari.sightings.add

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.SightingPhoto
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.PhotoSuggestions
import dev.mokveld.safari.data.local.SightingPhotoStore
import java.time.Instant as JavaInstant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

val LocalSightingPhotoStore =
    staticCompositionLocalOf<SightingPhotoStore> {
        error("Sighting photo storage is unavailable")
    }

@Composable
internal fun SightingPhotoControls(
    photo: SightingPhoto?,
    store: SightingPhotoStore,
    suggestions: PhotoSuggestions?,
    busy: Boolean,
    failed: Boolean,
    enabled: Boolean,
    onPick: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onUseTime: () -> Unit,
    onUseLocation: () -> Unit,
    onUseRoute: () -> Unit,
    selectedPoint: Waypoint?,
    placementConfirmed: Boolean,
    onConfirm: () -> Unit,
    photoSelectionActive: Boolean,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.sighting_photo), style = MaterialTheme.typography.titleSmall)
        if (busy) CircularProgressIndicator()
        if (photo == null) {
            OutlinedButton(onClick = onPick, enabled = enabled) {
                Text(stringResource(R.string.sighting_add_photo))
            }
        } else {
            if (suggestions != null) {
                SightingPhotoPreview(photo, store)
                suggestions.time?.let { time ->
                    val label =
                        DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                            .withLocale(Locale.getDefault())
                            .withZone(ZoneId.systemDefault())
                            .format(JavaInstant.parse(time.toString()))
                    Text(stringResource(R.string.sighting_photo_time, label))
                    if (suggestions.timeZoneAssumed) {
                        Text(
                            stringResource(R.string.sighting_photo_timezone),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = onUseTime, enabled = enabled) {
                        Text(stringResource(R.string.sighting_use_photo_time))
                    }
                }
                suggestions.location?.let { point ->
                    Text(stringResource(R.string.sighting_photo_coordinates, point.lat, point.long))
                    TextButton(onClick = onUseLocation, enabled = enabled) {
                        Text(stringResource(R.string.sighting_use_photo_location))
                    }
                }
            }
            if (suggestions != null && selectedPoint != null) {
                val time =
                    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
                        .withLocale(Locale.getDefault())
                        .withZone(ZoneId.systemDefault())
                        .format(JavaInstant.parse(selectedPoint.time.toString()))
                Text(stringResource(R.string.sighting_photo_selected_time, time))
                Text(
                    stringResource(
                        R.string.sighting_coordinates,
                        selectedPoint.location.lat,
                        selectedPoint.location.long,
                    ),
                )
                if (placementConfirmed) {
                    Text(stringResource(R.string.sighting_photo_confirmed))
                } else {
                    TextButton(onClick = onConfirm, enabled = enabled) {
                        Text(stringResource(R.string.sighting_confirm_photo_placement))
                    }
                }
            }
            if (failed) {
                TextButton(onClick = onRetry, enabled = enabled) {
                    Text(stringResource(R.string.sighting_retry))
                }
            }
            TextButton(onClick = onRemove, enabled = enabled) {
                Text(stringResource(R.string.sighting_remove_photo))
            }
        }
        if (failed)
            Text(
                stringResource(R.string.sighting_photo_failed),
                color = MaterialTheme.colorScheme.error,
            )
        if (photoSelectionActive) {
            TextButton(onClick = onUseRoute, enabled = enabled) {
                Text(stringResource(R.string.sighting_use_route))
            }
        }
    }
}

@Composable
internal fun SightingPhotoPreview(photo: SightingPhoto, store: SightingPhotoStore) {
    val bitmap by
        produceState<ImageBitmap?>(null, photo, store) {
            value = store.thumbnail(photo)?.asImageBitmap()
        }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = stringResource(R.string.sighting_photo),
            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
            contentScale = ContentScale.Fit,
        )
    }
}
