package dev.mokveld.safari.controls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.mokveld.location.rememberCurrentWayPointAsState
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.isInKruger
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList

@Composable
fun rememberLocationPermissionState() =
    rememberPermissionState(Manifest.permission.ACCESS_FINE_LOCATION)

@Composable
fun rememberPermissionState(permission: String): PermissionState {
    val context = checkNotNull(LocalActivity.current as? ComponentActivity)
    val grantedState = rememberSaveable { mutableStateOf(context.hasPermission(permission)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        grantedState.value = it
    }
    LifecycleStartEffect(grantedState, context) {
        grantedState.value = context.hasPermission(permission)
        onStopOrDispose { }
    }
    return remember {
        PermissionState(
            grantedState = grantedState,
            request = { launcher.launch(permission) }
        )
    }
}

private fun Context.hasPermission(name: String): Boolean =
    checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED

@Stable
class PermissionState(
    grantedState: State<Boolean>,
    val request: () -> Unit
) {
    val isGranted: Boolean by grantedState
}

@Composable
context(safari: SafariState)
fun SafariControls(
    openWishList: OpenWishList,
    openAddSightingDialog: OpenAddSightingDialog,
    modifier: Modifier = Modifier,
) {
    val permissionState = rememberLocationPermissionState()
    Box(modifier) {
        if (permissionState.isGranted) {
            val currentWaypoint by rememberCurrentWayPointAsState()
            val activeSafari by safari.activeSafari.collectAsState()
            if (activeSafari != null) {
                Column {
                    LazyRow {
                        item { Button(onClick = { openAddSightingDialog() }) { Text("Add sighting") } }
                        item { Button(onClick = { safari.finish() }) { Text("Stop") } }

                    }
                }
            } else if (currentWaypoint == null) {
                Column { LazyRow(Modifier.fillMaxWidth()) { item { Text("Waiting for location") } } }
            } else if (currentWaypoint?.isInKruger() == true) {
                Column {
                    LazyRow(Modifier.fillMaxWidth()) {
                        item { Button(onClick = { activeSafari }) { Text("Start Safari") } }
                    }
                }
            } else {
                Column {
                    Text("You're currently not in Kruger")
                    LazyRow(Modifier.fillMaxWidth()) {
                        item { Button(onClick = { openWishList() }) { Text("Wishlist") } }
                        item { Button(onClick = safari::startFake) { Text("Start Fake Safari") } }
                    }
                }
            }
        } else {
            LaunchedEffect(permissionState) { permissionState.request() }
        }
    }
}

@Composable
private fun Rationale() {
    Text("We need this for reasons")
}
