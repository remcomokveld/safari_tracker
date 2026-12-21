package dev.mokveld.safari.community

internal actual fun bundledCatalogueJson(): String =
    checkNotNull(ParkCatalogue::class.java.getResourceAsStream("/park-catalogue.json"))
        .bufferedReader().use { it.readText() }
