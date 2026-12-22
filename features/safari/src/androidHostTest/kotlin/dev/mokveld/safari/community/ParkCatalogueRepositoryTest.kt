package dev.mokveld.safari.community

import app.cash.sqldelight.async.coroutines.awaitCreate
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.mokveld.foundation.common.database.SqlDriverFactory
import dev.mokveld.foundation.common.datastore.DefaultDataStoreProvider
import dev.mokveld.safari.TestGraph
import dev.mokveld.safari.data.Animal
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import dev.mokveld.safari.data.local.AnimalDataSource
import dev.mokveld.safari.data.local.ParkCatalogueRepository
import dev.mokveld.safari.data.local.SafariDataSource
import dev.mokveld.safari.data.local.SafariDatabase
import dev.mokveld.safari.data.runTest
import dev.zacsweers.metro.createGraph
import inc.dna.coroutines.test.runTest
import java.io.File
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ParkCatalogueRepositoryTest {
    @TempDir lateinit var directory: File
    private val baseline
        get() =
            kotlinx.coroutines.runBlocking {
                dev.mokveld.safari.community.BundledParkCatalogue.load()
            }

    private fun repository(scope: CoroutineScope) =
        ParkCatalogueRepository(
            DefaultDataStoreProvider({ spec -> File(directory, "${spec.fileName}.json") }, scope),
            scope,
        )

    private fun transport(candidate: ParkCatalogue?) =
        object : CatalogueTransport {
            override suspend fun downloadCatalogue(afterRevision: Long) = candidate
        }

    @Test
    fun `bundled fallback works offline and durable newer revision survives storage reopen`() =
        runTest {
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            val candidate =
                baseline.copy(
                    revision = 2,
                    name = "Cached park name",
                    featuredSpeciesIds = baseline.featuredSpeciesIds.reversed(),
                )
            try {
                val first = repository(firstScope)
                assertEquals(baseline, first.current())
                assertTrue(first.refresh(transport(candidate)))
                assertEquals(candidate, first.catalogue.value)
                assertEquals(
                    candidate.featuredSpeciesIds.first(),
                    AnimalDataSource(first).loadFeaturedAnimals().first().isoId,
                )
            } finally {
                firstScope.coroutineContext.job.cancelAndJoin()
            }
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                val reopened = repository(secondScope)
                assertEquals(candidate, reopened.current())
                val unavailable =
                    object : CatalogueTransport {
                        override suspend fun downloadCatalogue(
                            afterRevision: Long,
                        ): ParkCatalogue? = throw java.io.IOException("offline")
                    }
                try {
                    reopened.refresh(unavailable)
                    fail<Unit>("Expected offline failure")
                } catch (_: java.io.IOException) {}
                assertEquals(candidate, reopened.current())
                assertFalse(reopened.refresh(transport(null)))
                assertFalse(reopened.refresh(transport(baseline)))
                assertEquals(candidate, reopened.current())
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun `invalid snapshots and immutable revision changes never replace durable last good data`() =
        runTest {
            val firstScope = CoroutineScope(coroutineContext + SupervisorJob())
            val good = baseline.copy(revision = 2, name = "Good revision")
            try {
                val repository = repository(firstScope)
                repository.refresh(transport(good))
                val invalid =
                    listOf(
                        good.copy(revision = 3, schemaVersion = 99),
                        good.copy(revision = 3, species = good.species.drop(1)),
                        good.copy(
                            revision = 3,
                            publicSpeciesIds = good.publicSpeciesIds + "ZAF-KNP-MAM-021",
                        ),
                        good.copy(name = "Rewritten same revision"),
                    )
                for (candidate in invalid) {
                    try {
                        repository.refresh(transport(candidate))
                        fail<Unit>("Expected invalid update rejection")
                    } catch (_: IllegalArgumentException) {}
                    assertEquals(good, repository.catalogue.value)
                }
            } finally {
                firstScope.coroutineContext.job.cancelAndJoin()
            }
            val secondScope = CoroutineScope(coroutineContext + SupervisorJob())
            try {
                assertEquals(good, repository(secondScope).current())
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
            }
        }

    @Test
    fun `cached new species stays resolvable after sighting and catalogue storage reopen`() =
        createGraph<TestGraph>().runTest {
            val firstScope = CoroutineScope(kotlin.coroutines.coroutineContext + SupervisorJob())
            val added =
                Animal(
                    "ZAF-KNP-NEW-001",
                    "New personal species",
                    "Example species",
                    Animal.Type.SmallMammal,
                )
            val candidate = baseline.copy(revision = 2, species = baseline.species + added)
            val url = "jdbc:sqlite:${File(directory, "sightings.sqlite").absolutePath}"
            var driver = JdbcSqliteDriver(url)
            SafariDatabase.Schema.awaitCreate(driver)
            val point =
                Waypoint(baseline.publishedAt, baseline.center.latitude, baseline.center.longitude)
            try {
                val first = repository(firstScope)
                val animals = AnimalDataSource(first)
                val source =
                    SafariDataSource(
                        SqlDriverFactory { _, _ -> driver },
                        animals,
                        lazy { Clock.System },
                        scope.backgroundScope,
                    )
                source.startSafari(point)
                val activeFeed =
                    source
                        .getAllSightings()
                        .stateIn(scope.backgroundScope, SharingStarted.Eagerly, emptyList())
                scope.runCurrent()
                first.refresh(transport(candidate))
                source.addSighting(Sighting(point.time, point.location, added), "new-species-save")
                assertEquals(added, activeFeed.first { it.isNotEmpty() }.single().animal)
                assertTrue(
                    source.communitySync.pendingWork().first().isEmpty(),
                    "New species must remain personal",
                )
                try {
                    first.refresh(transport(baseline.copy(revision = 3)))
                    fail<Unit>("A cached species referenced by a sighting cannot be removed")
                } catch (_: IllegalArgumentException) {}
            } finally {
                firstScope.coroutineContext.job.cancelAndJoin()
                driver.close()
            }
            val secondScope = CoroutineScope(kotlin.coroutines.coroutineContext + SupervisorJob())
            driver = JdbcSqliteDriver(url)
            try {
                val animals = AnimalDataSource(repository(secondScope))
                val source =
                    SafariDataSource(
                        SqlDriverFactory { _, _ -> driver },
                        animals,
                        lazy { Clock.System },
                        scope.backgroundScope,
                    )
                assertEquals(added, source.getAllSightings().first().single().animal)
                assertTrue(source.isSightingSaved("new-species-save"))
                assertTrue(source.hasActiveSafari())
            } finally {
                secondScope.coroutineContext.job.cancelAndJoin()
                driver.close()
            }
        }
}
