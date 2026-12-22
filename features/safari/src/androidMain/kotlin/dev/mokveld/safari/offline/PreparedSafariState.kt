package dev.mokveld.safari.offline

import dev.mokveld.safari.data.SafariState
import dev.mokveld.safari.data.Waypoint

/**
 * Only new real-drive starts are gated. All ongoing recording and local saving delegate unchanged.
 */
class PreparedSafariState(private val real: SafariState, private val ready: suspend () -> Boolean) :
    SafariState by real {
    override suspend fun start(waypoint: Waypoint) {
        if (real.activeSafari.value != null) return
        check(ready()) { "Prepare the required Kruger maps before starting a safari." }
        real.start(waypoint)
    }
}
