package dev.mokveld.safari.map

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.data.Sighting
import dev.mokveld.safari.data.Waypoint
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SightingGroupsTest {
    private val animals =
        kotlinx.coroutines
            .runBlocking { dev.mokveld.safari.community.BundledParkCatalogue.load() }
            .species
    private val now = Instant.parse("2026-12-19T12:00:00Z")

    private fun sighting(id: Int, species: Int = 0) =
        Sighting(now, Waypoint.Point(-24.99, 31.59), animals[species], "$id")

    @Test
    fun `dense equal-valued observations are counted rather than discarded`() {
        val rows = (0..1000).map { ProjectedSighting(sighting(it), 100f, 100f) }
        val group = groupSightings(rows).single()
        assertEquals(1001, group.members.size)
        assertEquals(rows.map { it.sighting.id }.toSet(), group.members.map { it.id }.toSet())
        assertEquals(groupSightings(rows), groupSightings(rows.reversed()))
    }

    @Test
    fun `zooming separates groups while exact coordinate observations remain reachable`() {
        val a = ProjectedSighting(sighting(1), 0f, 0f)
        val b = ProjectedSighting(sighting(2), 40f, 0f)
        assertEquals(1, groupSightings(listOf(a, b)).size)
        assertEquals(2, groupSightings(listOf(a, b.copy(x = 160f))).size)
        assertEquals(
            2,
            groupSightings(listOf(a, a.copy(sighting = sighting(3)))).single().members.size,
        )
    }

    @Test
    fun `neighboring cells group and every finite observation belongs to one group`() {
        val rows =
            (0..500).map { ProjectedSighting(sighting(it), (it % 31) * 19f, (it / 31) * 17f) }
        val groups = groupSightings(rows)
        assertEquals(rows.size, groups.sumOf { it.members.size })
        assertEquals(rows.size, groups.flatMap { it.members }.map { it.id }.toSet().size)
        for (a in groups.indices) for (b in a + 1 until groups.size) {
            val dx = groups[a].anchor.x - groups[b].anchor.x
            val dy = groups[a].anchor.y - groups[b].anchor.y
            assertTrue(dx * dx + dy * dy >= 96f * 96f)
        }
        assertEquals(
            1,
            groupSightings(
                    listOf(
                        ProjectedSighting(sighting(1), 87f, 0f),
                        ProjectedSighting(sighting(2), 89f, 0f),
                    ),
                )
                .size,
        )
    }

    @Test
    fun `time and species selection applies before counting and clearing restores all species`() {
        val rows = listOf(sighting(1), sighting(2, 1), sighting(3).copy(time = now - 3.hours))
        val recent = filterSightings(rows, SightingRange.RECENT, now)
        assertEquals(listOf(rows[1]), filterSpecies(recent, listOf(animals[1].isoId)))
        assertEquals(recent, filterSpecies(recent, emptyList()))
        assertTrue(filterSpecies(recent, listOf("absent-species")).isEmpty())
        assertEquals(rows, filterSpecies(rows, animals.map { it.isoId }))
    }
}
