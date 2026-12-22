package dev.mokveld.safari.data

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.local.*
import dev.mokveld.safari.offline.dueReplayPoints
import dev.zacsweers.metro.createGraph
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DevelopmentReplayPersistenceTest {
    @TempDir lateinit var directory: File

    @Test
    fun `normal journal replay resumes without duplicate fixes and retains normal public outbox behavior`() =
        createGraph<TestGraph>().runTest {
            // The normal schema, not a demo database.
            val url = "jdbc:sqlite:${File(directory, "safari.sqlite")}"
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            val started = Instant.parse("2026-12-18T10:00:00Z")
            val clock =
                object : Clock {
                    override fun now() = started
                }
            fun source() =
                SafariDataSource(
                    SqlDriverFactory { _, name ->
                        assertEquals("safari", name)
                        driver
                    },
                    safari.animalDataSource,
                    lazy { clock },
                    scope.backgroundScope,
                )
            val route = safari.exampleRouteDataSource.loadWaypoints()
            assertEquals(5.hours, route.last().time - route.first().time)
            val normal = source()
            normal.startSafari(Waypoint(started, route.first().location))
            val session = normal.getActiveSessionStream().first()!!
            val due = dueReplayPoints(route, session.startTime, started + 10.minutes, started)
            assertTrue(due.isNotEmpty())
            due.forEach { normal.addWaypoint(it) }
            val before = normal.getWaypoints(session.id).first()
            driver.close()
            driver = JdbcSqliteDriver(url)
            try {
                val recovered = source()
                assertEquals(session, recovered.getActiveSessionStream().first())
                val tail = recovered.getLastWaypoint(session.id)
                val remaining =
                    dueReplayPoints(route, session.startTime, started + 20.minutes, tail.time)
                remaining.forEach {
                    recovered.addWaypoint(it)
                    recovered.addWaypoint(it)
                }
                val points = recovered.getWaypoints(session.id).first()
                assertEquals(points.size, points.map { it.time }.distinct().size)
                assertEquals(before, points.take(before.size))
                val catalogue = safari.animalDataSource.loadAnimals()
                val public = catalogue.first { it.isoId == "ZAF-KNP-MAM-070" }
                val personal = catalogue.first {
                    it.isoId.contains("RHINO", true) ||
                        it.commonName.contains("rhinoceros", true) ||
                        it.commonName.contains("rhino", true)
                }
                for (animal in listOf(public, personal)) {
                    val observation = Sighting(points.last().time, points.last().location, animal)
                    recovered.addSighting(observation, animal.isoId)
                    recovered.addSighting(observation, animal.isoId)
                }
                assertEquals(2, recovered.getAllSightings().first().size)
                assertEquals(1, recovered.communitySync.pendingWork().first().size)
            } finally {
                driver.close()
            }
        }
}
