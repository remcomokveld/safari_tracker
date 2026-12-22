package dev.mokveld.safari

import androidx.datastore.core.DataStore
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ParkCatalogueRepository
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/** Supplies the catalogue for integration cases without an Android application graph. */
class JvmTestContext(val scope: CoroutineScope) {
    private val catalogueStore =
        object : DataStoreProvider {
            override fun <T : Any> get(spec: DataStoreProvider.Spec<T>): DataStore<T?> =
                object : DataStore<T?> {
                    private val state = MutableStateFlow<T?>(null)
                    private val lock = Mutex()
                    override val data = state

                    override suspend fun updateData(transform: suspend (T?) -> T?): T? =
                        lock.withLock {
                            transform(state.value).also { state.value = it }
                        }
                }
        }
    val animalDataSource = AnimalDataSource(ParkCatalogueRepository(catalogueStore, scope))
}

/** These integration tests use real JDBC and HTTP I/O, with a bounded application lifetime. */
fun runJvmTest(block: suspend JvmTestContext.() -> Unit) = runBlocking {
    val applicationJob = SupervisorJob(coroutineContext.job)
    val applicationScope = CoroutineScope(applicationJob + Dispatchers.Default)
    try {
        withTimeout(30.seconds) { JvmTestContext(applicationScope).block() }
    } finally {
        applicationJob.cancelAndJoin()
    }
}
