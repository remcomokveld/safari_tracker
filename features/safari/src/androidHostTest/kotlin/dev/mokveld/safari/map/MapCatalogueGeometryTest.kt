package dev.mokveld.safari.map

import dev.mokveld.safari.community.BundledParkCatalogue
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MapCatalogueGeometryTest {
    private val boundary =
        """{"type":"FeatureCollection","features":[{"type":"Feature","properties":{},"geometry":{"type":"Polygon","coordinates":[[[30,-26],[33,-26],[33,-22],[30,-22],[30,-26]],[[31,-25],[31,-24],[32,-24],[32,-25],[31,-25]]]}}]}"""

    @Test
    fun `map camera bounds follow catalogue geometry rather than prototype constants`() {
        val region = parkMapRegion(boundary)
        assertEquals(30.0, region.west)
        assertEquals(33.0, region.east)
        assertEquals(-26.0, region.south)
        assertEquals(-22.0, region.north)
        val baseline =
            parkMapRegion(
                kotlinx.coroutines
                    .runBlocking { dev.mokveld.safari.community.BundledParkCatalogue.load() }
                    .boundary
                    .toString(),
            )
        assertTrue(baseline.west < LIVE_LONGITUDE && baseline.east > LIVE_LONGITUDE)
    }

    @Test
    fun `outside scrim preserves catalogue outline and shades interior holes`() {
        val features =
            Json.parseToJsonElement(outsideParkMask(boundary))
                .jsonObject
                .getValue("features")
                .jsonArray
        assertEquals(2, features.size)
        val rings =
            features
                .first()
                .jsonObject
                .getValue("geometry")
                .jsonObject
                .getValue("coordinates")
                .jsonArray
        val source =
            Json.parseToJsonElement(boundary)
                .jsonObject
                .getValue("features")
                .jsonArray
                .single()
                .jsonObject
                .getValue("geometry")
                .jsonObject
                .getValue("coordinates")
                .jsonArray
        assertEquals(source.first().jsonArray.reversed(), rings[1].jsonArray)
        assertEquals(
            source[1],
            features[1]
                .jsonObject
                .getValue("geometry")
                .jsonObject
                .getValue("coordinates")
                .jsonArray
                .single(),
        )
    }

    private companion object {
        const val LIVE_LONGITUDE = 31.60012
    }
}
