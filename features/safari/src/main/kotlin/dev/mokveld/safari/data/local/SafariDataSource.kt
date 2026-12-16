package dev.mokveld.safari.data.local

import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.mokveld.foundation.common.coroutines.ApplicationScope
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.safari.SafariId
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import inc.dna.coroutines.currentDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import logcat.logcat
import java.util.UUID
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Clock


@Inject
@SingleIn(AppScope::class)
class SafariDataSource(
    driverFactory: SqlDriverFactory,
    animalDataSource: AnimalDataSource,
    lazyClock: Lazy<Clock>,
    @param:ApplicationScope private val scope: CoroutineScope
) {
    private val clock by lazyClock
    private val database = createSafariDatabase(driverFactory)
    val communitySync = dev.mokveld.safari.community.CommunitySync(database)
    private val animals = scope.async { animalDataSource.loadAnimals() }

    private val sessionLock = Mutex()

    suspend fun startSafari(startingPoint: Waypoint): SafariId = sessionLock.withLock {
        getActiveSession()?.let { return@withLock it.id }
        val safariId = SafariId(UUID.randomUUID().toString())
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

    suspend fun finishActiveSafari() = sessionLock.withLock {
        val session = getActiveSession() ?: return@withLock
        database.safariQueries.finishSession(clock.now(), session.id)
    }

    fun getActiveSessionStream(): Flow<SafariSession?> =
        flow {
            emitAll(
                database.safariQueries.getActiveSession().asFlow()
                    .mapToOneOrNull(currentDispatchers().io)
            )
        }


    suspend fun hasActiveSafari(): Boolean = getActiveSession() != null

    private suspend fun getActiveSession(): SafariSession? =
        database.safariQueries.getActiveSession().awaitAsOneOrNull()

    suspend fun addWaypoint(waypoint: Waypoint) {
        getActiveSession()?.let { session ->
            logcat { "Adding ${waypoint.location.lat},${waypoint.location.long}" }
            database.safariQueries.addWaypoint(
                safariId = session.id,
                time = waypoint.time,
                location = waypoint.location,
            )
        }
    }

    suspend fun getLastWaypoint(safariId: SafariId): Waypoint {
        return database.safariQueries.getLastWaypoint(safariId).awaitAsOne()
            .let { Waypoint(it.time, it.location) }

    }

    fun getWaypoints(safariId: SafariId): Flow<List<Waypoint>> {
        return database.safariQueries.getWaypoints(safariId = safariId, mapper = ::Waypoint)
            .asFlow()
            .mapToList(EmptyCoroutineContext)
    }

    suspend fun isSightingSaved(operationId: String): Boolean =
        database.safariQueries.hasSightingOperation(operationId).awaitAsOne() > 0

    suspend fun addSighting(sighting: Sighting, operationId: String? = null) {
        val session = checkNotNull(getActiveSession()) {
            "Sightings can only be added while a Safari is active"
        }
        database.transaction {
            val inserted = database.safariQueries.addSighting(
                safariId = session.id,
                time = sighting.time,
                location = sighting.location,
                animalId = sighting.animal.isoId,
                operationId = operationId,
            )
            if (inserted > 0 && dev.mokveld.safari.community.PublicSpecies.contains(sighting.animal.isoId)) {
                database.communityQueries.queue(
                    UUID.randomUUID().toString(), sighting.animal.isoId,
                    sighting.time.toEpochMilliseconds(), sighting.location.lat, sighting.location.long,
                )
            }
        }
    }

    fun getSightings(safariId: SafariId): Flow<List<Sighting>> {
        return flow {
            val animals = animals.await()
            emitAll(
                database.safariQueries.getSightings(
                    safariId,
                    { time, location, animalId ->
                        Sighting(
                            location = location,
                            time = time,
                            animal = animals.first { it.isoId == animalId }
                        )
                    }
                ).asFlow().mapToList(currentDispatchers().io)
            )
        }
    }

    fun getAllSightings(): Flow<List<Sighting>> = flow {
        val animalsById = animals.await().associateBy { it.isoId }
        emitAll(
            database.safariQueries.getAllSightings { time, location, animalId ->
                Sighting(time, location, animalsById.getValue(animalId))
            }.asFlow().mapToList(currentDispatchers().io)
        )
    }

    suspend fun getLastTrackedWaypoint(): Waypoint? {
        TODO("Not yet implemented")
    }
}
