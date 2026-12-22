package dev.mokveld.safari.offline

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Cancellation cleanup stays inside this lease before a replacement worker can touch the SDK. */
internal class DownloadExecutionLease {
    private val mutex = Mutex()
    val isLocked
        get() = mutex.isLocked

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
