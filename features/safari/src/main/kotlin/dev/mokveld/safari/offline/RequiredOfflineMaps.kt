@file:OptIn(org.maplibre.compose.ExperimentalMaplibreComposeApi::class)

package dev.mokveld.safari.offline

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.files.Path
import org.maplibre.compose.map.MapRuntime
import org.maplibre.compose.map.createMapRuntime
import org.maplibre.compose.offline.*
import kotlin.time.Duration.Companion.seconds

internal data class PreparationState(
    val opening: Boolean = true,
    val packs: List<LocalPackStatus> = emptyList(),
    val filesHealthy: Boolean = false,
    val error: String? = null,
) {
    val ready get() = !opening && error == null && baselineReady(packs, filesHealthy)
}

internal data class PreparedMapResources(val runtime: MapRuntime, val styleUrl: String)

/** Required packs have their own stable runtime; experiments cannot remove or overwrite them. */
class RequiredOfflineMaps private constructor(application: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val directory = File(application.filesDir, "required-maps/${RequiredMapPlan.version}")
    private val style = File(directory, "liberty-vector-v1.json")
    private val database = File(directory, "maps.db")
    private val expectedStyle = application.assets.open("map-preview/liberty-vector-v1.json").use { it.readBytes() }
    private val connectivity = application.getSystemService(android.net.ConnectivityManager::class.java)
    private val pixelRatio = application.resources.displayMetrics.density
    private val mutex = Mutex()
    private val problem = MutableStateFlow<String?>(null)
    private val snapshot = MutableStateFlow(PreparationState())
    internal val state = snapshot.asStateFlow()
    internal var resources: PreparedMapResources? = null
        private set
    private var openedResources: PreparedMapResources? = null
    private val blocked = mutableSetOf<String>()

    private var openingJob: Job = scope.launch { open() }

    private suspend fun open() {
        try {
            val created = withContext(Dispatchers.IO) {
                check(directory.mkdirs() || directory.isDirectory)
                if (!style.isFile || !style.readBytes().contentEquals(expectedStyle)) {
                    val temp = File(directory, "style.tmp")
                    java.io.FileOutputStream(temp).use { it.write(expectedStyle); it.fd.sync() }
                    check(temp.renameTo(style))
                }
                check(style.readBytes().contentEquals(expectedStyle))
                PreparedMapResources(createMapRuntime {
                    cacheFile = Path(database.absolutePath)
                    userAgent = "SafariTracker-RequiredKruger/1.0 (dev.mokveld.safari)"
                    maximumCacheSizeBytes = 5L * 1024 * 1024
                }, android.net.Uri.fromFile(style).toString())
            }
            openedResources = created
            resources = created
            created.runtime.offlineStorage.state.collectLatest { storageState ->
                when (storageState) {
                    is OfflineStorageState.Loading -> snapshot.value = PreparationState()
                    is OfflineStorageState.Failed -> {
                        resources = null
                        snapshot.value = PreparationState(opening = false, error = "Saved maps could not be opened. Free device storage, then retry.")
                    }
                    is OfflineStorageState.Ready -> {
                        resources = created
                        val owned = storageState.packs.filter { pack -> RequiredMapPlan.sections.any { it.id == pack.metadata.value?.decodeToString() } }
                        if (owned.isEmpty()) publish(emptyList())
                        else combine(owned.map { pack -> pack.downloadProgress.map { progress ->
                            val status = status(pack, progress)
                            if (status.bytes >= RequiredMapPlan.maxBytes || status.tiles > RequiredMapPlan.maxTiles) {
                                blocked += status.id
                                created.runtime.offlineStorage.pause(pack)
                            }
                            status.copy(error = if (status.id in blocked) "Provider download limit reached. This section cannot qualify; keep other saved sections." else status.error)
                        } }) { it.toList() }.combine(problem) { packs, _ -> packs }.collect { publish(it) }
                    }
                    else -> snapshot.value = PreparationState()
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) {
            resources = null
            snapshot.value = PreparationState(opening = false, error = "Map storage is unavailable. Free device storage and retry. Your drive and sightings are safe.")
        }
    }

    private fun status(pack: OfflinePack, progress: DownloadProgress): LocalPackStatus {
        val id = pack.metadata.value?.decodeToString().orEmpty()
        val section = RequiredMapPlan.sections.firstOrNull { it.id == id }
        val expected = section?.let { OfflinePackDefinition.TilePyramid(resources!!.styleUrl, it.bounds, pixelRatio, 0.0, RequiredMapPlan.maxZoom.toDouble()) }
        val healthy = progress as? DownloadProgress.Healthy
        return LocalPackStatus(id, pack.definition == expected,
            healthy?.status == DownloadStatus.Complete, healthy?.isRequiredResourceCountPrecise == true,
            healthy?.completedResourceCount ?: 0, healthy?.requiredResourceCount ?: 0,
            healthy?.completedResourceBytes ?: 0, healthy?.completedTileCount ?: 0,
            healthy?.status == DownloadStatus.Downloading,
            if (progress is DownloadProgress.Error) "Download interrupted. Check connection and available storage, then resume." else null,
            reported = progress is DownloadProgress.Healthy || progress is DownloadProgress.Error)
    }

    private suspend fun filesHealthy(deep: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            database.isFile && database.length() > 0 && style.isFile && style.readBytes().contentEquals(expectedStyle) &&
                (!deep || SQLiteDatabase.openDatabase(database.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    db.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                })
        }.getOrDefault(false)
    }

    private suspend fun publish(packs: List<LocalPackStatus>) {
        val healthy = filesHealthy()
        snapshot.value = PreparationState(packs.any { !it.reported }, packs, healthy,
            problem.value ?: if (!healthy && packs.isNotEmpty()) "Required map files are missing or damaged. Free storage and retry opening maps." else null)
    }

    /** A drive start rechecks actual pack status and files, never a saved setup Boolean. */
    suspend fun verifyReady(): Boolean {
        if (withTimeoutOrNull(10.seconds) { state.first { !it.opening } } == null) return false
        refresh()
        return state.value.ready
    }

    internal suspend fun refresh() {
        val healthy = filesHealthy(deep = true)
        snapshot.value = snapshot.value.copy(filesHealthy = healthy,
            error = if (!healthy && snapshot.value.packs.isNotEmpty()) "Required map files are missing or damaged. Free storage and retry opening maps." else null)
    }

    internal suspend fun download(id: String) = mutex.withLock {
        problem.value = null
        val section = RequiredMapPlan.sections.single { it.id == id }
        check(section.tileCount() <= RequiredMapPlan.maxTiles)
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        check(network?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) {
            "No connection. Connect to Wi-Fi or mobile data, then resume this section."
        }
        org.maplibre.compose.network.MapConnectivity.mode = org.maplibre.compose.network.ConnectivityMode.Automatic
        check(directory.usableSpace > RequiredMapPlan.maxBytes + 10_000_000) { "Not enough free space. Free at least 60 MB, then resume." }
        val maps = checkNotNull(resources) { "Map storage is unavailable. Retry opening saved maps." }
        val storage = maps.runtime.offlineStorage
        val local = storage.state.first { it !is OfflineStorageState.Loading }
        check(local is OfflineStorageState.Ready) { "Map storage is unavailable. Retry opening saved maps." }
        check(id !in blocked) { "Provider limit reached for this section. Existing sections remain saved." }
        check(local.packs.none { it.downloadProgress.value.let { p -> p is DownloadProgress.Healthy && p.status == DownloadStatus.Downloading } }) { "Pause the current section before starting another." }
        val definition = OfflinePackDefinition.TilePyramid(maps.styleUrl, section.bounds, pixelRatio, 0.0, RequiredMapPlan.maxZoom.toDouble())
        val existing = local.packs.firstOrNull { it.metadata.value?.decodeToString() == id && it.definition == definition }
        val pack = existing ?: storage.create(definition, id.encodeToByteArray())
        val current = status(pack, pack.downloadProgress.value)
        check(current.bytes < RequiredMapPlan.maxBytes && current.tiles <= RequiredMapPlan.maxTiles) { "Provider limit reached for this section." }
        if (!current.usable) storage.resume(pack)
    }

    internal fun pause(id: String) {
        val storage = resources?.runtime?.offlineStorage ?: return
        (storage.state.value as? OfflineStorageState.Ready)?.packs.orEmpty()
            .filter { it.metadata.value?.decodeToString() == id }.forEach(storage::pause)
    }

    internal suspend fun retryStorage() {
        mutex.withLock {
            if (snapshot.value.error != null || resources == null) {
                openingJob.cancelAndJoin()
                openedResources?.runtime?.close()
                openedResources = null
                resources = null
                snapshot.value = PreparationState()
                openingJob = scope.launch { open() }
            } else refresh()
        }
    }

    internal suspend fun remove(id: String) = mutex.withLock {
        val storage = resources?.runtime?.offlineStorage ?: return@withLock
        (storage.state.value as? OfflineStorageState.Ready)?.packs.orEmpty()
            .filter { it.metadata.value?.decodeToString() == id }.forEach { storage.delete(it) }
        blocked -= id
    }
    companion object {
        private var instance: RequiredOfflineMaps? = null
        @Synchronized fun get(context: android.content.Context): RequiredOfflineMaps = instance
            ?: RequiredOfflineMaps(context.applicationContext as Application).also { instance = it }
    }

}
