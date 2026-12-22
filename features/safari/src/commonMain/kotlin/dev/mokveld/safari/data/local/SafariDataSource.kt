@file:OptIn(ExperimentalUuidApi::class)

package dev.mokveld.safari.data.local

import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.community.CommunitySync
import dev.mokveld.safari.community.ConfirmationSync
import dev.mokveld.safari.community.PublicSpecies
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.SightingPhoto
import dev.mokveld.safari.data.Waypoint
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Inject
@SingleIn(AppScope::class)
class SafariDataSource(
    driverFactory: SqlDriverFactory,
    private val animalDataSource: AnimalDataSource,
    lazyClock: Lazy<Clock>,
    @param:ApplicationScope private val scope: CoroutineScope,
) {
    private val clock by lazyClock
    private val database = createSafariDatabase(driverFactory)
    val communitySync = CommunitySync(database)
    val confirmations = ConfirmationSync(database)

    private val sessionLock = Mutex()

    suspend fun startSafari(startingPoint: Waypoint): SafariId = sessionLock.withLock {
        getActiveSession()?.let {
            return@withLock it.id
        }
        val safariId = SafariId(Uuid.random().toString())
        database.transaction {
            val startTime = clock.now()
            database.transaction {
                with(database.safariQueries) {
                    check(addSession(safariId, startTime) == 1L)
                    check(addWaypoint(safariId, startTime, startingPoint.location) == 1L)
                }
            }
        }
        safariId
    }

    suspend fun finishActiveSafari(expectedId: SafariId? = null): Boolean = sessionLock.withLock {
        val session = getActiveSession() ?: return@withLock false
        if (expectedId != null && session.id != expectedId) return@withLock false
        database.safariQueries.finishSession(clock.now(), session.id)
        true
    }

    fun getActiveSessionStream(): Flow<SafariSession?> = flow {
        emitAll(
            database.safariQueries.getActiveSession().asFlow().mapToOneOrNull(safariIoDispatcher),
        )
    }

    suspend fun hasActiveSafari(): Boolean = getActiveSession() != null

    private suspend fun getActiveSession(): SafariSession? =
        database.safariQueries.getActiveSession().awaitAsOneOrNull()

    suspend fun addWaypoint(waypoint: Waypoint) {
        getActiveSession()?.let { session ->
            database.safariQueries.addWaypoint(
                safariId = session.id,
                time = waypoint.time,
                location = waypoint.location,
            )
        }
    }

    suspend fun getLastWaypoint(safariId: SafariId): Waypoint {
        return database.safariQueries.getLastWaypoint(safariId).awaitAsOne().let {
            Waypoint(it.time, it.location)
        }
    }

    fun getWaypoints(safariId: SafariId): Flow<List<Waypoint>> {
        return database.safariQueries
            .getWaypoints(safariId = safariId, mapper = ::Waypoint)
            .asFlow()
            .mapToList(EmptyCoroutineContext)
    }

    suspend fun isSightingSaved(operationId: String): Boolean =
        database.safariQueries.hasSightingOperation(operationId).awaitAsOne() > 0

    suspend fun addSighting(sighting: Sighting, operationId: String? = null) {
        val session =
            checkNotNull(getActiveSession()) {
                "Sightings can only be added while a Safari is active"
            }
        database.transaction {
            val inserted =
                database.safariQueries.addSighting(
                    safariId = session.id,
                    time = sighting.time,
                    location = sighting.location,
                    animalId = sighting.animal.isoId,
                    operationId = operationId,
                    photoId = sighting.photo?.id,
                    photoMimeType = sighting.photo?.mimeType,
                )
            if (inserted > 0 && PublicSpecies.contains(sighting.animal.isoId)) {
                val publicId = Uuid.random().toString()
                val localRowId = database.safariQueries.lastSightingRowId().awaitAsOne()
                database.communityQueries.linkIdentity(localRowId, publicId)
                database.communityQueries.queue(
                    publicId,
                    sighting.animal.isoId,
                    sighting.time,
                    sighting.location.lat,
                    sighting.location.long,
                )
            }
        }
    }

    fun getSightings(safariId: SafariId): Flow<List<Sighting>> = flow {
        emitAll(
            combine(
                database.safariQueries
                    .getSightings(safariId)
                    .asFlow()
                    .mapToList(safariIoDispatcher),
                animalDataSource.catalogueStream(),
            ) { rows, _ ->
                val animalsById = animalDataSource.loadAnimals().associateBy { it.isoId }
                rows.mapNotNull { row ->
                    animalsById[row.animalId]?.let {
                        Sighting(
                            row.time,
                            row.location,
                            it,
                            photo =
                                row.photoId?.let { id ->
                                    SightingPhoto(id, checkNotNull(row.photoMimeType))
                                },
                        )
                    }
                }
            },
        )
    }

    fun getAllSightings(): Flow<List<Sighting>> = flow {
        emitAll(
            combine(
                database.safariQueries.getAllSightings().asFlow().mapToList(safariIoDispatcher),
                animalDataSource.catalogueStream(),
            ) { rows, _ ->
                // Resolve against the latest durable catalogue even if row/catalogue notifications
                // race.
                val animalsById = animalDataSource.loadAnimals().associateBy { it.isoId }
                rows.mapNotNull { row ->
                    animalsById[row.animalId]?.let {
                        Sighting(
                            row.time,
                            row.location,
                            it,
                            photo =
                                row.photoId?.let { id ->
                                    SightingPhoto(id, checkNotNull(row.photoMimeType))
                                },
                        )
                    }
                }
            },
        )
    }

    /** Offline-only map projection; public identities are never inferred from equal coordinates. */
    fun getMapSightings(): Flow<List<Sighting>> = flow {
        emitAll(
            combine(
                database.communityQueries.mapSightings().asFlow().mapToList(safariIoDispatcher),
                animalDataSource.catalogueStream(),
            ) { rows, _ ->
                val animals = animalDataSource.loadAnimals().associateBy { it.isoId }
                rows
                    .mapNotNull { row ->
                        val personal = row.identity.startsWith("personal:")
                        if (!personal && !PublicSpecies.contains(row.speciesId))
                            return@mapNotNull null
                        val animal = animals[row.speciesId] ?: return@mapNotNull null
                        val point =
                            row.localLocation
                                ?: Waypoint.Point(
                                    row.latitude ?: return@mapNotNull null,
                                    row.longitude ?: return@mapNotNull null,
                                )
                        Sighting(
                            row.observedAt,
                            point,
                            animal,
                            row.identity,
                            row.photoId?.let { id ->
                                SightingPhoto(id, checkNotNull(row.photoMimeType))
                            },
                        )
                    }
                    .sortedWith(compareByDescending<Sighting> { it.time }.thenBy { it.id })
            },
        )
    }

    suspend fun getLastTrackedWaypoint(): Waypoint? {
        TODO("Not yet implemented")
    }
}
