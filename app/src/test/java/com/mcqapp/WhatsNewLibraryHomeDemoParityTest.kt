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
