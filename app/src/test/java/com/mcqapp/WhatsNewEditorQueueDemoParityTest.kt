package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the editor-queue Prev/Next what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real editor top bar and question,
 * so these pin it to the real queue controls and position string, and to the
 * scripted move-to-next behaviour. Resource key parity is checked so the en/hi
 * pair stays 1:1.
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
    fun theSceneShowsAFullEditorForm() {
        val scene = demo()
        // The demo must look like the main editor screen, not a cropped snippet.
        assertTrue("must show question label", scene.contains("R.string.question"))
        assertTrue("must show options section", scene.contains("R.string.options"))
        assertTrue("must show correct-answer hint", scene.contains("R.string.tick_the_correct_answer_s"))
        assertTrue("must show add option", scene.contains("R.string.add_option"))
        assertTrue("must show difficulty", scene.contains("R.string.difficulty"))
        assertTrue("must show marks", scene.contains("R.string.marks_default_1"))
        assertTrue("must show explanation", scene.contains("R.string.explanation"))
        assertTrue("must show save action", scene.contains("R.string.save"))
        assertTrue("must show delete action", scene.contains("R.string.delete_question"))
        assertTrue("must show category context", scene.contains("R.string.category"))
        assertTrue("must show passage context", scene.contains("R.string.passage"))
        assertTrue("must show no-passage context", scene.contains("R.string.no_passage"))
    }

    @Test
    fun theSceneScriptsNextToMoveToTheNextQuestion() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        // Starts on question 2 of 5 and moves through the queue.
        assertTrue("script must start at queue index 1 (2 of 5)", scene.contains("index = 1"))
        assertTrue("tapping Next must advance to queue index 2 (3 of 5)", scene.contains("index = 2"))
        assertTrue("script must continue to queue index 3 (4 of 5)", scene.contains("index = 3"))
        // The finger lands on the Next control.
        assertTrue("Next must be a demo target", scene.contains("demoTarget(targets, TARGET_NEXT)"))
        assertTrue("script must move the finger to Next", scene.contains("targets.center(TARGET_NEXT)"))
        // Shows save/move feedback.
        assertTrue("must show moving/saving progress", scene.contains("R.string.moving_progress"))
        assertTrue("must show saved feedback", scene.contains("R.string.saved"))
        // Final frame shows the next question.
        assertTrue("final frame must show the next question", scene.contains("finalFrame"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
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
            "demo_editor_queue_paper_name",
            "demo_editor_queue_question_label",
            "demo_editor_queue_question_two",
            "demo_editor_queue_q2_opt_a",
            "demo_editor_queue_q2_opt_b",
            "demo_editor_queue_q2_opt_c",
            "demo_editor_queue_q2_opt_d",
            "demo_editor_queue_question_three",
            "demo_editor_queue_q3_opt_a",
            "demo_editor_queue_q3_opt_b",
            "demo_editor_queue_q3_opt_c",
            "demo_editor_queue_q3_opt_d",
            "demo_editor_queue_question_four",
            "demo_editor_queue_q4_opt_a",
            "demo_editor_queue_q4_opt_b",
            "demo_editor_queue_q4_opt_c",
            "demo_editor_queue_q4_opt_d",
            "demo_editor_queue_difficulty_value",
            "demo_editor_queue_explanation"
        )
        assertEquals("demo string key set must match the known keys", required, en)
    }

    @Test
    fun demoCopyNamesQueuePositionAndNextMove() {
        val en = File("src/main/res/values/strings_demo_editor_queue.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_editor_queue_hi.xml").readText()
        // The copy must explain the core behaviour: position in queue, Next
        // saves and moves to the next question, Prev goes back, no return to list.
        assertTrue("en must mention position like 2 of 5", en.contains("2 of 5"))
        assertTrue("en must mention Next", en.contains("Next"))
        assertTrue("en must mention save and move", en.contains("save your change and move to the next question"))
        assertTrue("en must mention Prev", en.contains("Prev"))
        assertTrue("en must mention without returning to the list", en.contains("without returning to the list"))
        assertTrue("hi must mention Next", hi.contains("Next"))
        assertTrue("hi must mention Prev", hi.contains("Prev"))
        assertTrue("hi must mention 5 में से 2", hi.contains("5 में से 2"))
        assertTrue("hi must mention लिस्ट", hi.contains("लिस्ट"))
    }
}
