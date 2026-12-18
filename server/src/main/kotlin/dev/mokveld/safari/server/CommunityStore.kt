package dev.mokveld.safari.server

import dev.mokveld.safari.community.CommunityPage
import dev.mokveld.safari.community.CommunityRecord
import dev.mokveld.safari.community.PublicSighting
import dev.mokveld.safari.community.PublicSpecies
import java.nio.file.Path
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Clock
import kotlin.time.Instant

/** Immutable public metadata only. Each operation opens and closes its own SQLite connection. */
class CommunityStore(path: Path, private val clock: Clock = Clock.System) {
    private val url = "jdbc:sqlite:${path.toAbsolutePath()}"

    init {
        Files.createDirectories(path.toAbsolutePath().parent)
        connection().use { db ->
            db.createStatement().use { it.execute("""
                CREATE TABLE IF NOT EXISTS sightings (
                    sequence INTEGER PRIMARY KEY AUTOINCREMENT,
                    id TEXT UNIQUE NOT NULL, speciesId TEXT NOT NULL,
                    observedAt TEXT NOT NULL, latitude REAL NOT NULL,
                    longitude REAL NOT NULL, receivedAt TEXT NOT NULL
                )
            """.trimIndent()) }
        }
    }

    private fun connection(): Connection = DriverManager.getConnection(url).also { db ->
        db.createStatement().use { it.execute("PRAGMA busy_timeout=${15.seconds.inWholeMilliseconds}") }
    }

    enum class Publication { Created, Duplicate, Conflict }

    fun publish(value: PublicSighting): Publication {
        // The server checks the explicit catalog even if a client bypasses its own filtering.
        require(PublicSpecies.contains(value.speciesId))
        require(UUID.fromString(value.id).toString() == value.id)
        require(value.latitude.isFinite() && value.latitude in -90.0..90.0)
        require(value.longitude.isFinite() && value.longitude in -180.0..180.0)
        return connection().use { db ->
            db.createStatement().use { it.execute("BEGIN IMMEDIATE") }
            try {
                val old = db.prepareStatement("SELECT * FROM sightings WHERE id=?").use { query ->
                    query.setString(1, value.id)
                    query.executeQuery().use { if (it.next()) it.record() else null }
                }
                val result = if (old != null) {
                    val existing = PublicSighting(old.id, old.speciesId, old.observedAt, old.latitude, old.longitude)
                    if (existing == value) Publication.Duplicate else Publication.Conflict
                } else {
                    db.prepareStatement("INSERT INTO sightings(id,speciesId,observedAt,latitude,longitude,receivedAt) VALUES (?,?,?,?,?,?)").use { query ->
                        query.setString(1, value.id)
                        query.setString(2, value.speciesId)
                        query.setString(3, value.observedAt.toString())
                        query.setDouble(4, value.latitude)
                        query.setDouble(5, value.longitude)
                        query.setString(6, clock.now().toString())
                        query.executeUpdate()
                    }
                    Publication.Created
                }
                db.createStatement().use { it.execute("COMMIT") }
                result
            } catch (error: Exception) {
                db.createStatement().use { it.execute("ROLLBACK") }
                throw error
            }
        }
    }

    fun changes(after: Long, limit: Int = 100): CommunityPage {
        require(after >= 0 && limit in 1..100)
        val items = connection().use { db ->
            db.prepareStatement("SELECT * FROM sightings WHERE sequence > ? ORDER BY sequence LIMIT ?").use { query ->
                query.setLong(1, after)
                query.setInt(2, limit)
                query.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.record()) } }
            }
        }
        return CommunityPage(items, items.lastOrNull()?.sequence ?: after)
    }

    private fun ResultSet.record() = CommunityRecord(
        id = getString("id"), sequence = getLong("sequence"), speciesId = getString("speciesId"),
        observedAt = Instant.parse(getString("observedAt")), latitude = getDouble("latitude"),
        longitude = getDouble("longitude"), receivedAt = Instant.parse(getString("receivedAt")),
    )
}
