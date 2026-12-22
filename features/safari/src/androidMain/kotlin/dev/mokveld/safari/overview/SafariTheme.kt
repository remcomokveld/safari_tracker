package dev.mokveld.safari.overview

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun SafariTheme(content: @Composable () -> Unit) {
    val colors =
        if (isSystemInDarkTheme())
            darkColorScheme(
                primary = Color(0xFFA9D6B5),
                onPrimary = Color(0xFF123723),
                primaryContainer = Color(0xFF2C503B),
                secondaryContainer = Color(0xFF354B3B),
            )
        else
            lightColorScheme(
                primary = Color(0xFF285B40),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD1EAD5),
                onPrimaryContainer = Color(0xFF123723),
                secondaryContainer = Color(0xFFE0EADD),
                onSecondaryContainer = Color(0xFF263C2C),
                surface = Color(0xFFF9FAF5),
                background = Color(0xFFF9FAF5),
                surfaceContainer = Color(0xFFEEF2E9),
            )
    MaterialTheme(colorScheme = colors, content = content)
}
