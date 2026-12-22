package dev.mokveld.safari.map

import dev.mokveld.safari.offline.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RequiredMapPlanTest {
    private fun complete() =
        RequiredMapPlan.sections.map {
            LocalPackStatus(it.id, true, true, true, 1500, 1500, 30_000_000, 1400)
        }

    @Test
    fun `whole park detail plan fits provider budgets without relying on a visitor route`() {
        assertEquals(8, RequiredMapPlan.sections.size)
        assertEquals(8, RequiredMapPlan.sections.map { it.id }.distinct().size)
        assertTrue(
            RequiredMapPlan.sections.all { it.maxOfflineZoom == 14 && it.tileCount() <= 3000 },
        )
        for (lat in 0..100) for (lon in 0..20) {
            val latitude = -25.5301585 + lat * (3.2017685 / 100)
            val longitude = 30.8877657 + lon * (1.1458223 / 20)
            assertTrue(
                RequiredMapPlan.sections.any {
                    latitude in it.south..it.north && longitude in it.west..it.east
                },
            )
        }
    }

    @Test
    fun `overview ambient cache and partial packs never establish readiness`() {
        assertFalse(baselineReady(emptyList(), true))
        assertFalse(baselineReady(complete().dropLast(1), true))
        assertFalse(baselineReady(complete().map { it.copy(id = "old-overview") }, true))
        assertFalse(baselineReady(complete().map { it.copy(complete = false) }, true))
        assertTrue(baselineReady(complete(), true))
    }

    @Test
    fun `missing damaged or incomplete dependencies revoke readiness`() {
        val local = complete()
        assertFalse(baselineReady(local, false))
        for (bad in
            listOf(
                local[0].copy(reported = false),
                local[0].copy(precise = false),
                local[0].copy(definitionMatches = false),
                local[0].copy(downloaded = 1499),
                local[0].copy(required = 0),
                local[0].copy(bytes = 0),
                local[0].copy(bytes = 50_000_000),
                local[0].copy(tiles = 3001),
                local[0].copy(error = "storage unavailable"),
            )) {
            assertFalse(baselineReady(listOf(bad) + local.drop(1), true))
        }
        // Keep a complete last-good pack when a replacement attempt is partial or fails.
        assertTrue(
            baselineReady(local + local.map { it.copy(complete = false, error = "network") }, true),
        )
    }
}
