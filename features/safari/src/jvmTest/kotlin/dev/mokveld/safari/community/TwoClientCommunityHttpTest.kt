package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.map.SightingRange
import dev.mokveld.safari.map.filterSightings
import dev.mokveld.safari.runJvmTest
import dev.mokveld.safari.server.LocalCommunityServer
import dev.mokveld.safari.server.TesterAccess
import dev.mokveld.safari.server.TesterCredential
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Real loopback HTTP and independent files model two installations, not Android scheduling. */
class TwoClientCommunityHttpTest {
    @TempDir lateinit var directory: File

    @Test
    fun `two clients retain one marker per observation after uncertain upload retry and offline reopen`() =
        runJvmTest {
            assumeTrue(System.getenv("COMMUNITY_HTTP_TEST") == "1")
            val animals = animalDataSource
            val applicationScope = scope
            val catalogue = animals.loadAnimals()
            val lion = catalogue.first { it.isoId == "ZAF-KNP-MAM-077" }
            val rhino = catalogue.first { it.isoId == "ZAF-KNP-MAM-021" }
            val now = Clock.System.now()
            val recent = Waypoint(now - 10.minutes, -24.99, 31.59)
            val older = now - 3.hours

            class Installation(name: String) {
                private val url = "jdbc:sqlite:${File(directory, name).absolutePath}"
                private var driver: JdbcSqliteDriver? = null
                lateinit var source: SafariDataSource
                    private set

                suspend fun open(create: Boolean = false) {
                    check(driver == null)
                    driver = JdbcSqliteDriver(url)
                    if (create) SafariDatabase.Schema.awaitCreate(checkNotNull(driver))
                    source =
                        SafariDataSource(
                            SqlDriverFactory { _, _ -> checkNotNull(driver) },
                            animals,
                            lazy { Clock.System },
                            applicationScope,
                        )
                }

                fun close() {
                    driver?.close()
                    driver = null
                }
            }

            val author = Installation("author.sqlite")
            val observer = Installation("observer.sqlite")
            val authorToken = "a".repeat(43)
            val observerToken = "b".repeat(43)
            val access =
                TesterAccess.fromCredentials(
                    listOf(
                        TesterCredential("author", TesterAccess.tokenHash(authorToken)),
                        TesterCredential("observer", TesterAccess.tokenHash(observerToken)),
                    ),
                )
            var authorIds = emptySet<String>()
            var observerIds = emptySet<String>()
            try {
                author.open(create = true)
                observer.open(create = true)
                author.source.startSafari(recent)
                val localLion = Sighting(recent.time, recent.location, lion)
                author.source.addSighting(localLion, "author-offline-lion")
                author.source.addSighting(localLion, "author-offline-lion")
                author.source.addSighting(
                    Sighting(recent.time, recent.location, rhino),
                    "author-personal-rhino",
                )
                assertEquals(2, author.source.getMapSightings().first().size)
                assertEquals(1, author.source.communitySync.pendingWork().first().size)
                assertTrue(observer.source.getMapSightings().first().isEmpty())
                val authorBeforeUpload =
                    author.source.getMapSightings().first().map { checkNotNull(it.id) }.toSet()

                LocalCommunityServer(
                        File(directory, "server.sqlite").toPath(),
                        port = 0,
                        access = access,
                    )
                    .use { server ->
                        val endpoint = "http://127.0.0.1:${server.port}"
                        HttpCommunityTransport(endpoint, authorToken).use { authorHttp ->
                            HttpCommunityTransport(endpoint, observerToken).use { observerHttp ->
                                var acknowledgementLost = false
                                val interrupted =
                                    object : CommunityTransport {
                                        override suspend fun publish(sighting: PublicSighting) {
                                            authorHttp.publish(sighting)
                                            acknowledgementLost = true
                                            error("Connection lost after server commit")
                                        }

                                        override suspend fun download(after: Long) =
                                            authorHttp.download(after)
                                    }
                                try {
                                    author.source.communitySync.sync(interrupted)
                                    fail<Unit>("Expected lost acknowledgement")
                                } catch (_: IllegalStateException) {}
                                assertTrue(acknowledgementLost)
                                assertEquals(
                                    1,
                                    author.source.communitySync.pendingWork().first().size,
                                )
                                assertEquals(
                                    authorBeforeUpload,
                                    author.source
                                        .getMapSightings()
                                        .first()
                                        .map { checkNotNull(it.id) }
                                        .toSet(),
                                )

                                author.close()
                                observer.close()
                                author.open()
                                observer.open()
                                author.source.communitySync.sync(authorHttp)
                                observer.source.communitySync.sync(observerHttp)
                                assertTrue(
                                    author.source.communitySync.pendingWork().first().isEmpty(),
                                )
                                assertEquals(1, authorHttp.download(0).items.size)
                                assertEquals(
                                    authorBeforeUpload,
                                    author.source
                                        .getMapSightings()
                                        .first()
                                        .map { checkNotNull(it.id) }
                                        .toSet(),
                                )
                                assertEquals(
                                    lion.isoId,
                                    observer.source.getMapSightings().first().single().animal.isoId,
                                )

                                // Two separate observations can have identical animal, time and
                                // position.
                                observer.source.startSafari(recent)
                                observer.source.addSighting(
                                    Sighting(recent.time, recent.location, lion),
                                    "observer-own-lion",
                                )
                                observer.source.communitySync.sync(observerHttp)
                                author.source.communitySync.sync(authorHttp)
                                val authorAfter = author.source.getMapSightings().first()
                                val observerAfter = observer.source.getMapSightings().first()
                                assertEquals(2, authorAfter.count { it.animal.isoId == lion.isoId })
                                assertEquals(
                                    2,
                                    observerAfter.count { it.animal.isoId == lion.isoId },
                                )
                                assertEquals(
                                    2,
                                    observerAfter.map { checkNotNull(it.id) }.toSet().size,
                                )
                                assertEquals(
                                    1,
                                    authorAfter.count { it.animal.isoId == rhino.isoId },
                                )
                                assertTrue(observerAfter.none { it.animal.isoId == rhino.isoId })

                                author.source.addSighting(
                                    Sighting(older, recent.location, lion),
                                    "author-late-upload",
                                )
                                author.source.communitySync.sync(authorHttp)
                                observer.source.communitySync.sync(observerHttp)
                                val map = observer.source.getMapSightings().first()
                                assertEquals(3, map.size)
                                assertEquals(
                                    2,
                                    filterSightings(map, SightingRange.RECENT, now, 48.hours).size,
                                )
                                assertEquals(
                                    3,
                                    filterSightings(map, SightingRange.ALL, now, 48.hours).size,
                                )
                                assertTrue(map.any { it.time == older })
                                assertTrue(
                                    observer.source.communitySync
                                        .cachedFeed()
                                        .first()
                                        .single { it.observedAt == older }
                                        .receivedAt > older,
                                )
                                assertEquals(3, observerHttp.download(0).items.size)
                                assertTrue(
                                    observerHttp.download(0).items.none {
                                        it.speciesId == rhino.isoId
                                    },
                                )
                                assertTrue(
                                    author.source.communitySync.pendingWork().first().isEmpty(),
                                )
                                assertTrue(
                                    observer.source.communitySync.pendingWork().first().isEmpty(),
                                )
                                authorIds =
                                    author.source
                                        .getMapSightings()
                                        .first()
                                        .map { checkNotNull(it.id) }
                                        .toSet()
                                observerIds = map.map { checkNotNull(it.id) }.toSet()
                            }
                        }
                        author.close()
                        observer.close()
                    }

                // The server is stopped: final map reads must use only reopened local storage.
                author.open()
                observer.open()
                assertEquals(
                    authorIds,
                    author.source.getMapSightings().first().map { checkNotNull(it.id) }.toSet(),
                )
                assertEquals(
                    observerIds,
                    observer.source.getMapSightings().first().map { checkNotNull(it.id) }.toSet(),
                )
                assertEquals(4, author.source.getMapSightings().first().size)
                assertEquals(3, observer.source.getMapSightings().first().size)
                assertEquals(
                    2,
                    author.source.getAllSightings().first().count { it.animal.isoId == lion.isoId },
                )
                assertEquals(1, observer.source.getAllSightings().first().size)
            } finally {
                author.close()
                observer.close()
            }
        }
}
