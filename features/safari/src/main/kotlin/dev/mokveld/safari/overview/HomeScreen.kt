package dev.mokveld.safari.overview

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.mokveld.safari.controls.SafariControls
import dev.mokveld.safari.demo.DemoModeBanner
import dev.mokveld.safari.demo.DemoModeButton
import dev.mokveld.safari.demo.LocalSafariState
import dev.mokveld.safari.map.SafariMap
import dev.mokveld.safari.sightings.add.OpenAddSightingDialog
import dev.mokveld.safari.wishlist.OpenWishList

@Composable
fun HomeScreen(openWishList: OpenWishList, openAddSightingDialog: OpenAddSightingDialog) {
    val safariState = LocalSafariState.current
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("SAFARI TRACKER", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.5.sp, color = MaterialTheme.colorScheme.primary)
                    Text("Kruger National Park", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                }
                DemoModeButton()
            }
        }
        DemoModeBanner(compact = true)
        context(safariState) {
            Box(Modifier.weight(1f)) {
                SafariMap(Modifier.fillMaxSize())
                SafariControls(
                    openWishList = openWishList,
                    openAddSightingDialog = openAddSightingDialog,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
                )
            }
        }
    }
}
