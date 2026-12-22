package dev.mokveld.safari.offline

import dev.mokveld.foundation.common.datastore.DataStoreProvider
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
internal data class MapDownloadRequest(
    val generation: String = "",
    val ids: List<String> = emptyList(),
    val paused: Boolean = false,
    val error: String? = null,
    @Transient val loaded: Boolean = true,
) {
    val pending
        get() = loaded && ids.isNotEmpty() && !paused && error == null
}

/** DataStore owns atomic request commits independently of background scheduling. */
internal class MapDownloadRequests(provider: DataStoreProvider, scope: CoroutineScope) {
    private val store = provider.get(Spec)
    val state =
        store.data
            .map { it ?: MapDownloadRequest() }
            .stateIn(scope, SharingStarted.Eagerly, MapDownloadRequest(loaded = false))

    suspend fun current(): MapDownloadRequest = store.data.first() ?: MapDownloadRequest()

    suspend fun request(ids: List<String>) = change {
        require(ids.isNotEmpty() && ids.all { id -> RequiredMapPlan.sections.any { it.id == id } })
        if (it.pending) it else MapDownloadRequest(UUID.randomUUID().toString(), ids.distinct())
    }

    suspend fun pause() = change { it.copy(paused = true) }

    suspend fun complete(generation: String) = change {
        if (it.generation == generation) it.copy(ids = emptyList()) else it
    }

    suspend fun fail(generation: String, message: String) = change {
        if (it.generation == generation) it.copy(error = message) else it
    }

    private suspend fun change(transform: (MapDownloadRequest) -> MapDownloadRequest) {
        store.updateData { transform(it ?: MapDownloadRequest()) }
    }

    private object Spec : DataStoreProvider.Spec<MapDownloadRequest> {
        override val fileName = "map-download-${RequiredMapPlan.version}"
        override val serializer = MapDownloadRequest.serializer()
        override val backupEnabled = false
    }
}
