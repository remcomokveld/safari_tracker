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
    "ZAF-KNP-MAM-004" -> R.drawable.ic_buffalo
    "ZAF-KNP-MAM-007" -> R.drawable.ic_elephant
    "ZAF-KNP-MAM-011" -> R.drawable.ic_wild_dog
    "ZAF-KNP-MAM-040" -> R.drawable.ic_cheetah
    "ZAF-KNP-MAM-062" -> R.drawable.ic_impala
    "ZAF-KNP-MAM-113" -> R.drawable.ic_serval
    "ZAF-KNP-MAM-070" -> R.drawable.ic_leopard
    "ZAF-KNP-MAM-077" -> R.drawable.ic_lion
    "ZAF-KNP-MAM-021" -> R.drawable.ic_rhino
    "ZAF-KNP-MAM-141" -> R.drawable.ic_rhino
    else -> null
}