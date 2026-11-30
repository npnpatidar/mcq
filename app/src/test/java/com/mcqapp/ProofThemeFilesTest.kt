package com.mcqapp

import androidx.compose.ui.graphics.Color
import com.mcqapp.ui.theme.CustomTheme
import com.mcqapp.ui.theme.CustomThemeCodec
import com.mcqapp.ui.theme.ThemeSpec
import com.mcqapp.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Proof themes ship as files for the learner to import, not as built-in
 * entries in the picker. These tests push the shipped JSON through the real
 * import codec and check the scheme it derives, so a palette that would render
 * unreadable text fails here rather than after somebody imports it.
 */
class ProofThemeFilesTest {

    private val themeDir: File by lazy {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "themes")
            if (candidate.isDirectory) return@lazy candidate
            dir = dir.parentFile
        }
        error("themes not found above ${File("").absolutePath}")
    }

    private fun parse(fileName: String) = CustomThemeCodec.parse(File(themeDir, fileName).readText())

    @Test
    fun filesParseWithTheirNamesAndAllTwelveColours() {
        for (case in CASES) {
            val file = File(themeDir, case.fileName)
            assertTrue("missing theme file: ${file.path}", file.isFile)
            val parsed = parse(case.fileName)
            assertEquals(case.name, parsed.name)
            // ThemeSpec carries exactly the twelve six-digit seed colours the
            // import format accepts; compare them by role for a clear failure.
            assertEquals(coloursOf(case.spec), coloursOf(parsed.spec))
        }
    }

    @Test
    fun importedSchemesKeepTheOutlineVisibleInBothModes() {
        // buildScheme forces every text role to 4.5:1, so the outline is the
        // one contrast role that can actually fail on a sampled palette.
        for (case in CASES) {
            val parsed = parse(case.fileName)
            val theme = CustomTheme("proof-file-test", parsed.name, parsed.spec)
            for (dark in listOf(false, true)) {
                val s = theme.scheme(dark)
                val ratio = contrastRatio(s.outline, s.surface)
                assertTrue(
                    "${case.name} ${if (dark) "dark" else "light"}: outline is only " +
                        "%.2f:1".format(ratio),
                    ratio >= 3.0
                )
            }
        }
    }

    @Test
    fun lightAndDarkBackgroundsDiffer() {
        for (case in CASES) {
            val parsed = parse(case.fileName)
            val theme = CustomTheme("proof-file-test", parsed.name, parsed.spec)
            assertNotEquals(
                "${case.name}: light and dark backgrounds are identical",
                theme.scheme(false).background,
                theme.scheme(true).background
            )
        }
    }

    @Test
    fun bothFilesImportAsTwoDistinctThemes() {
        val themes = CASES.map { case ->
            val parsed = parse(case.fileName)
            CustomTheme("custom-${case.fileName.removeSuffix(".json")}", parsed.name, parsed.spec)
        }
        // importThemeText replaces an existing theme whose name matches
        // ignoring case, so equal names would collapse these two files into
        // one regardless of their different keys.
        val names = themes.map { it.name }
        assertEquals(2, names.size)
        assertFalse(names[0].equals(names[1], ignoreCase = true))
        assertEquals(2, CustomThemeCodec.decodeAll(CustomThemeCodec.encodeAll(themes)).size)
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
        "dark.background" to spec.darkBackground,
        "dark.surface" to spec.darkSurface,
        "dark.surfaceVariant" to spec.darkSurfaceVariant,
        "dark.onBackground" to spec.darkOnBackground
    )

    private data class ThemeFile(val fileName: String, val name: String, val spec: ThemeSpec)

    private companion object {
        // Both files carry the same two surface palettes so either still
        // derives a valid scheme if the device is in the other mode; only the
        // accents (and the name) come from the matching Proof variant.
        private val CASES = listOf(
            ThemeFile(
                fileName = "proof-light.json",
                name = "Proof Light",
                spec = ThemeSpec(
                    primary = Color(0xFF3D755D),
                    secondary = Color(0xFF5B65B9),
                    tertiary = Color(0xFF87691F),
                    error = Color(0xFFA44B42),
                    lightBackground = Color(0xFFF5F3ED),
                    lightSurface = Color(0xFFFAF9F5),
                    lightSurfaceVariant = Color(0xFFEFEDE6),
                    lightOnBackground = Color(0xFF2F312D),
                    darkBackground = Color(0xFF1E211E),
                    darkSurface = Color(0xFF282C27),
                    darkSurfaceVariant = Color(0xFF2C302A),
                    darkOnBackground = Color(0xFFDEDED5)
                )
            ),
            ThemeFile(
                fileName = "proof-dark.json",
                name = "Proof Dark",
                spec = ThemeSpec(
                    primary = Color(0xFF99BC9C),
                    secondary = Color(0xFFB0AFE0),
                    tertiary = Color(0xFFD3B45B),
                    error = Color(0xFFDC9488),
                    lightBackground = Color(0xFFF5F3ED),
                    lightSurface = Color(0xFFFAF9F5),
                    lightSurfaceVariant = Color(0xFFEFEDE6),
                    lightOnBackground = Color(0xFF2F312D),
                    darkBackground = Color(0xFF1E211E),
                    darkSurface = Color(0xFF282C27),
                    darkSurfaceVariant = Color(0xFF2C302A),
                    darkOnBackground = Color(0xFFDEDED5)
                )
            )
        )
    }
}
