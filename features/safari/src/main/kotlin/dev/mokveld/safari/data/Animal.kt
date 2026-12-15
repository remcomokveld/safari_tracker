package dev.mokveld.safari.data

import dev.mokveld.features.safari.R
import kotlinx.serialization.Serializable

@Serializable
data class Animal(
    val isoId: String,
    val commonName: String,
    val scientificName: String,
    val animalType: Type
) {
    enum class Type { LargeMammal, SmallMammal }
}

val Animal.icon get() = when (isoId) {
    "ZAF-KNP-MAM-077" -> R.drawable.ic_lion
    "ZAF-KNP-MAM-021" -> R.drawable.ic_rhino
    "ZAF-KNP-MAM-141" -> R.drawable.ic_rhino
    else -> null
}