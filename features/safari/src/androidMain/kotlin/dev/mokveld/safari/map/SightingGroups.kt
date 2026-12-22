package dev.mokveld.safari.map

import dev.mokveld.safari.data.Sighting
import kotlin.math.floor

internal data class ProjectedSighting(val sighting: Sighting, val x: Float, val y: Float)

internal data class SightingGroup(val anchor: ProjectedSighting, val members: List<Sighting>)

/** Screen-space groups preserve every visible observation, including equal-valued records. */
internal fun groupSightings(
    points: List<ProjectedSighting>,
    spacing: Float = 96f,
): List<SightingGroup> {
    require(spacing.isFinite() && spacing > 0)
    val groups = mutableListOf<Pair<ProjectedSighting, MutableList<Sighting>>>()
    val cells = mutableMapOf<Pair<Int, Int>, MutableList<Int>>()
    fun cell(v: Float) = floor(v / spacing).toInt()
    for (point in
        points
            .filter { it.x.isFinite() && it.y.isFinite() }
            .sortedBy {
                it.sighting.id
                    ?: "${it.sighting.time}:${it.sighting.animal.isoId}:${it.sighting.location}"
            }) {
        val cx = cell(point.x)
        val cy = cell(point.y)
        val nearby =
            (-1..1).flatMap { dx -> (-1..1).flatMap { dy -> cells[cx + dx to cy + dy].orEmpty() } }
        val index = nearby.firstOrNull {
            val anchor = groups[it].first
            val dx = point.x - anchor.x
            val dy = point.y - anchor.y
            dx * dx + dy * dy < spacing * spacing
        }
        if (index != null) groups[index].second += point.sighting
        else {
            cells.getOrPut(cx to cy) { mutableListOf() } += groups.size
            groups += point to mutableListOf(point.sighting)
        }
    }
    return groups.map { (anchor, members) ->
        SightingGroup(anchor, members.sortedByDescending { it.time })
    }
}

internal fun filterSpecies(sightings: List<Sighting>, selected: List<String>): List<Sighting> =
    if (selected.isEmpty()) sightings else sightings.filter { it.animal.isoId in selected }
