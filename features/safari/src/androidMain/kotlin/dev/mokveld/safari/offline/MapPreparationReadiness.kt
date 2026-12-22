package dev.mokveld.safari.offline

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PreparationState(
    val opening: Boolean = true,
    val packs: List<LocalPackStatus> = emptyList(),
    val filesHealthy: Boolean = false,
    val error: String? = null,
) {
    val ready
        get() = !opening && error == null && baselineReady(packs, filesHealthy)
}

/**
 * Publish a fresh native inventory after file checks; screen entry never copies cached pack state.
 */
internal class MapPreparationReadiness(
    private val readPacks: () -> List<LocalPackStatus>,
    private val checkFiles: suspend (deep: Boolean) -> Boolean,
    private val problem: () -> String?,
) {
    private val writes = Mutex()
    private var generation = 0L
    private val snapshot = MutableStateFlow(PreparationState())
    val state = snapshot.asStateFlow()

    fun opening() {
        generation++
        snapshot.value = PreparationState()
    }

    fun failed(message: String) {
        generation++
        snapshot.value = PreparationState(opening = false, error = message)
    }

    suspend fun refresh(deep: Boolean = false) = writes.withLock {
        val started = generation
        var healthy = checkFiles(deep)
        var packs = readPacks()
        // Completion can race a native database write/lock. Recheck locally before leaving a
        // fully downloaded install stuck in preparation; damaged files still never qualify.
        repeat(2) {
            if (!healthy && baselineReady(packs, filesHealthy = true)) {
                delay(250.milliseconds)
                healthy = checkFiles(deep)
                packs = readPacks()
            }
        }
        if (generation == started) {
            snapshot.value =
                PreparationState(
                    opening = packs.any { !it.reported },
                    packs = packs,
                    filesHealthy = healthy,
                    error =
                        problem()
                            ?: if (!healthy && packs.isNotEmpty())
                                "Required map files are missing or damaged. Free storage and retry opening maps."
                            else null,
                )
        }
    }
}
