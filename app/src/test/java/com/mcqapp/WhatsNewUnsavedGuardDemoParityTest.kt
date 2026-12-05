package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new unsaved-changes guard demo.
 *
 * The scene redraws the editor's leave-with-unsaved-changes flow with its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and string resources instead and anchor on stable
 * markers: the real unsaved-changes dialog strings the editor uses and the
 * string keys the demo defines.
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
        assertTrue(scene.contains("R.string.add_option"))
        assertTrue(scene.contains("R.string.difficulty"))
        assertTrue(scene.contains("R.string.delete_question"))
        // The finger must target the edited question and the back control, and
        // the dialog must be shown as the guard.
        assertTrue(scene.contains("demoTarget(targets, TARGET_BACK)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_QUESTION)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_DIALOG)"))
        assertTrue(scene.contains("showLeaveDialog"))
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
            "demo_unsaved_guard_edited_hint",
            "demo_unsaved_guard_category_label",
            "demo_unsaved_guard_category_value",
            "demo_unsaved_guard_option_a",
            "demo_unsaved_guard_option_b",
            "demo_unsaved_guard_difficulty_value"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
