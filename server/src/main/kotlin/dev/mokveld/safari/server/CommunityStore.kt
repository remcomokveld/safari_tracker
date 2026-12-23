package dev.mokveld.safari.server

import dev.mokveld.safari.community.*
import dev.mokveld.safari.community.CommunityPage
import dev.mokveld.safari.community.CommunityRecord
import dev.mokveld.safari.community.PublicSighting
import dev.mokveld.safari.community.PublicSpecies
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Immutable public metadata only. Each operation opens and closes its own SQLite connection. */
class CommunityStore(
    path: Path,
    private val clock: Clock = Clock.System,
    private val visibilityWindow: Duration = 48.hours,
) {
    private val url = "jdbc:sqlite:${path.toAbsolutePath()}"

    init {
        require(visibilityWindow.isFinite() && visibilityWindow > Duration.ZERO)
        Files.createDirectories(path.toAbsolutePath().parent)
        connection().use { db ->
            db.createStatement().use {
                it.execute(
                    """
                    CREATE TABLE IF NOT EXISTS sightings (
                        sequence INTEGER PRIMARY KEY AUTOINCREMENT,
                        id TEXT UNIQUE NOT NULL, speciesId TEXT NOT NULL,
                        observedAt TEXT NOT NULL, latitude REAL NOT NULL,
                        longitude REAL NOT NULL, receivedAt TEXT NOT NULL
                    )
                    """
                        .trimIndent(),
                )
            }
            db.createStatement().use {
                it.execute(
                    """
                    CREATE TABLE IF NOT EXISTS confirmations (
                        sequence INTEGER PRIMARY KEY AUTOINCREMENT,
                        id TEXT UNIQUE NOT NULL, sightingId TEXT NOT NULL REFERENCES sightings(id),
                        reporterId TEXT NOT NULL, kind TEXT NOT NULL,
                        observedAt TEXT NOT NULL, receivedAt TEXT NOT NULL
                    )
                    """
                        .trimIndent(),
                )
            }
        }
    }

    private fun connection(): Connection =
        DriverManager.getConnection(url).also { db ->
            db.createStatement().use {
                it.execute("PRAGMA busy_timeout=${15.seconds.inWholeMilliseconds}")
            }
            db.createStatement().use { it.execute("PRAGMA foreign_keys=ON") }
        }

    enum class Publication {
        Created,
        Duplicate,
        Conflict,
    }

    fun publish(value: PublicSighting): Publication {
        // The server checks the explicit catalog even if a client bypasses its own filtering.
        require(PublicSpecies.contains(value.speciesId))
        require(UUID.fromString(value.id).toString() == value.id)
        require(value.latitude.isFinite() && value.latitude in -90.0..90.0)
        require(value.longitude.isFinite() && value.longitude in -180.0..180.0)
        return connection().use { db ->
            db.createStatement().use { it.execute("BEGIN IMMEDIATE") }
            try {
                val old =
                    db.prepareStatement("SELECT * FROM sightings WHERE id=?").use { query ->
                        query.setString(1, value.id)
                        query.executeQuery().use { if (it.next()) it.record() else null }
                    }
                val result =
                    if (old != null) {
                        val existing =
                            PublicSighting(
                                old.id,
                                old.speciesId,
                                old.observedAt,
                                old.latitude,
                                old.longitude,
                            )
                        if (existing == value) Publication.Duplicate else Publication.Conflict
                    } else {
                        require(value.observedAt <= clock.now())
                        db.prepareStatement(
                                "INSERT INTO sightings(id,speciesId,observedAt,latitude,longitude,receivedAt) VALUES (?,?,?,?,?,?)",
                            )
                            .use { query ->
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
        val now = clock.now()
        // Compare whole seconds in SQLite, then check the exact Instant in Kotlin.
        // ISO strings with different fractional precision do not sort reliably as text.
        val earliestSecond = (now - visibilityWindow).toString().take(19)
        val items =
            connection().use { db ->
                db.prepareStatement(
                        "SELECT * FROM sightings WHERE sequence > ? AND substr(observedAt, 1, 19) >= ? ORDER BY sequence",
                    )
                    .use { query ->
                        query.setLong(1, after)
                        query.setString(2, earliestSecond)
                        query.executeQuery().use { rows ->
                            buildList {
                                while (size < limit && rows.next()) {
                                    val record = rows.record()
                                    if (
                                        SightingVisibility.contains(
                                            record.observedAt,
                                            now,
                                            visibilityWindow,
                                        )
                                    )
                                        add(record)
                                }
                            }
                        }
                    }
            }
        return CommunityPage(items, items.lastOrNull()?.sequence ?: after, visibilityWindow)
    }

    enum class ConfirmationPublication {
        Created,
        Duplicate,
        Conflict,
        UnknownSighting,
    }

    fun publishConfirmation(
        value: SightingConfirmation,
        reporter: String,
    ): ConfirmationPublication {
        require(UUID.fromString(value.id).toString() == value.id)
        require(UUID.fromString(value.sightingId).toString() == value.sightingId)
        require(reporter.isNotBlank())
        require(value.observedAt <= clock.now() + 5.minutes)
        return connection().use { db ->
            db.createStatement().use { it.execute("BEGIN IMMEDIATE") }
            try {
                val parent =
                    db.prepareStatement("SELECT observedAt FROM sightings WHERE id=?").use { q ->
                        q.setString(1, value.sightingId)
                        q.executeQuery().use {
                            if (it.next()) Instant.parse(it.getString(1)) else null
                        }
                    }
                val result =
                    if (parent == null) ConfirmationPublication.UnknownSighting
                    else {
                        require(value.observedAt >= parent)
                        val previous =
                            db.prepareStatement("SELECT * FROM confirmations WHERE id=?").use { q ->
                                q.setString(1, value.id)
                                q.executeQuery().use { r ->
                                    if (!r.next()) null
                                    else Pair(r.confirmation(), r.getString("reporterId"))
                                }
                            }
                        if (previous != null) {
                            val r = previous.first
                            if (
                                previous.second == reporter &&
                                    SightingConfirmation(
                                        r.id,
                                        r.sightingId,
                                        r.kind,
                                        r.observedAt,
                                    ) == value
                            )
                                ConfirmationPublication.Duplicate
                            else ConfirmationPublication.Conflict
                        } else {
                            db.prepareStatement(
                                    "INSERT INTO confirmations(id,sightingId,reporterId,kind,observedAt,receivedAt) VALUES (?,?,?,?,?,?)",
                                )
                                .use { q ->
                                    q.setString(1, value.id)
                                    q.setString(2, value.sightingId)
                                    q.setString(3, reporter)
                                    q.setString(4, value.kind.name)
                                    q.setString(5, value.observedAt.toString())
                                    q.setString(6, clock.now().toString())
                                    q.executeUpdate()
                                }
                            ConfirmationPublication.Created
                        }
                    }
                db.createStatement().use { it.execute("COMMIT") }
                result
            } catch (failure: Exception) {
                db.createStatement().use { it.execute("ROLLBACK") }
                throw failure
            }
        }
    }

    fun confirmationChanges(after: Long, limit: Int = 100): ConfirmationPage {
        require(after >= 0 && limit in 1..100)
        val items =
            connection().use { db ->
                db.prepareStatement(
                        "SELECT * FROM confirmations WHERE sequence > ? ORDER BY sequence LIMIT ?",
                    )
                    .use { q ->
                        q.setLong(1, after)
                        q.setInt(2, limit)
                        q.executeQuery().use { r ->
                            buildList { while (r.next()) add(r.confirmation()) }
                        }
                    }
            }
        return ConfirmationPage(items, items.lastOrNull()?.sequence ?: after)
    }

    private fun ResultSet.confirmation() =
        ConfirmationRecord(
            getString("id"),
            getLong("sequence"),
            getString("sightingId"),
            ConfirmationKind.valueOf(getString("kind")),
            Instant.parse(getString("observedAt")),
            Instant.parse(getString("receivedAt")),
        )

    private fun ResultSet.record() =
        CommunityRecord(
            id = getString("id"),
            sequence = getLong("sequence"),
            speciesId = getString("speciesId"),
            observedAt = Instant.parse(getString("observedAt")),
            latitude = getDouble("latitude"),
            longitude = getDouble("longitude"),
            receivedAt = Instant.parse(getString("receivedAt")),
        )
}
