package dev.mokveld.safari.map

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import kotlin.math.pow
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class MapCameraFitTest {
    @Test
    fun `park fits portrait and short viewports around reserved controls`() {
        for ((width, height) in listOf(411.0 to 650.0, 914.0 to 220.0, 320.0 to 180.0)) {
            val camera = fitMapRegion(PrototypePark, width, height, 64.0, 96.0)
            val world = 512 * 2.0.pow(camera.zoom)
            for (lat in listOf(PrototypePark.south, PrototypePark.north)) {
                val screenY =
                    height / 2 + (mercatorY(lat) - mercatorY(camera.center.latitude)) * world
                assertTrue(screenY >= minOf(64.0, height * 0.22) - 0.01)
                assertTrue(screenY <= height - minOf(96.0, height * 0.4) + 0.01)
            }
        }
    }

    @Test
    fun `single point fitting is finite and respects maximum zoom`() {
        val region = routeMapRegion(listOf(Waypoint.Point(-25.0, 31.5)))
        val camera = fitMapRegion(region, 320.0, 96.0, 20.0, 20.0, 15.0)
        assertTrue(camera.center.latitude.isFinite())
        assertEquals(15.0, camera.zoom)
    }

    private fun groupPoint(lat: Double, lon: Double, id: String) =
        Sighting(
            Instant.parse("2026-12-19T12:00:00Z"),
            Waypoint.Point(lat, lon),
            runBlocking { BundledParkCatalogue.load() }.species.first(),
            id,
        )

    @Test
    fun `three nearby sightings jump directly from park overview to their extent`() {
        val rows =
            listOf(
                groupPoint(-24.99, 31.59, "a"),
                groupPoint(-24.991, 31.591, "b"),
                groupPoint(-24.993, 31.594, "c"),
            )
        for ((width, height) in listOf(411.0 to 650.0, 914.0 to 220.0, 343.0 to 290.0)) {
            val overview = fitMapRegion(PrototypePark, width, height, 56.0, 96.0)
            val target =
                checkNotNull(sightingGroupCamera(rows, width, height, 56.0, 96.0, overview.zoom))
            assertTrue(
                target.zoom > overview.zoom + 2,
                "A fixed two-level step would leave these grouped",
            )
            assertTrue(target.zoom <= 16)
            assertTrue(target.center.longitude in 31.59..31.594)
            val world = 512 * 2.0.pow(target.zoom)
            val projected = rows.map { row ->
                val x = width / 2 + (row.location.long - target.center.longitude) / 360 * world
                val y =
                    height / 2 +
                        (mercatorY(row.location.lat) - mercatorY(target.center.latitude)) * world
                assertTrue(
                    x in 31.9..(width - 31.9),
                    "All group members must stay visible horizontally",
                )
                assertTrue(y in 0.0..height, "All group members must stay visible vertically")
                ProjectedSighting(row, x.toFloat(), y.toFloat())
            }
            if (height >= 600) {
                assertTrue(
                    groupSightings(projected).size > 1,
                    "The fitted portrait view must actually break up the group",
                )
                val oldWorld = 512 * 2.0.pow(overview.zoom + 2)
                val oldPoints = rows.map { row ->
                    ProjectedSighting(
                        row,
                        ((row.location.long - rows.first().location.long) / 360 * oldWorld)
                            .toFloat(),
                        ((mercatorY(row.location.lat) - mercatorY(rows.first().location.lat)) *
                                oldWorld)
                            .toFloat(),
                    )
                }
                assertEquals(
                    1,
                    groupSightings(oldPoints).size,
                    "Fixture must reproduce the old fixed-step failure",
                )
            }
        }
    }

    @Test
    fun `coincident sightings have no misleading geographic zoom action`() {
        assertNull(
            sightingGroupCamera(
                listOf(groupPoint(-24.99, 31.59, "a"), groupPoint(-24.99, 31.59, "b")),
                411.0,
                650.0,
                56.0,
                96.0,
                6.0,
            ),
        )
    }
}
