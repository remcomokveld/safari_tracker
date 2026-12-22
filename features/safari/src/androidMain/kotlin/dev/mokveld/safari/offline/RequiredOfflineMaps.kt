@file:OptIn(org.maplibre.compose.ExperimentalMaplibreComposeApi::class)

package dev.mokveld.safari.offline

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.files.Path
import org.maplibre.compose.map.MapRuntime
import org.maplibre.compose.map.createMapRuntime
import org.maplibre.compose.offline.*

data class PreparedMapResources(val runtime: MapRuntime, val styleUrl: String)

/** Required packs have their own stable runtime; experiments cannot remove or overwrite them. */
class RequiredOfflineMaps private constructor(application: Application) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val directory = File(application.filesDir, "required-maps/${RequiredMapPlan.version}")
    private val style = File(directory, "liberty-vector-v1.json")
    private val database = File(directory, "maps.db")
    private val expectedStyle =
        application.assets.open("map-preview/liberty-vector-v1.json").use { it.readBytes() }
    private val connectivity =
        application.getSystemService(android.net.ConnectivityManager::class.java)
    private val pixelRatio = application.resources.displayMetrics.density
    private val mutex = Mutex()
    private val problem = MutableStateFlow<String?>(null)
    private val readiness =
        MapPreparationReadiness(::nativeStatuses, ::filesHealthy) { problem.value }
    val state
        get() = readiness.state

    var resources: PreparedMapResources? = null
        private set

    private var openedResources: PreparedMapResources? = null
    private val blocked = mutableSetOf<String>()
    private val queue =
        RequiredDownloadQueue(
            scope,
            completedIds = {
                nativeStatuses().filter { it.usable }.mapTo(mutableSetOf()) { it.id }
            },
            downloadAndAwait = ::downloadAndAwait,
            pauseAndAwait = ::pauseAndAwait,
        )
    internal val downloads
        get() = durableDownloads

    private val workerLease = DownloadExecutionLease()
    private val commands = Mutex()
    private val execution = MutableStateFlow(DownloadQueueState())
    private val commandState = MutableStateFlow(DownloadQueueState())
    private val work by lazy { RequiredMapWork(application) }
    private val requests =
        MapDownloadRequests(
            (application as dev.mokveld.safari.overview.SafariGraph.Owner)
                .safariGraph
                .dataStoreProvider,
            scope,
        )
    private val transfers =
        dev.mokveld.safari.transfers.TransferExecution(scope) { executePendingRequest() }
    internal val durableDownloads by lazy {
        combine(requests.state, execution, commandState) { request, running, command ->
                DownloadQueueState(
                    active = request.pending || running.active || command.active,
                    currentId = running.currentId,
                    stopping = command.stopping,
                    paused = request.paused,
                    error = command.error ?: request.error,
                    waiting = request.pending && !running.active,
                    loading = !request.loaded,
                )
            }
            .stateIn(scope, SharingStarted.Eagerly, DownloadQueueState(loading = true))
    }

    init {
        scope.launch { requests.current() }
    }

    fun setForeground(value: Boolean) = transfers.setForeground(value)

    fun connectionAvailable() = transfers.request()

    internal suspend fun fromBackground(progress: suspend (MapDownloadProgress) -> Unit) =
        coroutineScope {
            val updates = launch {
                execution.collect { running ->
                    progress(
                        MapDownloadProgress(
                            running.currentId,
                            nativeStatuses().count { it.usable },
                        ),
                    )
                }
            }
            try {
                when (val result = transfers.fromBackground()) {
                    dev.mokveld.safari.transfers.TransferOutcome.Complete -> Unit
                    dev.mokveld.safari.transfers.TransferOutcome.Retry ->
                        throw OfflineDownloadFailure("Download interrupted", retryable = true)
                    is dev.mokveld.safari.transfers.TransferOutcome.Failed ->
                        throw OfflineDownloadFailure(result.message)
                }
            } finally {
                updates.cancelAndJoin()
            }
        }

    private suspend fun executePendingRequest(): dev.mokveld.safari.transfers.TransferOutcome {
        val request = requests.current()
        if (!request.pending) return dev.mokveld.safari.transfers.TransferOutcome.Complete
        return try {
            val finished =
                withTimeoutOrNull(8.minutes) {
                    executeRequested(request.ids) {}
                    true
                } ?: false
            if (finished) {
                requests.complete(request.generation)
                dev.mokveld.safari.transfers.TransferOutcome.Complete
            } else dev.mokveld.safari.transfers.TransferOutcome.Retry
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: OfflineDownloadFailure) {
            if (failure.retryable) dev.mokveld.safari.transfers.TransferOutcome.Retry
            else {
                val message = failure.message ?: "Map download cannot continue."
                requests.fail(request.generation, message)
                dev.mokveld.safari.transfers.TransferOutcome.Failed(message)
            }
        } catch (_: Exception) {
            dev.mokveld.safari.transfers.TransferOutcome.Retry
        }
    }

    private var openingJob: Job = scope.launch { open() }

    private suspend fun open() {
        try {
            val created =
                withContext(Dispatchers.IO) {
                    check(directory.mkdirs() || directory.isDirectory)
                    if (!style.isFile || !style.readBytes().contentEquals(expectedStyle)) {
                        val temp = File(directory, "style.tmp")
                        java.io.FileOutputStream(temp).use {
                            it.write(expectedStyle)
                            it.fd.sync()
                        }
                        check(temp.renameTo(style))
                    }
                    check(style.readBytes().contentEquals(expectedStyle))
                    PreparedMapResources(
                        createMapRuntime {
                            cacheFile = Path(database.absolutePath)
                            userAgent = "SafariTracker-RequiredKruger/1.0 (dev.mokveld.safari)"
                            maximumCacheSizeBytes = 5L * 1024 * 1024
                        },
                        android.net.Uri.fromFile(style).toString(),
                    )
                }
            openedResources = created
            resources = created
            created.runtime.offlineStorage.state.collectLatest { storageState ->
                when (storageState) {
                    is OfflineStorageState.Loading -> readiness.opening()
                    is OfflineStorageState.Failed -> {
                        resources = null
                        readiness.failed(
                            "Saved maps could not be opened. Free device storage, then retry.",
                        )
                    }
                    is OfflineStorageState.Ready -> {
                        resources = created
                        val owned =
                            storageState.packs.filter { pack ->
                                RequiredMapPlan.sections.any {
                                    it.id == pack.metadata.value?.decodeToString()
                                }
                            }
                        if (owned.isEmpty()) readiness.refresh()
                        else
                            combine(
                                    owned.map { pack ->
                                        pack.downloadProgress.map { progress ->
                                            val status = status(pack, progress)
                                            if (
                                                status.bytes >= RequiredMapPlan.maxBytes ||
                                                    status.tiles > RequiredMapPlan.maxTiles
                                            ) {
                                                blocked += status.id
                                                created.runtime.offlineStorage.pause(pack)
                                            }
                                            status.copy(
                                                error =
                                                    if (status.id in blocked)
                                                        "Provider download limit reached. This section cannot qualify; keep other saved sections."
                                                    else status.error,
                                            )
                                        }
                                    },
                                ) {
                                    it.toList()
                                }
                                .combine(problem) { packs, _ -> packs }
                                .collect { readiness.refresh() }
                    }
                    else -> readiness.opening()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            resources = null
            readiness.failed(
                "Map storage is unavailable. Free device storage and retry. Your drive and sightings are safe.",
            )
        }
    }

    private fun status(pack: OfflinePack, progress: DownloadProgress): LocalPackStatus {
        val id = pack.metadata.value?.decodeToString().orEmpty()
        val section = RequiredMapPlan.sections.firstOrNull { it.id == id }
        val expected = section?.let {
            OfflinePackDefinition.TilePyramid(
                resources!!.styleUrl,
                it.bounds,
                pixelRatio,
                0.0,
                RequiredMapPlan.maxZoom.toDouble(),
            )
        }
        val healthy = progress as? DownloadProgress.Healthy
        return LocalPackStatus(
            id,
            pack.definition == expected,
            healthy?.status == DownloadStatus.Complete,
            healthy?.isRequiredResourceCountPrecise == true,
            healthy?.completedResourceCount ?: 0,
            healthy?.requiredResourceCount ?: 0,
            healthy?.completedResourceBytes ?: 0,
            healthy?.completedTileCount ?: 0,
            healthy?.status == DownloadStatus.Downloading,
            if (id in blocked)
                "Provider download limit reached. This section cannot qualify; keep other saved sections."
            else if (progress is DownloadProgress.Error)
                "Download interrupted. Check connection and available storage, then resume."
            else null,
            reported = progress is DownloadProgress.Healthy || progress is DownloadProgress.Error,
        )
    }

    private suspend fun filesHealthy(deep: Boolean = false): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                    database.isFile &&
                        database.length() > 0 &&
                        style.isFile &&
                        style.readBytes().contentEquals(expectedStyle) &&
                        (!deep ||
                            SQLiteDatabase.openDatabase(
                                    database.absolutePath,
                                    null,
                                    SQLiteDatabase.OPEN_READONLY,
                                )
                                .use { db ->
                                    db.rawQuery("PRAGMA quick_check", null).use {
                                        it.moveToFirst() && it.getString(0) == "ok"
                                    }
                                })
                }
                .getOrDefault(false)
        }

    /** A drive start rechecks actual pack status and files, never a saved setup Boolean. */
    suspend fun verifyReady(): Boolean {
        if (withTimeoutOrNull(10.seconds) { state.first { !it.opening } } == null) return false
        refresh()
        return state.value.ready
    }

    internal suspend fun refresh() = readiness.refresh(deep = true)

    private fun nativeStatuses(): List<LocalPackStatus> {
        val storage = resources?.runtime?.offlineStorage ?: return emptyList()
        return (storage.state.value as? OfflineStorageState.Ready)?.packs.orEmpty().map {
            status(it, it.downloadProgress.value)
        }
    }

    internal fun downloadAll() = requestDownloads(RequiredMapPlan.sections.map { it.id })

    internal fun download(id: String) = requestDownloads(listOf(id))

    private fun command(pausing: Boolean = false, action: suspend () -> Unit) = scope.launch {
        commands.withLock {
            commandState.value = DownloadQueueState(active = true, stopping = pausing)
            var failure: String? = null
            try {
                withContext(NonCancellable) { action() }
            } catch (error: Exception) {
                failure = error.message ?: "Could not update the download request. Try again."
            } finally {
                commandState.value = DownloadQueueState(error = failure)
            }
        }
    }

    private fun requestDownloads(ids: List<String>) {
        command {
            mutex.withLock {
                check(!state.value.opening && state.value.error == null) {
                    "Retry opening saved maps before downloading."
                }
                requests.request(ids)
                transfers.request()
                work.request(ids)
            }
        }
    }

    internal fun pauseAll() =
        command(pausing = true) {
            requests.pause() // Commit intent before cancelling either execution entry point.
            transfers.stop()
            work.pause()
            workerLease.withLock {
                nativeStatuses().filter { it.downloading }.forEach { pauseAndAwait(it.id) }
            }
        }

    internal suspend fun executeRequested(
        ids: List<String>,
        progress: suspend (MapDownloadProgress) -> Unit,
    ) = workerLease.withLock {
        execution.value = DownloadQueueState(active = true)
        try {
            val opened =
                withTimeoutOrNull(15.seconds) { state.first { !it.opening } }
                    ?: throw OfflineDownloadFailure(
                        "Saved maps did not open. Open preparation and retry map storage.",
                    )
            // Native may lazily create its cache database with the first pack. An empty Ready
            // store plus the verified bundled style can prepare content; it never means Ready
            // for a safari. Existing packs still require the normal file verification.
            val emptyStyleHealthy =
                opened.packs.isEmpty() &&
                    withContext(Dispatchers.IO) {
                        runCatching {
                                style.isFile && style.readBytes().contentEquals(expectedStyle)
                            }
                            .getOrDefault(false)
                    }
            downloadCheck(
                downloadStoreCanPrepare(
                    opened.error,
                    opened.filesHealthy,
                    opened.packs.isEmpty(),
                    emptyStyleHealthy,
                ),
            ) {
                opened.error ?: "Map storage is unavailable. Open preparation and retry."
            }
            // Also handles a previous attempt whose SDK stop acknowledgement was interrupted.
            nativeStatuses().filter { it.downloading }.forEach { pauseAndAwait(it.id) }
            queue.execute(ids) { id ->
                execution.value = DownloadQueueState(active = true, currentId = id)
                progress(MapDownloadProgress(id, nativeStatuses().count { it.usable }))
            }
            refresh() // Completion publishes verified native status before the request is
            // acknowledged.
            progress(MapDownloadProgress(null, nativeStatuses().count { it.usable }))
        } finally {
            execution.value = DownloadQueueState()
        }
    }

    private data class StartedPack(
        val pack: OfflinePack,
        val previous: DownloadProgress?,
        val resumed: Boolean,
    )

    private suspend fun startPack(id: String): StartedPack = mutex.withLock {
        problem.value = null
        val section = RequiredMapPlan.sections.single { it.id == id }
        downloadCheck(section.tileCount() <= RequiredMapPlan.maxTiles)
        val maps =
            resources
                ?: throw OfflineDownloadFailure(
                    "Map storage is unavailable. Retry opening saved maps.",
                )
        val storage = maps.runtime.offlineStorage
        val local = storage.state.first { it !is OfflineStorageState.Loading }
        downloadCheck(local is OfflineStorageState.Ready) {
            "Map storage is unavailable. Retry opening saved maps."
        }
        downloadCheck(id !in blocked) {
            "Provider limit reached for this section. Existing sections remain saved."
        }
        downloadCheck(
            local.packs.none {
                it.downloadProgress.value.let { p ->
                    p is DownloadProgress.Healthy && p.status == DownloadStatus.Downloading
                }
            },
        ) {
            "Pause the current section before starting another."
        }
        val definition =
            OfflinePackDefinition.TilePyramid(
                maps.styleUrl,
                section.bounds,
                pixelRatio,
                0.0,
                RequiredMapPlan.maxZoom.toDouble(),
            )
        val existing =
            local.packs.firstOrNull {
                it.metadata.value?.decodeToString() == id && it.definition == definition
            }
        if (existing != null && status(existing, existing.downloadProgress.value).usable)
            return@withLock StartedPack(existing, null, false)
        downloadCheck(
            existing != null || local.packs.none { it.metadata.value?.decodeToString() == id },
        ) {
            "This section uses a different map configuration. Remove it before downloading it again."
        }
        val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        downloadCheck(
            network?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
            retryable = true,
        ) {
            "No connection. Connect to Wi-Fi or mobile data, then resume this section."
        }
        org.maplibre.compose.network.MapConnectivity.mode =
            org.maplibre.compose.network.ConnectivityMode.Automatic
        downloadCheck(directory.usableSpace > RequiredMapPlan.maxBytes + 10_000_000) {
            "Not enough free space. Free at least 60 MB, then resume."
        }
        val pack = existing ?: storage.create(definition, id.encodeToByteArray())
        val current = status(pack, pack.downloadProgress.value)
        downloadCheck(
            current.bytes < RequiredMapPlan.maxBytes && current.tiles <= RequiredMapPlan.maxTiles,
        ) {
            "Provider limit reached for this section."
        }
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
        val maps =
            resources
                ?: throw OfflineDownloadFailure(
                    "Map storage is unavailable. Retry opening saved maps.",
                )
        val progress =
            combine(maps.runtime.offlineStorage.state, started.pack.downloadProgress) {
                storage,
                value ->
                downloadCheck(storage is OfflineStorageState.Ready) {
                    "Map storage is unavailable. Retry opening saved maps."
                }
                value
            }
        // Ignore the pre-resume paused/error snapshot until native acknowledges this request.
        val acknowledged =
            withTimeoutOrNull(15.seconds) {
                progress.first { value ->
                    when (value) {
                        is DownloadProgress.Healthy ->
                            value.status == DownloadStatus.Downloading ||
                                value.status == DownloadStatus.Complete
                        is DownloadProgress.Error -> value != started.previous
                        else -> false
                    }
                }
            }
                ?: throw OfflineDownloadFailure(
                    "Download did not restart. Waiting to retry with connection.",
                    retryable = true,
                )
        val terminal =
            if (
                acknowledged is DownloadProgress.Healthy &&
                    acknowledged.status == DownloadStatus.Downloading
            ) {
                progress.first { value ->
                    value is DownloadProgress.Error ||
                        value is DownloadProgress.Healthy &&
                            value.status != DownloadStatus.Downloading
                }
            } else acknowledged
        downloadCheck(
            status(started.pack, terminal).usable,
            retryable = terminal is DownloadProgress.Error && id !in blocked,
        ) {
            if (terminal is DownloadProgress.Error)
                "Download interrupted. Check connection and available storage, then resume."
            else "Section paused or incomplete. Resume to finish preparing it."
        }
    }

    internal fun pause(id: String) {
        pauseAll()
    }

    private fun pauseNative(id: String) {
        val storage = resources?.runtime?.offlineStorage ?: return
        (storage.state.value as? OfflineStorageState.Ready)
            ?.packs
            .orEmpty()
            .filter { it.metadata.value?.decodeToString() == id }
            .forEach(storage::pause)
    }

    private suspend fun pauseAndAwait(id: String) {
        // Complete packs need no stop command and must keep their last-good usable status.
        if (nativeStatuses().any { it.id == id && it.usable }) return
        pauseNative(id)
        downloadCheck(
            withTimeoutOrNull(5.seconds) {
                state.first { snapshot -> snapshot.packs.none { it.id == id && it.downloading } }
            } != null,
        ) {
            "Pausing is taking longer than expected. Wait before resuming, or retry opening maps."
        }
    }

    internal suspend fun retryStorage() = commands.withLock {
        mutex.withLock {
            check(
                !workerLease.isLocked &&
                    !requests.current().pending &&
                    nativeStatuses().none { it.downloading },
            ) {
                "Pause downloads before reopening maps."
            }
            if (state.value.error != null || resources == null) {
                openingJob.cancelAndJoin()
                openedResources?.runtime?.close()
                openedResources = null
                resources = null
                readiness.opening()
                openingJob = scope.launch { open() }
            } else refresh()
        }
    }

    internal suspend fun remove(id: String) = commands.withLock {
        mutex.withLock {
            check(
                !workerLease.isLocked &&
                    !requests.current().pending &&
                    nativeStatuses().none { it.downloading },
            ) {
                "Pause all downloads before removing a section."
            }
            val storage = resources?.runtime?.offlineStorage ?: return@withLock
            (storage.state.value as? OfflineStorageState.Ready)
                ?.packs
                .orEmpty()
                .filter { it.metadata.value?.decodeToString() == id }
                .forEach { storage.delete(it) }
            blocked -= id
        }
    }

    companion object {
        private var instance: RequiredOfflineMaps? = null

        @Synchronized
        fun get(context: android.content.Context): RequiredOfflineMaps =
            instance
                ?: RequiredOfflineMaps(context.applicationContext as Application).also {
                    instance = it
                }
    }
}
