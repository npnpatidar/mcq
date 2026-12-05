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
    fun theSceneIsAFullStrictTestScreen() {
        val scene = demo()
        // Full test-screen chrome, not a snippet.
        assertTrue("back affordance", scene.contains("R.string.back"))
        assertTrue("timer", scene.contains("R.string.r2_test_time_remaining"))
        assertTrue("save and exit", scene.contains("R.string.test_ux_save_and_exit"))
        assertTrue("bookmark icon", scene.contains("R.string.bookmark_question"))
        assertTrue("question progress", scene.contains("R.string.question_progress_text"))
        assertTrue("strict exam label", scene.contains("R.string.strict_exam_aids_hidden_until_submit"))
        assertTrue("previous", scene.contains("R.string.previous"))
        assertTrue("next", scene.contains("R.string.next"))
        // Starts on the main test screen (grid closed, question shown).
        assertTrue("initial state shows question 5", scene.contains("var currentNumber by remember { mutableIntStateOf(5) }"))
        assertTrue("grid starts closed", scene.contains("var showGrid by remember { mutableStateOf(false) }"))
    }

    @Test
    fun theSceneShowsANeutralGridWithNoFeedbackColours() {
        val scene = demo()
        // Every cell uses the same neutral surface, like strict mode.
        assertTrue(scene.contains("MaterialTheme.colorScheme.surfaceVariant"))
        assertTrue(scene.contains("MaterialTheme.colorScheme.onSurfaceVariant"))
        // No answered/flagged verdict colours in the grid — the whole point.
        assertFalse(
            "strict-mode jump grid must not use verdict feedback colours",
            scene.contains("verdictColors()")
        )
        assertFalse("no correct/answered feedback colour", scene.contains("correctContainer"))
        assertFalse("no wrong feedback colour", scene.contains("wrongContainer"))
        assertFalse("no tricky/flagged feedback colour", scene.contains("trickyContainer"))
        // The grid cells themselves must not carry status styling.
        // Grid labels are plain numbers only.
        assertTrue("grid shows question numbers", scene.contains("(number).toString()"))
    }

    @Test
    fun theSceneScriptsOpeningTheGrid() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        assertTrue("final frame must show the grid", scene.contains("finalFrame"))
        assertTrue("final frame must end with the finger hidden", scene.contains("finger.hide()"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_TOGGLE)"))
        // The script opens the grid, jumps to a question, and returns.
        assertTrue(scene.contains("showGrid = true"))
        assertTrue(scene.contains("showGrid = false"))
        assertTrue("must jump to an allowed question", scene.contains("currentNumber = 9"))
        assertTrue("must show jumping back", scene.contains("currentNumber = 5"))
        assertTrue("must target a grid cell", scene.contains("demoTarget(targets, TARGET_CELL_9)"))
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
            "demo_strict_jump_grid_paper_title",
            "demo_strict_jump_grid_question",
            "demo_strict_jump_grid_q5_a",
            "demo_strict_jump_grid_q5_b",
            "demo_strict_jump_grid_q5_c",
            "demo_strict_jump_grid_q5_d",
            "demo_strict_jump_grid_q9",
            "demo_strict_jump_grid_q9_a",
            "demo_strict_jump_grid_q9_b",
            "demo_strict_jump_grid_q9_c",
            "demo_strict_jump_grid_q9_d"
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
