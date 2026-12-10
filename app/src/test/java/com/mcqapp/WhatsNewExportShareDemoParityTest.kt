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
        // Every format, in the real enum's entry order: the scene iterates
        // ExportFormat.entries itself rather than a hand-picked subset in a
        // hand-picked order.
        assertTrue(
            "the chooser must iterate every real format in entry order",
            scene.contains("ExportFormat.entries")
        )
        assertFalse(
            "the chooser must not hand-pick a subset of formats",
            scene.contains("listOf(ExportFormat.JSON_INLINE, ExportFormat.PDF")
        )
        val realOrder = listOf(
            "JSON_INLINE", "ZIP", "HTML", "HTML_QUIZ",
            "PDF", "PDF_ANSWER_KEY", "APKG", "DOCX"
        )
        val enumSource = File("src/main/java/com/mcqapp/data/export/ExportFormat.kt").readText()
        val enumOrder = Regex("""^\s{4}(\w+)\(""", RegexOption.MULTILINE)
            .findAll(enumSource).map { it.groupValues[1] }
            .filter { it in realOrder }.toList()
        assertEquals(
            "the real enum order the scene inherits must be the shipped order",
            realOrder,
            enumOrder
        )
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
    fun theChooserKeepsNoInnerScrollAndAlwaysOffersCancel() {
        val scene = source()
        // All eight formats live in the chooser's bounded scrolling column,
        // as the real dialog's verticalScroll keeps every format reachable.
        assertTrue(
            "the format list must scroll in a DemoScroll viewport",
            scene.contains("val formatScroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(formatScroll)")
        )
        assertTrue(
            "format descriptions must not be line-capped (the caveat rides in them)",
            !scene.contains("maxLines = 3")
        )
        // The real dialog always offers a way out.
        assertTrue(
            "the chooser must offer Cancel",
            scene.contains("R.string.cancel")
        )
        val save = scene.indexOf("R.string.share_save")
        val share = scene.indexOf("R.string.share_share")
        val cancel = scene.indexOf("R.string.cancel")
        assertTrue("Cancel must be a chooser action", cancel >= 0)
        assertTrue("Save must be a chooser action", save >= 0)
        assertTrue("Share must be a chooser action", share >= 0)
        assertTrue("Cancel precedes Save", cancel < save)
        assertTrue("Save precedes Share", save < share)
    }

    @Test
    fun theSceneDrawsTheRealPaperNameTopBarFieldAndOptionText() {
        val scene = source()
        // 64 dp, the real TopAppBar's own height.
        assertFalse(
            "the top bars must be 64 dp, not 56 dp rows",
            scene.contains("height(56.dp)")
        )
        assertTrue(
            "the top bars must be 64 dp",
            scene.contains("height(64.dp)")
        )
        // The paper name is the top-bar title only: no second label under the
        // search row.
        assertFalse(
            "the scene must not draw the paper name twice",
            scene.contains("Style" + " = MaterialTheme.typography.labelSmall") &&
                scene.contains("R.string.demo_export_share_paper_name")
        )
        val paperNameUses = Regex("""demo_export_share_paper_name""").findAll(scene).count()
        assertEquals("the paper name must appear once in the source", 1, paperNameUses)
        // The search row is Browse's own field, with a clear button that clears.
        assertTrue(
            "the search row must be an OutlinedTextField",
            scene.contains("OutlinedTextField(")
        )
        assertTrue(
            "the clear action must clear the field",
            scene.contains("IconButton(onClick = { typed = \"\" })")
        )
        assertFalse(
            "the scene must not draw a rounded 52 dp search box",
            scene.contains("height(52.dp)")
        )
        // The option rows carry the real option text, in the app's verdict colour.
        val card = scene.substringAfter("private fun DemoQuestionCard(")
            .substringBefore("private fun BrowseTopBar")
        assertTrue(
            "the option rows must draw their text",
            scene.contains("ROW_ONE_OPTIONS") && scene.contains("ROW_TWO_OPTIONS")
        )
        assertFalse(
            "the option rows must not be letter-only stand-ins",
            scene.contains("options = listOf(")
        )
        assertTrue(
            "the correct-option glyph must use the app's verdict colour",
            card.contains("verdictColors().correctBorder")
        )
        assertFalse(
            "the correct-option glyph must not use the primary colour (the explanation lightbulb's tint aside)",
            card.contains("MaterialTheme.colorScheme.primary") &&
                !card.contains("tint = MaterialTheme.colorScheme.primary")
        )
        // Only the Checkbox toggles selection, so only it carries the target.
        assertTrue(
            "the checkbox itself must be the finger target",
            card.contains(".demoTarget(targets, targetName)")
        )
        assertFalse(
            "the whole card must not carry the finger target",
            card.contains("Modifier\n            .fillMaxWidth()\n            .demoTarget(targets, targetName)")
        )
        // The full card draws its explanation, and its actions hide in
        // selection mode as real Browse hides them.
        assertTrue(
            "the full card must draw the explanation",
            card.contains("Icons.Default.Lightbulb") &&
                card.contains("R.string.demo_export_share_explanation")
        )
        assertTrue(
            "the action row must be gated on not selecting",
            card.contains("if (!selectionMode)")
        )
        // The category title the real card draws at its top, and the six row actions.
        assertTrue(
            "the cards must draw their category title",
            card.contains("R.string.demo_export_share_category")
        )
        assertTrue(
            "the cards must draw Browse's six row actions",
            card.contains("R.string.move_up") && card.contains("R.string.delete_question")
        )
        // The second row is the compact row, so the scene fits the stage.
        assertTrue(
            "the second card must be the compact row",
            scene.contains("compact = true")
        )
    }

    @Test
    fun theBulkActionSitsAboveTheSearchAndTheListsScroll() {
        val scene = source()
        assertTrue(
            "the bulk action must sit above the search row",
            scene.indexOf("MatchInBulkBookmarkActions(") <
                scene.indexOf("BrowseSearchRow(")
        )
        assertTrue(
            "the scene must own DemoScrolls for the cards and the formats",
            scene.contains("val scroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(scroll)")
        )
        // The script scrolls to each checkbox, and to the fifth (PDF) format
        // row, before tapping it.
        val script = scene.substringAfter("script = {")
        val oneAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_ROW_ONE)")
        val twoAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_ROW_TWO)")
        val formatAt = script.indexOf("formatScroll.scrollToTarget(targets, TARGET_FORMAT)")
        assertTrue(
            "the script must scroll to each checkbox before tapping it",
            oneAt >= 0 && twoAt > oneAt &&
                script.indexOf("targets.center(TARGET_ROW_ONE)", oneAt) > oneAt &&
                script.indexOf("targets.center(TARGET_ROW_TWO)", twoAt) > twoAt
        )
        assertTrue(
            "the script must scroll to the PDF format before tapping it",
            formatAt > twoAt &&
                script.indexOf("targets.center(TARGET_FORMAT)", formatAt) > formatAt
        )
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
            "demo_export_share_question_two",
            "demo_export_share_category",
            "demo_export_share_opt_a",
            "demo_export_share_opt_b",
            "demo_export_share_opt_c",
            "demo_export_share_opt_d",
            "demo_export_share_opt_e",
            "demo_export_share_opt_f",
            "demo_export_share_opt_g",
            "demo_export_share_opt_h",
            "demo_export_share_explanation"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
