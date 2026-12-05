package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new appearance/language/theme settings demo.
 *
 * The scene redraws the Appearance settings controls out of its own
 * composables. This anchors the demo to the real feature's strings and theme
 * model, and pins the English/Hindi string keys one-for-one because a missing
 * translation silently falls back at runtime.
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
}
