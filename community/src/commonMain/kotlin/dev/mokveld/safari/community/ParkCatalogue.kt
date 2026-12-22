package dev.mokveld.safari.community

import dev.mokveld.safari.community.resources.Res
import dev.mokveld.safari.data.Animal
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.ExperimentalResourceApi

@Serializable
data class GeoPoint(val latitude: Double, val longitude: Double) {
    fun validate() {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
    }
}

/** Versioned immutable public reference data, independent of sightings and demo state. */
@Serializable
data class ParkCatalogue(
    val schemaVersion: Int,
    val revision: Long,
    val publishedAt: Instant,
    val parkId: String,
    val name: String,
    val center: GeoPoint,
    val boundary: JsonObject,
    val species: List<Animal>,
    val featuredSpeciesIds: List<String>,
    val publicSpeciesIds: Set<String>,
) {
    // Delegated properties are derived, not serialized.
    val polygons: List<List<List<GeoPoint>>> by lazy {
        require(boundary.getValue("type").jsonPrimitive.content == "FeatureCollection")
        boundary.getValue("features").jsonArray.map { feature ->
            require(feature.jsonObject.getValue("type").jsonPrimitive.content == "Feature")
            val geometry = feature.jsonObject.getValue("geometry").jsonObject
            require(geometry.getValue("type").jsonPrimitive.content == "Polygon")
            geometry.getValue("coordinates").jsonArray.map { ring ->
                ring.jsonArray.map { coordinate ->
                    val numbers = coordinate.jsonArray
                    require(numbers.size == 2)
                    GeoPoint(numbers[1].jsonPrimitive.double, numbers[0].jsonPrimitive.double)
                }
            }
        }
    }

    /** Refuse incompatible schemas, invalid geometry, missing IDs and policy expansion. */
    fun validate(previous: ParkCatalogue? = null): ParkCatalogue {
        require(schemaVersion == 1 && revision > 0 && parkId == "ZAF-KNP" && name.isNotBlank())
        center.validate()
        require(species.isNotEmpty() && species.size <= 10_000)
        val ids = species.map { it.isoId }.toSet()
        require(ids.size == species.size)
        require(
            species.all {
                it.isoId.isNotBlank() &&
                    it.commonName.isNotBlank() &&
                    it.scientificName.isNotBlank()
            },
        )
        require(
            featuredSpeciesIds.distinct().size == featuredSpeciesIds.size &&
                ids.containsAll(featuredSpeciesIds),
        )
        // A catalogue update cannot expand the agreed publishing policy or enable rhino.
        require(publicSpeciesIds == PublicSpecies.ids && ids.containsAll(publicSpeciesIds))
        require(
            polygons.isNotEmpty() &&
                polygons.sumOf { polygon -> polygon.sumOf { it.size } } <= 50_000,
        )
        polygons.forEach { polygon ->
            require(polygon.isNotEmpty())
            polygon.forEach { ring ->
                require(ring.size >= 4 && ring.first() == ring.last())
                ring.forEach(GeoPoint::validate)
                val area =
                    ring.zipWithNext().sumOf { (a, b) ->
                        a.longitude * b.latitude - b.longitude * a.latitude
                    }
                require(abs(area) > 1e-12)
            }
        }
        require(contains(center))
        if (previous != null) {
            require(parkId == previous.parkId && ids.containsAll(previous.species.map { it.isoId }))
            require(revision >= previous.revision)
            require(revision != previous.revision || this == previous) { "A revision is immutable" }
        }
        return this
    }

    fun featuredAnimals(): List<Animal> {
        val order = featuredSpeciesIds.withIndex().associate { it.value to it.index }
        return species.sortedWith(
            compareBy<Animal> { order[it.isoId] ?: Int.MAX_VALUE }.thenBy { it.commonName },
        )
    }

    /** Point-in-polygon handles the outline and holes; bounding rectangles are insufficient. */
    fun contains(point: GeoPoint): Boolean = polygons.any { rings ->
        inRing(point, rings.first()) && rings.drop(1).none { inRing(point, it) }
    }

    private fun inRing(point: GeoPoint, ring: List<GeoPoint>): Boolean {
        var inside = false
        ring.zipWithNext().forEach { (a, b) ->
            val cross =
                (point.longitude - a.longitude) * (b.latitude - a.latitude) -
                    (point.latitude - a.latitude) * (b.longitude - a.longitude)
            if (
                abs(cross) < 1e-10 &&
                    point.latitude in
                        minOf(a.latitude, b.latitude)..maxOf(a.latitude, b.latitude) &&
                    point.longitude in
                        minOf(a.longitude, b.longitude)..maxOf(a.longitude, b.longitude)
            )
                return true
            if (
                (a.latitude > point.latitude) != (b.latitude > point.latitude) &&
                    point.longitude <
                        (b.longitude - a.longitude) * (point.latitude - a.latitude) /
                            (b.latitude - a.latitude) + a.longitude
            )
                inside = !inside
        }
        return inside
    }
}

object BundledParkCatalogue {
    private val mutex = Mutex()
    @Volatile private var cached: ParkCatalogue? = null

    /** Available after [load] completes. Access never performs I/O. */
    val value: ParkCatalogue
        get() = checkNotNull(cached) { "Load the bundled catalogue first" }

    /** Uses the packaged resource by default; host tests supply the same merged asset directly. */
    @OptIn(ExperimentalResourceApi::class)
    suspend fun load(readResource: suspend (String) -> ByteArray = Res::readBytes): ParkCatalogue =
        cached
            ?: mutex.withLock {
                cached
                    ?: withContext(Dispatchers.IO) {
                            val json =
                                readResource(
                                    "files/park-catalogue.json",
                                )
                            Json.decodeFromString<ParkCatalogue>(json.decodeToString()).validate()
                        }
                        .also { cached = it }
            }
}

interface CatalogueTransport {
    /**
     * Null means the server has the same revision; unsupported or invalid snapshots must not be
     * installed.
     */
    suspend fun downloadCatalogue(afterRevision: Long): ParkCatalogue?
}
