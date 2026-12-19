package dev.mokveld.safari.map

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.data.Animal
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SpeciesSectionsTest {
    private val animals = BundledParkCatalogue.value.species
    @Test fun `Big Five then large cats then other mammals keep every species exactly once`() {
        val sections = speciesSections(animals.reversed())
        assertEquals(listOf("Big Five", "Large cats", "Other large mammals", "Other species"), sections.map { it.title })
        assertEquals(setOf("ZAF-KNP-MAM-004", "ZAF-KNP-MAM-007", "ZAF-KNP-MAM-021", "ZAF-KNP-MAM-070", "ZAF-KNP-MAM-077", "ZAF-KNP-MAM-141"), sections.first().animals.map { it.isoId }.toSet())
        assertEquals(listOf("Cheetah"), sections[1].animals.map { it.commonName })
        val ids = sections.flatMap { it.animals }.map { it.isoId }
        assertEquals(animals.size, ids.size)
        assertEquals(animals.map { it.isoId }.toSet(), ids.toSet())
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(sections[2].animals.all { it.animalType == Animal.Type.LargeMammal })
        assertEquals(sections, speciesSections(animals))
    }
    @Test fun `search retains priority and skips empty categories`() {
        assertEquals(listOf("Big Five"), speciesSections(animals, " RHINO ").map { it.title })
        assertEquals(2, speciesSections(animals, "rhino").single().animals.size)
        assertEquals(listOf("Large cats"), speciesSections(animals, "cheetah").map { it.title })
        assertTrue(speciesSections(animals, "not a species").isEmpty())
        assertTrue(speciesSections(emptyList()).isEmpty())
    }
}
