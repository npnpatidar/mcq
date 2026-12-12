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
        // Undo is confirmed by Browse's second success message, the real
        // restored plural, shown after the row comes back.
        assertTrue(
            "the restored confirmation must use the real restored plural",
            scene.contains("R.plurals.browse_bulk_restored")
        )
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
    fun theCardsCarryTheOptionTextAndTheirOwnExplanations() {
        val scene = source("DeleteUndoDemo.kt")
        val card = scene.substringAfter("private fun DemoBrowseQuestionCard(")
            .substringBefore("private fun ConfirmDeleteDialog(")
        // The option rows carry the real option text, not a bare letter.
        assertTrue(
            "the option rows must draw their text",
            scene.contains("ROW_OPTIONS")
        )
        assertFalse(
            "the option rows must not be letter-only stand-ins",
            scene.contains("DemoOptionRow(label = \"")
        )
        // The correct marker is the app's own verdict colour.
        assertTrue(
            "the correct-option glyph must use the app's verdict colour",
            card.contains("verdictColors().correctBorder")
        )
        assertFalse(
            "the correct-option glyph must not use the primary colour",
            card.contains("MaterialTheme.colorScheme.primary") &&
                !card.contains("tint = MaterialTheme.colorScheme.primary")
        )
        // Each row shows its own explanation: one shared line would teach that
        // two different questions have the same back.
        assertTrue(
            "each card must be given its own explanation string",
            scene.contains("explanationRes = R.string.demo_delete_undo_explanation,") &&
                scene.contains("explanationRes = R.string.demo_delete_undo_explanation_two")
        )
        assertFalse(
            "the cards must not read one shared explanation string",
            scene.contains("explanationRes = R.string.demo_delete_undo_explanation)")
        )
        // Only the correct glyph is coloured; the option text stays onSurface.
        assertTrue(
            "only the glyph must take the verdict colour",
            card.contains("color = glyphColor")
        )
        assertFalse(
            "the option label must not take the verdict colour",
            card.contains("color = color")
        )
        // The second row is the compact row, below the full card in the
        // scrolling list.
        assertTrue(
            "the second card must be the compact row",
            scene.contains("compact = true")
        )
        // The category title the real card draws at its top, in tertiary.
        assertTrue(
            "the cards must draw their category title",
            card.contains("R.string.demo_delete_undo_category")
        )
        assertTrue(
            "the category title must be tertiary",
            card.contains("MaterialTheme.colorScheme.tertiary")
        )
        // The search row is Browse's own field, not a drawn 44 dp box.
        assertTrue(
            "the search row must be an OutlinedTextField",
            scene.contains("OutlinedTextField(")
        )
        assertFalse(
            "the scene must not draw a rounded 44 dp search box",
            scene.contains("height(44.dp)")
        )
        // The index is labelLarge at the real weight.
        assertFalse(
            "the row index must not be semi-bold",
            card.contains("fontWeight = FontWeight.SemiBold")
        )
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("DeleteUndoDemo.kt")
        assertTrue(scene.contains("internal fun DeleteUndoDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun undoShowsTheRestoredMessageAndTheListScrolls() {
        val scene = source("DeleteUndoDemo.kt")
        val script = scene.substringAfter("script = {")
        // After the Undo tap the row is restored and the restored message
        // appears (and is held) before the ending.
        val undoAt = script.indexOf("targets.center(TARGET_UNDO)")
        val restoredAt = script.indexOf("showRestored = true")
        assertTrue(
            "the restored message must follow the Undo tap",
            undoAt >= 0 && restoredAt > undoAt &&
                script.indexOf("deleted = false", undoAt) in undoAt until restoredAt
        )
        assertTrue(
            "the restored snackbar must draw the real plural",
            scene.contains("private fun RestoredSnackbar(") &&
                scene.contains("R.plurals.browse_bulk_restored, 1, 1")
        )
        // The bulk action sits above the sticky search row, and the cards
        // sit in the list's scroll viewport.
        assertTrue(
            "the bulk action must sit above the search row",
            scene.indexOf("MatchInBulkBookmarkActions(") <
                scene.indexOf("DemoSearchRow()")
        )
        assertTrue(
            "the scene must own a DemoScroll for its card list",
            scene.contains("val scroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(scroll)")
        )
        val scrollAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_DELETE)")
        assertTrue(
            "the script must scroll to the delete icon before tapping it",
            scrollAt >= 0 &&
                script.indexOf("targets.center(TARGET_DELETE)", scrollAt) > scrollAt
        )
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
            "demo_delete_undo_category",
            "demo_delete_undo_explanation",
            "demo_delete_undo_explanation_two",
            "demo_delete_undo_opt_a",
            "demo_delete_undo_opt_b",
            "demo_delete_undo_opt_c",
            "demo_delete_undo_opt_d"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
