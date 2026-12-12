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
        assertTrue("grid shows question numbers", scene.contains("number.toString()"))
    }

    @Test
    fun theGridUsesTheRealPaletteShape() {
        val scene = demo()
        // The real palette is an adaptive 44 dp column grid in a fixed 180 dp
        // box, so the visible rows follow the device width.
        assertTrue(
            "the grid must use the real adaptive column rule",
            scene.contains("GridCells.Adaptive(44.dp)")
        )
        assertTrue(
            "the grid must use the real fixed height",
            scene.contains(".height(180.dp)")
        )
        assertTrue("the grid must be a LazyVerticalGrid", scene.contains("LazyVerticalGrid("))
        // Total inset is the real 16 dp: the outer column carries it, so the
        // grid card itself adds none — and its inner padding is the real 12 dp.
        val gridCard = scene.substringAfter("private fun StrictJumpGridCard(")
            .substringBefore("private fun StrictBottomBar(")
        assertFalse(
            "the grid card must not add a second horizontal inset",
            gridCard.contains(".padding(horizontal = 16.dp)")
        )
        assertTrue(
            "the grid card must use the real 12 dp inner padding",
            gridCard.contains("Modifier.padding(12.dp)")
        )
    }

    @Test
    fun theQuestionRowsAndBottomBarMatchTheRealTestScreen() {
        val scene = demo()
        // The real option row draws a radio button and the option text only;
        // letters live in the export writers.
        assertFalse(
            "the scene must not prefix option rows with letters",
            scene.contains("text = \"\$key.\"")
        )
        // The real option row is a Card with 12 dp padding and a 2 dp border
        // when selected.
        assertTrue(
            "the option row must match the real padding",
            scene.contains("Modifier.padding(12.dp)")
        )
        assertTrue(
            "the option row must use the real 2 dp selected border",
            scene.contains("if (selected) 2.dp else 1.dp")
        )
        // The header is the real 48 dp question-clock control.
        assertTrue(
            "the question header must be the real 48 dp clock control",
            scene.contains(".height(48.dp)")
        )
        // Submit appears on the last question, like the real bottom bar.
        assertTrue(
            "the bottom bar must offer Submit on the last question",
            scene.contains("currentNumber == QUESTION_COUNT")
        )
        // The always-present second row: in strict mode Show answer is gated
        // off, so Submit test stands alone at full weight in every frame.
        assertTrue(
            "the second row must draw Submit test",
            scene.contains("R.string.submit_test_2")
        )
        assertTrue(
            "the second row must follow the real canReveal gate",
            scene.contains("ExamMode.canReveal(practiceMode = false, strictMode = true)")
        )
        assertFalse(
            "strict mode must not draw a Show answer button",
            scene.contains("R.string.show_answer")
        )
        // The bookmark toggle swaps to the filled icon with the primary tint.
        assertTrue(
            "the bookmark toggle must use the filled icon when set",
            scene.contains("Icons.Default.Bookmark")
        )
    }

    @Test
    fun theSceneFitsTheStage() {
        val scene = demo()
        // Height rule (fixed stage): the question body is a height-bounded
        // scroll viewport under the grid card, so the body absorbs the grid
        // opening instead of the stage rescaling.
        assertTrue(
            "the question body must scroll in a DemoScroll viewport",
            scene.contains("DemoScroll()") &&
                scene.contains(".viewport(scroll)") &&
                scene.contains(".weight(1f)")
        )
        // No invented compaction: the options stay drawn while the grid is
        // open, below it in the scrolling body, as on the real screen.
        assertFalse(
            "the question body must not compact while the grid is open",
            scene.contains("compact")
        )
        val body = scene.substringAfter("private fun StrictQuestionBody(")
            .substringBefore("private fun OptionRow(")
        assertFalse(
            "the options must not be conditional on the grid being closed",
            body.contains("if (!")
        )
        val script = scene.substringAfter("script = {")
        assertTrue(
            "the script must scroll question 9's option into view before tapping it",
            script.indexOf("scrollToTarget(targets, TARGET_Q9_OPTION)") >
                script.indexOf("currentNumber = 9")
        )
    }

    @Test
    fun theTopBarTrimsMatchTheRealTestScreen() {
        val scene = demo()
        val topBar = scene.substringAfter("private fun StrictTopBar(")
            .substringBefore("private fun StrictQuestionBody(")
        assertTrue(
            "Save & exit must be the real TextButton action",
            topBar.contains("TextButton(onClick = {})")
        )
        assertFalse(
            "the timer icon must use the real default size",
            topBar.contains("size(16.dp)")
        )
        assertFalse(
            "the timer text must use the real default style",
            topBar.contains("labelMedium")
        )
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
            "demo_strict_jump_grid_q9",
            "demo_strict_jump_grid_q9_a",
            "demo_strict_jump_grid_q9_b",
            "demo_strict_jump_grid_q9_c"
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

    /**
     * The owner's animated-tap ruling: the finger is theatre and never
     * dispatches a touch, so every tap in the script must be answered by a
     * visible state change. A tap the scene does not answer is a defect — the
     * finger taps a control and nothing moves on screen.
     */
    @Test
    fun everyTapInTheScriptAnswersWithAStateChange() {
        val scene = demo()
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
