package dev.mokveld.foundation.common.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import inc.dna.coroutines.dispatchers
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.plus
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class DefaultDataStoreProvider(
    private val fileProvider: DataStoreFileProvider,
    @ApplicationScope private val scope: CoroutineScope,
) : DataStoreProvider {

    private val stores = ConcurrentHashMap<DataStoreProvider.Spec<*>, DataStore<*>>()

    override fun <T : Any> get(spec: DataStoreProvider.Spec<T>): DataStore<T?> {
        return stores.computeIfAbsent(spec) {
            DataStoreFactory.create(
                StoreSerializer(spec.serializer),
                scope =
                    scope +
                        SupervisorJob(scope.coroutineContext.job) +
                        scope.dispatchers.io +
                        CoroutineName("DataStore:${spec.fileName}"),
                produceFile = { fileProvider.get(spec) },
            )
        } as DataStore<T?>
    }

    class StoreSerializer<T : Any>(private val serializer: KSerializer<T>) : Serializer<T?> {
        override val defaultValue: T? = null

        override suspend fun readFrom(input: InputStream): T? {
            return try {
                Json.decodeFromStream(serializer.nullable, input)
            } catch (e: SerializationException) {
                throw CorruptionException("Unable to read", e)
            }
        }

        override suspend fun writeTo(t: T?, output: OutputStream) {
            Json.encodeToStream(serializer.nullable, t, output)
        }
    }

    fun interface DataStoreFileProvider {
        fun get(spec: DataStoreProvider.Spec<*>): File
    }
}
