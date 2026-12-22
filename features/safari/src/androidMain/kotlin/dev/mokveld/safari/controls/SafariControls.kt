package dev.mokveld.safari.controls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.mokveld.features.safari.R
import dev.mokveld.location.rememberCurrentWayPointAsState
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.demo.LocalDemoControls
import dev.mokveld.safari.isInPark
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun rememberLocationPermissionState() =
    rememberPermissionState(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
fun rememberPermissionState(permission: String): PermissionState {
    val context = checkNotNull(LocalActivity.current as? ComponentActivity)
    val grantedState = rememberSaveable { mutableStateOf(context.hasPermission(permission)) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            grantedState.value = it
        }
    LifecycleStartEffect(grantedState, context) {
        grantedState.value = context.hasPermission(permission)
        onStopOrDispose {}
    }
    return remember {
        PermissionState(
            grantedState = grantedState,
            request = { launcher.launch(permission) },
        )
    }
}

private fun Context.hasPermission(name: String): Boolean =
    checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

@Stable
class PermissionState(
    grantedState: State<Boolean>,
    val request: () -> Unit,
) {
    val isGranted: Boolean by grantedState
}

@Composable
context(safari: SafariState)
fun SafariControls(
    openWishList: OpenWishList,
    openAddSightingDialog: OpenAddSightingDialog,
    modifier: Modifier = Modifier,
    prepareMaps: () -> Unit = {},
) {
    val catalogue = dev.mokveld.safari.overview.currentParkCatalogue()
    val demo = LocalDemoControls.current?.state
    val activeSafari by safari.activeSafari.collectAsState()
    if (demo != null && demo.scenario != dev.mokveld.safari.demo.DemoScenario.LIVE_GPS) {
        DriveActions(
            safari,
            demo.currentWaypoint,
            activeSafari != null,
            openAddSightingDialog,
            modifier,
        )
        return
    }
    // Existing drives and saving never depend on map readiness or a permission prompt.
    if (activeSafari != null) {
        DriveActions(safari, null, true, openAddSightingDialog, modifier)
        return
    }
    if (demo == null) {
        val maps =
            dev.mokveld.safari.offline.RequiredOfflineMaps.get(
                androidx.compose.ui.platform.LocalContext.current,
            )
        val preparation by maps.state.collectAsState()
        androidx.lifecycle.compose.LifecycleStartEffect(maps) {
            val refresh =
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    maps.refresh()
                }
            onStopOrDispose { refresh.cancel() }
        }
        if (!preparation.ready) {
            val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
            Column(
                modifier
                    .padding(16.dp)
                    .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                    .padding(12.dp),
            ) {
                if (!short) {
                    Text(
                        "Prepare Kruger maps before starting a safari",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        if (
                            dev.mokveld.safari.overview.LocalSafariGraph.current.configuration
                                .developmentMode
                        )
                            "Browse while preparing the offline maps."
                        else "Browse now or try a practice drive while maps download.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(onClick = prepareMaps) { Text("Prepare maps") }
            }
            return
        }
    }
    if (dev.mokveld.safari.overview.LocalSafariGraph.current.configuration.developmentMode) {
        DriveActions(
            safari,
            dev.mokveld.safari.overview.LocalSafariGraph.current.development?.idleWaypoint(),
            false,
            openAddSightingDialog,
            modifier,
        )
        return
    }
    val permissionState = rememberLocationPermissionState()
    var locating by rememberSaveable { mutableStateOf(false) }
    if (!locating) {
        Row(modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = {
                    locating = true
                    if (!permissionState.isGranted) permissionState.request()
                },
            ) {
                Text(stringResource(R.string.drive_start))
            }
        }
    } else if (!permissionState.isGranted) {
        Column(
            modifier
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                .padding(16.dp),
        ) {
            Text(stringResource(R.string.drive_location_reason))
            Button(onClick = permissionState.request) {
                Text(stringResource(R.string.drive_enable_location))
            }
        }
    } else {
        val realWaypoint by rememberCurrentWayPointAsState()
        val demoWaypoint = demo?.liveWaypoint?.collectAsState()?.value
        val currentWaypoint = if (demo != null) demoWaypoint else realWaypoint
        if (currentWaypoint?.isInPark(catalogue) == true) {
            DriveActions(safari, currentWaypoint, false, openAddSightingDialog, modifier)
        } else {
            Column(
                modifier
                    .padding(16.dp)
                    .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                    .padding(16.dp),
            ) {
                Text(
                    if (currentWaypoint == null) stringResource(R.string.drive_waiting_location)
                    else stringResource(R.string.drive_outside_park, catalogue.name),
                )
                TextButton(onClick = { locating = false }) { Text("Browse map") }
            }
        }
    }
}

@Composable
private fun DriveActions(
    safari: SafariState,
    waypoint: dev.mokveld.safari.data.Waypoint?,
    active: Boolean,
    openAddSightingDialog: OpenAddSightingDialog,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    var starting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val start: () -> Unit = {
        scope.launch {
            try {
                safari.start(checkNotNull(waypoint))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                starting = false
            }
        }
    }
    // Browsing has no permission barrier. Ask only after the explicit Start intent, and
    // keep starting available if permission is declined (Android still permits the FGS).
    val notifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }
    Column(modifier.padding(16.dp)) {
        if (failed) Text(stringResource(R.string.drive_start_failed))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (active) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                ) {
                    TextButton(onClick = safari::finish) {
                        Text(stringResource(R.string.drive_finish))
                    }
                }
                ExtendedFloatingActionButton(
                    onClick = { openAddSightingDialog() },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.sighting_title)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = waypoint != null && !starting,
                    onClick = {
                        starting = true
                        failed = false
                        if (
                            Build.VERSION.SDK_INT >= 33 &&
                                !context.hasPermission(Manifest.permission.POST_NOTIFICATIONS)
                        ) {
                            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else start()
                    },
                ) {
                    Text(stringResource(R.string.drive_start))
                }
            }
        }
    }
}
