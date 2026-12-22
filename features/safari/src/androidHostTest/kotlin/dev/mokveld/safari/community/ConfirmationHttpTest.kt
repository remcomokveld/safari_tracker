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
import dev.mokveld.safari.server.*
import dev.zacsweers.metro.createGraph
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ConfirmationHttpTest {
    @TempDir lateinit var directory: File

    @Test
    fun `two independent stores exchange seen and not-found reports over real HTTP and retain them offline`() =
        createGraph<TestGraph>().runTest {
            Assumptions.assumeTrue(
                System.getenv("COMMUNITY_HTTP_TEST") == "1",
            )
            val token = "a".repeat(43)
            val observerToken = "b".repeat(43)
            val access =
                TesterAccess.fromCredentials(
                    listOf(
                        TesterCredential("author", TesterAccess.tokenHash(token)),
                        TesterCredential("observer", TesterAccess.tokenHash(observerToken)),
                    ),
                )
            val authorUrl = "jdbc:sqlite:${File(directory, "author.sqlite").absolutePath}"
            val observerUrl = "jdbc:sqlite:${File(directory, "observer.sqlite").absolutePath}"
            var authorDriver = JdbcSqliteDriver(authorUrl)
            var observerDriver = JdbcSqliteDriver(observerUrl)
            SafariDatabase.Schema.awaitCreate(authorDriver)
            SafariDatabase.Schema.awaitCreate(observerDriver)
            fun author() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> authorDriver },
                    safari.animalDataSource,
                    lazy { Clock.System },
                    scope.backgroundScope,
                )
            fun observer() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> observerDriver },
                    safari.animalDataSource,
                    lazy { Clock.System },
                    scope.backgroundScope,
                )
            var a = author()
            var b = observer()
            val at = Clock.System.now() - 10.minutes
            val waypoint = Waypoint(at, -24.99, 31.59)
            a.startSafari(waypoint)
            val lion = safari.animalDataSource.loadAnimals().first { it.isoId == "ZAF-KNP-MAM-077" }
            a.addSighting(Sighting(at, waypoint.location, lion), "fixture-sighting")
            LocalCommunityServer(
                    File(directory, "server.sqlite").toPath(),
                    port = 0,
                    access = access,
                )
                .use { server ->
                    HttpCommunityTransport("http://127.0.0.1:${server.port}", token).use { http ->
                        HttpCommunityTransport("http://127.0.0.1:${server.port}", observerToken)
                            .use { observerHttp ->
                                a.communitySync.sync(http)
                                b.communitySync.sync(observerHttp)
                                val authorMarker = a.getMapSightings().first().single()
                                val observerMarker = b.getMapSightings().first().single()
                                val publicId =
                                    checkNotNull(
                                        b.confirmations.publicIdentity(
                                            checkNotNull(observerMarker.id),
                                        ),
                                    )
                                assertEquals(
                                    publicId,
                                    a.confirmations.publicIdentity(checkNotNull(authorMarker.id)),
                                )
                                a.confirmations.record(
                                    publicId,
                                    ConfirmationKind.Seen,
                                    at + 1.minutes,
                                )
                                authorDriver.close()
                                authorDriver = JdbcSqliteDriver(authorUrl)
                                a = author()
                                a.confirmations.sync(http)
                                b.confirmations.sync(observerHttp)
                                assertEquals(
                                    at + 1.minutes,
                                    b.confirmations.summary(publicId).first().lastSeen,
                                )
                                b.confirmations.record(
                                    publicId,
                                    ConfirmationKind.NotFound,
                                    at + 2.minutes,
                                )
                                b.confirmations.sync(observerHttp)
                                a.confirmations.sync(http)
                                assertEquals(1, a.getMapSightings().first().size)
                                assertEquals(at, a.getMapSightings().first().single().time)
                                authorDriver.close()
                                observerDriver.close()
                                authorDriver = JdbcSqliteDriver(authorUrl)
                                observerDriver = JdbcSqliteDriver(observerUrl)
                                a = author()
                                b = observer()
                                for (source in listOf(a, b)) {
                                    val summary = source.confirmations.summary(publicId).first()
                                    assertEquals(at + 1.minutes, summary.lastSeen)
                                    assertEquals(at + 2.minutes, summary.lastNotFound)
                                    assertNull(summary.pending)
                                    assertEquals(0L, source.communitySync.pendingCount().first())
                                    assertEquals(1, source.getMapSightings().first().size)
                                }
                            }
                    }
                }
            authorDriver.close()
            observerDriver.close()
        }
}
