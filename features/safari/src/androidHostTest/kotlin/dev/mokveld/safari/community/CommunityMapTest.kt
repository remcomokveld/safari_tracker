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
import dev.mokveld.safari.map.SightingRange
import dev.mokveld.safari.map.filterSightings
import dev.zacsweers.metro.createGraph
import inc.dna.coroutines.test.runTest as runCoroutineTest
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class CommunityMapTest {
    @TempDir lateinit var directory: File
    private val observed = Instant.parse("2026-12-19T10:00:00.123456789Z")
    private val point
        get() = Waypoint(observed, -24.99, 31.59)

    private class Remote : CommunityTransport {
        val records = linkedMapOf<String, PublicSighting>()
        var loseAck = true

        override suspend fun publish(sighting: PublicSighting) {
            val prior = records.putIfAbsent(sighting.id, sighting)
            check(prior == null || prior == sighting)
            if (loseAck) {
                loseAck = false
                error("Lost acknowledgement")
            }
        }

        override suspend fun download(after: Long): CommunityPage {
            val rows =
                records.values
                    .mapIndexed { index, s ->
                        CommunityRecord(
                            s.id,
                            index + 1L,
                            s.speciesId,
                            s.observedAt,
                            s.latitude,
                            s.longitude,
                            s.observedAt + 24.hours,
                        )
                    }
                    .filter { it.sequence > after }
            return CommunityPage(rows, rows.lastOrNull()?.sequence ?: after, 48.hours)
        }
    }

    @Test
    fun `two stores retain distinct equal observations without author duplicates through uncertain ack and reopen`() =
        createGraph<TestGraph>().runTest {
            val animals = safari.animalDataSource
            val public = animals.loadAnimals().first { PublicSpecies.contains(it.isoId) }
            val personal = animals.loadAnimals().first { it.isoId == "ZAF-KNP-MAM-021" }
            val urls = listOf("a", "b").map { "jdbc:sqlite:${File(directory, "$it.sqlite")}" }
            var a = JdbcSqliteDriver(urls[0])
            var b = JdbcSqliteDriver(urls[1])
            SafariDatabase.Schema.awaitCreate(a)
            SafariDatabase.Schema.awaitCreate(b)
            fun source(d: JdbcSqliteDriver) =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> d },
                    animals,
                    lazy { Clock.System },
                    scope.backgroundScope,
                )
            try {
                // Create a gap: hidden rowids would be renumbered by VACUUM without an explicit PK.
                a.execute(
                    null,
                    "INSERT INTO sighting(safariId,time,location,animalId,operationId) VALUES ('temporary', '$observed', '-24.99:31.59', 'UNKNOWN', 'temporary')",
                    0,
                )
                val author = source(a)
                val visitor = source(b)
                author.startSafari(point)
                author.addSighting(Sighting(observed, point.location, public), "one")
                author.addSighting(Sighting(observed, point.location, public), "two")
                author.addSighting(Sighting(observed, point.location, public), "two")
                author.addSighting(Sighting(observed, point.location, personal), "private")
                a.execute(null, "DELETE FROM sighting WHERE operationId = 'temporary'", 0)
                val before = author.getMapSightings().first()
                assertEquals(3, before.size)
                assertEquals(3, before.map { it.id }.toSet().size)
                val remote = Remote()
                assertThrows(IllegalStateException::class.java) {
                    runCoroutineTest { author.communitySync.sync(remote) }
                }
                assertEquals(3, author.getMapSightings().first().size)
                a.close()
                a = JdbcSqliteDriver(urls[0])
                source(a).communitySync.sync(remote)
                visitor.communitySync.sync(remote)
                assertEquals(2, remote.records.size)
                assertEquals(3, source(a).getMapSightings().first().size)
                assertTrue(source(a).communitySync.pendingWork().first().isEmpty())
                val received = visitor.getMapSightings().first()
                assertEquals(2, received.size)
                assertEquals(2, received.map { it.id }.toSet().size)
                assertTrue(received.all { it.animal == public && it.time == observed })
                assertTrue(
                    filterSightings(received, SightingRange.RECENT, observed + 24.hours, 48.hours)
                        .isEmpty(),
                )
                b.close()
                b = JdbcSqliteDriver(urls[1])
                a.close()
                a = JdbcSqliteDriver(urls[0])
                a.execute(null, "VACUUM", 0)
                b.execute(null, "VACUUM", 0)
                assertEquals(received, source(b).getMapSightings().first())
                assertEquals(before, source(a).getMapSightings().first())
            } finally {
                a.close()
                b.close()
            }
        }

    @Test
    fun `unknown catalogue IDs and private cached observations stay off the community map`() =
        createGraph<TestGraph>().runTest {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            SafariDatabase.Schema.awaitCreate(driver)
            try {
                val species =
                    safari.animalDataSource
                        .loadAnimals()
                        .first { PublicSpecies.contains(it.isoId) }
                        .isoId
                driver.execute(
                    null,
                    "INSERT INTO sighting(safariId,time,location,animalId) VALUES ('test', '$observed', '-24.99:31.59', 'UNKNOWN')",
                    0,
                )
                for ((index, id) in listOf(species, "UNKNOWN", "ZAF-KNP-MAM-021").withIndex()) {
                    driver.execute(
                        null,
                        "INSERT INTO communitySighting VALUES ('cached-$index', ${index + 1}, '$id', '$observed', -24.99, 31.59, '$observed')",
                        0,
                    )
                }
                val source =
                    SafariDataSource(
                        SqlDriverFactory { _, _ -> driver },
                        safari.animalDataSource,
                        lazy { Clock.System },
                        scope.backgroundScope,
                    )
                assertEquals(species, source.getMapSightings().first().single().animal.isoId)
                assertTrue(source.getAllSightings().first().isEmpty())
            } finally {
                driver.close()
            }
        }
}
