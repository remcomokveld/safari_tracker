@file:OptIn(ExperimentalAtomicApi::class)

package dev.mokveld.foundation.common.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioSerializer
import androidx.datastore.core.okio.OkioStorage
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.plus
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import okio.BufferedSink
import okio.BufferedSource
import okio.FileSystem
import okio.Path.Companion.toPath

/** The application supplies a persistent directory for app-owned state. */
fun interface IosStorageDirectory {
    fun path(): String
}

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class IosDataStoreProvider(
    private val directory: IosStorageDirectory,
    private val namespace: StorageNamespace,
    @ApplicationScope private val scope: CoroutineScope,
) : DataStoreProvider {
    private val stores = AtomicReference<Map<DataStoreProvider.Spec<*>, DataStore<*>>>(emptyMap())

    override fun <T : Any> get(spec: DataStoreProvider.Spec<T>): DataStore<T?> {
        while (true) {
            val previous = stores.load()
            @Suppress("UNCHECKED_CAST") val existing = previous[spec] as DataStore<T?>?
            if (existing != null) return existing
            val storeJob = SupervisorJob(scope.coroutineContext.job)
            val store =
                DataStoreFactory.create(
                    storage =
                        OkioStorage(
                            fileSystem = FileSystem.SYSTEM,
                            serializer = JsonSerializer(spec.serializer),
                            producePath = {
                                "${directory.path()}/${namespace.fileName(spec.fileName)}.json"
                                    .toPath()
                            },
                        ),
                    scope = scope + storeJob,
                )
            if (stores.compareAndSet(previous, previous + (spec to store))) return store
            storeJob.cancel()
        }
    }

    private class JsonSerializer<T : Any>(private val serializer: KSerializer<T>) :
        OkioSerializer<T?> {
        override val defaultValue: T? = null

        override suspend fun readFrom(source: BufferedSource): T? =
            try {
                Json.decodeFromString(serializer.nullable, source.readUtf8())
            } catch (failure: SerializationException) {
                throw CorruptionException("Unable to read", failure)
            }

        override suspend fun writeTo(t: T?, sink: BufferedSink) {
            sink.writeUtf8(Json.encodeToString(serializer.nullable, t))
        }
    }
}
