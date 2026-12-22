package dev.mokveld.safari.map

import kotlin.math.abs
import kotlin.math.pow
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PrototypeMapRegionTest {
    @Test
    fun `park download stays under the provider tile limit`() {
        assertTrue(PrototypePark.tileCount() in 1..3000)
        assertTrue(PrototypePark.copy(maxOfflineZoom = 14).tileCount() > 3000)
    }

    @Test
    fun `download definitions reject invalid ranges and unbounded zoom`() {
        assertThrows(IllegalArgumentException::class.java) {
            PrototypePark.copy(east = PrototypePark.west)
        }
        assertThrows(IllegalArgumentException::class.java) { PrototypePark.copy(south = -90.0) }
        assertThrows(IllegalArgumentException::class.java) {
            PrototypePark.copy(maxOfflineZoom = 22)
        }
    }

    @Test
    fun `all park corners fit both portrait and short landscape viewports`() {
        for ((width, height) in listOf(411.0 to 650.0, 914.0 to 220.0, 320.0 to 200.0)) {
            val camera = prototypeFit(PrototypePark, width, height)
            val world = 512 * 2.0.pow(camera.zoom)
            for (longitude in listOf(PrototypePark.west, PrototypePark.east)) {
                assertTrue(abs(longitude - camera.center.longitude) / 360 * world <= width / 2 - 1)
            }
            for (latitude in listOf(PrototypePark.south, PrototypePark.north)) {
                assertTrue(
                    abs(mercatorY(latitude) - mercatorY(camera.center.latitude)) * world <=
                        height / 2 - 1,
                )
            }
        }
    }

    @Test
    fun `overview minimum decreases when resized to short landscape`() {
        assertTrue(
            prototypeFit(PrototypePark, 411.0, 650.0).zoom >
                prototypeFit(PrototypePark, 914.0, 220.0).zoom,
        )
    }
}
