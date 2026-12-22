package dev.mokveld.safari.map

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.maplibre.compose.network.MapResourceKind

class SatelliteGlyphSubsetTest {
    private fun glyph(start: Int) =
        "https://api.maptiler.com/fonts/Noto%20Sans%20Regular/$start-${start + 255}.pbf?key=test"

    @Test
    fun `Kruger labels with accents and punctuation retain their glyphs`() {
        for (character in "Skukuza São N’wanetsi – Ελληνικά Кириллица") {
            assertFalse(
                omitSatelliteGlyphRange(glyph(character.code / 256 * 256), MapResourceKind.Glyphs),
            )
        }
        assertTrue(omitSatelliteGlyphRange(glyph(0x4E00), MapResourceKind.Glyphs))
    }

    @Test
    fun `subset never intercepts imagery other providers or malformed glyph paths`() {
        assertFalse(omitSatelliteGlyphRange(glyph(0x4E00), MapResourceKind.Tile))
        assertFalse(
            omitSatelliteGlyphRange(
                glyph(0x4E00).replace("api.maptiler.com", "example.com"),
                MapResourceKind.Glyphs,
            ),
        )
        assertFalse(
            omitSatelliteGlyphRange(
                "https://api.maptiler.com/fonts/Font/100-200.pbf",
                MapResourceKind.Glyphs,
            ),
        )
        assertFalse(omitSatelliteGlyphRange("invalid URI", MapResourceKind.Glyphs))
    }
}
