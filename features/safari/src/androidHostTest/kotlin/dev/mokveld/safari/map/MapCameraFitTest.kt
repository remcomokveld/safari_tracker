package dev.mokveld.safari.map

import dev.mokveld.safari.data.Waypoint
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.pow

class MapCameraFitTest {
    @Test fun `park fits portrait and short viewports around reserved controls`() {
        for ((width, height) in listOf(411.0 to 650.0, 914.0 to 220.0, 320.0 to 180.0)) {
            val camera = fitMapRegion(PrototypePark, width, height, 64.0, 96.0)
            val world = 512 * 2.0.pow(camera.zoom)
            for (lat in listOf(PrototypePark.south, PrototypePark.north)) {
                val screenY = height / 2 + (mercatorY(lat) - mercatorY(camera.center.latitude)) * world
                assertTrue(screenY >= minOf(64.0, height * 0.22) - 0.01)
                assertTrue(screenY <= height - minOf(96.0, height * 0.4) + 0.01)
            }
        }
    }
    @Test fun `single point fitting is finite and respects maximum zoom`() {
        val region = routeMapRegion(listOf(Waypoint.Point(-25.0, 31.5)))
        val camera = fitMapRegion(region, 320.0, 96.0, 20.0, 20.0, 15.0)
        assertTrue(camera.center.latitude.isFinite())
        assertEquals(15.0, camera.zoom)
    }
}
