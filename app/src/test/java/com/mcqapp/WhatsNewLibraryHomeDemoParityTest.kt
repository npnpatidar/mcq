package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the library-home what's-new demo.
 *
 * The scene redraws a library paper card out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real library card uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewLibraryHomeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealLibraryCardLabels() {
        val scene = source("LibraryHomeDemo.kt")
        // The real library card labels the Study action with the due/new count.
        assertTrue(
            "the scene must use the real Study due/new label",
            scene.contains("R.string.paper_study_due_new")
        )
        // The real library card exposes Test and Browse actions.
        assertTrue(
            "the scene must use the real Test label",
            scene.contains("R.string.of_test")
        )
        assertTrue(
            "the scene must use the real Browse label",
            scene.contains("R.string.of_browse")
        )
        // The real Study button switches its label on the due/new counts;
        // the due-only branch is the second demo card's label. The trailing
        // comma keeps these from matching the due/new string as a prefix.
        assertTrue(
            "the scene must use the real Study due-only label",
            scene.contains("R.string.paper_study_due,")
        )
        assertTrue(
            "the scene must use the real Study new-only label",
            scene.contains("R.string.paper_study_new,")
        )
    }

    @Test
    fun theSceneMirrorsThePaperCardActionRow() {
        val scene = source("LibraryHomeDemo.kt")
        // The shipped paper-card row, in order: Test (labelled button),
        // Export (icon-only), Browse (labelled button), Add question
        // (icon-only, after Browse), Add category, Edit paper, overflow.
        // Each label occurs once in the scene, so source position is the
        // visual order; the leech/Mistakes icons are count-gated on the real
        // card and these demo papers have neither count.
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
    }

    @Test
    fun theSceneTopBarMatchesLibraryScreen() {
        val scene = source("LibraryHomeDemo.kt")
        // LibraryScreen's TopAppBar: menu navigation icon, app title, and
        // the library overflow action.
        assertTrue(
            "top bar must use the real open-menu label",
            scene.contains("R.string.open_menu")
        )
        assertTrue(
            "top bar must use the real app title",
            scene.contains("R.string.mcq_app")
        )
        assertTrue(
            "top bar must use the real library overflow label",
            scene.contains("R.string.library_more_actions")
        )
    }

    @Test
    fun theDrawerMatchesTheRealNavigationDrawer() {
        val scene = source("LibraryHomeDemo.kt")
        // LibraryDrawer's header is "Menu", never the app name.
        assertTrue(
            "the drawer header must be the real Menu label",
            scene.contains("text = stringResource(R.string.menu)")
        )
        assertFalse(
            "the app name must appear once only (the top bar), never as the drawer header",
            """R\.string\.mcq_app""".toRegex().findAll(scene).count() != 1
        )
        // The real drawer rows, in their shipped order, each with the icon the
        // real LibraryDrawer draws for it. Source order is the visual order.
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
        val labelPositions = rows.map { scene.indexOf(it) }
        assertTrue(
            "every real drawer row label must be present: $rows (positions $labelPositions)",
            labelPositions.all { it >= 0 }
        )
        assertTrue(
            "drawer rows must keep the shipped order History < Sessions < Stats < " +
                "Bookmarks < Tags < Search < Passages < Settings < AI schemas",
            labelPositions == labelPositions.sorted()
        )
        // The three rows the demo used to draw with the wrong icons: the real
        // drawer's own icons, pinned per row.
        assertTrue(
            "the History row must use the real History icon",
            scene.contains("DrawerRow(R.string.history, Icons.Default.History)")
        )
        assertTrue(
            "the Statistics row must use the real QueryStats icon",
            scene.contains("DrawerRow(R.string.stats, Icons.Default.QueryStats)")
        )
        assertTrue(
            "the Settings row must use the real Settings icon",
            scene.contains("DrawerRow(R.string.settings, Icons.Default.Settings)")
        )
        // The drawer lists the papers before Import, then Import itself.
        assertTrue(
            "a paper row must sit before the drawer's Import action",
            scene.indexOf("R.string.demo_library_home_paper_name") <
                scene.indexOf("demoTarget(targets, TARGET_IMPORT)")
        )
    }

    @Test
    fun thePaperCardMirrorsTheRealCardSummaryAndTargets() {
        val scene = source("LibraryHomeDemo.kt")
        // The real card's summary line is built from the plural and the minute
        // term, never from a hardcoded demo meta string.
        assertTrue(
            "the card summary must use the real question plural",
            scene.contains("R.plurals.r2_lib_questions_count")
        )
        assertTrue(
            "the card summary must use the real minutes string",
            scene.contains("R.string.r2_lib_minutes, minutes")
        )
        val metaKeys = stringKeys("src/main/res/values/strings_demo_library_home.xml")
        assertFalse(
            "no hardcoded demo paper-meta string may remain",
            metaKeys.contains("demo_library_home_paper_meta") ||
                metaKeys.contains("demo_library_home_paper_meta_2")
        )
        // The real card's 16dp body padding and 48dp icon actions: the repo's
        // own accessibility rule rejects a touch target below 48dp.
        assertTrue(
            "the card body must use the real 16dp padding",
            scene.contains("Modifier.padding(16.dp)")
        )
        assertFalse(
            "no icon action may stay a 40dp box",
            scene.contains("Modifier.size(40.dp)")
        )
        // The add-paper action is the real FAB, and the list carries the real
        // scroll padding so the FAB never covers a row.
        assertTrue(
            "the add action must be a FloatingActionButton",
            scene.contains("FloatingActionButton(")
        )
        assertTrue(
            "the list must carry the real 88dp bottom padding",
            scene.contains("bottom = 88.dp")
        )
        // The real list opens with the daily-goal gauge and the saved-test card.
        assertTrue(
            "the list must draw the real daily-goal gauge",
            scene.contains("DailyGoalIndicator(")
        )
        assertTrue(
            "the list must draw the real unfinished-test card",
            scene.contains("UnfinishedTestCard(")
        )
    }

    @Test
    fun theSceneTargetsTheStudyAction() {
        val scene = source("LibraryHomeDemo.kt")
        assertTrue(
            "Study action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_STUDY)")
        )
        assertTrue(
            "Browse action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_BROWSE)")
        )
        assertTrue(
            "Add FAB must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ADD)")
        )
        assertTrue(
            "Import action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_IMPORT)")
        )
        assertTrue(
            "Import must use the real label",
            scene.contains("R.string.import_questions")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    /**
     * Round 9: every tap the finger makes must play the real effect of the
     * control it taps. The script's own order pins that: each tap is followed
     * in the same block by the state change that draws the screen the real
     * control opens.
     */
    @Test
    fun everyTapPlaysTheRealScreenTheControlOpens() {
        val scene = source("LibraryHomeDemo.kt")
        // Tap Study -> the study screen opens (the card's Study action
        // navigates to the study route). In the script the tap sits between
        // the move and the phase change, so the phase change after the move
        // pins the tap's effect.
        assertTrue(
            "the Study tap must open the study screen",
            scene.indexOf("phase = LibraryHomePhase.STUDY") >
                scene.indexOf("finger.moveTo(targets.center(TARGET_STUDY))")
        )
        // Tap Browse -> the browse screen opens (the card's Browse action
        // navigates to the browse route).
        assertTrue(
            "the Browse tap must open the browse screen",
            scene.indexOf("phase = LibraryHomePhase.BROWSE") >
                scene.indexOf("finger.moveTo(targets.center(TARGET_BROWSE))")
        )
        // Tap the + FAB -> the New paper dialog opens.
        assertTrue(
            "the add-paper tap must open the New paper dialog",
            scene.indexOf("phase = LibraryHomePhase.NEW_PAPER") >
                scene.indexOf("finger.moveTo(targets.center(TARGET_ADD))")
        )
        // Tap the menu -> the drawer opens.
        assertTrue(
            "the menu tap must open the drawer",
            scene.indexOf("menuOpen = true") >
                scene.indexOf("finger.moveTo(targets.center(TARGET_MENU))")
        )
        // Tap Import in the drawer -> the real action launches the system
        // file picker (LibraryScreen.kt:352), which no scene draws: the
        // drawer closes, the finger hides for the picker beat, and no
        // import screen (whose every value comes from the picked file) is
        // invented from the library paper's counts. Read from the tap's own
        // position: the final frame also closes the drawer, so the first
        // match in the file is not the one this tap answers with.
        val importTap = scene.indexOf("finger.moveTo(targets.center(TARGET_IMPORT))")
        assertTrue(
            "the drawer Import tap must close the drawer first",
            scene.indexOf("menuOpen = false", importTap) > importTap
        )
        assertTrue(
            "the drawer Import tap must hide the finger for the picker beat",
            scene.indexOf("finger.hide()", importTap) > importTap
        )
        assertFalse(
            "no import-screen phase may answer the drawer Import tap",
            scene.contains("LibraryHomePhase.IMPORT") || scene.contains("ImportScreenFrame")
        )
        // No tap stays a pure highlight any more: after every tap in the
        // script the next statement is the state change that draws the real
        // screen, never a bare highlight.
        val scriptLines = scene.substringAfter("script = {").lines()
        val taps = scriptLines.withIndex().filter { it.value.trim() == "finger.tap()" }
        assertTrue("the script taps controls", taps.isNotEmpty())
        taps.forEach { tap ->
            val next = scriptLines.getOrNull(tap.index + 1)?.trim().orEmpty()
            // The drawer's Import button does wear its pressed state for one
            // frame before the drawer closes and the import screen opens; a
            // Study, Browse or FAB highlight as the tap's only answer is the
            // defect this pins.
            assertFalse(
                "the tap at script line ${tap.index + 1} must be answered with a state " +
                    "change, not a highlight",
                next in setOf(
                    "studyHighlighted = true",
                    "browseHighlighted = true",
                    "fabHighlighted = true"
                )
            )
        }
    }

    @Test
    fun theStudyFrameDrawsTheRealStudyScreen() {
        val scene = source("LibraryHomeDemo.kt")
        // The study screen the card's Study action opens: its header actions,
        // its unanswered card and its pre-reveal footer.
        assertTrue(
            "the study frame must draw the real card-actions overflow",
            scene.contains("R.string.suspend_card_actions")
        )
        assertTrue(
            "the study frame must draw the real Done action",
            scene.contains("R.string.done_for_now")
        )
        assertTrue(
            "the study frame must draw the real bookmark toggle",
            scene.contains("R.string.bookmark_question")
        )
        assertTrue(
            "the study frame must draw the real guess row",
            scene.contains("R.string.guessing") &&
                scene.contains("R.string.guessing_this_is_a_guess")
        )
        assertTrue(
            "the study frame must draw the real Check action",
            scene.contains("R.string.check")
        )
        assertTrue(
            "the study options must carry the real option mark",
            scene.contains("OptionMark(")
        )
    }

    @Test
    fun theBrowseFrameDrawsTheRealBrowseScreen() {
        val scene = source("LibraryHomeDemo.kt")
        // The browse screen the card's Browse action opens: its top-bar
        // actions, its search field with the filter toggle, and its question
        // rows.
        assertTrue(
            "the browse frame must use the real Add question action",
            scene.contains("R.string.add_question")
        )
        assertTrue(
            "the browse frame must use the real Duplicates action",
            scene.contains("R.string.duplicates_title")
        )
        assertTrue(
            "the browse frame must use the real Select action",
            scene.contains("R.string.select")
        )
        assertTrue(
            "the browse frame must use the real search label",
            scene.contains("R.string.search_text_tags_options")
        )
        assertTrue(
            "the browse frame must use the real filter toggle label",
            scene.contains("R.string.r2_browse_show_filters")
        )
        assertTrue(
            "the browse frame must draw the real question index",
            scene.contains("R.string.editor_index")
        )
        assertTrue(
            "the browse frame must draw the real Duplicates icon",
            scene.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "the browse frame must draw the real Select icon",
            scene.contains("Icons.Default.Checklist")
        )
    }

    @Test
    fun theNewPaperFrameDrawsTheRealDialog() {
        val scene = source("LibraryHomeDemo.kt")
        // The New paper dialog the add FAB opens: the create title, the four
        // fields the real dialog shows on a create, and its two actions.
        assertTrue(
            "the dialog frame must use the real New paper title",
            scene.contains("stringResource(R.string.new_paper)")
        )
        assertTrue(
            "the dialog frame must use the real title field",
            scene.contains("stringResource(R.string.title)")
        )
        assertTrue(
            "the dialog frame must use the real description field",
            scene.contains("stringResource(R.string.description)")
        )
        assertTrue(
            "the dialog frame must use the real duration field",
            scene.contains("stringResource(R.string.duration_minutes_0_untimed)")
        )
        assertTrue(
            "the dialog frame must use the real negative-marking field",
            scene.contains("stringResource(R.string.negative_marking_e_g_0_33)")
        )
        assertTrue(
            "the dialog frame must offer the real Save and Cancel actions",
            scene.contains("stringResource(R.string.save)") &&
                scene.contains("stringResource(R.string.cancel)")
        )
    }

    /**
     * LH-1/LH-2: the drawer Import tap launches the real file-picker step
     * and nothing else. The old scene skipped the picker and landed on a
     * prefilled import form whose every value (title "General Science",
     * 30 minutes, 0.25, the library card's own 24-question count) was
     * invented — on the real screen each comes from the picked file
     * (ImportScreen.kt:316-355). The picker itself is system UI no scene
     * draws, so the tap's beat hides the finger instead.
     */
    @Test
    fun theDrawerImportLaunchesThePickerStepOnly() {
        val scene = source("LibraryHomeDemo.kt")
        assertTrue(
            "the drawer must keep the real Import action label",
            scene.contains("R.string.import_questions")
        )
        assertFalse(
            "no prefilled import form may be drawn from library counts",
            scene.contains("ImportScreenFrame") ||
                scene.contains("demo_library_home_import_button_label") ||
                scene.contains("demo_library_home_import_category")
        )
        assertFalse(
            "the import preview header must not be borrowed for the form",
            scene.contains("R.plurals.import_preview_new_count")
        )
        val en = File("src/main/res/values/strings_demo_library_home.xml").readText()
        assertFalse(
            "the invented import-form demo strings must be gone",
            en.contains("demo_library_home_import_category") ||
                en.contains("demo_library_home_import_button_label")
        )
        assertTrue(
            "the spoken description must disclose the unshown picker",
            en.contains("system file picker (not shown)")
        )
    }

    /**
     * LH-3/LH-4/LH-5/LH-6/LH-7/LH-8/CR-1/CR-2: the home list and drawer
     * scroll, the Study header carries its stats row, the Browse search
     * toggle is its own button with bodyMedium options and the row action
     * row, the drawer paper row is titleSmall at the default drawer width,
     * the New-paper description grows from one line, and the paper card is
     * the canonical demo-paper spec. Each pin fails on the old scene.
     */
    @Test
    fun theHomeDrawerStudyAndBrowseFramesAreRealAndScrollable() {
        val scene = source("LibraryHomeDemo.kt")
        // LH-6/CR-2: the home list scrolls with the real 16dp padding, and
        // the script scrolls to Study/Browse before tapping them.
        assertTrue(
            "the home list must scroll in a DemoScroll viewport",
            scene.contains(".viewport(homeScroll)")
        )
        assertTrue(
            "the script must scroll to Study and Browse before tapping",
            scene.contains("homeScroll.scrollToTarget(targets, TARGET_STUDY)") &&
                scene.contains("homeScroll.scrollToTarget(targets, TARGET_BROWSE)")
        )
        assertTrue(
            "the home list must use the real 16dp horizontal padding",
            scene.contains("start = 16.dp") && scene.contains("end = 16.dp")
        )
        assertFalse(
            "the home list must not keep the old 12dp horizontal padding",
            scene.contains("start = 12.dp")
        )
        // CR-1: the canonical General Science spec, with its description
        // line and conditional summary terms.
        assertTrue(
            "the paper must be the canonical 120 / 30 / 0.25 spec",
            scene.contains("private const val SAMPLE_QUESTIONS = 120") &&
                scene.contains("private const val SAMPLE_MINUTES = 30") &&
                scene.contains("private const val SAMPLE_NEGATIVE = 0.25")
        )
        assertTrue(
            "the card must show the canonical description line",
            scene.contains("R.string.demo_library_home_paper_description")
        )
        assertTrue(
            "the summary terms must be conditional, as the real card drops zeros",
            scene.contains("if (minutes > 0) {") && scene.contains("SAMPLE_NEGATIVE > 0.0")
        )
        assertTrue(
            "the summary must use the real negative term",
            scene.contains("R.string.r2_lib_negative, SAMPLE_NEGATIVE")
        )
        // LH-7: the drawer width is Material3's default cap, not 280dp, and
        // its list scrolls with Import pinned.
        assertTrue(
            "the drawer must use the default capped width",
            scene.contains("widthIn(max = 360.dp)")
        )
        assertFalse(
            "the drawer must not keep the fixed 280dp width",
            scene.contains(".width(280.dp)")
        )
        assertTrue(
            "the drawer list must scroll in a viewport",
            scene.contains(".viewport(drawerScroll)")
        )
        // LH-3: the Study header's stats/clock row.
        assertTrue(
            "the Study frame must draw the stats/clock row",
            scene.contains("R.string.reviewed_this_session") &&
                scene.contains("R.plurals.session_elapsed_minutes") &&
                scene.contains("R.string.r2_study_clock_state")
        )
        // LH-4: the filter toggle is drawn beside the field as its own
        // 48 dp icon — the script never taps it, so it must not be a
        // focusable no-op button; no trailing icon carries it.
        assertTrue(
            "the filter toggle must be drawn beside the field",
            scene.contains("R.string.r2_browse_show_filters")
        )
        assertFalse(
            "the untapped filter toggle must not be a no-op IconButton",
            scene.contains("IconButton(onClick = {})")
        )
        assertFalse(
            "the filter toggle must not live in the field's trailing slot",
            scene.contains("trailingIcon")
        )
        // LH-5: options are bodyMedium and the row carries its action row.
        assertTrue(
            "browse options must use bodyMedium",
            scene.contains("style = MaterialTheme.typography.bodyMedium")
        )
        assertTrue(
            "the browse row must carry its bottom action row",
            scene.contains("R.string.move_up") &&
                scene.contains("R.string.browse_move_to_position") &&
                scene.contains("R.string.browse_add_bookmark") &&
                scene.contains("R.string.delete_question")
        )
        // LH-8: the New-paper description field has no forced two lines.
        // (The paper card's description text legitimately caps at the real
        // card's two lines, so the pin reads the dialog field alone.)
        val dialogDescriptionField = scene
            .substringAfter("label = { Text(stringResource(R.string.description)) }")
            .substringBefore("Spacer(Modifier.height(8.dp))")
        assertFalse(
            "the dialog description field must not force two lines",
            dialogDescriptionField.contains("minLines") ||
                dialogDescriptionField.contains("maxLines")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_library_home.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_library_home_hi.xml")
        assertEquals("en/hi demo_library_home key sets must match", en, hi)
        assertTrue("expected demo_library_home title", en.contains("demo_library_home_title"))
        assertTrue("expected demo_library_home body", en.contains("demo_library_home_body"))
        assertTrue(
            "expected demo_library_home description",
            en.contains("demo_library_home_demo_description")
        )
    }
}
