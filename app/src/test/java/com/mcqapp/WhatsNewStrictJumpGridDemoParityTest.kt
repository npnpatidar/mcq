package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the strict-mode neutral jump grid what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real TestScreen jump grid, so
 * these pin it to the real strings and the one behaviour that matters: in
 * strict mode the grid shows only neutral question numbers, never answered or
 * flagged feedback colours. Resource key parity is checked so the en/hi pair
 * stays 1:1.
 */
class WhatsNewStrictJumpGridDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/StrictJumpGridDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealJumpGridStrings() {
        val scene = demo()
        // The toggle and grid chrome come from the real test screen, not demo copy.
        assertTrue(scene.contains("R.string.test_ux_jump_grid"))
        assertTrue(scene.contains("R.string.test_ux_jump_grid_hide"))
        assertTrue(scene.contains("R.string.questions"))
        assertTrue(scene.contains("R.string.position_progress_text"))
    }

    @Test
    fun theSceneShowsANeutralGridWithNoFeedbackColours() {
        val scene = demo()
        // Every cell uses the same neutral surface, like strict mode.
        assertTrue(scene.contains("MaterialTheme.colorScheme.surfaceVariant"))
        assertTrue(scene.contains("MaterialTheme.colorScheme.onSurfaceVariant"))
        // No answered/flagged verdict colours — the whole point of the feature.
        assertFalse(
            "strict-mode jump grid must not use verdict feedback colours",
            scene.contains("verdictColors()")
        )
        assertFalse(scene.contains("primaryContainer"))
        assertFalse(scene.contains("errorContainer"))
        assertFalse(scene.contains("tertiaryContainer"))
    }

    @Test
    fun theSceneScriptsOpeningTheGrid() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        assertTrue("final frame must show the grid", scene.contains("finalFrame"))
        assertTrue("final frame must end with the finger hidden", scene.contains("finger.hide()"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_TOGGLE)"))
        // The script opens the grid.
        assertTrue(scene.contains("showGrid = true"))
        assertTrue(scene.contains("showGrid = false"))
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_strict_jump_grid.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_strict_jump_grid_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_strict_jump_grid_title",
            "demo_strict_jump_grid_body",
            "demo_strict_jump_grid_demo_description",
            "demo_strict_jump_grid_question"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
    }

    @Test
    fun demoCopyNamesTheStrictNeutralJumpBehaviour() {
        val en = File("src/main/res/values/strings_demo_strict_jump_grid.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_strict_jump_grid_hi.xml").readText()
        // The copy must explain the core behaviour: strict mode, jump grid, no feedback.
        assertTrue(en.contains("strict"))
        assertTrue(en.contains("Jump to question"))
        assertTrue(en.contains("without seeing feedback"))
        assertTrue(en.contains("looks the same"))
        assertTrue(hi.contains("सख्त"))
        assertTrue(hi.contains("प्रश्न पर जाएँ"))
        assertTrue(hi.contains("बिना कोई प्रतिक्रिया देखे"))
    }
}
