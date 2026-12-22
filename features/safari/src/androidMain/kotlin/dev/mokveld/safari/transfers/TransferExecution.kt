package dev.mokveld.safari.transfers

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal sealed interface TransferOutcome {
    data object Complete : TransferOutcome

    data object Retry : TransferOutcome

    data class Failed(val message: String) : TransferOutcome
}

internal data class TransferActivity(
    val running: Boolean = false,
    val outcome: TransferOutcome? = null,
)

/** One process-owned attempt, shared by foreground callers and background entry points. */
internal class TransferExecution(
    private val scope: CoroutineScope,
    private val interval: Duration = 30.seconds,
    private val execute: suspend () -> TransferOutcome,
) {
    private val lock = Any()
    private val signals = Channel<Unit>(Channel.CONFLATED)
    private var foreground = false
    private var foregroundLoop: Job? = null
    private var backgroundOwners = 0
    private var attempt: Deferred<TransferOutcome>? = null
    private val activity = MutableStateFlow(TransferActivity())
    val state = activity.asStateFlow()

    fun request() {
        signals.trySend(Unit)
    }

    fun setForeground(value: Boolean) =
        synchronized(lock) {
            if (foreground == value) return@synchronized
            foreground = value
            if (value) {
                foregroundLoop = scope.launch {
                    while (isActive) {
                        runShared()
                        withTimeoutOrNull(interval) { signals.receive() }
                    }
                }
            } else {
                foregroundLoop?.cancel()
                foregroundLoop = null
                if (backgroundOwners == 0) attempt?.cancel()
            }
        }

    suspend fun fromBackground(): TransferOutcome {
        synchronized(lock) { backgroundOwners++ }
        try {
            return runShared()
        } finally {
            val cleanup =
                synchronized(lock) {
                    backgroundOwners--
                    if (!foreground && backgroundOwners == 0) attempt?.also { it.cancel() }
                    else null
                }
            withContext(NonCancellable) { cleanup?.join() }
        }
    }

    suspend fun stop() {
        val cleanup = synchronized(lock) { attempt?.also { it.cancel() } }
        withContext(NonCancellable) { cleanup?.join() }
    }

    private suspend fun runShared(): TransferOutcome {
        while (true) {
            val shared =
                synchronized(lock) {
                    attempt
                        ?: scope
                            .async(start = CoroutineStart.LAZY) {
                                activity.value =
                                    TransferActivity(
                                        running = true,
                                        outcome = activity.value.outcome,
                                    )
                                try {
                                    val result =
                                        try {
                                            execute()
                                        } catch (cancelled: CancellationException) {
                                            throw cancelled
                                        } catch (_: Exception) {
                                            TransferOutcome.Retry
                                        }
                                    activity.value = TransferActivity(outcome = result)
                                    result
                                } finally {
                                    activity.value = activity.value.copy(running = false)
                                }
                            }
                            .also { next ->
                                attempt = next
                                next.invokeOnCompletion {
                                    synchronized(lock) { if (attempt === next) attempt = null }
                                }
                                next.start()
                            }
                }
            try {
                return shared.await()
            } catch (cancelled: CancellationException) {
                currentCoroutineContext().ensureActive()
                shared
                    .join() // A new foreground owner must wait for the cancelled attempt's cleanup.
            }
        }
    }
}
