package dev.mokveld.safari.data

import kotlinx.serialization.Serializable

@Serializable
data class Animal(
    val isoId: String,
    val commonName: String,
    val scientificName: String,
    val animalType: Type,
) {
    enum class Type {
        LargeMammal,
        SmallMammal,
    }
}
