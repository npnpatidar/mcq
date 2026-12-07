package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the import-preview what's-new demo scene (id:
 * import_preview).
 *
 * The scene redraws the import preview/report flow out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the real library and import
 * screen labels, notice, badges, and report lines the real flow renders. The
 * string files are also checked for one-for-one en/hi key parity so the demo
 * never ships a missing translation.
 */
class WhatsNewImportPreviewDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ImportPreviewDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    /** Every plural under [path], by resource name, with its full body. */
    private fun pluralBodies(path: String): Map<String, String> {
        val bodies = HashMap<String, String>()
        Regex("""<plurals name="([^"]+)"(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(File(path).readText())
            .forEach { bodies[it.groupValues[1]] = it.groupValues[2] }
        return bodies
    }

    @Test
    fun theSceneStartsFromTheLibraryAndUsesTheRealImportEntryPoint() {
        val scene = source()
        // The flow starts on the main Library screen and enters import from the
        // menu/drawer, like the real app.
        assertTrue("the scene must show the Library top bar title", scene.contains("R.string.mcq_app"))
        assertTrue("the scene must show the menu action", scene.contains("R.string.open_menu"))
        assertTrue("the scene must show the drawer menu label", scene.contains("R.string.menu"))
        assertTrue("the scene must show the Import action", scene.contains("R.string.import_questions"))
        assertTrue("the scene must model the drawer opening", scene.contains("drawerOpen = true"))
        assertTrue("the scene must move from library to the preview screen", scene.contains("showPreview = true"))
    }

    @Test
    fun theSceneUsesTheRealImportPreviewCopyAndBadges() {
        val scene = source()
        // The preview is the same screen the real import flow shows.
        assertTrue("the scene must use the Import questions title", scene.contains("R.string.import_questions"))
        assertTrue("the scene must show the paper details section", scene.contains("R.string.paper_details"))
        assertTrue(
            "the scene must show the large-bank notice",
            scene.contains("R.string.import_large_bank_notice")
        )
        assertTrue(
            "the scene must show the new-question count",
            scene.contains("R.plurals.import_preview_new_count")
        )
        assertTrue(
            "the scene must show the duplicate count",
            scene.contains("R.string.import_preview_duplicate_count")
        )
        assertTrue(
            "the scene must show the duplicate match explanation",
            scene.contains("R.string.matched_by_question_text_options")
        )
        // Badges come from the real import preview.
        assertTrue("the scene must show the FLASHCARD badge", scene.contains("R.string.r2_import_badge_flashcard"))
        assertTrue("the scene must show the DUPLICATE badge", scene.contains("R.string.r2_import_badge_duplicate"))
    }

    @Test
    fun theImportButtonLabelCarriesTheRealShapeAndACorrectPlural() {
        val scene = source()
        // The real button's label is built in Kotlin (ImportViewModel.importButton(),
        // ImportViewModel.kt:412-418) and carries the new-question count —
        // "Import N new questions" — so the demo retypes that shape. It has no
        // string resource to borrow, and the retyped copy once read "Import 1 new
        // questions", which is wrong at one. The scene therefore draws it as a
        // plural keyed on the previewed count.
        assertTrue(
            "the button label must be the real count-inclusive shape",
            scene.contains("R.plurals.demo_import_preview_button_label")
        )
        assertFalse(
            "the button label must not be a flat string",
            scene.contains("R.string.demo_import_preview_button_label")
        )
        // One call site per pane, each passing the previewed count twice
        // (quantity, then the format argument).
        val calls = Regex(
            "pluralStringResource\\(\\s*R\\.plurals\\.demo_import_preview_button_label,\\s*" +
                "PREVIEW_NEW_QUESTIONS,\\s*PREVIEW_NEW_QUESTIONS\\s*\\)"
        ).findAll(scene).count()
        assertEquals("both panes must offer the Import button", 2, calls)
        // The count is the same one the pane's own new-count header shows.
        assertTrue(
            "the scene must declare the previewed new-question count",
            scene.contains("private const val PREVIEW_NEW_QUESTIONS = 1")
        )
        // The plural must be correct at one and at more than one, in both
        // locales: "Import 1 new question" and "Import N new questions".
        val en = pluralBodies("src/main/res/values/strings_demo_import_preview.xml")
        val hi = pluralBodies("src/main/res/values-hi/strings_demo_import_preview_hi.xml")
        val enBody = en.getValue("demo_import_preview_button_label")
        val hiBody = hi.getValue("demo_import_preview_button_label")
        assertTrue(
            "the one form must read: Import 1 new question",
            enBody.contains("quantity=\"one\">Import %1\$d new question<")
        )
        assertTrue(
            "the other form must carry the count format argument",
            enBody.contains("quantity=\"other\">Import %1\$d new questions<")
        )
        assertTrue(
            "the Hindi one form must read: 1 नया प्रश्न इम्पोर्ट करें",
            hiBody.contains("quantity=\"one\">%1\$d नया प्रश्न इम्पोर्ट करें<")
        )
        assertTrue(
            "the Hindi other form must carry the count format argument",
            hiBody.contains("quantity=\"other\">%1\$d नए प्रश्न इम्पोर्ट करें<")
        )
    }

    @Test
    fun thePreviewIsSplitSoItFitsTheStage() {
        val scene = source()
        // The high fit finding: the whole preview (form plus both row groups)
        // is roughly twice the stage height. The scene plays the two halves of
        // the real screen as two states instead, so no state stacks all of it.
        assertTrue(
            "the preview must be split into a form pane and a rows pane",
            scene.contains("private enum class PreviewPane") &&
                scene.contains("PreviewPane.FORM") &&
                scene.contains("PreviewPane.ROWS")
        )
        assertTrue(
            "the script must play the form pane first",
            scene.contains("pane = PreviewPane.FORM")
        )
        assertTrue(
            "the script must play the rows pane after the form",
            scene.contains("pane = PreviewPane.ROWS")
        )
        // Each pane draws its own Import action, so the button the finger taps
        // is always inside the state that is on screen.
        assertTrue(
            "both panes must offer the Import action",
            """demoTarget\(targets, TARGET_IMPORT\)""".toRegex().findAll(scene).count() == 2
        )
    }

    @Test
    fun aPreviewRowListsEveryOptionWithTheRealMarks() {
        val scene = source()
        // The real row lists every option of the question, with a tick on the
        // correct one and a circle on the rest.
        assertTrue(
            "a row must render every option of the question",
            scene.contains("options.forEachIndexed { index, optionRes ->")
        )
        assertTrue(
            "the correct option must carry the real tick mark",
            scene.contains("if (isCorrect) \"\u2713\" else \"\u25cb\"")
        )
        assertTrue(
            "the tick must be bold and the circle plain, as the real row draws them",
            scene.contains("fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal")
        )
        // Delete and Edit are the real card's 48dp touch targets.
        assertFalse(
            "the Delete and Edit actions must not be bare 18dp icons",
            scene.contains(".padding(horizontal = 4.dp).size(18.dp)") ||
                scene.contains("modifier = Modifier.padding(start = 4.dp).size(18.dp)")
        )
        assertTrue(
            "the row actions must be 48dp boxes",
            scene.contains("Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center)")
        )
    }

    @Test
    fun theLibraryCardLabelsTestTheWayTheRealCardDoes() {
        val scene = source()
        // The library entry point is the real paper card: Test, not "Start test".
        assertTrue("the library card must use the real Test label", scene.contains("R.string.of_test"))
        assertTrue("the library card must use the real Browse label", scene.contains("R.string.of_browse"))
        assertFalse(
            "the library card must not label the test action \"Start test\"",
            scene.contains("R.string.start_test")
        )
        assertTrue(
            "Study and Test must be labelled buttons, not pills",
            scene.contains("Text(stringResource(R.string.of_test))") &&
                scene.contains("Icon(Icons.Default.PlayArrow, contentDescription = null)")
        )
        assertTrue(
            "the library card's action row must stay icon-only after Browse",
            scene.contains("Icons.Default.FileDownload")
        )
    }

    @Test
    fun theCompletionReportOffersTheRealFollowUpActions() {
        val scene = source()
        // The real report's follow-up actions, then the single OK action.
        assertTrue("the report must offer Study now", scene.contains("R.string.of_study_now"))
        assertTrue("the report must offer Take a test", scene.contains("R.string.of_take_test"))
        assertTrue("the report must offer Open paper", scene.contains("R.string.of_open_paper"))
        assertTrue("the report must keep the OK action", scene.contains("R.string.ok"))
    }

    @Test
    fun theSceneShowsACompletionReportWithoutARealFilePicker() {
        val scene = source()
        // The report uses the real import completion strings.
        assertTrue("the scene must show the import-complete title", scene.contains("R.string.import_complete"))
        assertTrue(
            "the scene must report added questions",
            scene.contains("R.plurals.followup_import_new_questions")
        )
        assertTrue(
            "the scene must report duplicates skipped",
            scene.contains("R.plurals.followup_import_duplicate_questions")
        )
        // No real picker or document flow runs in the demo.
        assertFalse("the scene must not launch a system picker", scene.contains("createChooser"))
        assertFalse("the scene must not use a real document picker", scene.contains("ActivityResultContracts"))
        assertFalse("the scene must not remember a file launcher", scene.contains("rememberLauncherForActivityResult"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not open a document", scene.contains("OpenDocument"))
    }

    @Test
    fun theSceneEndsOnTheCompletionReport() {
        val scene = source()
        // The final frame is the explanatory frame: the report is open and the
        // finger is hidden.
        assertTrue("final frame must show the report", scene.contains("reportOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the report must include the OK action", scene.contains("R.string.ok"))
    }

    @Test
    fun theSceneDrawsTheRealDrawerAndATopAppBarHeight() {
        val scene = source()
        // The drawer lists the real destinations, in the real order.
        val rows = listOf(
            "R.string.history",
            "R.string.sessions",
            "R.string.stats",
            "R.string.bookmarks",
            "R.string.tags_screen_title",
            "R.string.search",
            "R.string.passages",
            "R.string.settings",
            "R.string.ai_schemas"
        )
        val positions = rows.map { scene.indexOf(it) }
        assertTrue(
            "every real drawer row label must be present: $rows (positions $positions)",
            positions.all { it >= 0 }
        )
        assertTrue(
            "drawer rows must keep the shipped order",
            positions == positions.sorted()
        )
        // The import screen's own top bar height, not a 56dp row.
        assertTrue(
            "the preview top bar must use the 64dp TopAppBar height",
            scene.contains(".height(64.dp)")
        )
        assertFalse(
            "the preview top bar must not stay a 56dp row",
            scene.contains(".height(56.dp)")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_import_preview.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_import_preview_hi.xml")
        val expected = setOf(
            "demo_import_preview_title",
            "demo_import_preview_body",
            "demo_import_preview_demo_description",
            "demo_import_preview_library_paper_name",
            "demo_import_preview_library_paper_meta",
            "demo_import_preview_library_paper_name_two",
            "demo_import_preview_library_paper_meta_two",
            "demo_import_preview_paper_name",
            "demo_import_preview_description",
            "demo_import_preview_category_name",
            "demo_import_preview_question_new",
            "demo_import_preview_option_new_a",
            "demo_import_preview_option_new_b",
            "demo_import_preview_option_new_c",
            "demo_import_preview_option_new_d",
            "demo_import_preview_question_duplicate",
            "demo_import_preview_option_duplicate_a",
            "demo_import_preview_option_duplicate_b",
            "demo_import_preview_option_duplicate_c",
            "demo_import_preview_option_duplicate_d",
            "demo_import_preview_button_importing"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        // The button label is a plural, so its key parity is checked on the
        // plural key set: one entry per locale, same name, one and other in
        // both (pinned by theImportButtonLabelCarriesTheRealShapeAndACorrectPlural
        // and by the shared everyPluralASceneShowsCarriesOneAndOtherInBothLocales).
        assertEquals(
            "English demo plurals must match the expected key set",
            setOf("demo_import_preview_button_label"),
            pluralBodies("src/main/res/values/strings_demo_import_preview.xml").keys
        )
        assertEquals(
            "Hindi demo plurals must mirror the English keys one-for-one",
            pluralBodies("src/main/res/values/strings_demo_import_preview.xml").keys,
            pluralBodies("src/main/res/values-hi/strings_demo_import_preview_hi.xml").keys
        )
        // No unused demo string may remain: the removed flat label is gone in
        // both locales.
        assertFalse(
            "en must not declare the removed flat button label",
            en.contains("demo_import_preview_button_label")
        )
        assertFalse(
            "hi must not declare the removed flat button label",
            hi.contains("demo_import_preview_button_label")
        )
    }
}