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
 * and options labels, the correct-answer prompt, and the Save action. They also
 * pin the two fidelity fixes the review found: Save leaves the editor (no
 * "Saved" bar stays on the editor) and Browse's normal top bar carries no
 * overflow action. The string files are checked for one-for-one en/hi key
 * parity so the demo never ships a missing translation.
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
        assertTrue("the scene must label the question section", scene.contains("R.string.question"))
        assertTrue("the scene must label the options section", scene.contains("R.string.options"))
        assertTrue("the scene must show the tick-correct prompt", scene.contains("R.string.tick_the_correct_answer_s"))
        assertTrue("the scene must use the Save action", scene.contains("R.string.save"))
        // A real option row holds a block list whose field is labelled "Text".
        assertTrue("the option field must use the real text label", scene.contains("R.string.text"))
        // The real Add option action is text only: the Add icon belongs to
        // Browse's Add-question action alone.
        assertTrue("the scene must show the Add option action", scene.contains("R.string.add_option"))
        assertEquals(
            "only Browse's Add-question action may draw the Add icon",
            1,
            Regex("Icons\\.Default\\.Add").findAll(scene).count()
        )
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
    fun savingLeavesTheEditorAndReturnsToTheBrowseList() {
        val scene = source()
        // The real Save pops the editor (QuestionEditorScreen.kt: the save
        // callback calls popBackStack) and shows no snackbar, so the scene must
        // not park a "Saved" bar on top of the open editor.
        assertFalse(
            "the scene must not draw a Saved confirmation bar",
            scene.contains("R.string.saved")
        )
        assertTrue(
            "the script must return to the Browse list after Save",
            scene.contains("saved = true")
        )
        assertTrue(
            "the script must set the Browse phase after Save",
            scene.contains("phase = NewMcqPhase.BROWSE")
        )
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The new question joins the paper's list, so the saved state is
        // visible on the Browse phase rather than on a bar over the editor.
        assertTrue(
            "the Browse phase must render the saved question",
            scene.contains("BrowseListPhase(targets = targets, saved = saved)")
        )
    }

    @Test
    fun theBrowseTopBarCarriesNoOverflowAction() {
        val scene = source()
        // Browse's normal (non-selection) top bar is back, title and Add only;
        // the MoreVert overflow appears in selection mode.
        assertFalse(
            "the Browse top bar must not draw an overflow action",
            scene.contains("Icons.Default.MoreVert")
        )
    }

    @Test
    fun theEditorStaysInsideTheStageHeight() {
        val scene = source()
        // The editor phase hands FittedDemo its intrinsic height, so a tall
        // form shrinks the whole scene below the readable line. The scene is cut
        // to the question, two options, the Add-option action and Save, and it
        // does not scroll: a scroll would hand the fit the full content height.
        assertFalse("the editor phase must not scroll", scene.contains("verticalScroll"))
        assertFalse("the editor phase must not draw a marks field", scene.contains("marks_default_1"))
        // Two options only: no third option target and no third option field.
        assertFalse("the scene must not draw a third option", scene.contains("TARGET_OPTION_C"))
        assertFalse(
            "the scene must not build a third option value",
            scene.contains("demo_new_mcq_option_c")
        )
        // A ReadOnly field must not be dimmed into looking enabled when the real
        // screen disables it: the first row's move-up and the last row's
        // move-down are drawn at the disabled alpha.
        assertTrue(
            "a disabled row action must be dimmed",
            scene.contains("alpha = if (canMoveUp) 1f else disabledAlpha")
        )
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
            "demo_new_mcq_list_q3",
            "demo_new_mcq_question_text",
            "demo_new_mcq_option_a",
            "demo_new_mcq_option_b"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}