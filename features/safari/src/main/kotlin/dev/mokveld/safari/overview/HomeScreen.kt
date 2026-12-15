package dev.mokveld.safari.overview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.mokveld.location.SwitchingWaypointProvider
import dev.mokveld.safari.controls.SafariControls
import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.map.SafariMap
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList
import dev.zacsweers.metro.GraphExtension


@Composable
fun HomeScreen(
    openWishList: OpenWishList,
    openAddSightingDialog: OpenAddSightingDialog
) {
    val safariState = LocalSafariGraph.current.safariState
    Column(
        Modifier.fillMaxSize()
    ) {
        context(safariState) {
            Box(Modifier.weight(1F)) {
                SafariMap(Modifier.fillMaxSize())
                Column(
                    Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeContent)
                ) {
                    val fakeLocationProvider = LocalSafariGraph.current.fakeLocationProvider
                    val fakeState by fakeLocationProvider.state.collectAsStateWithLifecycle()
                    fakeState?.let {
                        FloatingActionButton(
                            onClick = { fakeLocationProvider.togglePlayPause() },
                        ) {
                            if (!it.isDriving)
                                Icon(Icons.Default.PlayArrow, "resume")
                            else {
                                Icon(Icons.Default.Pause, "pause")
                            }
                        }
                        FloatingActionButton(
                            onClick = { fakeLocationProvider.increaseMultiplier() },
                        ) {
                            Text("${it.speedMultiplier}X")
                        }

                        Text((it.now).toString())
                    }
                }
            }
            SafariControls(
                openWishList = openWishList,
                openAddSightingDialog = openAddSightingDialog,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeContent.only(WindowInsetsSides.Bottom)
                )
            )
        }
    }
}


