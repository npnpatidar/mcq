package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the bulk move/copy what's-new demo.
 *
 * The scene redraws Browse's move/copy flow out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and the string resources instead and anchor on stable names: the real
 * string ids the move dialog and confirmation use, and the demo-target ids the
 * script taps.
 */
class WhatsNewBulkMoveCopyDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealMoveCopyFlowStrings() {
        val scene = source("BulkMoveCopyDemo.kt")
        // The flow the scene shows is Browse's own: Move action opens the
        // picker (Move/Copy, paper, destination), the cross-paper move warns
        // and discloses the collision rule, and the confirmation names how
        // many questions moved.
        assertTrue(scene.contains("R.string.move"))
        assertTrue(scene.contains("R.string.copy"))
        assertTrue(scene.contains("R.string.paper"))
        assertTrue(scene.contains("R.string.cancel"))
        assertTrue(scene.contains("R.plurals.move_n_questions_to"))
        assertTrue(scene.contains("R.plurals.questions_moved_count"))
        assertTrue(scene.contains("R.string.move_cross_paper_warning"))
        assertTrue(scene.contains("R.string.r2_browse_move_collision_warning"))
        assertTrue(scene.contains("R.string.r2_browse_move_collision_toast"))
    }

    @Test
    fun theSceneMirrorsTheBrowseTopBars() {
        val scene = source("BulkMoveCopyDemo.kt")
        // Normal Browse top bar (BrowseScreen): icon-only Add, Duplicates and
        // Select. Each keeps its spoken name as the icon's content
        // description; neither Duplicates nor Select may come back as a
        // visible top-bar label. The script still enters selection mode by
        // tapping the Select (Checklist) icon, so it stays a demo target.
        assertTrue(
            "normal top bar must draw the Add icon",
            scene.contains("Icons.Default.Add") &&
                scene.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertTrue(
            "normal top bar must draw the Duplicates (CopyAll) icon",
            scene.contains("Icons.Default.CopyAll") &&
                scene.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "normal top bar must draw the Select (Checklist) icon",
            scene.contains("Icons.Default.Checklist") &&
                scene.contains("contentDescription = stringResource(R.string.select)")
        )
        assertFalse(
            "the Select label must not be rendered as visible text in the top bar",
            scene.contains("Text(stringResource(R.string.select))")
        )
        assertFalse(
            "the Duplicates label must not be rendered as visible text in the top bar",
            scene.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "the finger must still tap Select to enter selection mode",
            scene.contains("demoTarget(targets, TARGET_SELECT)")
        )
        // Selection-mode top bar (BrowseScreen): Close navigation, the
        // selected-count title, the MoreVert overflow and SelectAll icons,
        // then the labelled Edit, Move, Export and Delete actions.
        assertTrue(
            "selection top bar must keep the Close navigation icon",
            scene.contains("Icons.Default.Close")
        )
        assertTrue(
            "selection top bar title must name the selected count",
            scene.contains("R.string.n_selected")
        )
        assertTrue(
            "selection top bar must keep the overflow (MoreVert) icon",
            scene.contains("Icons.Default.MoreVert") &&
                scene.contains("contentDescription = stringResource(R.string.of_more_actions)")
        )
        assertTrue(
            "selection top bar must keep the SelectAll icon",
            scene.contains("Icons.Default.SelectAll") &&
                scene.contains("contentDescription = stringResource(R.string.select_all)")
        )
        assertTrue(
            "selection top bar must keep its labelled Edit, Export and Delete actions",
            scene.contains("stringResource(R.string.edit)") &&
                scene.contains("stringResource(R.string.export)") &&
                scene.contains("stringResource(R.string.delete)")
        )
    }

    @Test
    fun theSceneTargetsMoveActionAndDestination() {
        val scene = source("BulkMoveCopyDemo.kt")
        // The script taps Move to open the picker, then taps a destination
        // category to confirm — the two actions the feature teaches.
        assertTrue(
            "Move action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_MOVE_ACTION)")
        )
        assertTrue(
            "a destination category must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DESTINATION)")
        )
    }

    @Test
    fun theFinalFrameShowsTheMovedConfirmation() {
        val scene = source("BulkMoveCopyDemo.kt")
        // The parked/explanatory frame must leave the moved confirmation
        // visible, not the picker mid-way.
        assertTrue(
            "final frame must show the moved confirmation",
            scene.contains("showConfirmation = true")
        )
        assertTrue(
            "final frame must hide the picker",
            scene.contains("showDialog = false")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_bulk_move_copy.xml"))
        val hi = stringNames(res("values-hi/strings_demo_bulk_move_copy_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_bulk_move_copy_",
            en.isNotEmpty() && en.all { it.startsWith("demo_bulk_move_copy_") }
        )
    }
}
