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

    /**
     * IP-1: one consistent truncated-bank state. The notice (20 of 240), the
     * button ("Import 240 questions", the real truncated label shape from
     * ImportViewModel.kt:414) and the report counts all describe the same
     * file. The old scene combined the 240 notice with an "Import 1 new
     * question" button, a combination the real screen can never show.
     *
     * The label is a demo `<plurals>`, not a `<string>`: a "%1$d followed by
     * words" string trips lint's PluralsCandidate, and quantity selection
     * keeps the drawn text at 240 ("other") exactly as the old string read,
     * with a correct singular under "one" for completeness.
     */
    @Test
    fun theImportButtonLabelMatchesTheTruncatedBankNotice() {
        val scene = source()
        assertTrue(
            "the button label must be the demo plurals with the total count",
            scene.contains("R.plurals.demo_import_preview_button_label") &&
                scene.contains("TOTAL_QUESTIONS")
        )
        assertFalse(
            "the old <string> button label must not return (PluralsCandidate)",
            scene.contains("R.string.demo_import_preview_button_label")
        )
        assertEquals(
            "the one pinned Import button must draw the label once",
            1,
            Regex("""R\.plurals\.demo_import_preview_button_label,\s*TOTAL_QUESTIONS,\s*TOTAL_QUESTIONS""")
                .findAll(scene).count()
        )
        assertTrue(
            "the scene must declare the one consistent bank state",
            scene.contains("private const val TOTAL_QUESTIONS = 240") &&
                scene.contains("private const val PREVIEWED_QUESTIONS = 20") &&
                scene.contains("private const val PREVIEW_NEW_QUESTIONS = 19")
        )
        assertTrue(
            "the notice must be drawn with the same previewed/total counts",
            scene.contains("PREVIEWED_QUESTIONS") && scene.contains("TOTAL_QUESTIONS")
        )
        val en = File("src/main/res/values/strings_demo_import_preview.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_import_preview_hi.xml").readText()
        val enPlurals = pluralBodies("src/main/res/values/strings_demo_import_preview.xml")
        val hiPlurals = pluralBodies("src/main/res/values-hi/strings_demo_import_preview_hi.xml")
        val enBody = enPlurals["demo_import_preview_button_label"] ?: ""
        val hiBody = hiPlurals["demo_import_preview_button_label"] ?: ""
        assertTrue(
            "the English 'other' item must read: Import %1\$d questions (the drawn 240 text)",
            enBody.contains("quantity=\"other\">Import %1\$d questions<")
        )
        assertTrue(
            "the English 'one' item must read: Import %1\$d question",
            enBody.contains("quantity=\"one\">Import %1\$d question<")
        )
        assertTrue(
            "the Hindi 'one' and 'other' items must carry the count format argument",
            hiBody.contains("quantity=\"one\">%1\$d प्रश्न इम्पोर्ट करें<") &&
                hiBody.contains("quantity=\"other\">%1\$d प्रश्न इम्पोर्ट करें<")
        )
        assertFalse(
            "neither locale may keep the old <string> button label",
            en.contains("<string name=\"demo_import_preview_button_label\"") ||
                hi.contains("<string name=\"demo_import_preview_button_label\"")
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
        // The real screen pins one Import button below its list; the demo
        // does the same, so the button the finger taps is always on screen
        // whichever pane is showing.
        assertEquals(
            "one pinned Import action must serve both panes",
            1,
            """demoTarget\(targets, TARGET_IMPORT\)""".toRegex().findAll(scene).count()
        )
        // Each pane scrolls in its own height-bounded viewport (IP-8).
        assertTrue(
            "both panes must scroll in DemoScroll viewports",
            scene.contains(".viewport(formScroll)") && scene.contains(".viewport(rowsScroll)")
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
            "demo_import_preview_library_paper_name_two",
            "demo_import_preview_paper_name",
            "demo_import_preview_description",
            "demo_import_preview_category_name",
            "demo_import_preview_question_new",
            "demo_import_preview_option_new_a",
            "demo_import_preview_option_new_b",
            "demo_import_preview_option_new_c",
            "demo_import_preview_option_new_d",
            "demo_import_preview_question_duplicate",
            "demo_import_preview_flashcard_back",
            "demo_import_preview_button_importing"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        // The button label is a <plurals>, not a <string> (PluralsCandidate):
        // exactly that one plurals, with one+other in both locales. It sits
        // in R.plurals, so the <string> key sets above rightly omit it.
        val enPlurals = pluralBodies("src/main/res/values/strings_demo_import_preview.xml")
        val hiPlurals = pluralBodies("src/main/res/values-hi/strings_demo_import_preview_hi.xml")
        assertEquals(
            "English plurals must be exactly the button label",
            setOf("demo_import_preview_button_label"),
            enPlurals.keys
        )
        assertEquals(
            "Hindi plurals must mirror the English plurals one-for-one",
            enPlurals.keys,
            hiPlurals.keys
        )
        val enButtonBody = enPlurals["demo_import_preview_button_label"] ?: ""
        val hiButtonBody = hiPlurals["demo_import_preview_button_label"] ?: ""
        listOf("one", "other").forEach { quantity ->
            assertTrue(
                "the English button plurals must carry quantity=$quantity",
                enButtonBody.contains("quantity=\"$quantity\"")
            )
            assertTrue(
                "the Hindi button plurals must carry quantity=$quantity",
                hiButtonBody.contains("quantity=\"$quantity\"")
            )
        }
        assertFalse(
            "neither locale may declare the button label as a <string>",
            en.contains("demo_import_preview_button_label") ||
                hi.contains("demo_import_preview_button_label")
        )
        // The duplicate row is a zero-option flashcard, so its four option
        // strings were declared but never drawn (UnusedResources): they
        // stay deleted from both locales. The drawn flashcard back stays.
        val enText = File("src/main/res/values/strings_demo_import_preview.xml").readText()
        val hiText = File("src/main/res/values-hi/strings_demo_import_preview_hi.xml").readText()
        assertFalse(
            "neither locale may bring back the unused duplicate options",
            enText.contains("demo_import_preview_option_duplicate") ||
                hiText.contains("demo_import_preview_option_duplicate")
        )
        // The invented category-count meta strings are gone in both locales
        // (IP-7): card summaries are built from the real terms instead.
        assertFalse(
            "en must not declare the invented library paper metas",
            en.contains("demo_import_preview_library_paper_meta") ||
                en.contains("demo_import_preview_library_paper_meta_two")
        )
        assertFalse(
            "hi must not declare the invented library paper metas",
            hi.contains("demo_import_preview_library_paper_meta") ||
                hi.contains("demo_import_preview_library_paper_meta_two")
        )
    }

    /**
     * IP-2/IP-3/IP-4/IP-5/IP-6/IP-7/IP-9/IP-10/IP-11: the duplicate row is a
     * true flashcard, the report counts and layout are the real dialog's,
     * the picker beat is played, the entry cards use the real summary, the
     * form fields keep their dropdowns and multiline description, the row
     * label and tick match the real row, and the importing state shows its
     * spinner and progress. Each pin fails on the old scene.
     */
    @Test
    fun thePreviewRowsReportAndImportingStateAreConsistent() {
        val scene = source()
        // The FLASHCARD badge rides only on a zero-option row, whose back is
        // drawn as its answer.
        assertTrue(
            "the duplicate row must be a zero-option flashcard",
            scene.contains("options = emptyList()") &&
                scene.contains("R.string.demo_import_preview_flashcard_back") &&
                scene.contains("R.string.r2_import_answer_label")
        )
        // New rows carry no badge (IP-3's invented "new" badge stays gone).
        assertTrue(
            "the new row must carry no badges",
            scene.contains("badges = emptyList()")
        )
        val body = File("src/main/res/values/strings_demo_import_preview.xml").readText()
        assertFalse(
            "the card copy must not invent a new badge",
            body.contains("badges such as new")
        )
        // The zero-option duplicate row draws no options, so the four
        // demo_import_preview_option_duplicate_* strings are dead
        // (UnusedResources) and stay deleted from the scene and the file.
        assertFalse(
            "the duplicate options must not be drawn by the scene",
            scene.contains("demo_import_preview_option_duplicate")
        )
        assertFalse(
            "the duplicate option strings must stay deleted from the English file",
            body.contains("demo_import_preview_option_duplicate")
        )
        // The report: whole-import counts led by the new-papers line, in a
        // bounded scrolling slot under a headlineSmall title, with centred
        // wrap-content actions and a centred OK.
        assertTrue(
            "the report must lead with the new-papers line",
            scene.contains("R.plurals.followup_import_new_papers") &&
                scene.contains("REPORT_NEW_PAPERS") &&
                scene.contains("REPORT_NEW_QUESTIONS") &&
                scene.contains("REPORT_DUPLICATE_QUESTIONS")
        )
        assertTrue(
            "the report title must use headlineSmall",
            scene.contains("style = MaterialTheme.typography.headlineSmall")
        )
        assertTrue(
            "the report slot must be a bounded scrolling viewport",
            scene.contains(".viewport(reportScroll)")
        )
        assertTrue(
            "the report actions and OK must be centred, not full-width/end-aligned",
            scene.contains("horizontalAlignment = Alignment.CenterHorizontally") &&
                scene.contains("Modifier.align(Alignment.CenterHorizontally)")
        )
        assertFalse(
            "the follow-up actions must not be full-width buttons",
            scene.contains("TextButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {\n                            Text(stringResource(actionRes))")
        )
        // The picker beat: after the drawer Import tap the finger hides
        // before the preview opens.
        val drawerTap = scene.indexOf("finger.moveTo(targets.center(TARGET_IMPORT_DRAWER))")
        val pickerHide = scene.indexOf("finger.hide()", drawerTap)
        val previewOpen = scene.indexOf("showPreview = true", drawerTap)
        assertTrue(
            "the drawer Import tap must hide the finger for the picker beat",
            drawerTap > 0 && pickerHide > drawerTap && previewOpen > pickerHide
        )
        // Entry cards use the real summary terms, never a categories meta.
        assertTrue(
            "the entry cards must build the real summary line",
            scene.contains("R.plurals.r2_lib_questions_count") &&
                scene.contains("R.string.r2_lib_minutes, minutes") &&
                scene.contains("R.string.r2_lib_negative, negative")
        )
        // Suggestion fields keep their dropdown trailing icons (title and
        // category), and the description field is multi-line.
        assertTrue(
            "both suggestion fields must draw the dropdown trailing icon",
            Regex("""Icons\.Default\.ArrowDropDown""").findAll(scene).count() >= 2
        )
        val descriptionHead = scene.substringAfter("R.string.description_optional")
            .substringBefore("Spacer(Modifier.height(8.dp))")
        assertFalse(
            "the description field must not be singleLine",
            descriptionHead.contains("singleLine = true")
        )
        // Row label lines and the correct tick match the real row.
        assertTrue(
            "the row label must allow three lines",
            scene.contains("maxLines = 3")
        )
        assertFalse(
            "the row label must not keep the old two-line cap",
            scene.contains("maxLines = 2")
        )
        assertTrue(
            "the correct tick must use the real verdict colour",
            scene.contains("verdictColors().correctBorder")
        )
        // The importing state: in-button spinner plus progress bar and count.
        assertTrue(
            "the importing state must show its spinner and progress",
            scene.contains("CircularProgressIndicator(") &&
                scene.contains("LinearProgressIndicator(") &&
                scene.contains("R.string.import_importing_progress")
        )
        // The library entry list scrolls with the real 16dp padding.
        assertTrue(
            "the library entry must scroll with 16dp padding",
            scene.contains(".viewport(libraryScroll)") &&
                scene.contains("start = 16.dp, end = 16.dp")
        )
    }
}