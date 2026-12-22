package dev.mokveld.safari.map

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.mokveld.features.safari.R
import dev.mokveld.safari.overview.SafariTheme

@Composable
fun MapAttribution(satellite: Boolean, modifier: Modifier = Modifier) {
    val uri = LocalUriHandler.current
    Surface(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 8.dp).heightIn(min = if (satellite) 48.dp else 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (satellite)
                Image(
                    painterResource(R.drawable.maptiler_logo),
                    "MapTiler",
                    Modifier.size(width = 80.dp, height = 48.dp)
                        .clickable { uri.openUri("https://www.maptiler.com/") }
                        .padding(end = 8.dp),
                )
            Text(
                buildAnnotatedString {
                    if (satellite) {
                        withLink(LinkAnnotation.Url("https://www.maptiler.com/copyright/")) {
                            append("© MapTiler")
                        }
                        append(" · ")
                    }
                    withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright")) {
                        append("© OpenStreetMap contributors")
                    }
                    if (!satellite) {
                        append(" · ")
                        withLink(LinkAnnotation.Url("https://openmaptiles.org/")) {
                            append("© OpenMapTiles")
                        }
                        append(" · ")
                        withLink(LinkAnnotation.Url("https://openfreemap.org/")) {
                            append("OpenFreeMap")
                        }
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 320)
@Composable
private fun MapAttributionPreview() {
    SafariTheme { MapAttribution(satellite = true) }
}
