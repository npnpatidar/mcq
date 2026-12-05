package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the new-question + Save (MCQ) what's-new demo scene
 * (id: new_mcq).
 *
 * The scene redraws the new-question editor as a stand-in, and nothing
 * structural pins that redraw to the real editor. These read the source instead
 * and anchor on the real strings the editor uses for its title, the question
 * and options labels, the correct-answer prompt, and the Save action/feedback.
 * The string files are also checked for one-for-one en/hi key parity so the
 * demo never ships a missing translation.
 */
class WhatsNewNewMcqDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/NewMcqDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealEditorCopy() {
        val scene = source()
        // The stand-in is the new-question editor: same title and the same
        // question/options labels and correct-answer prompt the real form uses.
        assertTrue("the scene must use the new-question title", scene.contains("R.string.new_question_title"))
        assertTrue("the scene must label the question field", scene.contains("R.string.question"))
        assertTrue("the scene must label the options section", scene.contains("R.string.options"))
        assertTrue("the scene must show the tick-correct prompt", scene.contains("R.string.tick_the_correct_answer_s"))
        assertTrue("the scene must use the Save action", scene.contains("R.string.save"))
        assertTrue("the scene must show the Saved confirmation", scene.contains("R.string.saved"))
    }

    @Test
    fun theSceneStartsFromBrowseAndOpensTheEditor() {
        val scene = source()
        // The flow starts on the main Browse list and enters the editor via the
        // Add question action (owner feedback).
        assertTrue("the scene must show the Add question action", scene.contains("R.string.add_question"))
        assertTrue("the scene must show the Browse search field", scene.contains("R.string.search_text_tags_options"))
        assertTrue("the scene must model a Browse phase", scene.contains("NewMcqPhase.BROWSE"))
        assertTrue("the scene must model an Editor phase", scene.contains("NewMcqPhase.EDITOR"))
        assertTrue("the scene must open the editor from Browse", scene.contains("phase = NewMcqPhase.EDITOR"))
    }

    @Test
    fun theSceneShowsTheInAppEditorOnly() {
        val scene = source()
        // The demo stays inside the editor; it must never launch a picker,
        // share sheet, or external activity.
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not use a share intent", scene.contains("ACTION_SEND"))
    }

    @Test
    fun theSceneEndsOnTheSavedConfirmation() {
        val scene = source()
        // The final frame is the explanatory frame: saved confirmation visible,
        // finger hidden.
        assertTrue("final frame must show the saved state", scene.contains("saved = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the scene must render the saved confirmation string", scene.contains("R.string.saved"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_new_mcq.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_new_mcq_hi.xml")
        val expected = setOf(
            "demo_new_mcq_title",
            "demo_new_mcq_body",
            "demo_new_mcq_demo_description",
            "demo_new_mcq_paper_title",
            "demo_new_mcq_list_q1",
            "demo_new_mcq_list_q2",
            "demo_new_mcq_question_text",
            "demo_new_mcq_option_a",
            "demo_new_mcq_option_b",
            "demo_new_mcq_option_c"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
