package dev.mokveld.safari.sightings.add

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.icon
import dev.mokveld.safari.data.local.DraftPhoto
import dev.mokveld.safari.data.local.PhotoSuggestions
import dev.mokveld.safari.data.local.SightingDraft
import dev.mokveld.safari.demo.DemoModeBanner
import dev.mokveld.safari.demo.LocalSafariState
import dev.mokveld.safari.demo.LocalSightingScope
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.mokveld.safari.overview.currentParkCatalogue
import java.time.Instant as JavaInstant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun AddSightingScreen(close: () -> Unit) {
    val catalogue = currentParkCatalogue()
    val graph = LocalSafariGraph.current
    val safariState = LocalSafariState.current
    val safari by safariState.activeSafari.collectAsStateWithLifecycle()
    val timeline = remember(safari?.waypoints) { RouteTimeline(safari?.waypoints.orEmpty()) }
    var animals by remember { mutableStateOf<List<Animal>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadFailed by remember { mutableStateOf(false) }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var selectedAnimalId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTimeMillis by rememberSaveable {
        mutableStateOf<Long?>(null)
    }
    var lookbackMinutes by rememberSaveable { mutableIntStateOf(30) }
    var photo by remember { mutableStateOf<DraftPhoto?>(null) }
    var photoPlacementConfirmed by remember { mutableStateOf(false) }
    var photoObservationTime by remember { mutableStateOf<Instant?>(null) }
    var photoLocation by remember { mutableStateOf<Waypoint.Point?>(null) }
    var suggestions by remember { mutableStateOf<PhotoSuggestions?>(null) }
    var importedPhotoId by remember { mutableStateOf<String?>(null) }
    var photoBusy by remember { mutableStateOf(false) }
    var photoFailed by remember { mutableStateOf(false) }
    var photoAttempt by remember { mutableIntStateOf(0) }
    var finalizing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val savedMessage = stringResource(R.string.sighting_saved)
    val repository = graph.experienceRepository
    val photoStore = LocalSightingPhotoStore.current
    val experienceScope = LocalSightingScope.current
    val draftKey = safari?.startedAt?.let { "$experienceScope:$it" }
    var readyDraftKey by remember { mutableStateOf<String?>(null) }
    var operationId by remember { mutableStateOf<String?>(null) }
    var draftLoadFailed by remember { mutableStateOf(false) }
    var draftLoadAttempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(draftKey, draftLoadAttempt) {
        val key = draftKey ?: return@LaunchedEffect
        readyDraftKey = null
        draftLoadFailed = false
        try {
            val draft = repository.loadDraft(key)
            if (draft != null && safariState.isSightingSaved(draft.operationId)) {
                repository.clearDraft(key, draft.operationId)
                draft.photo?.let { photoStore.release(it) }
                close()
                return@LaunchedEffect
            }
            photo = draft?.photo
            photoObservationTime = draft?.photoObservationTime
            photoLocation = draft?.photoLocation
            photoPlacementConfirmed = draft?.photoPlacementConfirmed ?: false
            selectedAnimalId = draft?.animalId
            selectedTimeMillis =
                draft?.selectedTimeMillis
                    ?: safari?.waypoints?.lastOrNull()?.time?.toEpochMilliseconds()
            lookbackMinutes = draft?.lookbackMinutes?.coerceAtLeast(30) ?: 30
            operationId = draft?.operationId ?: UUID.randomUUID().toString()
            readyDraftKey = key
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            draftLoadFailed = true
        }
    }
    fun draftSnapshot(key: String, id: String, reopen: Boolean = true) =
        SightingDraft(
            key = key,
            operationId = id,
            animalId = selectedAnimalId,
            selectedTimeMillis = selectedTimeMillis,
            lookbackMinutes = lookbackMinutes,
            reopenOnLaunch = reopen,
            photo = photo,
            photoObservationTime = photoObservationTime,
            photoLocation = photoLocation,
            photoPlacementConfirmed = photoPlacementConfirmed,
        )

    var includePhotoLocation by rememberSaveable { mutableStateOf(false) }
    val pickPhoto =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val key = readyDraftKey
                val id = operationId
                if (key != null && id != null) {
                    photoBusy = true
                    photoFailed = false
                    scope.launch {
                        try {
                            val acquired =
                                photoStore.acquire(
                                    uri,
                                    experienceScope != "real",
                                    includePhotoLocation,
                                )
                            val snapshot = draftSnapshot(key, id).copy(photo = acquired)
                            repository.saveDraft(snapshot)
                            repository.flush()
                            photo = acquired
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            photoFailed = true
                        } finally {
                            photoBusy = false
                        }
                    }
                }
            }
        }
    var showPhotoLocationPermission by rememberSaveable { mutableStateOf(false) }
    val requestPhotoLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            includePhotoLocation = granted
            pickPhoto.launch(arrayOf("image/*"))
        }
    fun choosePhoto() {
        if (
            Build.VERSION.SDK_INT >= 29 &&
                context.checkSelfPermission(Manifest.permission.ACCESS_MEDIA_LOCATION) !=
                    PackageManager.PERMISSION_GRANTED
        ) {
            showPhotoLocationPermission = true
        } else {
            includePhotoLocation = true
            pickPhoto.launch(arrayOf("image/*"))
        }
    }
    if (showPhotoLocationPermission) {
        AlertDialog(
            onDismissRequest = { showPhotoLocationPermission = false },
            title = { Text(stringResource(R.string.sighting_photo_permission_title)) },
            text = { Text(stringResource(R.string.sighting_photo_permission_explanation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPhotoLocationPermission = false
                        requestPhotoLocation.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
                    },
                ) {
                    Text(stringResource(R.string.sighting_allow_photo_location))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPhotoLocationPermission = false
                        includePhotoLocation = false
                        pickPhoto.launch(arrayOf("image/*"))
                    },
                ) {
                    Text(stringResource(R.string.sighting_choose_without_location))
                }
            },
        )
    }
    LaunchedEffect(photo, photoAttempt) {
        val selected = photo ?: return@LaunchedEffect
        photoBusy = true
        photoFailed = false
        importedPhotoId = null
        suggestions = null
        try {
            suggestions = photoStore.import(selected)
            importedPhotoId = selected.attachment.id
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            photoFailed = true
        } finally {
            photoBusy = false
        }
    }
    LaunchedEffect(
        readyDraftKey,
        selectedAnimalId,
        selectedTimeMillis,
        lookbackMinutes,
        photo,
        photoObservationTime,
        photoLocation,
    ) {
        val key = readyDraftKey ?: return@LaunchedEffect
        val id = operationId ?: return@LaunchedEffect
        if (key == draftKey && !saving) repository.saveDraft(draftSnapshot(key, id))
    }
    val draftReady = draftKey != null && readyDraftKey == draftKey
    val editable = draftReady && !saving && !finalizing && !photoBusy
    val closeRecording: () -> Unit = {
        val key = readyDraftKey
        val id = operationId
        if (key != null && id != null && key == draftKey) {
            repository.saveDraft(draftSnapshot(key, id, reopen = false))
        }
        close()
    }
    BackHandler(enabled = !saving && !photoBusy, onBack = closeRecording)

    LaunchedEffect(loadAttempt, catalogue.revision) {
        loading = true
        loadFailed = false
        try {
            animals = catalogue.featuredAnimals()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
        } finally {
            loading = false
        }
    }

    val window =
        remember(timeline, lookbackMinutes, selectedTimeMillis) {
            if (timeline.waypoints.isEmpty()) null
            else
                SightingRouteWindow(
                    timeline,
                    lookbackMinutes.minutes,
                    selectedTimeMillis?.let(Instant::fromEpochMilliseconds),
                )
        }
    val first = window?.start
    val last = window?.end
    val selectStop: (RouteStop) -> Unit = { stop ->
        photoObservationTime = null
        photoLocation = null
        photoPlacementConfirmed = false
        selectedTimeMillis = stop.start.time.toEpochMilliseconds()
        last?.let {
            lookbackMinutes =
                maxOf(lookbackMinutes, (it - stop.start.time).inWholeMinutes.toInt() + 1)
        }
    }
    val selectedTime =
        if (first != null && last != null) {
            Instant.fromEpochMilliseconds(selectedTimeMillis ?: last.toEpochMilliseconds())
                .coerceIn(first, last)
        } else null
    val observationTime = photoObservationTime ?: selectedTime
    val point =
        remember(timeline, observationTime, photoLocation) {
            observationTime?.let { time ->
                photoLocation?.let { Waypoint(time, it) } ?: timeline.waypointAt(time)
            }
        }
    val animal = animals.firstOrNull { it.isoId == selectedAnimalId }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
    ) {
        val shortWindow = maxHeight < 480.dp
        Scaffold(
            topBar = { DemoModeBanner(Modifier.statusBarsPadding(), compact = true) },
            bottomBar = {
                Surface(tonalElevation = 2.dp) {
                    Column(
                        Modifier.fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(
                                horizontal = 16.dp,
                                vertical = if (shortWindow) 4.dp else 16.dp,
                            ),
                    ) {
                        if (saveFailed) {
                            Text(
                                stringResource(R.string.sighting_save_failed),
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            enabled =
                                animal != null &&
                                    point != null &&
                                    safari != null &&
                                    draftReady &&
                                    !photoBusy &&
                                    (photo == null ||
                                        (importedPhotoId == photo?.attachment?.id &&
                                            photoPlacementConfirmed)) &&
                                    !saving,
                            onClick = {
                                val sighting =
                                    Sighting(
                                        checkNotNull(point).time,
                                        point.location,
                                        checkNotNull(animal),
                                        photo = photo?.attachment,
                                    )
                                saving = true
                                saveFailed = false
                                scope.launch {
                                    try {
                                        repository.saveDraft(
                                            draftSnapshot(
                                                checkNotNull(draftKey),
                                                checkNotNull(operationId),
                                            ),
                                        )
                                        repository.flush()
                                        safariState.addSighting(sighting, checkNotNull(operationId))
                                        finalizing = true
                                        repository.clearDraft(
                                            checkNotNull(draftKey),
                                            checkNotNull(operationId),
                                        )
                                        photo?.let { photoStore.release(it) }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        saveFailed = true
                                        return@launch
                                    } finally {
                                        saving = false
                                    }
                                    Toast.makeText(context, savedMessage, Toast.LENGTH_SHORT).show()
                                    close()
                                }
                            },
                        ) {
                            Text(
                                stringResource(
                                    if (saving) R.string.sighting_saving
                                    else R.string.sighting_save,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(vertical = if (shortWindow) 8.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (shortWindow) 8.dp else 16.dp),
            ) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.sighting_title),
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = closeRecording, enabled = !saving && !photoBusy) {
                            Text(stringResource(R.string.sighting_close))
                        }
                    }
                }
                if (draftLoadFailed) {
                    item {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                stringResource(R.string.sighting_restore_failed),
                                color = MaterialTheme.colorScheme.error,
                            )
                            TextButton(onClick = { draftLoadAttempt++ }) {
                                Text(stringResource(R.string.sighting_retry))
                            }
                        }
                    }
                }
                item {
                    Text(
                        stringResource(R.string.sighting_animal),
                        Modifier.padding(horizontal = 20.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                item {
                    when {
                        loading ->
                            Text(
                                stringResource(R.string.sighting_loading_animals),
                                Modifier.padding(horizontal = 20.dp),
                            )
                        loadFailed ->
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                Text(stringResource(R.string.sighting_animals_failed))
                                TextButton(onClick = { loadAttempt++ }) {
                                    Text(stringResource(R.string.sighting_retry))
                                }
                            }
                        else ->
                            AnimalPicker(animals, selectedAnimalId, enabled = editable) {
                                selectedAnimalId = it.isoId
                            }
                    }
                }
                item(key = "photo") {
                    SightingPhotoControls(
                        photo = photo?.attachment,
                        store = photoStore,
                        suggestions = suggestions,
                        busy = photoBusy,
                        failed = photoFailed,
                        enabled = editable,
                        onPick = ::choosePhoto,
                        onRetry = { photoAttempt++ },
                        onRemove = {
                            val selected = photo
                            val key = readyDraftKey
                            val id = operationId
                            if (selected != null && key != null && id != null) {
                                photoBusy = true
                                scope.launch {
                                    try {
                                        repository.saveDraft(
                                            draftSnapshot(key, id)
                                                .copy(
                                                    photo = null,
                                                    photoObservationTime = null,
                                                    photoLocation = null,
                                                    photoPlacementConfirmed = false,
                                                ),
                                        )
                                        repository.flush()
                                        photo = null
                                        photoObservationTime = null
                                        photoLocation = null
                                        photoPlacementConfirmed = false
                                        suggestions = null
                                        importedPhotoId = null
                                        photoFailed = false
                                        photoStore.discard(selected)
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        photoFailed = true
                                    } finally {
                                        photoBusy = false
                                    }
                                }
                            }
                        },
                        onUseTime = {
                            suggestions?.time?.let { time ->
                                photoObservationTime = time
                                photoPlacementConfirmed = false
                                if (
                                    time in
                                        (timeline.waypoints.firstOrNull()?.time ?: time)..(timeline
                                                .waypoints
                                                .lastOrNull()
                                                ?.time ?: time)
                                ) {
                                    selectedTimeMillis = time.toEpochMilliseconds()
                                    val age =
                                        (timeline.waypoints.last().time - time)
                                            .inWholeMinutes
                                            .toInt()
                                    lookbackMinutes = maxOf(lookbackMinutes, age + 1)
                                }
                            }
                        },
                        onUseLocation = {
                            photoLocation = suggestions?.location
                            photoPlacementConfirmed = false
                        },
                        onUseRoute = {
                            photoObservationTime = null
                            photoLocation = null
                            photoPlacementConfirmed = false
                        },
                        selectedPoint = point,
                        placementConfirmed = photoPlacementConfirmed,
                        onConfirm = { photoPlacementConfirmed = true },
                        photoSelectionActive =
                            photoObservationTime != null || photoLocation != null,
                    )
                }
                if (
                    safari == null ||
                        selectedTime == null ||
                        first == null ||
                        last == null ||
                        window == null
                ) {
                    item {
                        Text(
                            stringResource(
                                if (safari == null) R.string.sighting_no_session
                                else R.string.sighting_no_route,
                            ),
                            Modifier.padding(horizontal = 20.dp),
                        )
                    }
                } else {
                    item {
                        Column(
                            Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                stringResource(
                                    R.string.sighting_time,
                                    (observationTime ?: selectedTime).displayTime(),
                                ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                stringResource(R.string.sighting_where),
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    }
                    item(key = "route-map") {
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            SightingRouteMap(
                                window.route,
                                point,
                                window.stops,
                                height = if (shortWindow) 128.dp else 200.dp,
                            )
                        }
                    }
                    item(key = "timeline") {
                        Column(
                            Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val duration = (last - first).inWholeMilliseconds.toFloat()
                            if (duration > 0f) {
                                val timelineLabel = stringResource(R.string.sighting_timeline)
                                Slider(
                                    value =
                                        (selectedTime - first)
                                            .inWholeMilliseconds
                                            .toFloat()
                                            .coerceIn(0f, duration),
                                    onValueChange = {
                                        photoObservationTime = null
                                        photoLocation = null
                                        photoPlacementConfirmed = false
                                        selectedTimeMillis =
                                            first.toEpochMilliseconds() + it.roundToLong()
                                    },
                                    valueRange = 0f..duration,
                                    enabled = editable,
                                    modifier =
                                        Modifier.semantics {
                                            contentDescription = timelineLabel
                                            stateDescription = selectedTime.displayTime()
                                        },
                                )
                                StopTimeline(window)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        first.displayTime(),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                    Text(
                                        last.displayTime(),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                if (window.hasEarlier) {
                                    TextButton(
                                        onClick = { lookbackMinutes += 30 },
                                        enabled = editable,
                                    ) {
                                        Text(stringResource(R.string.sighting_show_earlier))
                                    }
                                }
                                if (lookbackMinutes > 30 || last - first > 30.minutes) {
                                    TextButton(
                                        onClick = {
                                            lookbackMinutes = 30
                                            selectedTimeMillis = null
                                            photoObservationTime = null
                                            photoLocation = null
                                            photoPlacementConfirmed = false
                                        },
                                        enabled = editable,
                                    ) {
                                        Text(stringResource(R.string.sighting_recent_window))
                                    }
                                }
                            }
                        }
                    }
                    item(key = "location-and-stops") {
                        Column(
                            Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                stringResource(R.string.sighting_stop_legend),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (point == null) {
                                Text(
                                    stringResource(R.string.sighting_gap),
                                    color = MaterialTheme.colorScheme.error,
                                )
                            } else {
                                val exact = timeline.waypoints.any { it.time == selectedTime }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        stringResource(
                                            if (exact) R.string.sighting_recorded_location
                                            else R.string.sighting_route_location,
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Text(
                                        stringResource(
                                            R.string.sighting_coordinates,
                                            point.location.lat,
                                            point.location.long,
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val previous = window.stops.lastOrNull { it.end < selectedTime }
                            val next = window.stops.firstOrNull { it.start.time > selectedTime }
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { previous?.let(selectStop) },
                                    enabled = previous != null && editable,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(R.string.sighting_previous_stop))
                                }
                                OutlinedButton(
                                    onClick = { next?.let(selectStop) },
                                    enabled = next != null && editable,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(stringResource(R.string.sighting_next_stop))
                                }
                            }
                        }
                    }
                    if (window.stops.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.sighting_no_stops),
                                Modifier.padding(horizontal = 20.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    items(window.stops, key = { it.start.time.toEpochMilliseconds() }) { stop ->
                        FilterChip(
                            selected = selectedTime >= stop.start.time && selectedTime <= stop.end,
                            enabled = editable,
                            onClick = { selectStop(stop) },
                            modifier = Modifier.padding(horizontal = 20.dp),
                            label = {
                                Text(
                                    stringResource(
                                        R.string.sighting_stop,
                                        stop.start.time.displayTime(),
                                        stop.end.displayTime(),
                                        (stop.end - stop.start.time).inWholeMinutes,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimalPicker(
    animals: List<Animal>,
    selectedId: String?,
    enabled: Boolean,
    select: (Animal) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(animals, selectedId) {
        val index = animals.indexOfFirst { it.isoId == selectedId }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index })
            listState.scrollToItem(index)
    }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(animals, key = { it.isoId }) { animal ->
            val selected = animal.isoId == selectedId
            Surface(
                shape = MaterialTheme.shapes.medium,
                color =
                    if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.surfaceContainer,
                modifier =
                    Modifier.width(104.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .selectable(
                            selected,
                            enabled = enabled,
                            role = Role.RadioButton,
                            onClick = { select(animal) },
                        ),
            ) {
                Column(
                    Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val icon = animal.icon
                        if (icon != null)
                            Icon(
                                painterResource(icon),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                            )
                        else
                            Icon(
                                Icons.Default.Pets,
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                            )
                        if (selected)
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).align(Alignment.TopEnd),
                            )
                    }
                    Text(
                        animal.commonName,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        minLines = 2,
                    )
                }
            }
        }
    }
}

@Composable
private fun StopTimeline(window: SightingRouteWindow) {
    val first = window.start
    val duration = (window.end - first).inWholeMilliseconds.toFloat()
    val stopColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val gapColor = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        fun x(time: Instant) =
            ((time - first).inWholeMilliseconds / duration * size.width).coerceIn(0f, size.width)
        drawLine(
            trackColor,
            Offset(0f, size.height / 2),
            Offset(size.width, size.height / 2),
            strokeWidth = size.height,
        )
        window.gaps.forEach { (a, b) ->
            drawLine(
                gapColor,
                Offset(x(a.time), size.height / 2),
                Offset(x(b.time), size.height / 2),
                strokeWidth = size.height,
            )
            drawLine(
                trackColor,
                Offset(x(a.time), size.height / 2),
                Offset(x(b.time), size.height / 2),
                strokeWidth = size.height,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
        }
        window.stops.forEach { stop ->
            drawLine(
                stopColor,
                Offset(x(stop.start.time), size.height / 2),
                Offset(x(stop.end), size.height / 2),
                strokeWidth = size.height,
            )
        }
    }
}

internal fun Instant.displayTime(): String =
    DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        .withZone(ZoneId.systemDefault())
        .format(JavaInstant.ofEpochMilli(toEpochMilliseconds()))

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun SightingAnimalPickerPreview() {
    val animals =
        listOf(
                Triple("070", "Leopard", "Panthera pardus"),
                Triple("077", "Lion", "Panthera leo"),
                Triple("007", "African elephant", "Loxodonta africana"),
                Triple("004", "African buffalo", "Syncerus caffer"),
                Triple("040", "Cheetah", "Acinonyx jubatus"),
                Triple("011", "African wild dog", "Lycaon pictus"),
                Triple("113", "Serval", "Leptailurus serval"),
            )
            .map { (id, name, scientificName) ->
                Animal("ZAF-KNP-MAM-$id", name, scientificName, Animal.Type.LargeMammal)
            }
    MaterialTheme {
        Surface {
            Column(
                Modifier.padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.sighting_animal),
                    Modifier.padding(horizontal = 20.dp),
                    style = MaterialTheme.typography.titleSmall,
                )
                AnimalPicker(animals, "ZAF-KNP-MAM-070", enabled = true, select = {})
            }
        }
    }
}
