package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new unsaved-changes guard demo.
 *
 * The scene redraws the editor's leave-with-unsaved-changes flow with its own
 * composables, so nothing structural pins that redraw to what actually ships.
 * These read the source and string resources instead and anchor on stable
 * markers: the real unsaved-changes dialog strings the editor uses, the
 * editor's own copy for the fields it drew with demo strings before, and the
 * height cut that keeps the scene on the stage.
 */
class WhatsNewUnsavedGuardDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealUnsavedChangesDialogStrings() {
        val scene = source("UnsavedGuardDemo.kt")
        // The dialog copy and actions come from the real editor strings, not
        // demo-local literals, so the scene stays faithful to what ships.
        assertTrue(scene.contains("R.string.unsaved_changes_title"))
        assertTrue(scene.contains("R.string.unsaved_changes_message"))
        assertTrue(scene.contains("R.string.save"))
        assertTrue(scene.contains("R.string.cancel"))
        assertTrue(scene.contains("R.string.discard"))
        // A draft that cannot be saved keeps Save blocked and adds the real
        // invalid-draft line, so the dialog shows both.
        assertTrue(
            "the dialog must show the real invalid-draft line",
            scene.contains("R.string.unsaved_changes_invalid")
        )
        assertTrue(
            "the dialog must block Save on an invalid draft",
            scene.contains("TextButton(onClick = {}, enabled = false)")
        )
    }

    @Test
    fun theSceneStartsOnTheMainEditorScreen() {
        val scene = source("UnsavedGuardDemo.kt")
        // The scene is anchored in the real editor: back affordance, editor
        // title, queue position, and the main editor sections/actions.
        assertTrue(scene.contains("R.string.back"))
        assertTrue(scene.contains("R.string.edit_question_title"))
        assertTrue(scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        assertTrue(scene.contains("R.string.prev"))
        assertTrue(scene.contains("R.string.next"))
        assertTrue(scene.contains("R.string.question"))
        assertTrue(scene.contains("R.string.options"))
        assertTrue(scene.contains("R.string.r2_editor_card_type_multiple_choice"))
        // The finger must target the edited question and the back control, and
        // the dialog must be shown as the guard.
        assertTrue(scene.contains("demoTarget(targets, TARGET_BACK)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_QUESTION)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_DIALOG)"))
        assertTrue(scene.contains("showLeaveDialog"))
    }

    @Test
    fun theSceneUsesTheRealEditorCopyForWhatItDraws() {
        val scene = source("UnsavedGuardDemo.kt")
        // Category and difficulty copy now come from the real app strings, so
        // the demo cannot drift from the app.
        assertTrue(
            "the editor's own strings replace the demo-local copies",
            !scene.contains("demo_unsaved_guard_edited_hint") &&
                !scene.contains("demo_unsaved_guard_category_label") &&
                !scene.contains("demo_unsaved_guard_category_value") &&
                !scene.contains("demo_unsaved_guard_difficulty_value")
        )
        // The edited state is pointed out by the finger, not by an invented
        // hint under the field.
        assertFalse("no invented hint may sit under the field", scene.contains("edited_hint"))
        // Delete stays an icon with the real string as its accessible name.
        assertTrue(
            "the delete action must name itself with the real string",
            scene.contains("contentDescription = stringResource(R.string.delete_question)")
        )
        assertFalse(
            "the delete action must not carry a visible text label",
            scene.contains("Text(stringResource(R.string.delete_question))")
        )
        // The question cannot be saved yet, so Save is blocked and the editor
        // says why.
        assertTrue(
            "the editor must show the no-answer warning",
            scene.contains("R.string.no_correct_answer_warning")
        )
        assertTrue("the editor must block Save", scene.contains("enabled = false"))
    }

    @Test
    fun theSceneFitsTheStage() {
        val scene = source("UnsavedGuardDemo.kt")
        // A scrolling scene hands FittedDemo its full content height, so the
        // scene must not scroll: it is cut to the top bar, the question, the
        // card-type chips, the options and the save row.
        assertFalse("the scene must not scroll", scene.contains("verticalScroll"))
        // The preview section is cut from this scene.
        assertFalse("the scene must not draw a preview section", scene.contains("R.string.preview"))
        // A disabled row action is drawn dimmed, as the real editor's are.
        assertTrue(
            "a disabled row action must be dimmed",
            scene.contains("alpha = if (canMoveUp) 1f else 0.38f")
        )
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("UnsavedGuardDemo.kt")
        assertTrue(scene.contains("internal fun UnsavedGuardDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_unsaved_guard.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_unsaved_guard_hi.xml")
        val expected = setOf(
            "demo_unsaved_guard_title",
            "demo_unsaved_guard_body",
            "demo_unsaved_guard_demo_description",
            "demo_unsaved_guard_question_text",
            "demo_unsaved_guard_option_a",
            "demo_unsaved_guard_option_b"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}