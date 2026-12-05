package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new per-row delete-with-Undo demo.
 *
 * The scene redraws Browse's delete-confirm-then-undo flow with its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and string resources instead and anchor on stable
 * markers: the real delete/confirm/undo strings Browse uses and the string keys
 * the demo defines.
 */
class WhatsNewDeleteUndoDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealDeleteConfirmAndUndoStrings() {
        val scene = source("DeleteUndoDemo.kt")
        // The row delete affordance and the confirm dialog come from the real
        // Browse strings, not demo-local literals, so the scene stays faithful.
        assertTrue(scene.contains("R.string.delete_question"))
        assertTrue(scene.contains("R.plurals.delete_n_questions"))
        assertTrue(scene.contains("R.string.browse_delete_with_undo"))
        assertTrue(scene.contains("R.string.delete"))
        assertTrue(scene.contains("R.string.cancel"))
        // The post-delete snackbar uses the real deleted/undo affordance.
        assertTrue(scene.contains("R.string.browse_single_deleted"))
        assertTrue(scene.contains("R.string.undo"))
        assertTrue(scene.contains("Icons.Default.Delete"))
        // The finger must target the delete icon, the confirm button, and Undo.
        assertTrue(scene.contains("demoTarget(targets, TARGET_DELETE)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_CONFIRM_DELETE)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_UNDO)"))
        // The confirm step must be present (never one-tap).
        assertTrue(scene.contains("showConfirm"))
    }

    @Test
    fun theSceneShowsAGenuineBrowseListWithTopBarAndRowActions() {
        val scene = source("DeleteUndoDemo.kt")
        // Starts on the main Browse screen: top bar chrome and search row.
        assertTrue(scene.contains("R.string.back"))
        assertTrue(scene.contains("R.string.add_question"))
        assertTrue(scene.contains("R.string.duplicates_title"))
        assertTrue(scene.contains("R.string.select"))
        // Browse's normal top bar is icon-only at 320 dp: Add, Duplicates and
        // Select are icons labelled for TalkBack, never visible text buttons.
        assertTrue(scene.contains("Icons.Default.Add"))
        assertTrue(scene.contains("Icons.Default.CopyAll"))
        assertTrue(scene.contains("Icons.Default.Checklist"))
        assertFalse(scene.contains("Text(stringResource(R.string.duplicates_title))"))
        assertFalse(scene.contains("Text(stringResource(R.string.select))"))
        assertTrue(scene.contains("R.string.search_text_tags_options"))
        // Question rows carry the real Browse action icons/nitty-gritty:
        // move up/down, edit, move-to-position, bookmark, delete.
        assertTrue(scene.contains("Icons.Default.KeyboardArrowUp"))
        assertTrue(scene.contains("Icons.Default.KeyboardArrowDown"))
        assertTrue(scene.contains("Icons.Default.Edit"))
        assertTrue(scene.contains("Icons.Default.BookmarkBorder"))
        assertTrue(scene.contains("R.string.edit_question"))
        assertTrue(scene.contains("R.string.browse_add_bookmark"))
        assertTrue(scene.contains("R.string.browse_move_to_position"))
        assertTrue(scene.contains("R.string.move_up"))
        assertTrue(scene.contains("R.string.move_down"))
        assertTrue(scene.contains("R.string.explanation"))
        assertTrue(scene.contains("Icons.Default.Lightbulb"))
        // Two question cards are shown (a list), and the deleted one is restored.
        assertTrue(scene.contains("R.string.demo_delete_undo_card_question_two"))
        assertTrue(scene.contains("deleted = false"))
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("DeleteUndoDemo.kt")
        assertTrue(scene.contains("internal fun DeleteUndoDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_delete_undo.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_delete_undo_hi.xml")
        val expected = setOf(
            "demo_delete_undo_title",
            "demo_delete_undo_body",
            "demo_delete_undo_demo_description",
            "demo_delete_undo_paper_title",
            "demo_delete_undo_card_question",
            "demo_delete_undo_card_question_two",
            "demo_delete_undo_explanation"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
