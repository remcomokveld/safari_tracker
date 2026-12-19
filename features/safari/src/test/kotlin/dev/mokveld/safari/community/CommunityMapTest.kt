package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.async.coroutines.awaitMigrate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.data.runTest
import dev.mokveld.safari.map.SightingRange
import dev.mokveld.safari.map.filterSightings
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration.Companion.hours

class CommunityMapTest {
    @TempDir lateinit var directory: File
    private val observed = Instant.parse("2026-12-19T10:00:00.123456789Z")
    private val point get() = Waypoint(observed, -24.99, 31.59)
    private class Remote : CommunityTransport {
        val records = linkedMapOf<String, PublicSighting>()
        var loseAck = true
        override suspend fun publish(sighting: PublicSighting) {
            val prior = records.putIfAbsent(sighting.id, sighting)
            check(prior == null || prior == sighting)
            if (loseAck) { loseAck = false; error("Lost acknowledgement") }
        }
        override suspend fun download(after: Long): CommunityPage {
            val rows = records.values.mapIndexed { index, s ->
                CommunityRecord(s.id, index + 1L, s.speciesId, s.observedAt, s.latitude, s.longitude, s.observedAt + 24.hours)
            }.filter { it.sequence > after }
            return CommunityPage(rows, rows.lastOrNull()?.sequence ?: after)
        }
    }

    @Test fun `two stores retain distinct equal observations without author duplicates through uncertain ack and reopen`() = createGraph<TestGraph>().runTest {
        val animals = safari.animalDataSource
        val public = animals.loadAnimals().first { PublicSpecies.contains(it.isoId) }
        val personal = animals.loadAnimals().first { it.isoId == "ZAF-KNP-MAM-021" }
        val urls = listOf("a", "b").map { "jdbc:sqlite:${File(directory, "$it.sqlite")}" }
        var a = JdbcSqliteDriver(urls[0]); var b = JdbcSqliteDriver(urls[1])
        SafariDatabase.Schema.awaitCreate(a); SafariDatabase.Schema.awaitCreate(b)
        fun source(d: JdbcSqliteDriver) = SafariDataSource(SqlDriverFactory { _, _ -> d }, animals, lazy { Clock.System }, scope.backgroundScope)
        try {
            // Create a gap: hidden rowids would be renumbered by VACUUM without an explicit PK.
            a.execute(null, "INSERT INTO sighting(safariId,time,location,animalId,operationId) VALUES ('temporary', '$observed', '-24.99:31.59', 'UNKNOWN', 'temporary')", 0)
            val author = source(a); val visitor = source(b)
            author.startSafari(point)
            author.addSighting(Sighting(observed, point.location, public), "one")
            author.addSighting(Sighting(observed, point.location, public), "two")
            author.addSighting(Sighting(observed, point.location, public), "two")
            author.addSighting(Sighting(observed, point.location, personal), "private")
            a.execute(null, "DELETE FROM sighting WHERE operationId = 'temporary'", 0)
            val before = author.getMapSightings().first()
            assertEquals(3, before.size); assertEquals(3, before.map { it.id }.toSet().size)
            val remote = Remote()
            assertThrows(IllegalStateException::class.java) { kotlinx.coroutines.test.runTest { author.communitySync.sync(remote) } }
            assertEquals(3, author.getMapSightings().first().size)
            a.close(); a = JdbcSqliteDriver(urls[0])
            source(a).communitySync.sync(remote); visitor.communitySync.sync(remote)
            assertEquals(2, remote.records.size)
            assertEquals(3, source(a).getMapSightings().first().size)
            assertTrue(source(a).communitySync.pendingWork().first().isEmpty())
            val received = visitor.getMapSightings().first()
            assertEquals(2, received.size); assertEquals(2, received.map { it.id }.toSet().size)
            assertTrue(received.all { it.animal == public && it.time == observed })
            assertTrue(filterSightings(received, SightingRange.RECENT, observed + 24.hours).isEmpty())
            b.close(); b = JdbcSqliteDriver(urls[1]); a.close(); a = JdbcSqliteDriver(urls[0])
            a.execute(null, "VACUUM", 0); b.execute(null, "VACUUM", 0)
            assertEquals(received, source(b).getMapSightings().first())
            assertEquals(before, source(a).getMapSightings().first())
        } finally { a.close(); b.close() }
    }

    @Test fun `v4 migration recovers only unique pending links and leaves unknown or private cache rows off the map`() = createGraph<TestGraph>().runTest {
        val driver = JdbcSqliteDriver("jdbc:sqlite:${File(directory, "legacy.sqlite")}")
        SafariDatabase.Schema.awaitCreate(driver)
        fun sql(s: String) = driver.execute(null, s, 0)
        try {
            sql("DROP TABLE sightingPublicIdentity")
            sql("DROP TABLE sighting")
            sql("CREATE TABLE sighting(safariId TEXT NOT NULL, time TEXT NOT NULL, location TEXT NOT NULL, animalId TEXT NOT NULL, operationId TEXT)")
            sql("CREATE UNIQUE INDEX sighting_operation_id ON sighting(operationId)")
            sql("INSERT INTO safariSession VALUES ('old', '$observed', NULL)")
            val species = safari.animalDataSource.loadAnimals().first { PublicSpecies.contains(it.isoId) }.isoId
            for ((id, time) in listOf("unique" to observed, "ambiguous1" to observed + 1.hours, "ambiguous2" to observed + 1.hours)) {
                sql("INSERT INTO sighting VALUES ('old', '$time', '-24.99:31.59', '$species', '$id')")
            }
            sql("INSERT INTO communityOutbox VALUES ('owned', '$species', '$observed', -24.99, 31.59)")
            sql("INSERT INTO communityOutbox VALUES ('ambiguous', '$species', '${observed + 1.hours}', -24.99, 31.59)")
            sql("INSERT INTO communitySighting VALUES ('owned', 1, '$species', '$observed', -24.99, 31.59, '$observed')")
            sql("INSERT INTO communitySighting VALUES ('ambiguous', 2, '$species', '${observed + 1.hours}', -24.99, 31.59, '$observed')")
            sql("INSERT INTO communitySighting VALUES ('private', 3, 'ZAF-KNP-MAM-021', '$observed', -24.99, 31.59, '$observed')")
            sql("INSERT INTO communitySighting VALUES ('unknown', 4, 'UNKNOWN', '$observed', -24.99, 31.59, '$observed')")
            sql("INSERT INTO sighting VALUES ('old', '$observed', '-24.99:31.59', 'UNKNOWN', 'unknown-local')")
            SafariDatabase.Schema.awaitMigrate(driver, 4, 5)
            val source = SafariDataSource(SqlDriverFactory { _, _ -> driver }, safari.animalDataSource, lazy { Clock.System }, scope.backgroundScope)
            val rows = source.getMapSightings().first()
            assertEquals(4, rows.size)
            sql("VACUUM")
            assertEquals(rows, source.getMapSightings().first())
            assertFalse(rows.any { it.id == "public:owned" })
            assertTrue(rows.any { it.id == "public:ambiguous" })
            assertEquals(3, source.getAllSightings().first().size)
            assertEquals(2, source.communitySync.pendingWork().first().size)
        } finally { driver.close() }
    }
    @Test fun `legacy ambiguity beyond upload batch never establishes ownership`() = createGraph<TestGraph>().runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SafariDatabase.Schema.awaitCreate(driver)
        try {
            val species = safari.animalDataSource.loadAnimals().first { PublicSpecies.contains(it.isoId) }.isoId
            driver.execute(null, "INSERT INTO sighting(safariId,time,location,animalId) VALUES ('old', '$observed', '-24.99:31.59', '$species')", 0)
            repeat(102) { i ->
                val time = if (i == 0 || i == 101) observed else observed + 1.hours
                driver.execute(null, "INSERT INTO communityOutbox VALUES ('outgoing-$i', '$species', '$time', -24.99, 31.59)", 0)
            }
            driver.execute(null, "INSERT INTO communitySighting VALUES ('outgoing-0', 1, '$species', '$observed', -24.99, 31.59, '$observed')", 0)
            val source = SafariDataSource(SqlDriverFactory { _, _ -> driver }, safari.animalDataSource, lazy { Clock.System }, scope.backgroundScope)
            assertEquals(2, source.getMapSightings().first().size)
        } finally { driver.close() }
    }

}
