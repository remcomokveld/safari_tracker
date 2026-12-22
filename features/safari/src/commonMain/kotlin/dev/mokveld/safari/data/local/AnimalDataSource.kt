package dev.mokveld.safari.data.local

import dev.mokveld.safari.data.Animal
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

@Inject
class AnimalDataSource(private val catalogueRepository: ParkCatalogueRepository) {
    internal fun catalogueStream() = flow {
        catalogueRepository.current()
        emitAll(catalogueRepository.catalogue)
    }

    suspend fun loadAnimals(): List<Animal> = catalogueRepository.current().species

    suspend fun loadFeaturedAnimals(): List<Animal> =
        catalogueRepository.current().featuredAnimals()
}
