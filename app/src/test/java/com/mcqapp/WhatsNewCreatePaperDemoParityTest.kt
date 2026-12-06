package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the create-a-new-paper what's-new demo.
 *
 * The scene redraws the library screen and the New paper dialog out of its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and the string resources instead and anchor on stable
 * names: the real string ids the library and dialog use, the demo-target ids
 * the script taps, and the final frame that a parked stage leaves behind.
 */
class WhatsNewCreatePaperDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealLibraryAndNewPaperStrings() {
        val scene = source("CreatePaperDemo.kt")
        // The flow starts on the real Library screen and opens the real New
        // paper dialog, so the demo must speak the same strings as the app.
        assertTrue(scene.contains("R.string.mcq_app"))
        assertTrue(scene.contains("R.string.open_menu"))
        assertTrue(scene.contains("R.string.library_more_actions"))
        assertTrue(scene.contains("R.string.new_paper"))
        assertTrue(scene.contains("R.string.title"))
        assertTrue(scene.contains("R.string.description"))
        assertTrue(scene.contains("R.string.duration_minutes_0_untimed"))
        assertTrue(scene.contains("R.string.negative_marking_e_g_0_33"))
        assertTrue(scene.contains("R.string.save"))
        assertTrue(scene.contains("R.string.cancel"))
    }

    @Test
    fun theSceneStartsOnTheLibraryAndTargetsTheAddAndSaveActions() {
        val scene = source("CreatePaperDemo.kt")
        // The script must tap the add-paper FAB, then the name field, then Save.
        assertTrue(
            "add-paper FAB must be a demo target",
            scene.contains("demoTarget(targets, TARGET_FAB)")
        )
        assertTrue(
            "name field must be a demo target",
            scene.contains("demoTarget(targets, TARGET_NAME_FIELD)")
        )
        assertTrue(
            "save action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SAVE)")
        )
        // The flow opens the New paper dialog during the script.
        assertTrue("script must open the dialog", scene.contains("dialogOpen = true"))
    }

    @Test
    fun theCreatedPaperIsTheRealEmptyPaperCard() {
        val scene = source("CreatePaperDemo.kt")
        // A new paper has no questions, so the real card shows the
        // empty-paper hint and the first-question action.
        assertTrue(
            "the created card must show the real empty-paper hint",
            scene.contains("R.string.of_empty_paper_hint")
        )
        assertTrue(
            "the created card must show the real first-question action",
            scene.contains("R.string.of_add_first_question")
        )
        // The card is the real one: Study, Test and Browse plus the icon row,
        // with the eye and Manage toggles.
        assertTrue(
            "the created card must show the real Study action",
            scene.contains("Icon(Icons.Default.PlayArrow, contentDescription = null)")
        )
        assertTrue(
            "the created card must show the real Test action",
            scene.contains("Text(stringResource(R.string.of_test))")
        )
        assertTrue(
            "the created card must show the real Browse action",
            scene.contains("Text(stringResource(R.string.of_browse))")
        )
        assertTrue(
            "the card must show the real category toggles",
            scene.contains("R.string.show_categories") &&
                scene.contains("R.string.manage")
        )
        // The summary line is the real card's plural, not a demo meta string.
        assertTrue(
            "the card summary must use the real question plural",
            scene.contains("R.plurals.r2_lib_questions_count")
        )
        val metaKeys = stringNames(res("values/strings_demo_create_paper.xml"))
        assertFalse(
            "no demo paper-meta string may remain",
            metaKeys.contains("demo_create_paper_new_meta") ||
                metaKeys.contains("demo_create_paper_existing_meta")
        )
        // The icon actions are the real 48dp targets.
        assertFalse(
            "no icon action may stay a 14dp box",
            scene.contains("Modifier.padding(horizontal = 14.dp, vertical = 12.dp)")
        )
    }

    @Test
    fun theNewPaperDialogAndTopBarMatchTheRealOnes() {
        val scene = source("CreatePaperDemo.kt")
        // The real PaperDialog has no placeholder in the name field.
        assertFalse(
            "the name field must not carry a placeholder",
            scene.contains("placeholder = {") ||
                scene.contains("R.string.demo_create_paper_name_hint")
        )
        val hintKeys = stringNames(res("values/strings_demo_create_paper.xml"))
        assertFalse(
            "the placeholder demo string must be gone",
            hintKeys.contains("demo_create_paper_name_hint")
        )
        // The real library top bar is a 64dp TopAppBar, not a 56dp row.
        assertTrue(
            "the library top bar must use the 64dp TopAppBar height",
            scene.contains(".height(64.dp)")
        )
        assertFalse(
            "the library top bar must not stay a 56dp row",
            scene.contains(".height(56.dp)")
        )
        assertTrue(
            "the top bar must keep the real menu and overflow labels",
            scene.contains("R.string.open_menu") &&
                scene.contains("R.string.library_more_actions")
        )
    }

    @Test
    fun theFinalFrameShowsTheCreatedPaperOnTheLibrary() {
        val scene = source("CreatePaperDemo.kt")
        // The parked/explanatory frame must leave the library visible with the
        // new paper created, not stuck mid-dialog.
        assertTrue(
            "final frame must close the dialog",
            scene.contains("dialogOpen = false")
        )
        assertTrue(
            "final frame must show the created paper",
            scene.contains("paperCreated = true")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_create_paper.xml"))
        val hi = stringNames(res("values-hi/strings_demo_create_paper_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_create_paper_",
            en.isNotEmpty() && en.all { it.startsWith("demo_create_paper_") }
        )
    }
}
