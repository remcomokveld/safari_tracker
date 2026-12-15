package dev.mokveld.safari.overview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.mokveld.safari.controls.SafariControls
import dev.mokveld.safari.demo.DemoModeBanner
import dev.mokveld.safari.demo.DemoModeButton
import dev.mokveld.safari.demo.LocalSafariState
import dev.mokveld.safari.map.SafariMap
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList

@Composable
fun HomeScreen(
    openWishList: OpenWishList,
    openAddSightingDialog: OpenAddSightingDialog,
) {
    val safariState = LocalSafariState.current
    Column(Modifier.fillMaxSize()) {
        DemoModeBanner(Modifier.windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top)))
        context(safariState) {
            Box(Modifier.weight(1f)) {
                SafariMap(Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeContent)
                        .padding(12.dp)
                ) { DemoModeButton() }
            }
            SafariControls(
                openWishList = openWishList,
                openAddSightingDialog = openAddSightingDialog,
                modifier = Modifier.windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Bottom)),
            )
        }
    }
}
