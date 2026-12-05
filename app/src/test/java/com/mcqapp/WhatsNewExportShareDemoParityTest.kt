package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the export/share selection what's-new demo scene (id:
 * export_share).
 *
 * The scene redraws Browse's export chooser out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the real export/share resources
 * and the ExportFormat metadata the real dialog renders. The string files are
 * also checked for one-for-one en/hi key parity so the demo never ships a
 * missing translation.
 */
class WhatsNewExportShareDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ExportShareDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealExportChooserCopyAndFormatMetadata() {
        val scene = source()
        // The chooser is the same one Browse shows: export action, the selected
        // count title, and the Save/Share actions.
        assertTrue("the scene must use the Export action label", scene.contains("R.string.export"))
        assertTrue(
            "the scene must use the selected-count export title",
            scene.contains("R.plurals.export_n_selected")
        )
        assertTrue("the scene must offer Save to file", scene.contains("R.string.share_save"))
        assertTrue("the scene must offer Share", scene.contains("R.string.share_share"))
        // Formats come from the real enum and render their caveat the same way
        // the real dialog does, so format notes stay honest.
        assertTrue("the scene must render real ExportFormat entries", scene.contains("ExportFormat."))
        assertTrue(
            "the scene must render format caveats via descriptionWithCaveat",
            scene.contains("descriptionWithCaveat")
        )
    }

    @Test
    fun theSceneShowsTheChooserWithoutTheRealSystemPicker() {
        val scene = source()
        // The demo ends on the in-app chooser; it must never launch the Android
        // share sheet or a real document picker.
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse(
            "the scene must not use a real document picker",
            scene.contains("ActivityResultContracts")
        )
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
    }

    @Test
    fun theSceneEndsOnTheChooserWithSaveShareVisible() {
        val scene = source()
        // The final frame is the explanatory frame: chooser open, a format
        // chosen, finger hidden. Save/Share are part of the chooser layout.
        assertTrue("final frame must show the chooser", scene.contains("dialogOpen = true"))
        assertTrue("final frame must pick a format", scene.contains("selectedFormat = ExportFormat.PDF"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("chooser must show the Save action", scene.contains("R.string.share_save"))
        assertTrue("chooser must show the Share action", scene.contains("R.string.share_share"))
    }

    @Test
    fun theNormalBrowseTopBarIsIconOnlyLikeBrowseScreen() {
        val scene = source()
        val topBar = scene.substringAfter("private fun BrowseTopBar")
            .substringBefore("private fun SelectionTopBar")
        // BrowseScreen's normal top bar is icon-only, in this order: Add
        // (add_question), Duplicates (CopyAll, duplicates_title) and Select
        // (Checklist, select) — named for TalkBack by content description.
        assertTrue(
            "top bar must show the Add icon",
            topBar.contains("Icons.Default.Add")
        )
        assertTrue(
            "Add must keep its add_question content description",
            topBar.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertTrue(
            "top bar must show the CopyAll duplicates icon",
            topBar.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "Duplicates must keep its duplicates_title content description",
            topBar.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "top bar must show the Checklist select icon",
            topBar.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "Select must keep its select content description",
            topBar.contains("contentDescription = stringResource(R.string.select)")
        )
        val addIndex = topBar.indexOf("Icons.Default.Add")
        val duplicatesIndex = topBar.indexOf("Icons.Default.CopyAll")
        val selectIndex = topBar.indexOf("Icons.Default.Checklist")
        assertTrue(
            "top-bar icons must be ordered Add, Duplicates, Select like BrowseScreen",
            addIndex >= 0 && addIndex < duplicatesIndex && duplicatesIndex < selectIndex
        )
        // No visible "Duplicates"/"Select" label: those strings may only be
        // content descriptions, never Text. (The story copy still says "tap
        // Select" — that names the action, not a drawn label.)
        assertFalse(
            "top bar must not draw Duplicates as visible text",
            topBar.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertFalse(
            "top bar must not draw Select as visible text",
            topBar.contains("text = stringResource(R.string.select)")
        )
        // The finger tap that enters selection targets the Checklist icon.
        assertTrue(
            "the SELECT finger target must be attached to the Checklist icon",
            Regex(
                """demoTarget\(targets, TARGET_SELECT\).*?Icons\.Default\.Checklist""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(topBar)
        )
    }

    @Test
    fun theSelectionBarMirrorsBrowseScreenSelectionMode() {
        val scene = source()
        val selectionBar = scene.substringAfter("private fun SelectionTopBar")
        // BrowseScreen selection mode: Close navigation, the n-selected
        // title, the MoreVert overflow, SelectAll, then Edit/Move/Export/
        // Delete text actions.
        assertTrue("selection bar must show Close", selectionBar.contains("Icons.Default.Close"))
        assertTrue(
            "selection bar must show the selected count",
            selectionBar.contains("R.string.n_selected")
        )
        assertTrue(
            "selection bar must show the overflow icon",
            selectionBar.contains("Icons.Default.MoreVert")
        )
        assertTrue(
            "overflow must keep its content description",
            selectionBar.contains("contentDescription = stringResource(R.string.of_more_actions)")
        )
        assertTrue("selection bar must show SelectAll", selectionBar.contains("Icons.Default.SelectAll"))
        assertTrue(
            "SelectAll must keep its content description",
            selectionBar.contains("contentDescription = stringResource(R.string.select_all)")
        )
        assertTrue("selection bar must offer Edit", selectionBar.contains("R.string.edit"))
        assertTrue("selection bar must offer Move", selectionBar.contains("R.string.move"))
        assertTrue("selection bar must offer Export", selectionBar.contains("R.string.export"))
        assertTrue("selection bar must offer Delete", selectionBar.contains("R.string.delete"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_export_share.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_export_share_hi.xml")
        val expected = setOf(
            "demo_export_share_title",
            "demo_export_share_body",
            "demo_export_share_demo_description",
            "demo_export_share_paper_name",
            "demo_export_share_question_one",
            "demo_export_share_question_two"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
