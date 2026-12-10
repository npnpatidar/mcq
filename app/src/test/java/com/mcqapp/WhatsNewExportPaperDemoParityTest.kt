package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the export-paper what's-new demo scene (id: export_paper).
 *
 * The scene redraws the library's export chooser out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read
 * the source instead and anchor on stable strings: the real export resources,
 * the real paper-card action row the Export action sits in, and the
 * ExportFormat metadata the real dialog renders. The string files are also
 * checked for one-for-one en/hi key parity so the demo never ships a missing
 * translation.
 */
class WhatsNewExportPaperDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ExportPaperDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealExportChooserCopyAndFormatMetadata() {
        val scene = source()
        // The chooser is the same one the library shows for a whole paper:
        // export action, the whole-paper format title, and the Save/Share actions.
        assertTrue("the scene must use the Export action label", scene.contains("R.string.export"))
        assertTrue(
            "the scene must use the whole-paper export format title",
            scene.contains("R.string.r2_lib_export_format_title")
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
    fun theSceneMirrorsThePaperCardActionRow() {
        val scene = source()
        // The shipped paper-card row, in order: Test (labelled button),
        // Export (icon-only), Browse (labelled button), Add question
        // (icon-only, after Browse), Add category, Edit paper, overflow.
        // Each label occurs once in the scene, so source position is the
        // visual order; the leech/Mistakes icons are count-gated on the real
        // card and this demo paper has neither count.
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
        // The row's icons are the real card's, in the same roles.
        assertTrue(
            "Test must use the real FactCheck icon",
            scene.contains("Icons.Default.FactCheck")
        )
        assertTrue(
            "Export must use the real FileDownload icon",
            scene.contains("Icons.Default.FileDownload")
        )
        assertTrue(
            "Browse must use the real List icon",
            scene.contains("Icons.AutoMirrored.Filled.List")
        )
        assertTrue("Add must use the real Add icon", scene.contains("Icons.Default.Add"))
        assertTrue(
            "Add category must use the real CreateNewFolder icon",
            scene.contains("Icons.Default.CreateNewFolder")
        )
        assertTrue("Edit must use the real Edit icon", scene.contains("Icons.Default.Edit"))
        assertTrue(
            "Overflow must use the real MoreVert icon",
            scene.contains("Icons.Default.MoreVert")
        )
        // Add question is icon-only: it is named only as a content
        // description, never as visible text — the old labelled-button form
        // (Icon + Text) must not come back.
        assertTrue(
            "Add question must be named by its content description",
            scene.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertFalse(
            "Add question must be icon-only, not a labelled button",
            scene.contains("Text(stringResource(R.string.add_question))")
        )
        // Test and Browse stay labelled buttons on the real card.
        assertTrue(
            "Test must keep its visible label",
            scene.contains("Text(stringResource(R.string.of_test))")
        )
        assertTrue(
            "Browse must keep its visible label",
            scene.contains("Text(stringResource(R.string.of_browse))")
        )
        // The sample card's summary line is the real card's: the question
        // plural, the minute term and the negative term.
        assertTrue(
            "the card summary must use the real question plural",
            scene.contains("R.plurals.r2_lib_questions_count")
        )
        assertTrue(
            "the card summary must use the real minutes term",
            scene.contains("R.string.r2_lib_minutes, MINUTES")
        )
        assertTrue(
            "the card summary must use the real negative term",
            scene.contains("R.string.r2_lib_negative, NEGATIVE")
        )
        // The description line the real card shows when the paper has one.
        assertTrue(
            "the card must show the paper description line",
            scene.contains("R.string.demo_export_paper_paper_description")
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
    fun theChooserRowsSelectAndTheActionsFollowTheRealOrder() {
        val scene = source()
        // The real row selects its format; the demo's rows used to be inert.
        assertTrue(
            "every format row must select its format",
            scene.contains(".clickable { selectedFormat = format }") &&
                scene.contains("RadioButton(\n                                selected = isSelected,") &&
                scene.contains("onClick = { selectedFormat = format }")
        )
        assertFalse(
            "no format row may keep a null onClick",
            scene.contains("onClick = null")
        )
        // One bottom row as the real AlertDialog lays its slots out: Cancel
        // (dismiss) beside Save to file and Share (confirm), in that order.
        assertTrue(
            "Cancel must come before Save and Share in the one bottom row",
            scene.lastIndexOf("R.string.cancel") < scene.indexOf("R.string.share_save") &&
                scene.indexOf("R.string.share_save") < scene.indexOf("R.string.share_share")
        )
        assertFalse(
            "Cancel must not be a full-width button stacked under Save/Share",
            scene.contains("modifier = Modifier.fillMaxWidth()\n                    ) {\n                        Text(stringResource(R.string.cancel))")
        )
        // The real dialog has no hint line, and the demo must not invent one.
        assertFalse(
            "the chooser must not show the invented hint line",
            scene.contains("R.string.demo_export_paper_hint")
        )
        // The shortening is named in the card copy instead.
        val body = File("src/main/res/values/strings_demo_export_paper.xml").readText()
        assertTrue(
            "the card copy must name the formats the chooser does not show",
            body.contains("eight formats")
        )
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

    /**
     * Round 9: no tap may stay unanswered. The real Save action opens the
     * system document picker, and this scene never shows a system picker, so
     * the finger must not tap Save: the chooser keeps the action on screen as
     * part of its layout, but the script no longer taps it.
     */
    @Test
    fun theFingerNeverTapsSaveToASystemPickerTheSceneDoesNotShow() {
        val scene = source()
        assertFalse(
            "the finger must not tap Save: the real picker is never shown",
            scene.contains("finger.moveTo(targets.center(TARGET_SAVE))")
        )
        assertFalse(
            "no Save demo target may stay behind for a tap the scene cannot play",
            scene.contains("demoTarget(targets, TARGET_SAVE)")
        )
        // The chooser keeps its real actions on screen.
        assertTrue("chooser must show the Save action", scene.contains("R.string.share_save"))
        assertTrue("chooser must show the Share action", scene.contains("R.string.share_share"))
    }

    /**
     * EP-1/EP-2/EP-5/EP-6/CR-1/CR-2: all eight formats in real order inside a
     * bounded scroll viewport, the content-only caveat unclipped, the real
     * 64dp top bar and centred rows, and the canonical demo-paper counts.
     * Each pin fails on the old three-format scene.
     */
    @Test
    fun theChooserListsAllEightFormatsInAScrollingViewport() {
        val scene = source()
        assertTrue(
            "the chooser must list every real format entry in order",
            scene.contains("ExportFormat.entries.toList()")
        )
        assertFalse(
            "the old three-format subset must not return",
            scene.contains("listOf(ExportFormat.JSON_INLINE, ExportFormat.HTML_QUIZ, ExportFormat.PDF)")
        )
        assertTrue(
            "the format column must scroll in a DemoScroll viewport",
            scene.contains(".viewport(formatScroll)")
        )
        assertTrue(
            "the script must scroll to each picked format before tapping it",
            scene.contains("formatScroll.scrollToTarget(targets, TARGET_FORMAT_HTML)") &&
                scene.contains("formatScroll.scrollToTarget(targets, TARGET_FORMAT)")
        )
        assertFalse(
            "the format description must not be ellipsised to three lines",
            scene.contains("maxLines = 3")
        )
        assertTrue(
            "format rows must align centre-vertically like the real dialog",
            scene.contains("verticalAlignment = Alignment.CenterVertically")
        )
        assertFalse(
            "format rows must not keep the old top alignment",
            scene.contains("verticalAlignment = Alignment.Top")
        )
        assertTrue(
            "the top bar must use the real 64dp height",
            scene.contains(".height(64.dp)")
        )
        assertFalse(
            "the top bar must not stay 56dp",
            scene.contains(".height(56.dp)")
        )
        assertTrue(
            "the paper card must sit in the 16dp-padded library list",
            scene.contains(".viewport(libraryScroll)") &&
                scene.contains(".padding(horizontal = 16.dp, vertical = 10.dp)")
        )
        assertTrue(
            "the demo paper must be the canonical 120-question spec",
            scene.contains("private const val QUESTIONS = 120")
        )
        // The card copy names the formats by their real titles now.
        val body = File("src/main/res/values/strings_demo_export_paper.xml").readText()
        assertTrue(
            "the card copy must use the real web-page format titles",
            body.contains("Web page (answers shown)") && body.contains("Web page (quiz mode)")
        )
    }

    /**
     * EP-4: the scene never draws the sharing-in-progress state (its Save
     * action would open the system picker, and Share is never tapped), so the
     * shipped disclosure must say so in the spoken demo description. Pin the
     * exact shipped sentence in both locales: removing the disclosure (or
     * weakening it to a vague "not shown") must fail. The pre-fix description
     * carried neither sentence.
     */
    @Test
    fun theDemoDescriptionDisclosesTheSharingStateTheSceneDoesNotShow() {
        val en = File("src/main/res/values/strings_demo_export_paper.xml").readText()
        val enDescription = en.substringAfter("\"demo_export_paper_demo_description\"")
            .substringAfter(">")
            .substringBefore("</string>")
        assertTrue(
            "the English description must disclose the sharing-in-progress slice verbatim",
            enDescription.contains(
                "Saving runs from the system file picker, which this demo does not show, " +
                    "and the sharing-in-progress state is not shown either."
            )
        )
        val hi = File("src/main/res/values-hi/strings_demo_export_paper_hi.xml").readText()
        val hiDescription = hi.substringAfter("\"demo_export_paper_demo_description\"")
            .substringAfter(">")
            .substringBefore("</string>")
        assertTrue(
            "the Hindi description must disclose the sharing-in-progress slice verbatim",
            hiDescription.contains("शेयर होते समय वाली स्थिति भी नहीं दिखाई जाती")
        )
        // The scene's own KDoc carries the same disclosure for maintainers.
        assertTrue(
            "the scene KDoc must call the sharing state a disclosed slice",
            source().contains("is a disclosed slice this scene does not draw")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_export_paper.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_export_paper_hi.xml")
        val expected = setOf(
            "demo_export_paper_title",
            "demo_export_paper_body",
            "demo_export_paper_demo_description",
            "demo_export_paper_paper_name",
            "demo_export_paper_paper_description"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
