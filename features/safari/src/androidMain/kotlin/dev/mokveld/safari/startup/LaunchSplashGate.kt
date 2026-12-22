package dev.mokveld.safari.startup

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class LaunchReadyReason {
    InitialMapFull,
    NonMap,
    MapError,
    Deadline,
    Destroyed,
}

/** Owns only the native overlay, never Android's first-draw/keep-on-screen condition. */
class LaunchSplashGate(
    private val scope: CoroutineScope,
    private val maximumWait: Duration = 3.seconds,
    private val onReleased: (LaunchReadyReason) -> Unit = {},
) {
    private var released = false
    private var remove: (() -> Unit)? = null
    private var deadline: Job? = null

    fun attach(removeOverlay: () -> Unit) {
        if (released) {
            removeOverlay()
            return
        }
        remove?.invoke()
        remove = removeOverlay
        deadline?.cancel()
        deadline = scope.launch {
            delay(maximumWait)
            release(LaunchReadyReason.Deadline)
        }
    }

    fun release(reason: LaunchReadyReason) {
        if (released) return
        released = true
        deadline?.cancel()
        val overlay = remove
        remove = null
        overlay?.invoke()
        onReleased(reason)
    }
}

/** A Full frame before initial camera/style/content application does not qualify. */
internal class InitialMapRenderGate(private val ready: () -> Unit) {
    private var fitted = false
    private var released = false

    fun fitting() {
        fitted = false
    }

    fun fitted() {
        fitted = true
    }

    fun frame(full: Boolean, styleReady: Boolean, contentReady: Boolean, cameraMatches: Boolean) {
        if (!released && fitted && full && styleReady && contentReady && cameraMatches) {
            released = true
            ready()
        }
    }
}
