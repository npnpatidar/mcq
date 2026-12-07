package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new appearance/language/theme settings demo.
 *
 * The scene redraws the Appearance settings controls out of its own
 * composables. This anchors the demo to the real feature's strings, the real
 * section order and the real controls, and pins the English/Hindi string keys
 * one-for-one because a missing translation silently falls back at runtime.
 */
class WhatsNewAppearanceSettingsDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/AppearanceSettingsDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): Set<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

    @Test
    fun theSceneUsesTheRealAppearanceAndLanguageStrings() {
        val scene = source()
        assertTrue(
            "the demo must be the expected composable",
            scene.contains("internal fun AppearanceSettingsDemo(")
        )
        assertTrue("theme mode label must use the real string", scene.contains("R.string.theme"))
        assertTrue("dark mode must use the real string", scene.contains("R.string.theme_dark"))
        assertTrue("light mode must use the real string", scene.contains("R.string.theme_light"))
        assertTrue("system theme must use the real string", scene.contains("R.string.theme_system_default"))
        assertTrue("language label must use the real string", scene.contains("R.string.language"))
        assertTrue("Hindi option must use the real string", scene.contains("R.string.language_hindi"))
        assertTrue("English option must use the real string", scene.contains("R.string.language_english"))
        assertTrue("system language must use the real string", scene.contains("R.string.language_system"))
        assertTrue("colour theme label must use the real string", scene.contains("R.string.color_theme"))
    }

    @Test
    fun theSceneUsesRealThemeModelAndStagesDarkThemeAndHindi() {
        val scene = source()
        assertTrue("the demo must use the real AppTheme model", scene.contains("AppTheme.NORD"))
        assertTrue("the demo must start from a real default theme", scene.contains("AppTheme.MATERIAL"))
        assertTrue("the demo must show theme swatches from the real theme", scene.contains("previewColors("))
        assertTrue("dark mode target must be registered", scene.contains("TARGET_THEME_DARK"))
        assertTrue("colour theme target must be registered", scene.contains("TARGET_THEME_PICKER"))
        assertTrue("Hindi target must be registered", scene.contains("TARGET_LANGUAGE_HINDI"))
        // The script/final frame selects Dark, a colour theme, and Hindi.
        assertTrue("script must select dark mode", scene.contains("themeMode = \"dark\""))
        assertTrue("script must select Hindi", scene.contains("language = \"hi\""))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // No activity recreation in the demo.
        assertTrue("demo must not recreate activity", !scene.contains("recreate("))
    }

    @Test
    fun theSectionDrawsTheRealControls() {
        val scene = source()
        // The section starts expanded, because the real Settings screen does.
        assertTrue(
            "the Appearance section must start expanded",
            scene.contains("expanded = true")
        )
        // The chevrons are the real expand icons.
        assertTrue(
            "the expanded section must use the real chevron-down icon",
            scene.contains("Icons.Default.KeyboardArrowDown")
        )
        assertFalse(
            "the section must not draw chevrons as text glyphs",
            scene.contains("\"\u25be\"") || scene.contains("\"\u25b8\"")
        )
        // The colour theme menu lists the app's own entries, all of them.
        assertTrue(
            "the theme menu must iterate the real theme entries",
            scene.contains("AppTheme.entries.forEach")
        )
        assertFalse(
            "the theme menu must not list a hand-picked four",
            scene.contains("listOf(AppTheme.MATERIAL, AppTheme.DRACULA")
        )
        // The text-size block draws the real four options and the preview sentence.
        assertTrue(
            "the text-size block must render the real FontScale options",
            scene.contains("FontScale.OPTIONS.forEach")
        )
        assertTrue(
            "the text-size block must show the real preview sentence",
            scene.contains("R.string.preview_the_quick_brown_fox_jumps_over_13_lazy_dogs")
        )
        assertFalse(
            "the text-size block must not keep a hardcoded English label",
            scene.contains("\"100% (Default)\"")
        )
        // The privacy and feedback rows are the real switch rows.
        assertTrue(
            "the privacy block must use the real switch row",
            scene.contains("R.string.load_remote_images")
        )
        assertTrue(
            "the feedback block must use the real switch row",
            scene.contains("R.string.haptic_feedback")
        )
        // Choosing Hindi changes the rows to Hindi, like the real section.
        assertTrue(
            "the language rows must follow the chosen language",
            scene.contains("hindiResources.getString(R.string.language_hindi)")
        )
    }

    @Test
    fun theSceneFitsTheStageThroughAFixedViewport() {
        val scene = source()
        // Height rule: the section is longer than the stage, so the scene shows
        // it through a fixed viewport and never lets an inner scroll hand the
        // fit the whole content height.
        assertFalse(
            "the scene must not scroll an inner block",
            scene.contains("verticalScroll")
        )
        assertTrue(
            "the scene must show the section through a fixed viewport",
            scene.contains("APPEARANCE_VIEWPORT") && scene.contains("clipToBounds()")
        )
        assertTrue(
            "the viewport must scroll the acted-on part into view",
            scene.contains("boundsInRoot()")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_appearance_settings.xml"))
        val hi = stringNames(res("values-hi/strings_demo_appearance_settings_hi.xml"))
        val expected = setOf(
            "demo_appearance_settings_title",
            "demo_appearance_settings_body",
            "demo_appearance_settings_demo_description"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }

    /**
     * The owner's animated-tap ruling: the finger is theatre and never
     * dispatches a touch, so every tap in the script must be answered by a
     * visible state change. A tap the scene does not answer is a defect — the
     * finger taps a control and nothing moves on screen.
     */
    @Test
    fun everyTapInTheScriptAnswersWithAStateChange() {
        val scene = source()
        val script = scriptBlock(scene)
        val taps = script.split("finger.tap()").drop(1)
        assertTrue("the script must tap at least once", taps.isNotEmpty())
        taps.forEachIndexed { index, after ->
            assertTrue(
                "tap ${index + 1} must be followed by a state change: a tap the " +
                    "scene does not answer is a dead tap",
                Regex("""^            \w+ = """, RegexOption.MULTILINE).containsMatchIn(after)
            )
        }
    }

    /** The scene's script block: the lambda DemoLoop runs, up to its own closing brace. */
    private fun scriptBlock(scene: String): String {
        val after = scene.substringAfter("script = {")
        val end = Regex("""^        \}$""", RegexOption.MULTILINE).find(after)
        return if (end != null) after.substring(0, end.range.first) else after
    }
}