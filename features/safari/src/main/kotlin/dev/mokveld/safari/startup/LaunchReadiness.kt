package dev.mokveld.safari.startup

import androidx.compose.runtime.staticCompositionLocalOf

val LocalLaunchReady = staticCompositionLocalOf<(LaunchReadyReason) -> Unit> { {} }
