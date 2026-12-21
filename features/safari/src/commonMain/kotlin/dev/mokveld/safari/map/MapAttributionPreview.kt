package dev.mokveld.safari.map

import androidx.compose.runtime.Composable

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 320)
@Composable
private fun MapAttributionPreview() {
    dev.mokveld.safari.overview.SafariTheme { MapAttribution(satellite = true) }
}
