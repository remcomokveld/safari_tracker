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
    private val queue = RequiredDownloadQueue(scope,
        completedIds = { nativeStatuses().filter { it.usable }.mapTo(mutableSetOf()) { it.id } },
        downloadAndAwait = ::downloadAndAwait,
        pauseAndAwait = ::pauseAndAwait,
    )
    internal val downloads = queue.state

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
            if (id in blocked) "Provider download limit reached. This section cannot qualify; keep other saved sections."
            else if (progress is DownloadProgress.Error) "Download interrupted. Check connection and available storage, then resume." else null,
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

    private fun nativeStatuses(): List<LocalPackStatus> {
        val storage = resources?.runtime?.offlineStorage ?: return emptyList()
        return (storage.state.value as? OfflineStorageState.Ready)?.packs.orEmpty().map { status(it, it.downloadProgress.value) }
    }

    internal fun downloadAll() = startDownloads(RequiredMapPlan.sections.map { it.id })
    internal fun download(id: String) = startDownloads(listOf(id))

    private fun startDownloads(ids: List<String>) {
        // Repeated taps are harmless; mutations/reopening must finish before a new queue starts.
        if (downloads.value.active) return
        check(!mutex.isLocked) { "Wait for the current map operation to finish, then resume." }
        check(!state.value.opening && state.value.error == null) { "Retry opening saved maps before downloading." }
        check(nativeStatuses().none { it.downloading }) { "Pause the current section before starting another download." }
        queue.start(ids)
    }

    internal fun pauseAll() {
        queue.pause()
        if (!downloads.value.active) nativeStatuses().filter { it.downloading }.forEach { pauseNative(it.id) }
    }

    private data class StartedPack(val pack: OfflinePack, val previous: DownloadProgress?, val resumed: Boolean)

    private suspend fun startPack(id: String): StartedPack = mutex.withLock {
        problem.value = null
        val section = RequiredMapPlan.sections.single { it.id == id }
        check(section.tileCount() <= RequiredMapPlan.maxTiles)
        val maps = checkNotNull(resources) { "Map storage is unavailable. Retry opening saved maps." }
        val storage = maps.runtime.offlineStorage
        val local = storage.state.first { it !is OfflineStorageState.Loading }
        check(local is OfflineStorageState.Ready) { "Map storage is unavailable. Retry opening saved maps." }
        check(id !in blocked) { "Provider limit reached for this section. Existing sections remain saved." }
        check(local.packs.none { it.downloadProgress.value.let { p -> p is DownloadProgress.Healthy && p.status == DownloadStatus.Downloading } }) { "Pause the current section before starting another." }
        val definition = OfflinePackDefinition.TilePyramid(maps.styleUrl, section.bounds, pixelRatio, 0.0, RequiredMapPlan.maxZoom.toDouble())
        val existing = local.packs.firstOrNull { it.metadata.value?.decodeToString() == id && it.definition == definition }
        if (existing != null && status(existing, existing.downloadProgress.value).usable) return@withLock StartedPack(existing, null, false)
        check(existing != null || local.packs.none { it.metadata.value?.decodeToString() == id }) { "This section uses a different map configuration. Remove it before downloading it again." }
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        check(network?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true) {
            "No connection. Connect to Wi-Fi or mobile data, then resume this section."
        }
        org.maplibre.compose.network.MapConnectivity.mode = org.maplibre.compose.network.ConnectivityMode.Automatic
        check(directory.usableSpace > RequiredMapPlan.maxBytes + 10_000_000) { "Not enough free space. Free at least 60 MB, then resume." }
        val pack = existing ?: storage.create(definition, id.encodeToByteArray())
        val current = status(pack, pack.downloadProgress.value)
        check(current.bytes < RequiredMapPlan.maxBytes && current.tiles <= RequiredMapPlan.maxTiles) { "Provider limit reached for this section." }
        if (current.usable) return@withLock StartedPack(pack, null, false)
        val previous = pack.downloadProgress.value
        storage.resume(pack)
        StartedPack(pack, previous, true)
    }

    private suspend fun downloadAndAwait(id: String) {
        // Finish local create/resume before cancellation cleanup pauses it. Navigation and Pause
        // cannot abandon an in-flight SDK creation and let a later command duplicate that pack.
        val started = withContext(NonCancellable) { startPack(id) }
        currentCoroutineContext().ensureActive()
        if (!started.resumed) return
        val maps = checkNotNull(resources) { "Map storage is unavailable. Retry opening saved maps." }
        val progress = combine(maps.runtime.offlineStorage.state, started.pack.downloadProgress) { storage, value ->
            check(storage is OfflineStorageState.Ready) { "Map storage is unavailable. Retry opening saved maps." }
            value
        }
        // Ignore the pre-resume paused/error snapshot until native acknowledges this request.
        val acknowledged = withTimeoutOrNull(15.seconds) { progress.first { value ->
            when (value) {
                is DownloadProgress.Healthy -> value.status == DownloadStatus.Downloading || value.status == DownloadStatus.Complete
                is DownloadProgress.Error -> value != started.previous
                else -> false
            }
        } } ?: error("Download did not restart. Check connection and storage, then resume.")
        val terminal = if (acknowledged is DownloadProgress.Healthy && acknowledged.status == DownloadStatus.Downloading) {
            progress.first { value -> value is DownloadProgress.Error || value is DownloadProgress.Healthy && value.status != DownloadStatus.Downloading }
        } else acknowledged
        check(status(started.pack, terminal).usable) {
            if (terminal is DownloadProgress.Error) "Download interrupted. Check connection and available storage, then resume."
            else "Section paused or incomplete. Resume to finish preparing it."
        }
    }

    internal fun pause(id: String) {
        if (downloads.value.active) queue.pause() else pauseNative(id)
    }

    private fun pauseNative(id: String) {
        val storage = resources?.runtime?.offlineStorage ?: return
        (storage.state.value as? OfflineStorageState.Ready)?.packs.orEmpty()
            .filter { it.metadata.value?.decodeToString() == id }.forEach(storage::pause)
    }

    private suspend fun pauseAndAwait(id: String) {
        // Complete packs need no stop command and must keep their last-good usable status.
        if (nativeStatuses().any { it.id == id && it.usable }) return
        pauseNative(id)
        check(withTimeoutOrNull(5.seconds) {
            state.first { snapshot -> snapshot.packs.none { it.id == id && it.downloading } }
        } != null) { "Pausing is taking longer than expected. Wait before resuming, or retry opening maps." }
    }

    internal suspend fun retryStorage() {
        mutex.withLock {
            check(!downloads.value.active && nativeStatuses().none { it.downloading }) { "Pause downloads before reopening maps." }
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
        check(!downloads.value.active && nativeStatuses().none { it.downloading }) { "Pause all downloads before removing a section." }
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
