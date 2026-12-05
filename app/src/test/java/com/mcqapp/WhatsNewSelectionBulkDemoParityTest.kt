package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the selection-and-bulk-action what's-new demo scene.
 *
 * The scene redraws Browse's selection mode out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the real icon-only top-bar
 * affordances that enter selection mode, the real overflow/bulk-action copy,
 * the real selection bar's text actions, and the real selection count label.
 * The string files are also checked for one-for-one en/hi key parity so the
 * demo never ships a missing translation.
 */
class WhatsNewSelectionBulkDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/SelectionBulkDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneEntersSelectionThroughTheRealSelectAffordance() {
        val scene = source()
        // Browse's normal top bar is icon-only after the paper title: Add,
        // Duplicates (CopyAll) and Select (Checklist), in that order. The
        // finger enters selection mode through the Checklist icon, never via
        // a long-press gesture, and neither Duplicates nor Select carries a
        // visible text label any more.
        assertTrue(
            "the scene must use Browse's real Select action",
            scene.contains("R.string.select")
        )
        assertTrue(
            "the scene must use the real Checklist icon for Select",
            scene.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "the scene must use the real CopyAll icon for Duplicates",
            scene.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "the scene must label Duplicates with the real copy",
            scene.contains("R.string.duplicates_title")
        )
        assertTrue(
            "the scene must show the real Add action in the normal bar",
            scene.contains("Icons.Default.Add") && scene.contains("R.string.add_question")
        )
        val addIndex = scene.indexOf("Icons.Default.Add")
        val duplicatesIndex = scene.indexOf("Icons.Default.CopyAll")
        val checklistIndex = scene.indexOf("Icons.Default.Checklist")
        assertTrue(
            "the normal bar must read Add, then Duplicates, then Select",
            addIndex >= 0 && addIndex < duplicatesIndex && duplicatesIndex < checklistIndex
        )
        assertFalse(
            "the scene must not show a visible Select text label",
            scene.contains("Text(stringResource(R.string.select))")
        )
        assertFalse(
            "the scene must not show a visible Duplicates text label",
            scene.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "the scene must show the real selected-count title",
            scene.contains("R.string.n_selected")
        )
        assertTrue(
            "selection mode must close through the real Close icon",
            scene.contains("Icons.Default.Close")
        )
        assertFalse(
            "the scene must not invent a long-press affordance",
            scene.contains("onLongClick") || scene.contains("detectTapGestures")
        )
    }

    @Test
    fun theSceneShowsRealBulkActionsInTheOverflowMenu() {
        val scene = source()
        // The overflow is the real bulk-action menu entry point in selection mode.
        assertTrue(
            "the scene must use the real overflow action icon",
            scene.contains("Icons.Default.MoreVert")
        )
        assertTrue(
            "the scene must label the overflow with the real copy",
            scene.contains("R.string.of_more_actions")
        )
        // Browse's selection bar keeps Select all as an icon and Edit, Move,
        // Export and Delete as (visible) text actions after the overflow.
        assertTrue(
            "the scene must use the real Select-all icon",
            scene.contains("Icons.Default.SelectAll") && scene.contains("R.string.select_all")
        )
        listOf(
            "R.string.edit",
            "R.string.move",
            "R.string.export",
            "R.string.delete"
        ).forEach { ref ->
            assertTrue("selection-bar action $ref must appear as text", scene.contains(ref))
        }
        val selectAllIndex = scene.indexOf("Icons.Default.SelectAll")
        val editIndex = scene.indexOf("stringResource(R.string.edit)")
        val moveIndex = scene.indexOf("stringResource(R.string.move)")
        val exportIndex = scene.indexOf("stringResource(R.string.export)")
        val deleteIndex = scene.indexOf("stringResource(R.string.delete)")
        assertTrue(
            "the selection bar must read overflow, Select all, Edit, Move, Export, Delete",
            selectAllIndex >= 0 &&
                selectAllIndex < editIndex &&
                editIndex < moveIndex &&
                moveIndex < exportIndex &&
                exportIndex < deleteIndex
        )
        // The menu shows real Browse bulk actions.
        listOf(
            "R.string.browse_select_range",
            "R.string.browse_invert_selection",
            "R.string.browse_bulk_bookmark",
            "R.string.r2_browse_add_tag",
            "R.string.browse_bulk_duplicate",
            "R.string.browse_bulk_assign_passage",
            "R.string.browse_bulk_unassign_passage"
        ).forEach { ref ->
            assertTrue("bulk action $ref must appear in the menu", scene.contains(ref))
        }
    }

    @Test
    fun theSceneEndsWithTwoSelectedAndTheMenuOpen() {
        val scene = source()
        // The final frame is the explanatory frame: two questions selected and
        // the bulk-action menu open, with the finger hidden.
        assertTrue("final frame must enter selection mode", scene.contains("selectionMode = true"))
        assertTrue("final frame must select the first question", scene.contains("selectedOne = true"))
        assertTrue("final frame must select the second question", scene.contains("selectedTwo = true"))
        assertTrue("final frame must show the bulk-action menu", scene.contains("menuOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_selection_bulk.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_selection_bulk_hi.xml")
        val expected = setOf(
            "demo_selection_bulk_title",
            "demo_selection_bulk_body",
            "demo_selection_bulk_demo_description",
            "demo_selection_bulk_paper_title",
            "demo_selection_bulk_question_one",
            "demo_selection_bulk_question_two"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        // The copy names the icon the finger taps: Select has no visible
        // label in Browse any more, so the body and the spoken description
        // must say "checklist icon" in both locales, not a tap on "Select".
        val enText = File("src/main/res/values/strings_demo_selection_bulk.xml").readText()
        val hiText = File("src/main/res/values-hi/strings_demo_selection_bulk_hi.xml").readText()
        assertTrue(
            "the English copy must name the checklist icon",
            enText.contains("checklist icon")
        )
        assertTrue(
            "the Hindi copy must name the checklist icon",
            hiText.contains("चेकलिस्ट आइकन")
        )
    }
}
