package dev.mokveld.safari.demo

import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.DemoSnapshot
import dev.mokveld.safari.data.local.ExperienceRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One demo instance shared by the UI and foreground location service. */
@Inject
@SingleIn(AppScope::class)
class DemoController(private val repository: ExperienceRepository) {
    private val restoreLock = Mutex()
    private var restored = false
    private var enabled = false
    private val recording = MutableStateFlow(false)
    val isRecording = recording.asStateFlow()
    internal val state = DemoSafariState { snapshot ->
        if (enabled) repository.saveDemo(snapshot)
        updateRecording()
    }

    suspend fun restore(): DemoSnapshot? = restoreLock.withLock {
        if (!restored) {
            repository.loadDemo()?.let {
                state.restore(it)
                enabled = true
            }
            restored = true
            updateRecording()
        }
        if (enabled) state.snapshot() else null
    }

    internal fun select(
        scenario: DemoScenario,
        animals: List<Animal>,
        route: List<Waypoint>,
        now: Instant,
    ) {
        enabled = true
        state.load(scenario, animals, route, now)
    }

    fun exit() {
        enabled = false
        recording.value = false
        repository.saveDemo(null)
    }

    suspend fun onLocationUpdate(waypoint: Waypoint) {
        restore()
        if (enabled) state.onLocationUpdate(waypoint)
    }

    private fun updateRecording() {
        recording.value =
            enabled && state.scenario == DemoScenario.LIVE_GPS && state.activeSafari.value != null
    }
}
