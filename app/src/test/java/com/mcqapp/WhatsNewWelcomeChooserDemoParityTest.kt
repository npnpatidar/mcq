package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the first-run welcome chooser what's-new demo.
 *
 * The scene redraws the welcome chooser out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real chooser uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewWelcomeChooserDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealWelcomeChooserLabels() {
        val scene = source("WelcomeChooserDemo.kt")
        // The real chooser names its title, body, and the three options with
        // these strings (LibraryScreen's first-run AlertDialog).
        assertTrue(
            "the scene must use the real chooser title",
            scene.contains("R.string.of_welcome_title")
        )
        assertTrue(
            "the scene must use the real chooser body",
            scene.contains("R.string.of_welcome_body")
        )
        assertTrue(
            "the scene must use the real sample option",
            scene.contains("R.string.of_welcome_sample")
        )
        assertTrue(
            "the scene must use the real create option",
            scene.contains("R.string.of_welcome_create")
        )
        assertTrue(
            "the scene must use the real import option",
            scene.contains("R.string.of_welcome_import")
        )
    }

    @Test
    fun theSceneTargetsTheSampleOption() {
        val scene = source("WelcomeChooserDemo.kt")
        assertTrue(
            "sample option must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SAMPLE)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_welcome_chooser.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_welcome_chooser_hi.xml")
        assertEquals("en/hi demo_welcome_chooser key sets must match", en, hi)
        assertTrue("expected demo_welcome_chooser title", en.contains("demo_welcome_chooser_title"))
        assertTrue("expected demo_welcome_chooser body", en.contains("demo_welcome_chooser_body"))
        assertTrue(
            "expected demo_welcome_chooser description",
            en.contains("demo_welcome_chooser_demo_description")
        )
    }
}
