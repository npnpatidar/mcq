package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the editor-queue Prev/Next what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real editor top bar and question,
 * so these pin it to the real queue controls and position string, and to the
 * scripted move-to-next behaviour. They also pin the fidelity fixes the review
 * found: the scene fits the stage (no scroll), the passage/difficulty fields
 * that drifted are gone, the option label is drawn as the real row draws it,
 * the Add option action is enabled, and the card copy uses the counter's own
 * shape (2/5). Resource key parity is checked so the en/hi pair stays 1:1.
 */
class WhatsNewEditorQueueDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/EditorQueueDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealEditorQueueControls() {
        val scene = demo()
        assertTrue(
            "editor title must use the real edit_question_title string",
            scene.contains("R.string.edit_question_title")
        )
        assertTrue(
            "position must use the real editor_queue_position string",
            scene.contains("R.string.editor_queue_position")
        )
        assertTrue("Prev must use the real prev string", scene.contains("R.string.prev"))
        assertTrue("Next must use the real next string", scene.contains("R.string.next"))
    }

    @Test
    fun theSceneFitsTheStageWithTheQueueControlsInContext() {
        val scene = demo()
        // The scene is cut to the parts that carry the feature, so its natural
        // height stays near the stage height.
        assertFalse("the scene must not scroll", scene.contains("verticalScroll"))
        assertTrue("must show question label", scene.contains("R.string.question"))
        assertTrue("must show options section", scene.contains("R.string.options"))
        assertTrue("must show correct-answer hint", scene.contains("R.string.tick_the_correct_answer_s"))
        assertTrue("must show save action", scene.contains("R.string.save"))
        assertTrue("must show delete action", scene.contains("R.string.delete_question"))
        // The drifting fields the review found are no longer drawn, so their
        // copy cannot drift: no "Passage" label that the real screen spells
        // "Assign to passage", and no hardcoded English difficulty value.
        assertFalse(
            "the scene must not label the passage field with the short string",
            scene.contains("stringResource(R.string.passage)")
        )
        assertFalse(
            "the scene must not draw a hardcoded English difficulty value",
            scene.contains("\"Medium\"")
        )
    }

    @Test
    fun theSceneScriptsNextToMoveToTheNextQuestion() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        // Starts on question 2/5 and moves through the queue.
        assertTrue("script must start at queue index 1 (2/5)", scene.contains("index = 1"))
        assertTrue("tapping Next must advance to queue index 2 (3/5)", scene.contains("index = 2"))
        assertTrue("script must continue to queue index 3 (4/5)", scene.contains("index = 3"))
        // The finger lands on the Next control.
        assertTrue("Next must be a demo target", scene.contains("demoTarget(targets, TARGET_NEXT)"))
        assertTrue("script must move the finger to Next", scene.contains("targets.center(TARGET_NEXT)"))
        // Shows save/move feedback: the real screen names an in-flight move
        // and reports a saved move as a snackbar.
        assertTrue("must show moving/saving progress", scene.contains("R.string.moving_progress"))
        assertTrue("must show saved feedback", scene.contains("R.string.saved"))
        assertTrue(
            "the moving label must be the real operation label string",
            scene.contains("stringResource(R.string.moving_progress)")
        )
        // The saved move is shown as the real screen shows it: a snackbar, not
        // an inline line of coloured text.
        assertTrue(
            "the saved flash must be drawn as a snackbar",
            scene.contains("inverseSurface")
        )
        // Final frame shows the next question.
        assertTrue("final frame must show the next question", scene.contains("finalFrame"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
    }

    @Test
    fun theOptionRowIsDrawnAsTheRealRowDrawsIt() {
        val scene = demo()
        // The real label is a plain text that takes the row width, not a
        // secondaryContainer chip.
        assertTrue(
            "the option label must use the real option_label string",
            scene.contains("R.string.option_label")
        )
        assertFalse(
            "the option label must not be drawn as a chip",
            scene.contains("secondaryContainer")
        )
        // The real Add option action is always enabled.
        assertFalse("Add option must not be drawn disabled", scene.contains("enabled = false"))
        // A disabled row action is drawn dimmed, as the real editor's are.
        assertTrue(
            "a disabled row action must be dimmed",
            scene.contains("alpha = 0.38f")
        )
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_editor_queue.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_editor_queue_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_editor_queue_title",
            "demo_editor_queue_body",
            "demo_editor_queue_demo_description",
            "demo_editor_queue_question_two",
            "demo_editor_queue_q2_opt_a",
            "demo_editor_queue_q2_opt_b",
            "demo_editor_queue_question_three",
            "demo_editor_queue_q3_opt_a",
            "demo_editor_queue_q3_opt_b",
            "demo_editor_queue_question_four",
            "demo_editor_queue_q4_opt_a",
            "demo_editor_queue_q4_opt_b"
        )
        assertEquals("demo string key set must match the known keys", required, en)
    }

    @Test
    fun demoCopyNamesQueuePositionAndNextMove() {
        val en = File("src/main/res/values/strings_demo_editor_queue.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_editor_queue_hi.xml").readText()
        // The copy must explain the core behaviour: position in queue, Next
        // saves and moves to the next question, Prev goes back, no return to list.
        // It uses the counter's own shape (2/5), not a spelled-out "2 of 5".
        assertTrue("en must mention position like 2/5", en.contains("2/5"))
        assertFalse("en must not spell the position out", en.contains("2 of 5"))
        assertTrue("en must mention Next", en.contains("Next"))
        assertTrue("en must mention save and move", en.contains("save your change and move to the next question"))
        assertTrue("en must mention Prev", en.contains("Prev"))
        assertTrue("en must mention without returning to the list", en.contains("without returning to the list"))
        assertTrue("hi must mention Next", hi.contains("Next"))
        assertTrue("hi must mention Prev", hi.contains("Prev"))
        assertTrue("hi must mention 2/5", hi.contains("2/5"))
        assertTrue("hi must mention लिस्ट", hi.contains("लिस्ट"))
    }
}