package dev.mokveld.safari.offline

import android.app.Application
import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.room.Room
import androidx.work.*
import androidx.work.impl.WorkDatabase
import androidx.work.impl.WorkManagerImpl
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import androidx.work.testing.*
import com.google.common.util.concurrent.Futures
import inc.dna.coroutines.test.runTest
import java.io.File
import java.util.Properties
import java.util.UUID
import java.util.concurrent.Executor
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, manifest = Config.NONE)
@OptIn(ExperimentalCoroutinesApi::class)
class RequiredMapWorkTest {
    private lateinit var context: Context
    private lateinit var manager: WorkManagerImpl
    private val executor = Executor { it.run() }
    private val configuration
        get() = Configuration.Builder().setExecutor(executor).setTaskExecutor(executor).build()

    private val selected = RequiredMapPlan.sections.take(3).map { it.id }

    private fun openManager(): WorkManagerImpl {
        val config = configuration
        val db =
            Room.databaseBuilder(context, WorkDatabase::class.java, "durable-map-work-test.db")
                .allowMainThreadQueries()
                .setQueryExecutor(executor)
                .setTransactionExecutor(executor)
                .build()
        return WorkManagerImpl(
                context,
                config,
                WorkManagerTaskExecutor(executor),
                db,
                schedulersCreator = { _, _, _, _, _, _ -> emptyList() },
            )
            .also { WorkManagerImpl.setDelegate(it) }
    }

    @Before
    fun setup() {
        context = RuntimeEnvironment.getApplication()
        manager = openManager()
    }

    @After
    fun cleanup() {
        if (::manager.isInitialized) manager.closeDatabase()
        WorkManagerImpl.setDelegate(null)
    }

    @Test
    fun `unique selected request survives real WorkManager database reopen and Pause is durable`() =
        runBlocking {
            val jobs = RequiredMapWork(context)
            jobs.request(selected)
            jobs.request(RequiredMapPlan.sections.map { it.id })
            var infos = manager.getWorkInfosForUniqueWork(RequiredMapWork.NAME).get()
            assertEquals(1, infos.count { !it.state.isFinished })
            val original = infos.single { !it.state.isFinished }.id
            assertArrayEquals(
                selected.toTypedArray(),
                manager.workDatabase
                    .workSpecDao()
                    .getWorkSpec(original.toString())!!
                    .input
                    .getStringArray(RequiredMapWork.SECTIONS),
            )
            manager.closeDatabase()
            manager = openManager()
            val reopened = RequiredMapWork(context)
            assertTrue(reopened.hasPending())
            infos = manager.getWorkInfosForUniqueWork(RequiredMapWork.NAME).get()
            assertEquals(original, infos.single { !it.state.isFinished }.id)
            val persisted = manager.workDatabase.workSpecDao().getWorkSpec(original.toString())!!
            assertTrue(persisted.expedited)
            assertEquals(
                OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST,
                persisted.outOfQuotaPolicy,
            )
            reopened.pause()
            assertFalse(reopened.hasPending())
            manager.closeDatabase()
            manager = openManager()
            val paused = RequiredMapWork(context)
            assertFalse(paused.hasPending())
            assertEquals(
                WorkInfo.State.CANCELLED,
                RequiredMapWork.latest(
                        manager.getWorkInfosForUniqueWork(RequiredMapWork.NAME).get(),
                    )!!
                    .state,
            )
            paused.request(selected)
            val resumed =
                manager.getWorkInfosForUniqueWork(RequiredMapWork.NAME).get().single {
                    !it.state.isFinished
                }
            assertNotEquals(original, resumed.id)
            assertEquals(NetworkType.CONNECTED, resumed.constraints.requiredNetworkType)
            val resumedSpec =
                manager.workDatabase.workSpecDao().getWorkSpec(resumed.id.toString())!!
            assertTrue(resumedSpec.expedited)
            assertEquals(
                OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST,
                resumedSpec.outOfQuotaPolicy,
            )
        }

    private fun worker(
        backend: MapDownloadBackend,
        foreground: MutableList<ForegroundInfo> = mutableListOf(),
        version: String = RequiredMapPlan.version,
    ): RequiredMapDownloadWorker {
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    parameters: WorkerParameters,
                ) = RequiredMapDownloadWorker(appContext, parameters, backend)
            }
        return TestListenableWorkerBuilder<RequiredMapDownloadWorker>(context)
            .setInputData(
                workDataOf(
                    RequiredMapWork.VERSION to version,
                    RequiredMapWork.SECTIONS to selected.toTypedArray(),
                ),
            )
            .setWorkerFactory(factory)
            .setForegroundUpdater { _, _, info ->
                foreground += info
                Futures.immediateVoidFuture()
            }
            .setProgressUpdater { _, _, _ -> Futures.immediateVoidFuture() }
            .build()
    }

    @Test
    @Config(sdk = [30])
    fun `expedited worker provides foreground notification before execution on Android 11`() =
        runBlocking {
            var executed = false
            val backend =
                object : MapDownloadBackend {
                    override suspend fun execute(
                        ids: List<String>,
                        progress: suspend (MapDownloadProgress) -> Unit,
                    ) {
                        executed = true
                    }
                }
            val info = worker(backend).getForegroundInfo()
            assertEquals(1003, info.notificationId)
            assertEquals(
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                info.foregroundServiceType,
            )
            assertEquals(
                "Starting map downloads",
                info.notification.extras.getCharSequence(Notification.EXTRA_TEXT),
            )
            assertEquals(1, info.notification.actions.size)
            assertFalse(executed)
        }

    /** Reopened file represents the native-storage contract; never an application journal DB. */
    private class DiskPacks(val file: File) {
        private fun read() =
            Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }

        private fun put(id: String, value: String) {
            val data = read()
            data[id] = value
            file.outputStream().use { data.store(it, null) }
        }

        fun seed(id: String, resources: Int, complete: Boolean) =
            put(id, "${UUID.randomUUID()}|$resources|$complete")

        fun identity(id: String) = read().getProperty(id)?.substringBefore('|')

        fun resources(id: String) = read().getProperty(id)?.split('|')?.get(1)?.toInt()

        fun completeIds() =
            read().stringPropertyNames().filter { read().getProperty(it).endsWith("|true") }.toSet()

        fun update(id: String, resources: Int, complete: Boolean) {
            val identity = identity(id) ?: UUID.randomUUID().toString()
            put(id, "$identity|$resources|$complete")
        }
    }

    private fun backend(
        store: DiskPacks,
        lease: DownloadExecutionLease = DownloadExecutionLease(),
        fail: Boolean = false,
        paused: MutableList<String> = mutableListOf(),
    ): MapDownloadBackend =
        object : MapDownloadBackend {
            override suspend fun execute(
                ids: List<String>,
                progress: suspend (MapDownloadProgress) -> Unit,
            ) = lease.withLock {
                val runner =
                    RequiredDownloadQueue(
                        CoroutineScope(currentCoroutineContext()),
                        store::completeIds,
                        downloadAndAwait = { id ->
                            store.update(id, maxOf(store.resources(id) ?: 0, 500), false)
                            if (fail)
                                throw OfflineDownloadFailure("Connection lost", retryable = true)
                            store.update(id, 1800, true)
                        },
                        pauseAndAwait = { paused += it },
                    )
                runner.execute(ids) { id ->
                    progress(MapDownloadProgress(id, store.completeIds().size))
                }
            }
        }

    @Test
    fun `cold worker retry reconstructs partial storage and never replaces completed identities`() =
        runTest {
            val file = File(context.cacheDir, "pack-contract.properties")
            val first = DiskPacks(file)
            first.seed(selected[0], 1800, true)
            first.seed(selected[1], 450, false)
            val good = first.identity(selected[0])
            val partial = first.identity(selected[1])
            val foreground = mutableListOf<ForegroundInfo>()
            val pauses = mutableListOf<String>()
            assertEquals(
                ListenableWorker.Result.retry(),
                worker(backend(first, fail = true, paused = pauses), foreground).doWork(),
            )
            assertEquals(500, first.resources(selected[1]))
            assertEquals(listOf(selected[1]), pauses)
            assertTrue(foreground.isNotEmpty())
            val reopened = DiskPacks(file)
            assertEquals(
                ListenableWorker.Result.success(),
                worker(backend(reopened), foreground).doWork(),
            )
            assertEquals(selected.toSet(), reopened.completeIds())
            assertEquals(good, reopened.identity(selected[0]))
            assertEquals(partial, reopened.identity(selected[1]))
            foreground.clear()
            assertEquals(
                ListenableWorker.Result.success(),
                worker(backend(DiskPacks(file)), foreground).doWork(),
            )
            assertTrue(foreground.isEmpty())
        }

    @Test
    fun `permanent storage failure stops while transient platform failure retries`() = runTest {
        fun failing(error: Exception) =
            object : MapDownloadBackend {
                override suspend fun execute(
                    ids: List<String>,
                    progress: suspend (MapDownloadProgress) -> Unit,
                ) {
                    throw error
                }
            }
        assertTrue(
            worker(failing(OfflineDownloadFailure("Free storage"))).doWork()
                is ListenableWorker.Result.Failure,
        )
        assertEquals(
            ListenableWorker.Result.retry(),
            worker(failing(IllegalStateException("Foreground start deferred"))).doWork(),
        )
        assertTrue(
            worker(failing(IllegalStateException()), version = "obsolete").doWork()
                is ListenableWorker.Result.Failure,
        )
    }

    @Test
    fun `bounded attempt yields retry and cancellation still cleans partial work`() = runTest {
        var cleaned = false
        val blocking =
            object : MapDownloadBackend {
                override suspend fun execute(
                    ids: List<String>,
                    progress: suspend (MapDownloadProgress) -> Unit,
                ) {
                    try {
                        awaitCancellation()
                    } finally {
                        cleaned = true
                    }
                }
            }
        val result = async { worker(blocking).doWork() }
        runCurrent()
        advanceTimeBy(8.minutes)
        runCurrent()
        assertEquals(ListenableWorker.Result.retry(), result.await())
        assertTrue(cleaned)
    }

    @Test
    fun `cancelled native creation retains lease until cleanup before another worker enters`() =
        runTest {
            val lease = DownloadExecutionLease()
            val creating = CompletableDeferred<Unit>()
            val events = mutableListOf<String>()
            val held =
                object : MapDownloadBackend {
                    override suspend fun execute(
                        ids: List<String>,
                        progress: suspend (MapDownloadProgress) -> Unit,
                    ) = lease.withLock {
                        try {
                            withContext(NonCancellable) {
                                creating.await()
                                events += "created"
                            }
                            awaitCancellation()
                        } finally {
                            withContext(NonCancellable) { events += "paused" }
                        }
                    }
                }
            val next =
                object : MapDownloadBackend {
                    override suspend fun execute(
                        ids: List<String>,
                        progress: suspend (MapDownloadProgress) -> Unit,
                    ) = lease.withLock { events += "next" }
                }
            val oldJob = launch { worker(held).doWork() }
            runCurrent()
            oldJob.cancel()
            runCurrent()
            val newJob = async { worker(next).doWork() }
            runCurrent()
            assertTrue(events.isEmpty())
            creating.complete(Unit)
            runCurrent()
            oldJob.join()
            assertEquals(ListenableWorker.Result.success(), newJob.await())
            assertEquals(listOf("created", "paused", "next"), events)
        }
}
