package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.runJvmTest
import java.io.File
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConfirmationSyncTest {
    @TempDir lateinit var directory: File
    private val observed = Instant.parse("2020-01-01T12:00:00.123456789Z")
    private val parent =
        PublicSighting(
            UUID.randomUUID().toString(),
            PublicSpecies.ids.first(),
            observed,
            -24.9,
            31.5,
        )

    private suspend fun seed(source: SafariDataSource) {
        source.communitySync.sync(
            object : CommunityTransport {
                override suspend fun publish(sighting: PublicSighting) =
                    error("No pending sightings expected")

                override suspend fun download(after: Long) =
                    if (after == 0L)
                        CommunityPage(
                            listOf(
                                CommunityRecord(
                                    parent.id,
                                    1,
                                    parent.speciesId,
                                    parent.observedAt,
                                    parent.latitude,
                                    parent.longitude,
                                    observed,
                                ),
                            ),
                            1,
                            48.hours,
                        )
                    else CommunityPage(emptyList(), after, 48.hours)
            },
        )
    }

    private class Remote : ConfirmationTransport {
        val records = linkedMapOf<String, SightingConfirmation>()
        var loseAcknowledgement = true

        override suspend fun publishConfirmation(value: SightingConfirmation) {
            check(records.putIfAbsent(value.id, value)?.let { it == value } != false)
            if (loseAcknowledgement) {
                loseAcknowledgement = false
                error("Connection lost after server commit")
            }
        }

        override suspend fun downloadConfirmations(after: Long): ConfirmationPage {
            val records =
                records.values
                    .mapIndexed { index, value ->
                        ConfirmationRecord(
                            value.id,
                            index + 1L,
                            value.sightingId,
                            value.kind,
                            value.observedAt,
                            value.observedAt + 1.minutes,
                        )
                    }
                    .filter { it.sequence > after }
            return ConfirmationPage(records, records.lastOrNull()?.sequence ?: after)
        }
    }

    @Test
    fun `offline report survives reopen and lost acknowledgement is shared exactly once`() =
        runJvmTest {
            val url = "jdbc:sqlite:${File(directory, "author.sqlite").absolutePath}"
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            fun source() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> driver },
                    animalDataSource,
                    lazy { Clock.System },
                    scope,
                )
            var author = source()
            seed(author)
            val time = observed + 1.minutes
            val id = UUID.randomUUID().toString()
            assertEquals(parent.id, author.confirmations.publicIdentity("public:${parent.id}"))
            assertNull(author.confirmations.publicIdentity("personal:999"))
            author.confirmations.record(parent.id, ConfirmationKind.Seen, time, id)
            author.confirmations.record(parent.id, ConfirmationKind.Seen, time, id)
            assertEquals(1L, author.communitySync.pendingCount().first())
            assertNull(author.confirmations.summary(parent.id).first().lastSeen)
            assertNotNull(author.confirmations.summary(parent.id).first().pending)
            driver.close()
            driver = JdbcSqliteDriver(url)
            author = source()
            val remote = Remote()
            try {
                author.confirmations.sync(remote)
                fail<Unit>("Expected uncertain acknowledgement")
            } catch (_: IllegalStateException) {}
            assertEquals(1L, author.communitySync.pendingCount().first())
            assertEquals(time, author.confirmations.summary(parent.id).first().lastSeen)
            driver.close()
            driver = JdbcSqliteDriver(url)
            author = source()
            author.confirmations.sync(remote)
            assertEquals(0L, author.communitySync.pendingCount().first())
            assertEquals(1, remote.records.size)
            assertNull(author.confirmations.summary(parent.id).first().pending)
            driver.close()
            val observerDriver =
                JdbcSqliteDriver("jdbc:sqlite:${File(directory, "observer.sqlite").absolutePath}")
            SafariDatabase.Schema.awaitCreate(observerDriver)
            val observer =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> observerDriver },
                    animalDataSource,
                    lazy { Clock.System },
                    scope,
                )
            seed(observer)
            observer.confirmations.sync(remote)
            assertEquals(time, observer.confirmations.summary(parent.id).first().lastSeen)
            observerDriver.close()
        }

    @Test
    fun `invalid feed pages do not advance cursor or publish partial evidence`() = runJvmTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SafariDatabase.Schema.awaitCreate(driver)
        val source =
            SafariDataSource(
                SqlDriverFactory { _, _ -> driver },
                animalDataSource,
                lazy { Clock.System },
                scope,
            )
        seed(source)
        val cursors = mutableListOf<Long>()
        var invalid = true
        val transport =
            object : ConfirmationTransport {
                override suspend fun publishConfirmation(value: SightingConfirmation) = Unit

                override suspend fun downloadConfirmations(after: Long): ConfirmationPage {
                    cursors += after
                    return ConfirmationPage(
                        listOf(
                            ConfirmationRecord(
                                UUID.randomUUID().toString(),
                                1,
                                parent.id,
                                ConfirmationKind.Seen,
                                observed + 1.minutes,
                                observed + 2.minutes,
                            ),
                        ),
                        if (invalid) 2 else 1,
                    )
                }
            }
        try {
            source.confirmations.sync(transport)
            fail<Unit>("Expected invalid cursor")
        } catch (_: IllegalArgumentException) {}
        assertNull(source.confirmations.summary(parent.id).first().lastSeen)
        invalid = false
        source.confirmations.sync(transport)
        assertEquals(listOf(0L, 0L), cursors)
        assertNotNull(source.confirmations.summary(parent.id).first().lastSeen)
        driver.close()
    }

    @Test
    fun `latest evidence uses observation time and pending reports never count as shared confirmations`() {
        val values =
            listOf(
                ConfirmationEvidence(ConfirmationKind.Seen, observed + 5.minutes, false),
                ConfirmationEvidence(ConfirmationKind.NotFound, observed + 3.minutes, false),
                ConfirmationEvidence(ConfirmationKind.Seen, observed + 2.minutes, false),
                ConfirmationEvidence(ConfirmationKind.NotFound, observed + 7.minutes, true),
            )
        val summary = summarizeConfirmations(values)
        assertEquals(observed + 5.minutes, summary.lastSeen)
        assertEquals(observed + 3.minutes, summary.lastNotFound)
        assertEquals(observed + 7.minutes, summary.pending?.observedAt)
    }

    @Test
    fun `rejected sighting upload cannot starve confirmation work but authentication stops both`() =
        runTest {
            var confirmations = 0
            try {
                communityTransferPass({ error("Rejected sighting") }, { confirmations++ })
                fail<Unit>("Expected retry")
            } catch (_: IllegalStateException) {}
            assertEquals(1, confirmations)
            try {
                communityTransferPass(
                    { throw CommunityUnauthorizedException() },
                    { confirmations++ },
                )
                fail<Unit>("Expected access rejection")
            } catch (_: CommunityUnauthorizedException) {}
            assertEquals(1, confirmations)
        }
}
