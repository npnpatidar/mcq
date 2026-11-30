package com.mcqapp

import androidx.compose.ui.graphics.Color
import com.mcqapp.ui.theme.CustomTheme
import com.mcqapp.ui.theme.CustomThemeCodec
import com.mcqapp.ui.theme.InvalidThemeException
import com.mcqapp.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure-JVM coverage for tinted-theming scheme imports. The palettes here are
 * representative of the documented common and legacy YAML shapes, including
 * inline comments and Base24's extra palette entries.
 */
class Base16ThemeTest {

    @Test
    fun currentSchemeYamlMapsEveryRoleAndPassesAA() {
        val parsed = CustomThemeCodec.parse(CURRENT_DARK)
        val spec = parsed.spec

        assertEquals("Corpus Dark", parsed.name)
        // One variant per file: the shared accents come from base0D/0E/0B/08.
        assertEquals(Color(0xFF61AFEF), spec.primary)
        assertEquals(Color(0xFFC678DD), spec.secondary)
        assertEquals(Color(0xFF4EC9B0), spec.tertiary)
        assertEquals(Color(0xFFE06C75), spec.error)
        assertEquals(Color(0xFF101820), spec.darkBackground)
        assertEquals(Color(0xFF1B2530), spec.darkSurface)
        assertEquals(Color(0xFF2C3947), spec.darkSurfaceVariant)
        assertEquals(Color(0xFFD6E2EE), spec.darkOnBackground)
        assertNull(spec.lightPrimary)
        assertNull(spec.darkPrimary)
        assertValidBothModes(parsed)
    }

    @Test
    fun legacyTopLevelSchemeUsesTheSameMapping() {
        val parsed = CustomThemeCodec.parse(LEGACY)

        assertEquals("Legacy Night", parsed.name)
        assertEquals(CustomThemeCodec.parse(CURRENT_DARK).spec, parsed.spec)
    }

    @Test
    fun base24ExtraPaletteKeysAreIgnored() {
        val withExtras = CURRENT_DARK + """
            
              base10: "#3d3a38"
              base11: "#1e1d1c"
              base12: "#e8bbd0"
              base13: "#4a4543"
              base14: "#2c3947"
              base15: "#cdab53"
              base16: "#5a6b7d"
              base17: "#ffffff"
        """.trimIndent()

        assertEquals(CustomThemeCodec.parse(CURRENT_DARK).spec, CustomThemeCodec.parse(withExtras).spec)
    }

    @Test
    fun bareUppercaseHexParsesLikeHashedLowercase() {
        val noHashUpper = CURRENT_DARK.replace(Regex("#[0-9a-fA-F]{6}")) {
            it.value.removePrefix("#").uppercase()
        }

        assertEquals(CustomThemeCodec.parse(CURRENT_DARK).spec, CustomThemeCodec.parse(noHashUpper).spec)
    }

    @Test
    fun aLightSchemeDerivesItsDarkCounterpart() {
        val parsed = CustomThemeCodec.parse(LIGHT)

        assertEquals(Color(0xFFF7F5EF), parsed.spec.lightBackground)
        assertEquals(Color(0xFF2F312D), parsed.spec.lightOnBackground)
        assertNotEquals(parsed.spec.lightBackground, parsed.spec.darkBackground)
        assertTrue(
            "derived dark background should be darker",
            luminanceOf(parsed.spec.darkBackground) < luminanceOf(parsed.spec.lightBackground)
        )
        assertValidBothModes(parsed)
    }

    @Test
    fun aDarkSchemeDerivesItsLightCounterpart() {
        val parsed = CustomThemeCodec.parse(CURRENT_DARK)

        assertNotEquals(parsed.spec.lightBackground, parsed.spec.darkBackground)
        assertTrue(
            "derived light background should be lighter",
            luminanceOf(parsed.spec.lightBackground) > luminanceOf(parsed.spec.darkBackground)
        )
        assertValidBothModes(parsed)
    }

    @Test
    fun anUnquotedVariantIsAccepted() {
        assertEquals("Corpus Light", CustomThemeCodec.parse(LIGHT).name)
    }

    @Test
    fun anUnknownVariantIsInferredFromTheBackground() {
        val explicit = CustomThemeCodec.parse(CURRENT_DARK).spec
        val sepia = CustomThemeCodec.parse(
            CURRENT_DARK.replace("variant: \"dark\"", "variant: \"sepia\"")
        ).spec

        // The tinted spec allows a variant to be anything; a dark base00 still
        // selects the dark palette rather than rejecting the scheme.
        assertEquals(explicit, sepia)
    }

    @Test
    fun invalidSchemesUseTheFriendlyRejection() {
        val missingBase = CURRENT_DARK.lines()
            .filterNot { it.trimStart().startsWith("base0F", ignoreCase = true) }
            .joinToString("\n")
        assertInvalid(missingBase)
        assertInvalid(CURRENT_DARK.replace("\"#101820\"", "\"#12345\""))
        assertInvalid(CURRENT_DARK.replace("\"Corpus Dark\"", "\"\""))
    }

    @Test
    fun aJsonFileStillGoesThroughTheJsonPath() {
        val parsed = CustomThemeCodec.parse(JSON_THEME)

        assertEquals("Json Theme", parsed.name)
        assertEquals(Color(0xFF7AA2F7), parsed.spec.primary)
        // A mode-specific accent is only representable by the JSON path.
        assertEquals(Color(0xFF123456), parsed.spec.lightPrimary)
        assertNull(parsed.spec.darkPrimary)
    }

    @Test
    fun yamlMimeTypesAreAdvertisedByTheThemePicker() {
        val screen = File("src/main/java/com/mcqapp/ui/settings/SettingsScreen.kt").readText()
        for (mime in listOf("application/yaml", "text/yaml", "application/x-yaml")) {
            assertTrue("theme picker does not advertise $mime", screen.contains("\"$mime\""))
        }
    }

    private fun assertInvalid(source: String) {
        val rejection = assertThrows(InvalidThemeException::class.java) {
            CustomThemeCodec.parse(source)
        }
        assertEquals(R.string.final_theme_invalid, rejection.resId)
        assertTrue(rejection.args.isEmpty())
    }

    private fun assertValidBothModes(parsed: com.mcqapp.ui.theme.ParsedCustomTheme) {
        val theme = CustomTheme("test", parsed.name, parsed.spec)
        for (dark in listOf(false, true)) {
            val s = theme.scheme(dark)
            assertTrue(contrastRatio(s.onBackground, s.background) >= 4.5)
            assertTrue(contrastRatio(s.onSurface, s.surface) >= 4.5)
            assertTrue(contrastRatio(s.primary, s.surface) >= 4.5)
            assertTrue(
                "${if (dark) "dark" else "light"} outline is only %.2f:1".format(
                    contrastRatio(s.outline, s.surface)
                ),
                contrastRatio(s.outline, s.surface) >= 3.0
            )
        }
    }

    private fun luminanceOf(color: Color): Double =
        com.mcqapp.ui.theme.luminance(color)

    private companion object {
        val CURRENT_DARK = """
            system: "base16"
            name: "Corpus Dark"
            slug: "corpus-dark"
            author: "Ada Lovelace"
            description: "A test palette with comments"
            variant: "dark"
            palette:
              base00: "#101820" # background
              base01: "#1b2530" # surface
              base02: "#2c3947" # surfaceVariant
              base03: "#3d4c5c"
              base04: "#5a6b7d"
              base05: "#d6e2ee" # onBackground
              base06: "#e8f0f7"
              base07: "#ffffff"
              base08: "#e06c75" # error
              base09: "#e8bbd0"
              base0A: "#fded02"
              base0B: "#4ec9b0" # tertiary
              base0C: "#b5e4f4"
              base0D: "#61afef" # primary
              base0E: "#c678dd" # secondary
              base0F: "#cdab53"
        """.trimIndent()

        val LEGACY = """
            scheme: "Legacy Night"
            author: "Grace Hopper"
            description: "deprecated shape"
            base00: "101820"
            base01: "1b2530"
            base02: "2c3947"
            base03: "3d4c5c"
            base04: "5a6b7d"
            base05: "d6e2ee"
            base06: "e8f0f7"
            base07: "ffffff"
            base08: "e06c75"
            base09: "e8bbd0"
            base0A: "fded02"
            base0B: "4ec9b0"
            base0C: "b5e4f4"
            base0D: "61afef"
            base0E: "c678dd"
            base0F: "cdab53"
        """.trimIndent()

        val LIGHT = """
            system: "base16"
            name: "Corpus Light"
            author: "Ada Lovelace"
            variant: light
            palette:
              base00: "f7f5ef"
              base01: "ffffff"
              base02: "e6e2d8"
              base03: "c9c5b9"
              base04: "8c887e"
              base05: "2f312d"
              base06: "1c1d1a"
              base07: "000000"
              base08: "a44b42"
              base09: "b5752e"
              base0A: "87691f"
              base0B: "3d755d"
              base0C: "4b7d8a"
              base0D: "3d5fbf"
              base0E: "5b65b9"
              base0F: "7a5a3a"
        """.trimIndent()

        val JSON_THEME = """
            {
              "name": "Json Theme",
              "primary": "#7aa2f7",
              "secondary": "#bb9af7",
              "tertiary": "#7dcfff",
              "error": "#f7768e",
              "light": {
                "background": "#e6e7ed",
                "surface": "#ffffff",
                "surfaceVariant": "#c4c8da",
                "onBackground": "#3760bf",
                "primary": "#123456"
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
