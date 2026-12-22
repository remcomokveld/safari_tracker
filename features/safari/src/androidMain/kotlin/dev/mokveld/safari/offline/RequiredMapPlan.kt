package dev.mokveld.safari.offline

import dev.mokveld.safari.map.PrototypeMapRegion

/** Fixed visitor coverage, independent of their drive and of community connectivity. */
internal object RequiredMapPlan {
    const val version = "kruger-vector-roads-v1"
    const val maxZoom = 14
    const val maxBytes = 50_000_000L
    const val maxTiles = 3000L
    val sections =
        (0 until 8).map { index ->
            val south = -25.54 + index * (3.22 / 8)
            PrototypeMapRegion(
                "$version-${index + 1}",
                "Section ${index + 1} of 8 · south to north",
                30.88,
                south,
                32.04,
                south + 3.22 / 8,
                maxZoom,
            )
        }
}

data class LocalPackStatus(
    val id: String,
    val definitionMatches: Boolean,
    val complete: Boolean,
    val precise: Boolean,
    val downloaded: Long,
    val required: Long,
    val bytes: Long,
    val tiles: Long,
    val downloading: Boolean = false,
    val error: String? = null,
    val reported: Boolean = true,
) {
    val usable
        get() =
            reported &&
                definitionMatches &&
                complete &&
                precise &&
                required > 0 &&
                downloaded >= required &&
                bytes > 0 &&
                bytes < RequiredMapPlan.maxBytes &&
                tiles in 1..RequiredMapPlan.maxTiles &&
                error == null
}

internal fun baselineReady(packs: List<LocalPackStatus>, filesHealthy: Boolean): Boolean =
    filesHealthy &&
        RequiredMapPlan.sections.all { section -> packs.any { it.id == section.id && it.usable } }

/** Empty lazy native storage may create its first pack; this is distinct from drive readiness. */
internal fun downloadStoreCanPrepare(
    error: String?,
    filesHealthy: Boolean,
    empty: Boolean,
    styleHealthy: Boolean,
) = error == null && (filesHealthy || empty && styleHealthy)
