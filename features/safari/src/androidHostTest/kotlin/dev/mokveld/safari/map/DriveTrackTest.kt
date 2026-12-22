package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class DriveTrackTest {
    private val start = Instant.parse("2026-12-15T10:00:00Z")

    private fun point(minute: Int) =
        Waypoint(start + minute.minutes, -24.99 + minute * 0.001, 31.59 + minute * 0.001)

    private fun features(json: String) =
        Json.parseToJsonElement(json).jsonObject.getValue("features").jsonArray

    private fun coordinate(json: JsonElement): Waypoint.Point {
        val coordinates = json.jsonArray
        return Waypoint.Point(
            coordinates[1].jsonPrimitive.double,
            coordinates[0].jsonPrimitive.double,
        )
    }

    private fun lines(track: DriveTrack) =
        features(track.lineJson).map {
            val geometry = it.jsonObject.getValue("geometry").jsonObject
            assertEquals("LineString", geometry["type"]?.jsonPrimitive?.content)
            geometry.getValue("coordinates").jsonArray.map(::coordinate)
        }

    private fun assertCoordinates(expected: List<Waypoint.Point>, actual: List<Waypoint.Point>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (a, b) ->
            assertEquals(a.lat, b.lat, 0.000001)
            assertEquals(a.long, b.long, 0.000001)
        }
    }

    @Test
    fun `full route retains every recorded point in time order`() {
        val recorded = (0..30).map(::point)
        val track = DriveTrack(recorded.reversed())
        assertCoordinates(recorded.map { it.location }, lines(track).single())
        assertEquals(recorded.map { it.location }, track.coordinates)
    }

    @Test
    fun `recording gaps split lines without losing either side of the drive`() {
        val track = DriveTrack(listOf(point(0), point(1), point(10), point(11)))
        val segments = lines(track)
        assertEquals(2, segments.size)
        assertCoordinates(listOf(point(0), point(1)).map { it.location }, segments[0])
        assertCoordinates(listOf(point(10), point(11)).map { it.location }, segments[1])
        assertEquals(4, track.coordinates.size)
    }

    @Test
    fun `new GPS samples extend the complete track rather than replacing it`() {
        val original = DriveTrack(listOf(point(0), point(1)))
        val extended = DriveTrack(listOf(point(0), point(1), point(2)))
        assertEquals(lines(original).single(), lines(extended).single().dropLast(1))
        assertEquals(point(2).location, extended.coordinates.last())
    }

    @Test
    fun `empty and single point tracks produce valid geometry`() {
        val empty = DriveTrack(emptyList())
        assertTrue(lines(empty).isEmpty())
        assertTrue(features(empty.anchorsJson).isEmpty())
        val single = DriveTrack(listOf(point(0)))
        assertTrue(lines(single).isEmpty())
        assertEquals(1, features(single.anchorsJson).size)
    }

    @Test
    fun `isolated samples remain visible without fabricated connecting lines`() {
        val track = DriveTrack(listOf(point(0), point(10), point(20)))
        assertTrue(lines(track).isEmpty())
        assertEquals(3, features(track.anchorsJson).size)
    }

    @Test
    fun `current location contains only the latest recorded point and clears with an empty drive`() {
        val track = DriveTrack(listOf(point(0), point(1), point(2)))
        val locations = features(track.latestJson)
        assertEquals(1, locations.size)
        assertCoordinates(
            listOf(point(2).location),
            locations.map {
                coordinate(it.jsonObject.getValue("geometry").jsonObject.getValue("coordinates"))
            },
        )
        assertTrue(features(DriveTrack(emptyList()).latestJson).isEmpty())
    }
}
