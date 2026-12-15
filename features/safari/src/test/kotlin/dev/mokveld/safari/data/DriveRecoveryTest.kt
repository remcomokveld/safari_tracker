package dev.mokveld.safari.data

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.async.coroutines.awaitMigrate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.zacsweers.metro.createGraph
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DriveRecoveryTest {
    @TempDir lateinit var directory: File

    @Test
    fun `reopened database recovers active drive points and deduplicates interrupted sighting submission`() =
        createGraph<TestGraph>().runTest {
            val file = File(directory, "drive.sqlite")
            val animals = safari.animalDataSource
            val firstDriver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
            SafariDatabase.Schema.awaitCreate(firstDriver)
            val first = SafariDataSource(SqlDriverFactory { _, _ -> firstDriver }, animals, lazy { Clock.System }, scope.backgroundScope)
            val time = Instant.parse("2026-12-15T10:00:00Z")
            val start = Waypoint(time, -24.99, 31.59)
            val id = first.startSafari(start)
            val next = Waypoint(time + 1.minutes, -24.98, 31.60)
            first.addWaypoint(next)
            first.addWaypoint(next)
            val sighting = Sighting(next.time, next.location, animals.loadAnimals().first())
            first.addSighting(sighting, "interrupted-draft")
            firstDriver.close()
            java.sql.DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT count(*) FROM waypoint").use { rows ->
                        assertTrue(rows.next())
                        assertEquals(2, rows.getInt(1), "Retry must not duplicate a recorded fix")
                    }
                }
            }

            val secondDriver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
            try {
                val second = SafariDataSource(SqlDriverFactory { _, _ -> secondDriver }, animals, lazy { Clock.System }, scope.backgroundScope)
                assertTrue(second.hasActiveSafari())
                assertEquals(id, second.getActiveSessionStream().first()?.id)
                assertEquals(2, second.getWaypoints(id).first().size)
                assertTrue(second.isSightingSaved("interrupted-draft"))
                second.addSighting(sighting, "interrupted-draft")
                assertEquals(listOf(sighting), second.getAllSightings().first())
            } finally { secondDriver.close() }
        }

    @Test
    fun `migration preserves existing sightings including records without operation IDs`() =
        createGraph<TestGraph>().runTest {
            val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
            try {
                driver.execute(null, "CREATE TABLE sighting (safariId TEXT NOT NULL, time TEXT NOT NULL, location TEXT NOT NULL, animalId TEXT NOT NULL)", 0)
                repeat(2) {
                    driver.execute(null, "INSERT INTO sighting VALUES ('drive', '2026-12-15T10:00:00Z', '-24.99:31.59', 'ZAF-KNP-MAM-070')", 0)
                }
                SafariDatabase.Schema.awaitMigrate(driver, 1, 2)
                val source = SafariDataSource(SqlDriverFactory { _, _ -> driver }, safari.animalDataSource, lazy { Clock.System }, scope.backgroundScope)
                val sightings = source.getAllSightings().first()
                assertEquals(2, sightings.size)
                assertTrue(sightings.all { it.animal.commonName == "Leopard" })
            } finally { driver.close() }
        }

    @Test
    fun `legacy duplicate fixes remain stored but are returned once after indexing`() =
        createGraph<TestGraph>().runTest {
            val file = File(directory, "legacy.sqlite")
            val url = "jdbc:sqlite:${file.absolutePath}"
            val driver = JdbcSqliteDriver(url)
            try {
                driver.execute(null, "CREATE TABLE waypoint (time TEXT NOT NULL, safariId TEXT NOT NULL, location TEXT NOT NULL)", 0)
                repeat(2) { driver.execute(null, "INSERT INTO waypoint VALUES ('2026-12-15T10:00:00Z', 'drive', '-24.99:31.59')", 0) }
                SafariDatabase.Schema.awaitMigrate(driver, 2, 3)
                val source = SafariDataSource(SqlDriverFactory { _, _ -> driver }, safari.animalDataSource, lazy { Clock.System }, scope.backgroundScope)
                assertEquals(1, source.getWaypoints(dev.mokveld.safari.SafariId("drive")).first().size)
                java.sql.DriverManager.getConnection(url).use { connection ->
                    connection.createStatement().use { statement ->
                        statement.executeQuery("SELECT count(*) FROM waypoint").use { rows ->
                            assertTrue(rows.next())
                            assertEquals(2, rows.getInt(1), "Migration must preserve stored history")
                        }
                    }
                }
            } finally { driver.close() }
        }

}
