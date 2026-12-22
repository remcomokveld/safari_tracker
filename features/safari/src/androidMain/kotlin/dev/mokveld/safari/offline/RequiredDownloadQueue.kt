package dev.mokveld.safari.offline

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class DownloadQueueState(
    val active: Boolean = false,
    val currentId: String? = null,
    val stopping: Boolean = false,
    val paused: Boolean = false,
    val error: String? = null,
    val waiting: Boolean = false,
    val loading: Boolean = false,
)

/** App-owned commands. Pack storage, not this transient queue, is the resume journal. */
internal class RequiredDownloadQueue(
    private val scope: CoroutineScope,
    private val completedIds: () -> Set<String>,
    private val downloadAndAwait: suspend (String) -> Unit,
    private val pauseAndAwait: suspend (String) -> Unit,
) {
    private val snapshot = MutableStateFlow(DownloadQueueState())
    val state = snapshot.asStateFlow()
    private var worker: Job? = null

    /** The caller owns the coroutine lifetime; the repository supplies the SDK execution lease. */
    suspend fun execute(ids: List<String>, currentSection: suspend (String) -> Unit = {}) {
        var current: String? = null
        try {
            for (id in ids.distinct()) {
                currentCoroutineContext().ensureActive()
                if (id in completedIds()) continue
                current = id
                currentSection(id)
                downloadAndAwait(id)
                currentCoroutineContext().ensureActive()
                withContext(NonCancellable) { pauseAndAwait(id) }
                current = null
            }
        } finally {
            current?.let { id -> withContext(NonCancellable) { pauseAndAwait(id) } }
        }
    }

    /** Keeps ownership through cancellation cleanup, including a pending local pack creation. */
    @Synchronized
    fun start(ids: List<String>): Boolean {
        if (worker != null) return false
        snapshot.value = DownloadQueueState(active = true)
        val job =
            scope.launch(start = CoroutineStart.LAZY) {
                try {
                    execute(ids) { id ->
                        snapshot.value = snapshot.value.copy(currentId = id)
                    }
                } catch (cancelled: CancellationException) {
                    snapshot.value = snapshot.value.copy(paused = true)
                    throw cancelled
                } catch (failure: Exception) {
                    snapshot.value =
                        snapshot.value.copy(
                            error =
                                failure.message
                                    ?: "Download interrupted. Check connection and storage, then resume.",
                        )
                }
            }
        worker = job
        job.invokeOnCompletion {
            synchronized(this) {
                if (worker === job) {
                    worker = null
                    snapshot.value =
                        snapshot.value.copy(active = false, currentId = null, stopping = false)
                }
            }
        }
        job.start()
        return true
    }

    @Synchronized
    fun pause() {
        if (worker == null) return
        snapshot.value = snapshot.value.copy(stopping = true, paused = true)
        worker?.cancel()
    }
}
