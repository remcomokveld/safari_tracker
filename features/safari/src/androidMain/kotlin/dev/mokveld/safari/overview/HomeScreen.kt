package dev.mokveld.safari.overview

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mokveld.safari.community.CommunitySyncIndicator
import dev.mokveld.safari.controls.SafariControls
import dev.mokveld.safari.demo.DemoModeBanner
import dev.mokveld.safari.demo.DemoModeButton
import dev.mokveld.safari.demo.LocalDemoControls
import dev.mokveld.safari.demo.LocalSafariState
import dev.mokveld.safari.map.MapAttribution
import dev.mokveld.safari.map.SafariMap
import dev.mokveld.safari.offline.PreparationScreen
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList

@Composable
fun HomeScreen(openWishList: OpenWishList, openAddSightingDialog: OpenAddSightingDialog) {
    val catalogue = currentParkCatalogue()
    val safariState = LocalSafariState.current
    var preparing by rememberSaveable { mutableStateOf(false) }
    val demo = LocalDemoControls.current
    if (preparing) {
        PreparationScreen(
            close = { preparing = false },
            practice = {
                preparing = false
                demo?.choose?.invoke()
            },
        )
        return
    }
    var controlsHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val shortWindow = maxHeight < 480.dp
        val wideWindow = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize()) {
            HomeHeader(catalogue.name, shortWindow) {
                if (demo?.state == null) {
                    CommunitySyncIndicator()
                    IconButton(onClick = { preparing = true }) {
                        Icon(
                            Icons.Default.Download,
                            contentDescription = "Offline maps",
                        )
                    }
                }
                if (shortWindow && demo?.state != null) {
                    DemoModeBanner(
                        if (wideWindow) Modifier.weight(1f) else Modifier.width(160.dp),
                        compact = true,
                        showScenario = wideWindow,
                    )
                } else {
                    DemoModeButton()
                }
            }
            if (!shortWindow) DemoModeBanner(compact = true)
            context(safariState) {
                Box(Modifier.weight(1f)) {
                    SafariMap(
                        Modifier.fillMaxSize(),
                        prepareMaps = { preparing = true },
                        bottomOverlay = with(density) { controlsHeight.toDp() } + 8.dp,
                    )
                    SafariControls(
                        openWishList = openWishList,
                        openAddSightingDialog = openAddSightingDialog,
                        prepareMaps = { preparing = true },
                        modifier =
                            Modifier.align(Alignment.BottomCenter)
                                .onSizeChanged { controlsHeight = it.height }
                                .padding(bottom = 16.dp),
                    )
                }
            }
            MapAttribution(
                satellite =
                    demo?.state != null &&
                        LocalSafariGraph.current.configuration.mapTilerKey.isNotBlank(),
            )
        }
    }
}

@Composable
internal fun HomeHeader(
    name: String,
    shortWindow: Boolean,
    actions: @Composable RowScope.() -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = if (shortWindow) 0.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (!shortWindow)
                    Text(
                        "SAFARI TRACKER",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.5.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                ParkName(name, shortWindow)
            }
            actions()
        }
    }
}

@Composable
private fun ParkName(name: String, shortWindow: Boolean) {
    Text(
        name,
        style =
            if (shortWindow) MaterialTheme.typography.titleMedium
            else MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Preview(showBackground = true)
@Composable
private fun ParkNamePreview() {
    val catalogue = previewParkCatalogue() ?: return
    MaterialTheme { ParkName(catalogue.name, shortWindow = false) }
}
