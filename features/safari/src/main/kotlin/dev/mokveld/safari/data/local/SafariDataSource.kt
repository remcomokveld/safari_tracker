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
    private val animals = scope.async { animalDataSource.loadAnimals() }

    suspend fun startSafari(startingPoint: Waypoint): SafariId {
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
        return safariId
    }

    suspend fun finishActiveSafari() {
        val session = checkNotNull(getActiveSession()) { "No active safari found to finish" }
        database.safariQueries.finishSession(clock.now(), session.id)
    }

    fun getActiveSessionStream(): Flow<SafariSession?> =
        flow {
            emitAll(
                database.safariQueries.getActiveSession().asFlow()
                    .mapToOneOrNull(currentDispatchers().io)
            )
        }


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

    suspend fun addSighting(sighting: Sighting) {
        val session = checkNotNull(getActiveSession()) {
            "Sightings can only be added while a Safari is active"
        }
        database.safariQueries.addSighting(
            safariId = session.id,
            time = sighting.time,
            location = sighting.location,
            animalId = sighting.animal.isoId
        )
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

    suspend fun getLastTrackedWaypoint(): Waypoint? {
        TODO("Not yet implemented")
    }
}
