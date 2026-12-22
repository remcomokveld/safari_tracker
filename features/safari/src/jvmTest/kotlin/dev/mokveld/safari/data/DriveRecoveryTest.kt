package dev.mokveld.safari.data

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.runJvmTest
import java.io.File
import java.sql.DriverManager
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DriveRecoveryTest {
    @TempDir lateinit var directory: File

    @Test
    fun `reopened database recovers active drive points and deduplicates interrupted sighting submission`() =
        runJvmTest {
            val file = File(directory, "drive.sqlite")
            val animals = animalDataSource
            val firstDriver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
            SafariDatabase.Schema.awaitCreate(firstDriver)
            val first =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> firstDriver },
                    animals,
                    lazy { Clock.System },
                    scope,
                )
            val time = Instant.parse("2026-12-15T10:00:00Z")
            val start = Waypoint(time, -24.99, 31.59)
            val id = first.startSafari(start)
            val next = Waypoint(time + 1.minutes, -24.98, 31.60)
            first.addWaypoint(next)
            first.addWaypoint(next)
            val sighting =
                Sighting(
                    next.time,
                    next.location,
                    animals.loadAnimals().first(),
                    photo = SightingPhoto("photo-123", "image/jpeg"),
                )
            first.addSighting(sighting, "interrupted-draft")
            firstDriver.close()
            DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}").use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("SELECT count(*) FROM waypoint").use { rows ->
                        assertTrue(rows.next())
                        assertEquals(2, rows.getInt(1), "Retry must not duplicate a recorded fix")
                    }
                }
            }

            val secondDriver = JdbcSqliteDriver("jdbc:sqlite:${file.absolutePath}")
            try {
                val second =
                    SafariDataSource(
                        SqlDriverFactory { _, _ -> secondDriver },
                        animals,
                        lazy { Clock.System },
                        scope,
                    )
                assertTrue(second.hasActiveSafari())
                assertEquals(id, second.getActiveSessionStream().first()?.id)
                assertEquals(2, second.getWaypoints(id).first().size)
                assertTrue(second.isSightingSaved("interrupted-draft"))
                second.addSighting(sighting, "interrupted-draft")
                assertEquals(listOf(sighting), second.getAllSightings().first())
            } finally {
                secondDriver.close()
            }
        }
}
