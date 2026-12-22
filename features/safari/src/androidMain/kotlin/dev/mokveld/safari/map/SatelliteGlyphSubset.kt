package dev.mokveld.safari.map

import java.net.URI
import org.maplibre.compose.network.*

/** Same label-script coverage as the MapTiler SDK's default offline glyph subset. */
private val SatelliteGlyphRanges =
    setOf(0x0000, 0x0100, 0x0200, 0x0300, 0x0400, 0x0500, 0x1D00, 0x1E00, 0x1F00, 0x2000, 0x2100)
private val GlyphRangePath = Regex("/fonts/[^/]+/(\\d+)-(\\d+)\\.pbf")

internal fun omitSatelliteGlyphRange(url: String, kind: MapResourceKind): Boolean {
    if (kind != MapResourceKind.Glyphs) return false
    val uri =
        try {
            URI(url)
        } catch (_: Exception) {
            return false
        }
    if (uri.scheme != "https" || uri.host !in setOf("api.maptiler.com", "api.maptiler.eu"))
        return false
    val range = GlyphRangePath.matchEntire(uri.rawPath) ?: return false
    val start = range.groupValues[1].toIntOrNull() ?: return false
    val end = range.groupValues[2].toIntOrNull() ?: return false
    if (start !in 0..0xFF00 || start % 256 != 0 || end != start + 255) return false
    return start !in SatelliteGlyphRanges
}

/**
 * Empty glyph sets intentionally omit unsupported scripts, both online and offline in this trial.
 */
internal val SatelliteGlyphSubset =
    MapResourceProvider(
        accepts = { omitSatelliteGlyphRange(it.url, it.kind) },
        load = { MapResourceLoad.Bytes(byteArrayOf()) },
    )
