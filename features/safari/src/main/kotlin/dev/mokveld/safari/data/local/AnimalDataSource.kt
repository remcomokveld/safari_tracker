package dev.mokveld.safari.data.local

import dev.mokveld.foundation.common.resources.ResourceReader
import dev.mokveld.safari.data.Animal
import dev.zacsweers.metro.Inject
import inc.dna.coroutines.currentDispatchers
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Inject
class AnimalDataSource(
    private val resourceReader: ResourceReader
) {
    suspend fun loadAnimals(): List<Animal> = with(currentDispatchers().io) {
        resourceReader.read("animals.json")
            .let { Json.decodeFromString<ParkAnimals>(it) }
            .animals
    }


    @Serializable
    data class ParkAnimals(val park: String, val animals: List<Animal>)
}


