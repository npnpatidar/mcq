package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the quick-capture (share-to-app) what's-new demo scene
 * (id: quick_capture).
 *
 * The scene redraws the "Save to bank" dialog out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on the real quick-capture strings the dialog and
 * the save flow use. The string files are also checked for one-for-one en/hi
 * key parity so the demo never ships a missing translation.
 */
class WhatsNewQuickCaptureDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/QuickCaptureDemo.kt").readText()

    /** The scene's source with every run of whitespace folded to one space. */
    private fun String.normaliseWhitespace(): String = replace(Regex("\\s+"), " ")

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealQuickCaptureDialogCopy() {
        val scene = source()
        // The dialog is the same "Save to bank" capture dialog: title, front
        // field label, save action, and the saved confirmation.
        assertTrue("the scene must use the Save to bank title", scene.contains("R.string.of_quick_capture_title"))
        assertTrue("the scene must label the front field", scene.contains("R.string.of_quick_capture_front"))
        assertTrue("the scene must use the Save card action", scene.contains("R.string.of_quick_capture_save"))
        assertTrue("the scene must show the saved confirmation", scene.contains("R.string.of_quick_capture_saved"))
    }

    @Test
    fun thePaperCardActionRowMatchesTheRealCard() {
        val scene = source()
        // The shipped paper-card row, in order: Test (labelled button),
        // Export (icon-only), Browse (labelled button), Add question
        // (icon-only, after Browse), Add category, Edit paper.
        val rowLabels = listOf(
            "R.string.of_test",
            "R.string.export",
            "R.string.of_browse",
            "R.string.add_question",
            "R.string.add_category",
            "R.string.edit_paper",
            "R.string.of_more_actions"
        )
        val positions = rowLabels.map { scene.indexOf(it) }
        assertTrue(
            "every paper-card action label must be present: $rowLabels (positions $positions)",
            positions.all { it >= 0 }
        )
        assertTrue(
            "paper-card action row must keep the shipped order " +
                "Test < Export < Browse < Add < Add category < Edit < Overflow: $rowLabels",
            positions == positions.sorted()
        )
        // Add question is icon-only: named by its content description only,
        // never visible text — the old labelled button must not come back.
        assertTrue(
            "Add question must be named by its content description",
            scene.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertFalse(
            "Add question must be icon-only, not a labelled button",
            scene.contains("Text(stringResource(R.string.add_question))")
        )
        // Every icon-only action is a 48dp touch target. The check reads the
        // whitespace-normalised source, so a reformat cannot break it.
        assertFalse(
            "no icon action may stay a 40dp box",
            scene.normaliseWhitespace().contains("Modifier.size(40.dp)")
        )
        assertTrue(
            "the card actions must be 48dp boxes",
            scene.normaliseWhitespace().contains(
                "Icons.Default.Add, contentDescription = stringResource(R.string.add_question)"
            )
        )
    }

    @Test
    fun theDialogSelectorsWrapsTheIconInAnIconButton() {
        val scene = source()
        // The real dialog puts the dropdown icon in an IconButton that opens
        // the menu, rather than drawing a bare icon.
        assertTrue(
            "the paper selector must wrap its icon in an IconButton",
            Regex("""IconButton\(onClick = \{\}, modifier = Modifier\.size\(48\.dp\)\) \{""")
                .containsMatchIn(scene)
        )
        assertFalse(
            "no selector may draw a bare ArrowDropDown icon",
            scene.normaliseWhitespace().contains(
                "trailingIcon = { Icon( imageVector = Icons.Default.ArrowDropDown,"
            )
        )
        assertTrue(
            "the selectors must keep the real ArrowDropDown icon",
            scene.contains("Icons.Default.ArrowDropDown")
        )
    }

    @Test
    fun theSceneShowsTheInAppDialogOnly() {
        val scene = source()
        // The real flow starts from the system share sheet, but the demo shows
        // only the in-app dialog; it must never launch a share sheet or picker.
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not use a real share intent", scene.contains("ACTION_SEND"))
    }

    @Test
    fun theSceneEndsOnTheSavedConfirmation() {
        val scene = source()
        // The final frame is the explanatory frame: dialog closed, saved
        // confirmation visible, finger hidden.
        assertTrue("final frame must close the dialog", scene.contains("dialogOpen = false"))
        assertTrue("final frame must show the saved confirmation", scene.contains("saved = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the scene must render the saved confirmation string", scene.contains("R.string.of_quick_capture_saved"))
    }

    @Test
    fun theSceneStartsFromTheMainLibraryAndUsesTheRealQuickCaptureFlow() {
        val scene = source()
        // Starts on the main Library screen and reaches Quick capture from the
        // real top-bar overflow menu entry point.
        assertTrue("the scene must start on the Library screen", scene.contains("R.string.mcq_app"))
        assertTrue("the scene must use the real overflow-menu entry point", scene.contains("R.string.library_more_actions"))
        assertTrue("the scene must use the real Quick capture menu action", scene.contains("R.string.quick_capture_action"))
        assertTrue("the scene must target the overflow menu", scene.contains("demoTarget(targets, TARGET_MORE)"))
        assertTrue("the scene must target the menu item", scene.contains("demoTarget(targets, TARGET_MENU_ITEM)"))
        // The real dialog fields are filled as part of the capture flow.
        assertTrue("the scene must show the back field", scene.contains("R.string.of_quick_capture_back"))
        assertTrue("the scene must show the tag field", scene.contains("R.string.of_quick_capture_tag"))
        assertTrue("the scene must show the paper field", scene.contains("R.string.of_quick_capture_paper"))
        assertTrue("the scene must show the category field", scene.contains("R.string.of_quick_capture_category"))
        // The flow opens the menu, opens the dialog, fills it, and saves.
        assertTrue(scene.contains("menuOpen = true"))
        assertTrue(scene.contains("dialogOpen = true"))
        assertTrue(scene.contains("fullFront.substring(0, (fullFront.length * frontFraction).toInt())"))
        assertTrue(scene.contains("fullBack.substring(0, (fullBack.length * backFraction).toInt())"))
        assertTrue(scene.contains("fullTag.substring(0, (fullTag.length * tagFraction).toInt())"))
    }

    /**
     * QC-1/QC-3/QC-4/QC-5: the card meta is the real summary format, the
     * empty category field is editable, both the library list and the dialog
     * scroll, and the card copy no longer implies the back is required.
     */
    @Test
    fun theCardsDialogAndCopyAreRealAndScrollable() {
        val scene = source()
        assertTrue(
            "the card summary must use the real question plural",
            scene.contains("R.plurals.r2_lib_questions_count")
        )
        assertTrue(
            "the card summary must use the real minutes and negative terms",
            scene.contains("R.string.r2_lib_minutes, minutes") &&
                scene.contains("R.string.r2_lib_negative, negative")
        )
        assertFalse(
            "no invented categories meta string may remain",
            scene.contains("demo_quick_capture_paper_meta")
        )
        // The empty category field is editable: its field carries no
        // readOnly = true (the demo's state has no category selected). The
        // readOnly of the neighbouring paper field sits further above than
        // this window, so the window isolates the category field's own head.
        val categoryLabel = scene.indexOf("R.string.of_quick_capture_category")
        val categoryHead = scene.substring((categoryLabel - 250).coerceAtLeast(0), categoryLabel)
        assertFalse(
            "the empty category field must be editable, not read-only",
            categoryHead.contains("readOnly = true")
        )
        // Both regions scroll in DemoScroll viewports, and the script scrolls
        // the back and tag fields into view before tapping them.
        assertTrue(
            "the library list must scroll in a viewport",
            scene.contains(".viewport(listScroll)")
        )
        assertTrue(
            "the dialog fields must scroll in a viewport",
            scene.contains(".viewport(dialogScroll)")
        )
        assertTrue(
            "the script must scroll to the back and tag fields before tapping",
            scene.contains("dialogScroll.scrollToTarget(targets, TARGET_BACK)") &&
                scene.contains("dialogScroll.scrollToTarget(targets, TARGET_TAG)")
        )
        // The library list uses the real 16dp content padding.
        assertTrue(
            "the list must use the real 16dp horizontal padding",
            scene.contains("start = 16.dp, end = 16.dp")
        )
        val body = File("src/main/res/values/strings_demo_quick_capture.xml").readText()
        assertTrue(
            "the card copy must not imply the back field is required",
            body.contains("a back too if you want")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_quick_capture.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_quick_capture_hi.xml")
        val expected = setOf(
            "demo_quick_capture_title",
            "demo_quick_capture_body",
            "demo_quick_capture_demo_description",
            "demo_quick_capture_paper_name",
            "demo_quick_capture_paper_name_2",
            "demo_quick_capture_front_value",
            "demo_quick_capture_back_value",
            "demo_quick_capture_tag_value"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
