package com.mcqapp

import androidx.compose.ui.graphics.Color
import com.mcqapp.ui.theme.CustomTheme
import com.mcqapp.ui.theme.CustomThemeCodec
import com.mcqapp.ui.theme.ThemeSpec
import com.mcqapp.ui.theme.buildScheme
import com.mcqapp.ui.theme.contrastRatio
import com.mcqapp.ui.theme.readableOn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Proof ships as one importable file for the learner, not as a built-in theme.
 * This test pushes the shipped JSON through the real import codec and checks
 * both mode palettes and the scheme each one derives, so a palette that would
 * render unreadable text fails here rather than after somebody imports it.
 */
class ProofThemeFilesTest {

    private val themeFile: File by lazy {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "themes/proof.json")
            if (candidate.isFile) return@lazy candidate
            dir = dir.parentFile
        }
        error("themes/proof.json not found above ${File("").absolutePath}")
    }

    private fun parse() = CustomThemeCodec.parse(themeFile.readText())

    @Test
    fun fileParsesWithItsNameAndEverySurfaceAndPerModeAccent() {
        assertTrue("missing theme file: ${themeFile.path}", themeFile.isFile)
        val parsed = parse()
        assertEquals("Proof", parsed.name)
        // ThemeSpec's shared seeds come from the light block because the file
        // pins no top-level accents; the per-mode fields are the real palette.
        assertEquals(coloursOf(EXPECTED), coloursOf(parsed.spec))
    }

    @Test
    fun eachModeUsesItsOwnProofGreenAfterDerivation() {
        val spec = parse().spec
        val light = buildScheme(spec, false)
        val dark = buildScheme(spec, true)
        assertEquals(readableOn(LIGHT_PRIMARY, LIGHT_SURFACE), light.primary)
        assertEquals(readableOn(DARK_PRIMARY, DARK_SURFACE), dark.primary)
        assertNotEquals("both modes derived the same green", light.primary, dark.primary)
        assertTrue(
            "light primary lost its green hue: ${light.primary}",
            light.primary.green > light.primary.red && light.primary.green > light.primary.blue
        )
        assertTrue(
            "dark primary lost its green hue: ${dark.primary}",
            dark.primary.green > dark.primary.red && dark.primary.green > dark.primary.blue
        )
    }

    @Test
    fun importedSchemeKeepsTheOutlineVisibleInBothModes() {
        // buildScheme forces every text role to 4.5:1, so the outline is the
        // one contrast role that can actually fail on a sampled palette.
        val parsed = parse()
        val theme = CustomTheme("proof-file-test", parsed.name, parsed.spec)
        for (dark in listOf(false, true)) {
            val s = theme.scheme(dark)
            val ratio = contrastRatio(s.outline, s.surface)
            assertTrue(
                "${parsed.name} ${if (dark) "dark" else "light"}: outline is only " +
                    "%.2f:1".format(ratio),
                ratio >= 3.0
            )
        }
    }

    @Test
    fun lightAndDarkBackgroundsDiffer() {
        val parsed = parse()
        val theme = CustomTheme("proof-file-test", parsed.name, parsed.spec)
        assertNotEquals(
            "light and dark backgrounds are identical",
            theme.scheme(false).background,
            theme.scheme(true).background
        )
    }

    @Test
    fun perModeAccentsSurviveTheStoredRoundTrip() {
        val parsed = parse()
        val theme = CustomTheme("proof-file-test", parsed.name, parsed.spec)
        val decoded = CustomThemeCodec.decodeAll(CustomThemeCodec.encodeAll(listOf(theme))).single()
        assertEquals("Proof", decoded.name)
        assertEquals(coloursOf(parsed.spec), coloursOf(decoded.spec))
    }

    private fun coloursOf(spec: ThemeSpec) = listOf(
        "primary" to spec.primary,
        "secondary" to spec.secondary,
        "tertiary" to spec.tertiary,
        "error" to spec.error,
        "light.background" to spec.lightBackground,
        "light.surface" to spec.lightSurface,
        "light.surfaceVariant" to spec.lightSurfaceVariant,
        "light.onBackground" to spec.lightOnBackground,
        "light.primary" to spec.lightPrimary,
        "light.secondary" to spec.lightSecondary,
        "light.tertiary" to spec.lightTertiary,
        "light.error" to spec.lightError,
        "dark.background" to spec.darkBackground,
        "dark.surface" to spec.darkSurface,
        "dark.surfaceVariant" to spec.darkSurfaceVariant,
        "dark.onBackground" to spec.darkOnBackground,
        "dark.primary" to spec.darkPrimary,
        "dark.secondary" to spec.darkSecondary,
        "dark.tertiary" to spec.darkTertiary,
        "dark.error" to spec.darkError
    )

    private companion object {
        val LIGHT_PRIMARY = Color(0xFF3D755D)
        val DARK_PRIMARY = Color(0xFF99BC9C)
        val LIGHT_SURFACE = Color(0xFFFAF9F5)
        val DARK_SURFACE = Color(0xFF282C27)
        val EXPECTED = ThemeSpec(
            primary = LIGHT_PRIMARY,
            secondary = Color(0xFF5B65B9),
            tertiary = Color(0xFF87691F),
            error = Color(0xFFA44B42),
            lightBackground = Color(0xFFF5F3ED),
            lightSurface = LIGHT_SURFACE,
            lightSurfaceVariant = Color(0xFFEFEDE6),
            lightOnBackground = Color(0xFF2F312D),
            darkBackground = Color(0xFF1E211E),
            darkSurface = DARK_SURFACE,
            darkSurfaceVariant = Color(0xFF2C302A),
            darkOnBackground = Color(0xFFDEDED5),
            lightPrimary = LIGHT_PRIMARY,
            lightSecondary = Color(0xFF5B65B9),
            lightTertiary = Color(0xFF87691F),
            lightError = Color(0xFFA44B42),
            darkPrimary = DARK_PRIMARY,
            darkSecondary = Color(0xFFB0AFE0),
            darkTertiary = Color(0xFFD3B45B),
            darkError = Color(0xFFDC9488)
        )
    }
}
