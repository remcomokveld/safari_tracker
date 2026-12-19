package dev.mokveld.safari.map

import dev.mokveld.safari.data.Animal

internal data class SpeciesSection(val title: String, val animals: List<Animal>)

private val bigFive = setOf(
    "ZAF-KNP-MAM-004", // Buffalo
    "ZAF-KNP-MAM-007", // Elephant
    "ZAF-KNP-MAM-021", // Black rhino
    "ZAF-KNP-MAM-070", // Leopard
    "ZAF-KNP-MAM-077", // Lion
    "ZAF-KNP-MAM-141", // White rhino
)
private val largeCats = setOf("ZAF-KNP-MAM-040", "ZAF-KNP-MAM-070", "ZAF-KNP-MAM-077")

/** Priority is exclusive: lion/leopard stay in Big Five, and both rhino species are included. */
internal fun speciesSections(animals: List<Animal>, query: String = ""): List<SpeciesSection> {
    val sections = animals.filter { it.commonName.contains(query.trim(), ignoreCase = true) }.groupBy {
        when {
            it.isoId in bigFive -> 0
            it.isoId in largeCats -> 1
            it.animalType == Animal.Type.LargeMammal -> 2
            else -> 3
        }
    }
    val titles = listOf("Big Five", "Large cats", "Other large mammals", "Other species")
    return titles.mapIndexedNotNull { index, title ->
        sections[index]?.let { SpeciesSection(title, it.sortedBy { animal -> animal.commonName.lowercase(java.util.Locale.ROOT) }) }
    }
}
