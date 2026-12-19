package dev.mokveld.safari.offline

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class MapDownloadRequest(
    val generation: String = "",
    val ids: List<String> = emptyList(),
    val paused: Boolean = false,
    val error: String? = null,
    val loaded: Boolean = true,
) {
    val pending get() = loaded && ids.isNotEmpty() && !paused && error == null
}

/** The durable user intent is independent of the background scheduler's database and backoff. */
internal class MapDownloadRequests(private val file: File) {
    private val mutex = Mutex()
    private val snapshot = MutableStateFlow(MapDownloadRequest(loaded = false))
    val state = snapshot.asStateFlow()
    suspend fun current(): MapDownloadRequest = withContext(Dispatchers.IO) { mutex.withLock { load() } }
    suspend fun request(ids: List<String>) = change {
        require(ids.isNotEmpty() && ids.all { id -> RequiredMapPlan.sections.any { it.id == id } })
        if (it.pending) it else MapDownloadRequest(UUID.randomUUID().toString(), ids.distinct())
    }
    suspend fun pause() = change { it.copy(paused = true) }
    suspend fun complete(generation: String) = change { if (it.generation == generation) it.copy(ids = emptyList()) else it }
    suspend fun fail(generation: String, message: String) = change { if (it.generation == generation) it.copy(error = message) else it }
    private fun load(): MapDownloadRequest {
        if (!snapshot.value.loaded) snapshot.value = if (file.exists()) Json.decodeFromString<MapDownloadRequest>(file.readText()) else MapDownloadRequest()
        return snapshot.value
    }
    private suspend fun change(transform: (MapDownloadRequest) -> MapDownloadRequest) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val previous = load()
            val next = transform(previous)
            if (next != previous) {
                check(file.parentFile!!.mkdirs() || file.parentFile!!.isDirectory)
                val temporary = File(file.parentFile, file.name + ".tmp")
                FileOutputStream(temporary).use { it.write(Json.encodeToString(next).encodeToByteArray()); it.fd.sync() }
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                snapshot.value = next
            }
        }
    }
}
