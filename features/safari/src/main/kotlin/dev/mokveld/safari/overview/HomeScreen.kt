package dev.mokveld.safari.overview

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mokveld.safari.controls.SafariControls
import dev.mokveld.safari.demo.DemoModeBanner
import dev.mokveld.safari.demo.DemoModeButton
import dev.mokveld.safari.demo.LocalDemoControls
import dev.mokveld.safari.demo.LocalSafariState
import dev.mokveld.safari.map.SafariMap
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList

@Composable
fun HomeScreen(openWishList: OpenWishList, openAddSightingDialog: OpenAddSightingDialog) {
    val catalogue = currentParkCatalogue()
    val safariState = LocalSafariState.current
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val shortWindow = maxHeight < 480.dp
        val wideWindow = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (shortWindow) 0.dp else 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (!shortWindow) {
                            Text("SAFARI TRACKER", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.primary)
                        }
                        ParkName(catalogue.name, shortWindow)
                    }
                    if (shortWindow && LocalDemoControls.current?.state != null) {
                        DemoModeBanner(if (wideWindow) Modifier.weight(1f) else Modifier.width(160.dp), compact = true, showScenario = wideWindow)
                    } else {
                        DemoModeButton()
                    }
                }
            }
            if (!shortWindow) DemoModeBanner(compact = true)
            context(safariState) {
                Box(Modifier.weight(1f)) {
                    SafariMap(Modifier.fillMaxSize())
                    SafariControls(
                        openWishList = openWishList,
                        openAddSightingDialog = openAddSightingDialog,
                        // Leave the map's logo and attribution in their own bottom strip.
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
                    )
                }
            }
        }
    }
}


@Composable
private fun ParkName(name: String, shortWindow: Boolean) {
    Text(
        name,
        style = if (shortWindow) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun ParkNamePreview() {
    MaterialTheme { ParkName(dev.mokveld.safari.community.BundledParkCatalogue.value.name, shortWindow = false) }
}
