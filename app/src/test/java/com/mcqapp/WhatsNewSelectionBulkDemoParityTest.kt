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
 * source instead and anchor on stable strings: the real Select affordance that
 * enters selection mode, the real overflow/bulk-action copy, and the real
 * selection count label. The string files are also checked for one-for-one
 * en/hi key parity so the demo never ships a missing translation.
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
        // Selection mode is entered via the Select action in Browse's top bar,
        // never via a long-press gesture.
        assertTrue(
            "the scene must use Browse's real Select action",
            scene.contains("R.string.select")
        )
        assertTrue(
            "the scene must show the real selected-count title",
            scene.contains("R.string.n_selected")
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
    }
}
