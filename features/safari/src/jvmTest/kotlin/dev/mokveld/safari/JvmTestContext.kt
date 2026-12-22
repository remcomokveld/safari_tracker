package dev.mokveld.safari

import androidx.datastore.core.DataStore
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ParkCatalogueRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/** Supplies the catalogue for integration cases without an Android application graph. */
class JvmTestContext(val scope: TestScope) {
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
    val animalDataSource =
        AnimalDataSource(ParkCatalogueRepository(catalogueStore, scope.backgroundScope))
}

fun runJvmTest(block: suspend JvmTestContext.() -> Unit) = runTest { JvmTestContext(this).block() }
