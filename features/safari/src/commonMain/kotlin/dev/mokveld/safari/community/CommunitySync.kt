package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.data.local.safariIoDispatcher
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Construct with the real SafariDatabase only. Demo snapshots never enter this store. */
class CommunitySync(private val database: SafariDatabase) {
    private val lock = Mutex()
    private val queries = database.communityQueries

    /** Offline feed for presentation; observation and receipt timestamps remain separate. */
    fun cachedFeed() =
        queries.cached().asFlow().mapToList(safariIoDispatcher).map { rows ->
            rows.sortedByDescending { it.observedAt }
        }

    fun pendingWork() = queries.pending().asFlow().mapToList(safariIoDispatcher)

    fun pendingCount() = queries.pendingCount().asFlow().mapToOne(safariIoDispatcher)

    fun lastRefresh() =
        queries.refreshState().asFlow().mapToOne(safariIoDispatcher).map { it.refreshedAt }

    fun visibilityWindow() =
        queries.refreshState().asFlow().mapToOne(safariIoDispatcher).map { it.visibilityWindow }

    suspend fun refreshState() = queries.refreshState().awaitAsOne()

    /** One bounded pass; WorkManager retries pending work after failure or process death. */
    suspend fun sync(transport: CommunityTransport) = lock.withLock {
        var failure: Exception? = null
        for (row in queries.pending().awaitAsList()) {
            try {
                check(PublicSpecies.contains(row.speciesId))
                transport.publish(
                    PublicSighting(
                        row.id,
                        row.speciesId,
                        row.observedAt,
                        row.latitude,
                        row.longitude,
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
                // Continue so a rejected record does not prevent other work or downloads.
            }
        }
        repeat(10) {
            val refresh = refreshState()
            val cursor = refresh.cursor
            val page = transport.download(cursor)
            require(page.items.size <= 100)
            require(page.visibilityWindow.isFinite() && page.visibilityWindow > Duration.ZERO)
            if (
                refresh.visibilityWindow != null &&
                    refresh.visibilityWindow != page.visibilityWindow
            ) {
                // A wider window can make records before the current cursor visible again.
                queries.advance(0, Clock.System.now(), page.visibilityWindow)
                return@repeat
            }
            var previous = cursor
            for (record in page.items) {
                require(record.sequence > previous)
                require(PublicSpecies.contains(record.speciesId))
                require(record.latitude.isFinite() && record.latitude in -90.0..90.0)
                require(record.longitude.isFinite() && record.longitude in -180.0..180.0)
                previous = record.sequence
            }
            require(page.nextCursor == previous)
            database.transaction {
                page.items.forEach { row ->
                    queries.cache(
                        row.id,
                        row.sequence,
                        row.speciesId,
                        row.observedAt,
                        row.latitude,
                        row.longitude,
                        row.receivedAt,
                    )
                }
                queries.advance(page.nextCursor, Clock.System.now(), page.visibilityWindow)
            }
            if (page.items.size < 100) {
                failure?.let { throw it }
                return@withLock
            }
        }
        failure?.let { throw it }
    }
}
