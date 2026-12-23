package dev.mokveld.safari.data.local

import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.foundation.common.datastore.DataStoreProvider
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.SightingPhoto
import dev.mokveld.safari.data.Waypoint
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class SightingDraft(
    val key: String,
    val operationId: String,
    val animalId: String? = null,
    val selectedTimeMillis: Long? = null,
    val lookbackMinutes: Int = 30,
    val reopenOnLaunch: Boolean = true,
    val photo: DraftPhoto? = null,
    val photoObservationTime: Instant? = null,
    val photoLocation: Waypoint.Point? = null,
    val photoPlacementConfirmed: Boolean = false,
)

@Serializable
data class DraftPhoto(
    val attachment: SightingPhoto,
    val sourceUri: String,
    val includeLocation: Boolean = false,
)

@Serializable
data class DemoSessionSnapshot(
    val startedAt: Instant,
    val waypoints: List<Waypoint>,
    val sightings: List<Sighting>,
)

@Serializable
data class DemoSnapshot(
    val scenario: String,
    val startingPoint: Waypoint?,
    val active: DemoSessionSnapshot?,
    val sightings: List<Sighting>,
    val appliedOperations: List<String> = emptyList(),
    val gpsOrigin: Waypoint? = null,
)

/** Ordered writes outlive screens; a read barrier waits for all preceding UI edits. */
@Inject
@SingleIn(AppScope::class)
class ExperienceRepository(
    provider: DataStoreProvider,
    @ApplicationScope scope: CoroutineScope,
) {
    private val drafts = provider.get(DraftsSpec)
    private val demo = provider.get(DemoSpec)

    private data class Write(
        val action: suspend () -> Unit,
        val completion: CompletableDeferred<Unit>?,
    )

    private val writes = Channel<Write>(Channel.UNLIMITED)
    private var writeFailure: Exception? = null

    init {
        scope.launch {
            for (write in writes) {
                try {
                    write.action()
                    writeFailure = null
                    write.completion?.complete(Unit)
                } catch (cancelled: CancellationException) {
                    write.completion?.cancel(cancelled)
                    throw cancelled
                } catch (error: Exception) {
                    writeFailure = error
                    write.completion?.completeExceptionally(error)
                }
            }
        }
    }

    fun saveDraft(draft: SightingDraft) {
        enqueue {
            drafts.updateData { current ->
                (current ?: Drafts()).copy(
                    entries = current?.entries.orEmpty() + (draft.key to draft),
                )
            }
        }
    }

    suspend fun loadDraft(key: String): SightingDraft? {
        flush()
        return drafts.data.first()?.entries?.get(key)
    }

    suspend fun clearDraft(key: String, operationId: String) {
        flush()
        awaitWrite {
            drafts.updateData { current ->
                if (current?.entries?.get(key)?.operationId == operationId)
                    current.copy(entries = current.entries - key)
                else current
            }
        }
    }

    suspend fun setDevelopmentReplayPending(requestedAt: Instant?) {
        awaitWrite {
            drafts.updateData { (it ?: Drafts()).copy(developmentReplayPending = requestedAt) }
        }
    }

    suspend fun setDevelopmentReplayDrive(startedAt: Instant) {
        awaitWrite {
            drafts.updateData {
                (it ?: Drafts()).copy(
                    developmentReplayDrive = startedAt,
                    developmentReplayPending = null,
                )
            }
        }
    }

    /** Recover a crash between normal SQL session creation and committing its replay marker. */
    suspend fun recoverDevelopmentReplay(startedAt: Instant, startsAtCamp: Boolean): Boolean {
        flush()
        val current = drafts.data.first()
        if (current?.developmentReplayDrive == startedAt) return true
        val pending = current?.developmentReplayPending ?: return false
        if (!startsAtCamp || startedAt < pending || startedAt - pending > 1.minutes) return false
        awaitWrite {
            drafts.updateData { saved ->
                if (saved?.developmentReplayPending == pending)
                    saved.copy(developmentReplayDrive = startedAt, developmentReplayPending = null)
                else saved
            }
        }
        return developmentReplayDrive() == startedAt
    }

    suspend fun developmentReplayDrive(): Instant? {
        flush()
        return drafts.data.first()?.developmentReplayDrive
    }

    fun saveDemo(snapshot: DemoSnapshot?) {
        enqueue { demo.updateData { snapshot } }
    }

    suspend fun loadDemo(): DemoSnapshot? {
        flush()
        return demo.data.first()
    }

    suspend fun flush() {
        awaitWrite { writeFailure?.let { throw it } }
    }

    private fun enqueue(action: suspend () -> Unit) {
        check(writes.trySend(Write(action, null)).isSuccess) { "Experience store is unavailable" }
    }

    private suspend fun awaitWrite(action: suspend () -> Unit) {
        val completion = CompletableDeferred<Unit>()
        writes.send(Write(action, completion))
        completion.await()
    }

    @Serializable
    private data class Drafts(
        val entries: Map<String, SightingDraft> = emptyMap(),
        val developmentReplayDrive: Instant? = null,
        val developmentReplayPending: Instant? = null,
    )

    private object DraftsSpec : DataStoreProvider.Spec<Drafts> {
        override val fileName = "sighting-drafts"
        override val serializer = Drafts.serializer()
    }

    private object DemoSpec : DataStoreProvider.Spec<DemoSnapshot> {
        override val fileName = "demo-session"
        override val serializer = DemoSnapshot.serializer()
    }
}
