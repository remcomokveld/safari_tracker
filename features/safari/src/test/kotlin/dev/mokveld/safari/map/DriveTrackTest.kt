package dev.mokveld.safari.map

import com.mapbox.geojson.FeatureCollection
import com.mapbox.geojson.LineString
import com.mapbox.geojson.Point
import dev.mokveld.safari.data.Waypoint
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DriveTrackTest {
    private val start = Instant.parse("2026-12-15T10:00:00Z")
    private fun point(minute: Int) = Waypoint(start + minute.minutes, -24.99 + minute * 0.001, 31.59 + minute * 0.001)
    private fun lines(track: DriveTrack) = FeatureCollection.fromJson(track.lineJson).features().orEmpty()
        .map { it.geometry() as LineString }

    private fun assertCoordinates(expected: List<Point>, actual: List<Point>) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (a, b) ->
            assertEquals(a.latitude(), b.latitude(), 0.000001)
            assertEquals(a.longitude(), b.longitude(), 0.000001)
        }
    }

    @Test
    fun `full route retains every recorded point in time order`() {
        val recorded = (0..30).map(::point)
        val track = DriveTrack(recorded.reversed())
        assertCoordinates(recorded.map { it.location.asPoint() }, lines(track).single().coordinates())
        assertEquals(recorded.map { it.location.asPoint() }, track.coordinates)
    }

    @Test
    fun `recording gaps split lines without losing either side of the drive`() {
        val track = DriveTrack(listOf(point(0), point(1), point(10), point(11)))
        val segments = lines(track)
        assertEquals(2, segments.size)
        assertCoordinates(listOf(point(0), point(1)).map { it.location.asPoint() }, segments[0].coordinates())
        assertCoordinates(listOf(point(10), point(11)).map { it.location.asPoint() }, segments[1].coordinates())
        assertEquals(4, track.coordinates.size)
    }

    @Test
    fun `new GPS samples extend the complete track rather than replacing it`() {
        val original = DriveTrack(listOf(point(0), point(1)))
        val extended = DriveTrack(listOf(point(0), point(1), point(2)))
        assertEquals(lines(original).single().coordinates(), lines(extended).single().coordinates().dropLast(1))
        assertEquals(point(2).location.asPoint(), extended.coordinates.last())
    }

    @Test
    fun `empty and single point tracks produce valid geometry`() {
        val empty = DriveTrack(emptyList())
        assertTrue(lines(empty).isEmpty())
        assertTrue(FeatureCollection.fromJson(empty.anchorsJson).features().orEmpty().isEmpty())
        val single = DriveTrack(listOf(point(0)))
        assertTrue(lines(single).isEmpty())
        assertEquals(1, FeatureCollection.fromJson(single.anchorsJson).features()?.size)
    }

    @Test
    fun `isolated samples remain visible without fabricated connecting lines`() {
        val track = DriveTrack(listOf(point(0), point(10), point(20)))
        assertTrue(lines(track).isEmpty())
        assertEquals(3, FeatureCollection.fromJson(track.anchorsJson).features()?.size)
    }

    @Test
    fun `current location contains only the latest recorded point and clears with an empty drive`() {
        val track = DriveTrack(listOf(point(0), point(1), point(2)))
        val locations = FeatureCollection.fromJson(track.latestJson).features().orEmpty()
        assertEquals(1, locations.size)
        assertCoordinates(listOf(point(2).location.asPoint()), locations.map { it.geometry() as Point })
        assertTrue(FeatureCollection.fromJson(DriveTrack(emptyList()).latestJson).features().orEmpty().isEmpty())
    }

}
