package com.mcqapp

import androidx.compose.ui.graphics.Color
import com.mcqapp.ui.theme.CustomTheme
import com.mcqapp.ui.theme.CustomThemeCodec
import com.mcqapp.ui.theme.InvalidThemeException
import com.mcqapp.ui.theme.ThemeSpec
import com.mcqapp.ui.theme.buildScheme
import com.mcqapp.ui.theme.contrastRatio
import com.mcqapp.ui.theme.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM coverage for the one-file theme format: old files must parse into
 * exactly the seed they always did, a file may pin a different accent per
 * mode, and a file with just one palette must derive the other deterministically.
 */
class CustomThemeFormatTest {

    @Test
    fun anOldShapeFileProducesExactlyTheOldSpec() {
        val spec = CustomThemeCodec.parse(OLD_SHAPE).spec

        assertEquals(OLD_SPEC, spec)
        // Explicitly, not just through data-class equality: a shared accent
        // must not be mistaken for a mode-specific override.
        assertNull(spec.lightPrimary)
        assertNull(spec.lightSecondary)
        assertNull(spec.lightTertiary)
        assertNull(spec.lightError)
        assertNull(spec.darkPrimary)
        assertNull(spec.darkSecondary)
        assertNull(spec.darkTertiary)
        assertNull(spec.darkError)
    }

    @Test
    fun aBomPrefixedJsonFileParsesIdentically() {
        val plain = CustomThemeCodec.parse(OLD_SHAPE)

        val withBom = CustomThemeCodec.parse("\uFEFF$OLD_SHAPE")
        val withSpaceThenBom = CustomThemeCodec.parse("  \r\n\uFEFF$OLD_SHAPE")

        assertEquals(plain.name, withBom.name)
        assertEquals(plain.spec, withBom.spec)
        assertEquals(plain.spec, withSpaceThenBom.spec)
        // A genuinely broken file still gets the friendly rejection.
        assertInvalid("\uFEFF{not json")
    }

    @Test
    fun twoModesCanPinDifferentAccentsAndTheSchemeUsesEach() {
        val spec = CustomThemeCodec.parse(TWO_MODE_ACCENTS).spec

        // No top-level accents: the shared seed comes from the first mode that
        // supplies them, but neither mode loses its own override.
        assertEquals(Color(0xFF1F5FD0), spec.primary)
        assertEquals(Color(0xFF1F5FD0), spec.lightPrimary)
        assertEquals(Color(0xFF6D28D9), spec.lightSecondary)
        assertEquals(Color(0xFF0F766E), spec.lightTertiary)
        assertEquals(Color(0xFFB91C1C), spec.lightError)
        assertEquals(Color(0xFFFF9E64), spec.darkPrimary)
        assertEquals(Color(0xFFC792EA), spec.darkSecondary)
        assertEquals(Color(0xFF7FDBCA), spec.darkTertiary)
        assertEquals(Color(0xFFF7768E), spec.darkError)

        val light = buildScheme(spec, false).primary
        val dark = buildScheme(spec, true).primary
        assertNotEquals(light, dark)
        // The blue light accent and the orange dark accent keep their hue
        // family after readableOn(): neither was deepened past recognition.
        assertTrue("light accent should stay blue", light.blue > light.red)
        assertTrue("dark accent should stay orange", dark.red > dark.blue)
    }

    @Test
    fun accentsInOneModeOnlyAreStillAValidSharedSeed() {
        val spec = CustomThemeCodec.parse(ACCENT_IN_LIGHT_ONLY).spec

        assertEquals(Color(0xFF1F5FD0), spec.primary)
        assertEquals(Color(0xFF1F5FD0), spec.lightPrimary)
        assertNull(spec.darkPrimary)
        // The dark mode has no override, so it derives from the same blue seed
        // (buildScheme may lighten it for contrast on the dark surface).
        val darkPrimary = buildScheme(spec, true).primary
        assertTrue("shared seed should stay blue", darkPrimary.blue > darkPrimary.red)
    }

    @Test
    fun aLightOnlyPaletteDerivesADarkOneWithAAContrast() {
        val spec = CustomThemeCodec.parse(LIGHT_ONLY).spec

        assertEquals(Color(0xFFF5F3ED), spec.lightBackground)
        assertEquals(Color(0xFFFAF9F5), spec.lightSurface)
        assertEquals(Color(0xFFEFEDE6), spec.lightSurfaceVariant)
        assertEquals(Color(0xFF2F312D), spec.lightOnBackground)
        assertValidDerivedModes(spec, fromLight = true)
    }

    @Test
    fun aDarkOnlyPaletteDerivesALightOneWithAAContrast() {
        val spec = CustomThemeCodec.parse(DARK_ONLY).spec

        assertEquals(Color(0xFF1E211E), spec.darkBackground)
        assertEquals(Color(0xFF282C27), spec.darkSurface)
        assertEquals(Color(0xFF2C302A), spec.darkSurfaceVariant)
        assertEquals(Color(0xFFDEDED5), spec.darkOnBackground)
        assertValidDerivedModes(spec, fromLight = false)
    }

    @Test
    fun incompleteFilesAreRejectedWithTheFriendlyReason() {
        assertInvalid(NO_ACCENTS)
        assertInvalid(NO_MODES)
        assertInvalid(PARTIAL_SURFACES)
        assertInvalid(
            TWO_MODE_ACCENTS.replace("\"#ff9e64\"", "\"#12345\"")
        )
    }

    @Test
    fun storedRoundTripKeepsPerModeAccentsAndTheirExplicitness() {
        val parsed = CustomThemeCodec.parse(TWO_MODE_ACCENTS)
        val theme = CustomTheme("custom-split", parsed.name, parsed.spec)

        val stored = CustomThemeCodec.encodeAll(listOf(theme))
        val decoded = CustomThemeCodec.decodeAll(stored).single()

        assertEquals(theme.spec, decoded.spec)
        assertEquals(theme.spec.lightPrimary, decoded.spec.lightPrimary)
        assertEquals(theme.spec.lightSecondary, decoded.spec.lightSecondary)
        assertEquals(theme.spec.lightTertiary, decoded.spec.lightTertiary)
        assertEquals(theme.spec.lightError, decoded.spec.lightError)
        assertEquals(theme.spec.darkPrimary, decoded.spec.darkPrimary)
        assertEquals(theme.spec.darkSecondary, decoded.spec.darkSecondary)
        assertEquals(theme.spec.darkTertiary, decoded.spec.darkTertiary)
        assertEquals(theme.spec.darkError, decoded.spec.darkError)
        // A second encode is byte-identical: explicit accents stay explicit,
        // and the absent ones stay absent rather than turning into nulls.
        assertEquals(stored, CustomThemeCodec.encodeAll(listOf(decoded)))
    }

    @Test
    fun aSharedAccentStoredFromAnOldShapeFileStaysDerived() {
        val parsed = CustomThemeCodec.parse(OLD_SHAPE)
        val theme = CustomTheme("custom-old", parsed.name, parsed.spec)

        val stored = CustomThemeCodec.encodeAll(listOf(theme))

        assertTrue(stored.contains("#7AA2F7"))
        assertFalseContains(stored, "\"lightPrimary\"")
        assertFalseContains(stored, "\"darkPrimary\"")
        assertEquals(OLD_SPEC, CustomThemeCodec.decodeAll(stored).single().spec)
    }

    @Test
    fun oldStoredEntriesStillDecode() {
        val raw = "[{\"key\":\"old\",\"file\":$OLD_SHAPE}]"

        val decoded = CustomThemeCodec.decodeAll(raw)

        assertEquals(1, decoded.size)
        assertEquals("old", decoded[0].key)
        assertEquals("Midnight", decoded[0].name)
        assertEquals(OLD_SPEC, decoded[0].spec)
    }

    @Test
    fun aDerivedPaletteIsByteStableAcrossStorage() {
        val parsed = CustomThemeCodec.parse(LIGHT_ONLY)
        val theme = CustomTheme("custom-light", parsed.name, parsed.spec)

        val decoded = CustomThemeCodec.decodeAll(CustomThemeCodec.encodeAll(listOf(theme))).single()

        // The derivation is rounded to the file's 8-bit channels, so writing
        // and reading a derived mode does not shift its colours.
        assertEquals(theme.spec, decoded.spec)
    }

    private fun assertValidDerivedModes(spec: ThemeSpec, fromLight: Boolean) {
        val light = buildScheme(spec, false)
        val dark = buildScheme(spec, true)
        assertNotEquals(light.background, dark.background)
        if (fromLight) {
            assertTrue(luminance(spec.darkBackground) < luminance(spec.lightBackground))
            assertTrue(luminance(spec.darkSurfaceVariant) < luminance(spec.lightSurfaceVariant))
            assertTrue(luminance(spec.darkOnBackground) > luminance(spec.lightOnBackground))
        } else {
            assertTrue(luminance(spec.lightBackground) > luminance(spec.darkBackground))
            assertTrue(luminance(spec.lightSurfaceVariant) > luminance(spec.darkSurfaceVariant))
            assertTrue(luminance(spec.lightOnBackground) < luminance(spec.darkOnBackground))
        }
        for (scheme in listOf(light, dark)) {
            assertTrue(
                "outline is only %.2f:1".format(contrastRatio(scheme.outline, scheme.surface)),
                contrastRatio(scheme.outline, scheme.surface) >= 3.0
            )
        }
    }

    private fun assertInvalid(json: String) {
        val rejection = assertThrows(InvalidThemeException::class.java) {
            CustomThemeCodec.parse(json)
        }
        assertEquals(R.string.final_theme_invalid, rejection.resId)
        assertTrue(rejection.args.isEmpty())
    }

    private fun assertFalseContains(haystack: String, needle: String) {
        assertTrue("$needle should be omitted from $haystack", !haystack.contains(needle))
    }

    private companion object {
        val OLD_SHAPE = """
            {
              "name": "Midnight",
              "primary": "#7aa2f7",
              "secondary": "#bb9af7",
              "tertiary": "#7dcfff",
              "error": "#f7768e",
              "light": {
                "background": "#e6e7ed",
                "surface": "#ffffff",
                "surfaceVariant": "#c4c8da",
                "onBackground": "#3760bf"
              },
              "dark": {
                "background": "#1a1b26",
                "surface": "#16161e",
                "surfaceVariant": "#292e42",
                "onBackground": "#c0caf5"
              }
            }
        """.trimIndent()

        val OLD_SPEC = ThemeSpec(
            primary = Color(0xFF7AA2F7),
            secondary = Color(0xFFBB9AF7),
            tertiary = Color(0xFF7DCFFF),
            error = Color(0xFFF7768E),
            lightBackground = Color(0xFFE6E7ED),
            lightSurface = Color(0xFFFFFFFF),
            lightSurfaceVariant = Color(0xFFC4C8DA),
            lightOnBackground = Color(0xFF3760BF),
            darkBackground = Color(0xFF1A1B26),
            darkSurface = Color(0xFF16161E),
            darkSurfaceVariant = Color(0xFF292E42),
            darkOnBackground = Color(0xFFC0CAF5)
        )

        val TWO_MODE_ACCENTS = """
            {
              "name": "Split",
              "light": {
                "background": "#eef2ff",
                "surface": "#ffffff",
                "surfaceVariant": "#d9e2f5",
                "onBackground": "#1b2559",
                "primary": "#1f5fd0",
                "secondary": "#6d28d9",
                "tertiary": "#0f766e",
                "error": "#b91c1c"
              },
              "dark": {
                "background": "#111827",
                "surface": "#16161e",
                "surfaceVariant": "#292e42",
                "onBackground": "#e5e7eb",
                "primary": "#ff9e64",
                "secondary": "#c792ea",
                "tertiary": "#7fdbca",
                "error": "#f7768e"
              }
            }
        """.trimIndent()

        val ACCENT_IN_LIGHT_ONLY = """
            {
              "name": "One Mode Accents",
              "light": {
                "background": "#ffffff",
                "surface": "#ffffff",
                "surfaceVariant": "#e0e0e0",
                "onBackground": "#202020",
                "primary": "#1f5fd0",
                "secondary": "#6d28d9",
                "tertiary": "#0f766e",
                "error": "#b91c1c"
              },
              "dark": {
                "background": "#111827",
                "surface": "#16161e",
                "surfaceVariant": "#292e42",
                "onBackground": "#e5e7eb"
              }
            }
        """.trimIndent()

        val LIGHT_ONLY = """
            {
              "name": "Only Light",
              "primary": "#3d755d",
              "secondary": "#5b65b9",
              "tertiary": "#87691f",
              "error": "#a44b42",
              "light": {
                "background": "#f5f3ed",
                "surface": "#faf9f5",
                "surfaceVariant": "#efede6",
                "onBackground": "#2f312d"
              }
            }
        """.trimIndent()

        val DARK_ONLY = """
            {
              "name": "Only Dark",
              "primary": "#99bc9c",
              "secondary": "#b0afe0",
              "tertiary": "#d3b45b",
              "error": "#dc9488",
              "dark": {
                "background": "#1e211e",
                "surface": "#282c27",
                "surfaceVariant": "#2c302a",
                "onBackground": "#deded5"
              }
            }
        """.trimIndent()

        val NO_ACCENTS = """
            {
              "name": "No Accents",
              "light": {
                "background": "#ffffff",
                "surface": "#ffffff",
                "surfaceVariant": "#e0e0e0",
                "onBackground": "#202020"
              },
              "dark": {
                "background": "#111827",
                "surface": "#16161e",
                "surfaceVariant": "#292e42",
                "onBackground": "#e5e7eb"
              }
            }
        """.trimIndent()

        val NO_MODES = """
            {
              "name": "No Modes",
              "primary": "#7aa2f7",
              "secondary": "#bb9af7",
              "tertiary": "#7dcfff",
              "error": "#f7768e"
            }
        """.trimIndent()

        val PARTIAL_SURFACES = """
            {
              "name": "Partial",
              "primary": "#7aa2f7",
              "secondary": "#bb9af7",
              "tertiary": "#7dcfff",
              "error": "#f7768e",
              "light": {
                "background": "#e6e7ed",
                "surface": "#ffffff",
                "onBackground": "#3760bf"
              },
              "dark": {
                "background": "#1a1b26",
                "surface": "#16161e",
                "surfaceVariant": "#292e42",
                "onBackground": "#c0caf5"
              }
            }
        """.trimIndent()
    }
}
