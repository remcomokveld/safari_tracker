package dev.mokveld.safari.map

import dev.mokveld.safari.community.BundledParkCatalogue
import dev.mokveld.safari.data.Animal
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class SpeciesSectionsTest {
    private val animals =
        kotlinx.coroutines
            .runBlocking { dev.mokveld.safari.community.BundledParkCatalogue.load() }
            .species

    @Test
    fun `Big Five then large cats then other mammals keep every species exactly once`() {
        val sections = speciesSections(animals.reversed())
        assertEquals(
            listOf("Big Five", "Large cats", "Other large mammals", "Other mammals"),
            sections.map { it.title },
        )
        assertEquals(
            setOf(
                "ZAF-KNP-MAM-004",
                "ZAF-KNP-MAM-007",
                "ZAF-KNP-MAM-021",
                "ZAF-KNP-MAM-070",
                "ZAF-KNP-MAM-077",
                "ZAF-KNP-MAM-141",
            ),
            sections.first().animals.map { it.isoId }.toSet(),
        )
        assertEquals(listOf("Cheetah"), sections[1].animals.map { it.commonName })
        val ids = sections.flatMap { it.animals }.map { it.isoId }
        assertEquals(animals.size, ids.size)
        assertEquals(animals.map { it.isoId }.toSet(), ids.toSet())
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(sections[2].animals.all { it.animalType == Animal.Type.LargeMammal })
        assertEquals(sections, speciesSections(animals))
    }

    @Test
    fun `search retains priority and skips empty categories`() {
        assertEquals(listOf("Big Five"), speciesSections(animals, " RHINO ").map { it.title })
        assertEquals(2, speciesSections(animals, "rhino").single().animals.size)
        assertEquals(listOf("Large cats"), speciesSections(animals, "cheetah").map { it.title })
        assertTrue(speciesSections(animals, "not a species").isEmpty())
        assertTrue(speciesSections(emptyList()).isEmpty())
    }

    @Test
    fun `small animals in coarse catalogue large-mammal type stay in other mammals`() {
        val sections = speciesSections(animals)
        val large =
            sections
                .single { it.title == "Other large mammals" }
                .animals
                .map { it.commonName }
                .toSet()
        assertEquals(
            setOf(
                "Blue wildebeest",
                "Burchell’s zebra",
                "Eland",
                "Hippopotamus",
                "Kudu",
                "Lichtenstein’s hartebeest",
                "Roan antelope",
                "Rothschild’s giraffe",
                "Sable antelope",
                "Tsessebe",
                "Waterbuck",
            ),
            large,
        )
        val other =
            sections.single { it.title == "Other mammals" }.animals.map { it.commonName }.toSet()
        assertTrue(
            other.containsAll(
                listOf(
                    "Dwarf mongoose",
                    "Cape hare",
                    "African wild cat",
                    "Small spotted genet",
                    "Rock hyrax",
                    "Caracal",
                    "Serval",
                ),
            ),
        )
        val unknown =
            animals
                .first()
                .copy(
                    isoId = "new-species",
                    commonName = "New species",
                    animalType = Animal.Type.LargeMammal,
                )
        assertEquals("Other mammals", speciesSections(listOf(unknown)).single().title)
    }
}
