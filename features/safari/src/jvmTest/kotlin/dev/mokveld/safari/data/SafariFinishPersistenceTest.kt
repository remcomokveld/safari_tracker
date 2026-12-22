package dev.mokveld.safari.data

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.runJvmTest
import java.io.File
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class SafariFinishPersistenceTest {
    @TempDir lateinit var directory: File

    @Test
    fun `confirmed finish survives reopen and stale actions cannot finish another safari`() =
        runJvmTest {
            val url = "jdbc:sqlite:${File(directory, "safari.sqlite")}"
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            val clock =
                object : Clock {
                    override fun now() = Instant.parse("2026-12-18T10:00:00Z")
                }
            fun source() =
                SafariDataSource(
                    SqlDriverFactory { _, _ -> driver },
                    animalDataSource,
                    lazy { clock },
                    scope.backgroundScope,
                )
            val point = Waypoint(clock.now(), -25.0, 31.5)
            var normal = source()
            val first = normal.startSafari(point)
            assertFalse(normal.finishActiveSafari(SafariId("unrelated-notification")))
            assertEquals(first, normal.getActiveSessionStream().first()?.id)
            driver.close()

            driver = JdbcSqliteDriver(url)
            try {
                normal = source()
                assertEquals(first, normal.getActiveSessionStream().first()?.id)
                assertTrue(normal.finishActiveSafari(first))
                assertFalse(normal.finishActiveSafari(first))
                assertNull(normal.getActiveSessionStream().first())
                val second = normal.startSafari(point)
                assertNotEquals(first, second)
                assertFalse(normal.finishActiveSafari(first))
                assertEquals(second, normal.getActiveSessionStream().first()?.id)
                assertEquals(1, normal.getWaypoints(first).first().size)
                assertEquals(1, normal.getWaypoints(second).first().size)
            } finally {
                driver.close()
            }
        }
}
