package dev.mokveld.safari.data

import dev.mokveld.safari.data.local.parseExampleRoute
import kotlin.time.Instant
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ExampleRouteParserTest {
    @Test
    fun `GeoJSON loader preserves coordinate order sorts time and deduplicates fixes`() {
        val points =
            parseExampleRoute(
                """{"type":"FeatureCollection","features":[
            {"type":"Feature","geometry":{"type":"Point","coordinates":[31.6,-25.1]},"properties":{"time":"2026-12-15T10:01:00Z"}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[31.5,-25.0]},"properties":{"time":"2026-12-15T10:00:00Z"}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[31.7,-25.2]},"properties":{"time":"2026-12-15T10:01:00Z"}}
        ]}""",
            )
        assertEquals(
            listOf(Waypoint.Point(-25.0, 31.5), Waypoint.Point(-25.1, 31.6)),
            points.map { it.location },
        )
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), points.first().time)
    }

    @Test
    fun `removing renderer helpers leaves the durable waypoint JSON contract unchanged`() {
        val point = Waypoint(Instant.parse("2026-12-15T10:00:00Z"), -25.0, 31.5)
        val json = Json.encodeToString(Waypoint.serializer(), point)
        val fields = Json.parseToJsonElement(json).jsonObject
        assertEquals(setOf("time", "location"), fields.keys)
        assertEquals(setOf("lat", "long"), fields.getValue("location").jsonObject.keys)
        assertEquals(point, Json.decodeFromString(Waypoint.serializer(), json))
    }

    @Test
    fun `empty or non-point sample data is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            parseExampleRoute("""{"features":[]}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            parseExampleRoute(
                """{"features":[{"geometry":{"type":"LineString","coordinates":[]}}]}""",
            )
        }
    }
}
