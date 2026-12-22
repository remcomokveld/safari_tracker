package dev.mokveld.safari.map

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.maptiler.maptilersdk.MTConfig
import com.maptiler.maptilersdk.map.*
import com.maptiler.maptilersdk.map.style.MTMapReferenceStyle
import com.maptiler.maptilersdk.offline.*
import dev.mokveld.features.safari.R
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.overview.LocalSafariGraph
import dev.mokveld.safari.overview.SafariTheme
import java.net.URL
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-owned SDK pack operations; the SDK persists packs independently of the safari journal.
 */
internal class MapTilerPackTrial
private constructor(private val context: Context, private val mapTilerKey: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _pack = MutableStateFlow<MTOfflinePack?>(null)
    val pack = _pack.asStateFlow()
    var loaded by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set

    var error by mutableStateOf<String?>(null)
        private set

    init {
        MTConfig.apiKey = mapTilerKey
        MTConfig.isTelemetryEnabled = false
        scope.launch { reload() }
    }

    private suspend fun reload() {
        try {
            _pack.value =
                MTOfflineManager.getPacks(context).firstOrNull {
                    it.contextData?.decodeToString() == PackTag
                }
            error = null
        } catch (_: Exception) {
            error = "Could not open saved satellite pack. Restart the app to retry."
        } finally {
            loaded = true
        }
    }

    fun download(points: List<Waypoint>) {
        if (busy || !loaded) return
        busy = true
        error = null
        scope.launch {
            try {
                check(mapTilerKey.isNotBlank())
                val pack =
                    _pack.value
                        ?: run {
                            val region = prototypeDriveRegion(points)
                            MTOfflineManager.createPack(
                                    context,
                                    MTOfflineRegionDefinition(
                                        bbox =
                                            MTBoundingBox(
                                                region.west,
                                                region.south,
                                                region.east,
                                                region.north,
                                            ),
                                        minZoom = 0,
                                        maxZoom = 13,
                                        referenceStyle =
                                            MTMapReferenceStyle.CUSTOM(
                                                URL(
                                                    "https://api.maptiler.com/maps/hybrid-v4/style.json?key=${mapTilerKey}",
                                                ),
                                            ),
                                        pixelRatio = 1f,
                                        maxTileCount = 1000,
                                    ),
                                    PackTag.encodeToByteArray(),
                                )
                                .also { _pack.value = it }
                        }
                when {
                    pack.isExpired -> pack.refresh()
                    pack.progress.totalResources > 0 -> pack.resume()
                    else -> pack.download()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = satellitePackFailure(failure)
            } finally {
                busy = false
            }
        }
    }

    fun pause() {
        _pack.value?.pause()
    }

    fun remove() {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                _pack.value?.let { MTOfflineManager.removePack(context, it) }
                _pack.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = "Could not remove satellite pack. Retry."
            } finally {
                busy = false
            }
        }
    }

    companion object {
        private const val PackTag = "safari-map-preview/maptiler-drive-hybrid-v1"
        private var instance: MapTilerPackTrial? = null

        @Synchronized
        fun get(context: Context, mapTilerKey: String): MapTilerPackTrial =
            instance
                ?: MapTilerPackTrial(context.applicationContext, mapTilerKey).also { instance = it }
    }
}

@Composable
internal fun MapTilerPackScreen(points: List<Waypoint>, close: () -> Unit) {
    BackHandler(onBack = close)
    val context = LocalContext.current
    val key = LocalSafariGraph.current.configuration.mapTilerKey
    val model = remember(context, key) { MapTilerPackTrial.get(context, key) }
    val pack by model.pack.collectAsState()
    val state = pack?.stateFlow?.collectAsState()?.value
    val progress = pack?.progressFlow?.collectAsState()?.value
    var viewing by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var viewError by remember { mutableStateOf<String?>(null) }
    val usable = state == MTOfflinePackState.COMPLETED && pack?.isExpired == false
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Satellite pack trial",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            TextButton(onClick = close) { Text("Close") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (viewing && usable)
                key(pack!!.id, retry) {
                    MapTilerPackView(
                        pack!!,
                        onFailure = {
                            viewing = false
                            viewError = "Could not open satellite pack. Try View pack again."
                        },
                    )
                }
            else
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Skukuza sample-drive area", style = MaterialTheme.typography.titleMedium)
                    Text("Download the satellite pack, then open it here to test without signal.")
                }
            if (viewing && usable)
                Surface(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                    SatellitePackAttribution()
                }
        }
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = 180.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SatellitePackStatus(
                status =
                    when {
                        !model.loaded -> "Opening saved satellite pack…"
                        pack == null -> "No satellite pack downloaded"
                        pack!!.isExpired -> "Expired · download again to refresh"
                        usable -> "Ready offline · ${pack!!.metadata.size / 1024} KB"
                        model.busy && state != MTOfflinePackState.DOWNLOADING ->
                            "Preparing download…"
                        else ->
                            "${state?.name?.lowercase()?.replaceFirstChar { it.uppercase() }} · ${progress?.downloadedResources ?: 0}/${progress?.totalResources ?: 0} resources"
                    },
                expires =
                    pack?.expiresAt?.let {
                        "Expires ${DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneId.systemDefault()).format(it)}"
                    },
                error = model.error ?: viewError,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state == MTOfflinePackState.DOWNLOADING)
                    TextButton(onClick = model::pause) { Text("Pause") }
                else if (!usable)
                    TextButton(
                        enabled = model.loaded && !model.busy && points.isNotEmpty(),
                        onClick = { model.download(points) },
                    ) {
                        Text(if (pack == null) "Download" else "Retry / resume")
                    }
                if (usable)
                    TextButton(
                        onClick = {
                            viewError = null
                            viewing = true
                            retry++
                        },
                    ) {
                        Text("View pack")
                    }
                if (pack != null)
                    TextButton(
                        enabled = !model.busy && state != MTOfflinePackState.DOWNLOADING,
                        onClick = {
                            viewing = false
                            model.remove()
                        },
                    ) {
                        Text("Remove")
                    }
            }
            Text(
                "Hybrid satellite · zoom 0–13 · maximum 1,000 resources. Uses MapTiler’s renderer and pack storage.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MapTilerPackView(pack: MTOfflinePack, onFailure: () -> Unit) {
    val context = LocalContext.current
    val controller = remember { MTMapViewController(context) }
    val region = pack.region.bbox
    val options = remember {
        MTMapOptions(
            center =
                LngLat((region.minLon + region.maxLon) / 2, (region.minLat + region.maxLat) / 2),
            zoom = 11.0,
            minZoom = 9.0,
            maxZoom = 13.0,
            scaleControlIsVisible = false,
            maptilerLogoIsVisible = false,
            attributionControlIsVisible = false,
            isSessionLogicEnabled = false,
            dragRotateIsEnabled = false,
            shouldDragToPitch = false,
        )
    }
    // Queue the pack before map initialization; waiting for ON_READY deadlocks on a cold offline
    // start.
    LaunchedEffect(pack.id) {
        try {
            controller.loadOfflinePack(pack, limitToRegion = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            onFailure()
        }
    }
    MTMapView(MTMapReferenceStyle.SATELLITE, options, controller, Modifier.fillMaxSize())
}

@Composable
private fun SatellitePackStatus(status: String, expires: String?, error: String?) {
    Text(status, style = MaterialTheme.typography.titleSmall)
    expires?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    error?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Preview(showBackground = true, widthDp = 320)
@Composable
private fun SatellitePackStatusPreview() {
    SafariTheme {
        Surface {
            Column(Modifier.padding(16.dp)) {
                SatellitePackStatus("Paused · 80/120 resources", "Expires in 30 days", null)
                SatellitePackAttribution()
            }
        }
    }
}

/** Never expose provider exception messages: resource URLs can contain the client key. */
internal fun satellitePackFailure(failure: Exception): String =
    when (failure) {
        is MTOfflineError.BadResponse ->
            "Satellite request failed (HTTP ${failure.statusCode}). Check key and account access before retrying."
        is MTOfflineError.ExceedsMaximumTileCount ->
            "Pack needs ${failure.requested} resources; trial limit is ${failure.limit}."
        is MTOfflineError.InsufficientStorage -> "Not enough device storage for this pack."
        is MTOfflineError.RateLimitExceeded -> "MapTiler request limit reached. Retry later."
        else -> "Satellite download failed. Check connection and account access, then retry."
    }

@Composable
private fun SatellitePackAttribution() {
    val uri = LocalUriHandler.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painterResource(R.drawable.maptiler_logo),
            "MapTiler",
            Modifier.size(width = 80.dp, height = 48.dp)
                .clickable { uri.openUri("https://www.maptiler.com/") }
                .padding(end = 8.dp),
        )
        Text(
            buildAnnotatedString {
                withLink(LinkAnnotation.Url("https://www.maptiler.com/copyright/")) {
                    append("© MapTiler")
                }
                append(" · ")
                withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright")) {
                    append("© OpenStreetMap contributors")
                }
            },
            style = MaterialTheme.typography.labelSmall,
        )
    }
}
