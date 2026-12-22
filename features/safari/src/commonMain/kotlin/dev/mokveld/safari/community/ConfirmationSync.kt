@file:OptIn(ExperimentalUuidApi::class)

package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.data.local.safariIoDispatcher
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class ConfirmationEvidence(
    val kind: ConfirmationKind,
    val observedAt: Instant,
    val pending: Boolean,
)

internal data class ConfirmationSummary(
    val lastSeen: Instant?,
    val lastNotFound: Instant?,
    val pending: ConfirmationEvidence?,
)

internal fun summarizeConfirmations(values: List<ConfirmationEvidence>) =
    ConfirmationSummary(
        values
            .filter { !it.pending && it.kind == ConfirmationKind.Seen }
            .maxOfOrNull { it.observedAt },
        values
            .filter { !it.pending && it.kind == ConfirmationKind.NotFound }
            .maxOfOrNull { it.observedAt },
        values.filter { it.pending }.maxByOrNull { it.observedAt },
    )

/**
 * Immutable local snapshots and feed transactions are independent of network/lifecycle ownership.
 */
class ConfirmationSync(private val database: SafariDatabase) {
    private val queries = database.confirmationsQueries
    private val lock = Mutex()

    suspend fun publicIdentity(mapIdentity: String) =
        withContext(safariIoDispatcher) { queries.eligible(mapIdentity).awaitAsOneOrNull()?.id }

    internal fun publicIdentityFlow(mapIdentity: String) =
        queries.eligible(mapIdentity).asFlow().mapToList(safariIoDispatcher).map {
            it.firstOrNull()?.id
        }

    internal fun summary(sightingId: String) =
        queries.reports(sightingId).asFlow().mapToList(safariIoDispatcher).map { rows ->
            summarizeConfirmations(
                rows.map {
                    ConfirmationEvidence(
                        ConfirmationKind.valueOf(it.kind),
                        it.observedAt,
                        it.pending != 0L,
                    )
                },
            )
        }

    suspend fun record(
        sightingId: String,
        kind: ConfirmationKind,
        observedAt: Instant,
        id: String = Uuid.random().toString(),
    ) =
        withContext(safariIoDispatcher + NonCancellable) {
            require(Uuid.parse(id).toString() == id)
            require(Uuid.parse(sightingId).toString() == sightingId)
            val parent =
                queries.parent(sightingId).awaitAsOneOrNull()
                    ?: error("This shared sighting is not available on this phone.")
            require(observedAt >= parent.observedAt)
            database.transaction {
                val existing = queries.ownById(id).awaitAsOneOrNull()
                if (existing == null) queries.queue(id, sightingId, kind.name, observedAt)
                else
                    require(
                        existing.sightingId == sightingId &&
                            existing.kind == kind.name &&
                            existing.observedAt == observedAt,
                    )
            }
        }

    suspend fun sync(transport: ConfirmationTransport) = lock.withLock {
        var failure: Exception? = null
        for (row in queries.pending().awaitAsList()) {
            try {
                transport.publishConfirmation(
                    SightingConfirmation(
                        row.id,
                        row.sightingId,
                        ConfirmationKind.valueOf(row.kind),
                        row.observedAt,
                    ),
                )
                queries.acknowledge(row.id)
            } catch (limited: CommunityRateLimitedException) {
                throw limited
            } catch (denied: CommunityUnauthorizedException) {
                throw denied
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failure = error
            }
        }
        repeat(10) {
            val cursor = queries.refreshState().awaitAsOne().cursor
            val page = transport.downloadConfirmations(cursor)
            require(page.items.size <= 100)
            require(page.items.map { it.id }.distinct().size == page.items.size)
            var previous = cursor
            for (record in page.items) {
                require(Uuid.parse(record.id).toString() == record.id)
                require(Uuid.parse(record.sightingId).toString() == record.sightingId)
                require(record.sequence > previous)
                val existing = queries.cachedById(record.id).awaitAsOneOrNull()
                if (existing != null)
                    require(
                        existing.sequence == record.sequence &&
                            existing.sightingId == record.sightingId &&
                            existing.kind == record.kind.name &&
                            existing.observedAt == record.observedAt &&
                            existing.receivedAt == record.receivedAt,
                    )
                previous = record.sequence
            }
            require(page.nextCursor == previous)
            database.transaction {
                page.items.forEach { record ->
                    queries.cache(
                        record.id,
                        record.sequence,
                        record.sightingId,
                        record.kind.name,
                        record.observedAt,
                        record.receivedAt,
                    )
                }
                queries.advance(page.nextCursor, Clock.System.now())
            }
            if (page.items.size < 100) {
                failure?.let { throw it }
                return@withLock
            }
        }
        failure?.let { throw it }
    }
}
