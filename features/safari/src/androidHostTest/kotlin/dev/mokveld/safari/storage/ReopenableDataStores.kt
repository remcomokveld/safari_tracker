package dev.mokveld.safari.storage

import dev.mokveld.foundation.common.datastore.DefaultDataStoreProvider
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.*

/**
 * Reopening waits for all DataStore actors to release their files before creating new instances.
 */
internal class ReopenableDataStores(
    private val directory: File,
    private val parent: CoroutineContext,
) {
    var scope = CoroutineScope(parent + SupervisorJob())
        private set

    var provider = provider()
        private set

    private fun provider() =
        DefaultDataStoreProvider({ spec -> File(directory, "${spec.fileName}.json") }, scope)

    suspend fun reopen() {
        close()
        scope = CoroutineScope(parent + SupervisorJob())
        provider = provider()
    }

    suspend fun close() {
        scope.coroutineContext.job.cancelAndJoin()
    }
}
