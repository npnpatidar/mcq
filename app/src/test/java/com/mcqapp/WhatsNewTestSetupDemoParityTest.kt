package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the test-setup what's-new demo.
 *
 * The scene redraws the test setup sheet out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real setup sheet uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewTestSetupDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealTestSetupLabels() {
        val scene = source("TestSetupDemo.kt")
        // The real setup sheet uses these labels for its title, type, count and options.
        assertTrue(
            "the scene must use the real Start a test title",
            scene.contains("R.string.test_setup_title")
        )
        assertTrue(
            "the scene must use the real Test type label",
            scene.contains("R.string.test_setup_type")
        )
        assertTrue(
            "the scene must use the real Random type label",
            scene.contains("R.string.test_setup_type_random")
        )
        assertTrue(
            "the scene must use the real Length label",
            scene.contains("R.string.test_setup_length")
        )
        assertTrue(
            "the scene must use the real Time label",
            scene.contains("R.string.test_setup_time")
        )
        assertTrue(
            "the scene must use the real Minutes label",
            scene.contains("R.string.test_setup_minutes")
        )
        assertTrue(
            "the scene must use the real Start action",
            scene.contains("R.string.test_setup_start")
        )
    }

    @Test
    fun theSceneTargetsStartAndDeclaresAFinalFrame() {
        val scene = source("TestSetupDemo.kt")
        assertTrue(
            "Start must be a demo target",
            scene.contains("demoTarget(targets, TARGET_START)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_test_setup.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_test_setup_hi.xml")
        assertEquals("en/hi demo_test_setup key sets must match", en, hi)
        assertTrue("expected demo_test_setup title", en.contains("demo_test_setup_title"))
        assertTrue("expected demo_test_setup body", en.contains("demo_test_setup_body"))
        assertTrue(
            "expected demo_test_setup description",
            en.contains("demo_test_setup_demo_description")
        )
        assertTrue(
            "expected demo_test_setup paper name",
            en.contains("demo_test_setup_paper_name")
        )
    }
}
