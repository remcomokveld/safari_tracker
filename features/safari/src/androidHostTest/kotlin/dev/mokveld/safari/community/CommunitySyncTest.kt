package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.data.runTest
import dev.mokveld.safari.demo.DemoSafariState
import dev.mokveld.safari.demo.DemoScenario
import dev.mokveld.safari.server.LocalCommunityServer
import dev.mokveld.safari.server.TesterAccess
import dev.mokveld.safari.server.TesterCredential
import dev.zacsweers.metro.createGraph
import java.io.File
import java.sql.DriverManager
import java.sql.SQLException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CommunitySyncTest {
    @TempDir lateinit var directory: File

    private class Remote : CommunityTransport {
        val records = linkedMapOf<String, PublicSighting>()
        var loseAcknowledgement = true
        val requestedCursors = mutableListOf<Long>()

        override suspend fun publish(sighting: PublicSighting) {
            val previous = records.putIfAbsent(sighting.id, sighting)
            check(previous == null || previous == sighting)
            if (loseAcknowledgement) {
                loseAcknowledgement = false
                error("Connection lost after server commit")
            }
        }

        override suspend fun download(after: Long): CommunityPage {
            requestedCursors += after
            val all =
                records.values.mapIndexed { index, value ->
                    CommunityRecord(
                        value.id,
                        index + 1L,
                        value.speciesId,
                        value.observedAt,
                        value.latitude,
                        value.longitude,
                        Instant.fromEpochMilliseconds(99999),
                    )
                }
            val page = all.filter { it.sequence > after }
            return CommunityPage(page, page.lastOrNull()?.sequence ?: after, 48.hours)
        }
    }

    @Test
    fun `real saves queue only seven public species and survive reopen and lost acknowledgement`() =
        createGraph<TestGraph>().runTest {
            val url = "jdbc:sqlite:${File(directory, "safari.sqlite").absolutePath}"
            val animals = safari.animalDataSource
            val time = Instant.parse("2026-12-15T10:00:00.123456789Z")
            val point = Waypoint(time, -24.99, 31.59)
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            fun source() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> driver },
                    animals,
                    lazy { Clock.System },
                    scope.backgroundScope,
                )
            val first = source()
            first.startSafari(point)
            val catalog = animals.loadAnimals()
            assertEquals(7, catalog.count { PublicSpecies.contains(it.isoId) })
            for (animal in catalog) {
                val sighting = Sighting(time, point.location, animal)
                first.addSighting(sighting, animal.isoId)
                first.addSighting(sighting, animal.isoId)
            }
            assertEquals(7, first.communitySync.pendingWork().first().size)
            driver.close()
            DriverManager.getConnection(url).use { connection ->
                connection.createStatement().use { statement ->
                    statement
                        .executeQuery(
                            "SELECT observedAt, typeof(observedAt) FROM communityOutbox LIMIT 1",
                        )
                        .use { rows ->
                            assertTrue(rows.next())
                            assertEquals(time.toString(), rows.getString(1))
                            assertEquals("text", rows.getString(2))
                        }
                }
            }
            driver = JdbcSqliteDriver(url)
            try {
                val reopened = source()
                assertEquals(catalog.size, reopened.getAllSightings().first().size)
                assertTrue(reopened.hasActiveSafari())
                assertEquals(7, reopened.communitySync.pendingWork().first().size)
                val remote = Remote()
                try {
                    reopened.communitySync.sync(remote)
                    fail<Unit>("Expected uncertain acknowledgement")
                } catch (_: IllegalStateException) {}
                assertEquals(7, remote.records.size)
                assertEquals(1, reopened.communitySync.pendingWork().first().size)
                driver.close()
                driver = JdbcSqliteDriver(url)
                val recovered = source()
                recovered.communitySync.sync(remote)
                assertEquals(7, remote.records.size, "Retry must use the same public ID")
                assertTrue(recovered.communitySync.pendingWork().first().isEmpty())
                assertEquals(listOf(0L, 7L), remote.requestedCursors)
                val cached = recovered.communitySync.cachedFeed().first()
                assertEquals(7, cached.size)
                assertTrue(
                    cached.all {
                        it.observedAt == time &&
                            it.receivedAt == Instant.fromEpochMilliseconds(99999)
                    },
                )
                driver.close()
                driver = JdbcSqliteDriver(url)
                assertEquals(cached, source().communitySync.cachedFeed().first())
                assertEquals(7, source().communitySync.refreshState().cursor)
            } finally {
                driver.close()
            }
        }

    @Test
    fun `invalid downloaded page does not advance cursor or partially cache`() =
        createGraph<TestGraph>().runTest {
            val sync = safari.safariDataSource.communitySync
            val transport =
                object : CommunityTransport {
                    override suspend fun publish(sighting: PublicSighting) = Unit

                    override suspend fun download(after: Long) =
                        CommunityPage(
                            listOf(
                                CommunityRecord(
                                    "one",
                                    1,
                                    "ZAF-KNP-MAM-077",
                                    Instant.fromEpochMilliseconds(1),
                                    0.0,
                                    0.0,
                                    Instant.fromEpochMilliseconds(2),
                                ),
                                CommunityRecord(
                                    "rhino",
                                    2,
                                    "ZAF-KNP-MAM-021",
                                    Instant.fromEpochMilliseconds(1),
                                    0.0,
                                    0.0,
                                    Instant.fromEpochMilliseconds(2),
                                ),
                            ),
                            2,
                            48.hours,
                        )
                }
            try {
                sync.sync(transport)
                fail<Unit>("Expected private species rejection")
            } catch (_: IllegalArgumentException) {}
            assertTrue(sync.cachedFeed().first().isEmpty())
            assertEquals(0, sync.refreshState().cursor)
        }

    @Test
    fun `Ktor client syncs against the local Ktor server with ISO timestamps`() =
        createGraph<TestGraph>().runTest {
            Assumptions.assumeTrue(
                System.getenv("COMMUNITY_HTTP_TEST") == "1",
            )
            val token = "a".repeat(43)
            val access =
                TesterAccess.fromCredentials(
                    listOf(
                        TesterCredential(
                            "fixture",
                            TesterAccess.tokenHash(token),
                        ),
                    ),
                )
            LocalCommunityServer(
                    File(directory, "http.sqlite").toPath(),
                    port = 0,
                    access = access,
                )
                .use { server ->
                    HttpCommunityTransport("http://127.0.0.1:${server.port}", "a".repeat(43)).use {
                        transport ->
                        val source = safari.safariDataSource
                        val observedAt =
                            Instant.fromEpochSeconds(
                                (Clock.System.now() - 1.hours).epochSeconds,
                                123_456_789,
                            )
                        val point = Waypoint(observedAt, -24.99, 31.59)
                        source.startSafari(point)
                        val lion =
                            safari.animalDataSource.loadAnimals().first {
                                it.isoId == "ZAF-KNP-MAM-077"
                            }
                        source.addSighting(Sighting(point.time, point.location, lion), "http-test")
                        source.communitySync.sync(transport)
                        assertTrue(source.communitySync.pendingWork().first().isEmpty())
                        val cached = source.communitySync.cachedFeed().first().single()
                        assertEquals(point.time, cached.observedAt)
                        assertTrue(cached.receivedAt > cached.observedAt)
                        assertNotNull(source.communitySync.refreshState().refreshedAt)
                        val same =
                            PublicSighting(
                                cached.id,
                                cached.speciesId,
                                cached.observedAt,
                                cached.latitude,
                                cached.longitude,
                            )
                        transport.publish(same)
                        assertEquals(1, transport.download(0).items.size)
                        assertTrue(transport.download(cached.sequence).items.isEmpty())
                    }
                }
        }

    @Test
    fun `demo logging never queues real outgoing work`() =
        createGraph<TestGraph>().runTest {
            val demo = DemoSafariState()
            val time = Instant.parse("2026-12-15T10:00:00Z")
            val animals = safari.animalDataSource.loadAnimals()
            val points = listOf(Waypoint(time, -24.99, 31.59))
            demo.load(DemoScenario.EMPTY_DRIVE, animals, points, time)
            demo.addSighting(
                Sighting(
                    time,
                    points.first().location,
                    animals.first { PublicSpecies.contains(it.isoId) },
                ),
            )
            assertTrue(safari.safariDataSource.communitySync.pendingWork().first().isEmpty())
            assertTrue(safari.safariDataSource.getAllSightings().first().isEmpty())
        }

    @Test
    fun `failed outbox insertion rolls back local save and failed cache insertion rolls back page`() =
        createGraph<TestGraph>().runTest {
            val url = "jdbc:sqlite:${File(directory, "atomic.sqlite").absolutePath}"
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            fun source() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> driver },
                    safari.animalDataSource,
                    lazy { Clock.System },
                    scope.backgroundScope,
                )
            val initial = source()
            val point = Waypoint(Instant.parse("2026-12-15T10:00:00Z"), -24.99, 31.59)
            initial.startSafari(point)
            val lion = safari.animalDataSource.loadAnimals().first { it.isoId == "ZAF-KNP-MAM-077" }
            driver.execute(
                null,
                "CREATE TRIGGER reject_queue BEFORE INSERT ON communityOutbox BEGIN SELECT RAISE(ABORT, 'disk write failure'); END",
                0,
            )
            try {
                initial.addSighting(Sighting(point.time, point.location, lion), "atomic-save")
                fail<Unit>("Expected outbox storage failure")
            } catch (_: SQLException) {}
            driver.close()
            driver = JdbcSqliteDriver(url)
            try {
                val recovered = source()
                assertFalse(recovered.isSightingSaved("atomic-save"))
                DriverManager.getConnection(url).use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT count(*) FROM sightingPublicIdentity").use {
                            rows ->
                            assertTrue(rows.next())
                            assertEquals(
                                0,
                                rows.getInt(1),
                                "Failed outbox insertion must also roll back ownership",
                            )
                        }
                    }
                }
                assertTrue(recovered.getAllSightings().first().isEmpty())
                driver.execute(null, "DROP TRIGGER reject_queue", 0)
                recovered.addSighting(Sighting(point.time, point.location, lion), "atomic-save")
                assertEquals(1, recovered.communitySync.pendingWork().first().size)
                driver.execute(
                    null,
                    "CREATE TRIGGER reject_second BEFORE INSERT ON communitySighting WHEN NEW.sequence = 2 BEGIN SELECT RAISE(ABORT, 'disk write failure'); END",
                    0,
                )
                val transport =
                    object : CommunityTransport {
                        override suspend fun publish(sighting: PublicSighting) = Unit

                        override suspend fun download(after: Long) =
                            CommunityPage(
                                (1L..2L).map {
                                    CommunityRecord(
                                        "public-$it",
                                        it,
                                        lion.isoId,
                                        Instant.fromEpochMilliseconds(1),
                                        0.0,
                                        0.0,
                                        Instant.fromEpochMilliseconds(2),
                                    )
                                },
                                2,
                                48.hours,
                            )
                    }
                try {
                    recovered.communitySync.sync(transport)
                    fail<Unit>("Expected cache storage failure")
                } catch (_: SQLException) {}
                driver.close()
                driver = JdbcSqliteDriver(url)
                assertTrue(source().communitySync.cachedFeed().first().isEmpty())
                assertEquals(0, source().communitySync.refreshState().cursor)
            } finally {
                driver.close()
            }
        }

    @Test
    fun `cached feed orders ISO timestamps by instant across fractional precision`() =
        createGraph<TestGraph>().runTest {
            val base = Instant.parse("2026-12-17T10:00:00Z")
            val fraction = Instant.parse("2026-12-17T10:00:00.100Z")
            val nanos = Instant.parse("2026-12-17T10:00:00.000000001Z")
            val received = Instant.parse("2026-12-18T12:00:00Z")
            val sync = safari.safariDataSource.communitySync
            val transport =
                object : CommunityTransport {
                    override suspend fun publish(sighting: PublicSighting) = Unit

                    override suspend fun download(after: Long) =
                        CommunityPage(
                            listOf(base, fraction, nanos).mapIndexed { index, instant ->
                                CommunityRecord(
                                    "time-$index",
                                    index + 1L,
                                    "ZAF-KNP-MAM-077",
                                    instant,
                                    0.0,
                                    0.0,
                                    received,
                                )
                            },
                            3,
                            48.hours,
                        )
                }
            sync.sync(transport)
            assertEquals(
                listOf(fraction, nanos, base),
                sync.cachedFeed().first().map { it.observedAt },
            )
        }

    @Test
    fun `rejected and rate limited requests stop the pass and keep outgoing work`() =
        createGraph<TestGraph>().runTest {
            val source = safari.safariDataSource
            val point = Waypoint(Instant.parse("2026-12-18T10:00:00Z"), -24.9, 31.5)
            source.startSafari(point)
            val animal =
                safari.animalDataSource.loadAnimals().first { PublicSpecies.contains(it.isoId) }
            repeat(2) {
                source.addSighting(Sighting(point.time, point.location, animal), "limited-$it")
            }
            for (failure in
                listOf(
                    CommunityUnauthorizedException(),
                    CommunityRateLimitedException(point.time),
                )) {
                var attempts = 0
                var downloads = 0
                val transport =
                    object : CommunityTransport {
                        override suspend fun publish(sighting: PublicSighting) {
                            attempts++
                            throw failure
                        }

                        override suspend fun download(after: Long): CommunityPage {
                            downloads++
                            error("Should not download after rejection")
                        }
                    }
                try {
                    source.communitySync.sync(transport)
                    fail<Unit>("Expected protected request failure")
                } catch (error: Exception) {
                    assertSame(failure, error)
                }
                assertEquals(1, attempts)
                assertEquals(0, downloads)
                assertEquals(2, source.communitySync.pendingWork().first().size)
            }
        }

    @Test
    fun `status counts the whole outbox and retains refresh information after reopen`() =
        createGraph<TestGraph>().runTest {
            val url = "jdbc:sqlite:${File(directory, "status.sqlite")}"
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            fun source() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> driver },
                    safari.animalDataSource,
                    lazy { Clock.System },
                    scope.backgroundScope,
                )
            try {
                val first = source()
                val time = Instant.parse("2026-12-19T10:00:00Z")
                val point = Waypoint(time, -24.99, 31.59)
                first.startSafari(point)
                val animals = safari.animalDataSource.loadAnimals()
                val lion = animals.first { it.isoId == "ZAF-KNP-MAM-077" }
                repeat(105) {
                    first.addSighting(Sighting(time, point.location, lion), "status-$it")
                }
                first.addSighting(
                    Sighting(time, point.location, animals.first { it.isoId == "ZAF-KNP-MAM-021" }),
                    "personal",
                )
                assertEquals(100, first.communitySync.pendingWork().first().size)
                assertEquals(105L, first.communitySync.pendingCount().first())
                assertNull(first.communitySync.lastRefresh().first())
                val remote = Remote().apply { loseAcknowledgement = false }
                first.communitySync.sync(remote)
                assertEquals(5L, first.communitySync.pendingCount().first())
                val refreshed = first.communitySync.lastRefresh().first()
                assertNotNull(refreshed)
                driver.close()
                driver = JdbcSqliteDriver(url)
                val reopened = source()
                assertEquals(5L, reopened.communitySync.pendingCount().first())
                assertEquals(refreshed, reopened.communitySync.lastRefresh().first())
                reopened.communitySync.sync(remote)
                assertEquals(0L, reopened.communitySync.pendingCount().first())
            } finally {
                driver.close()
            }
        }
}
