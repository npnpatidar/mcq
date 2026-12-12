package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the bookmark-from-Browse what's-new demo scene.
 *
 * The scene redraws Browse's bookmark toggle and the Bookmarks list out of its
 * own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source instead and anchor on stable strings: the
 * resource names and icon names the real Browse row and Bookmarks screen use.
 * The string files are also checked for one-for-one en/hi key parity so the
 * demo never ships a missing translation.
 */
class WhatsNewBookmarkBrowseDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/BookmarkBrowseDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    private fun stringWord(path: String, name: String): String? =
        Regex("""name="$name"[^>]*>([^<]*)<""")
            .find(File(path).readText())?.groupValues?.get(1)

    @Test
    fun theSceneUsesTheRealBrowseBookmarkIconsAndCopy() {
        val scene = source()
        // The Browse row flips between outline and filled, the same glyphs
        // BrowseScreen draws for the bookmark toggle.
        assertTrue(
            "the unbookmarked state must use the Browse outline icon",
            scene.contains("Icons.Default.BookmarkBorder")
        )
        assertTrue(
            "the bookmarked state must use the Browse filled icon",
            Regex("""Icons\.Default\.Bookmark(?!Border)""").containsMatchIn(scene)
        )
        // Browse names the toggle with browse_add/remove_bookmark, the same
        // labels it uses for the button's content description.
        assertTrue(
            "the toggle must use Browse's add-bookmark copy",
            scene.contains("R.string.browse_add_bookmark")
        )
        assertTrue(
            "the toggle must use Browse's remove-bookmark copy",
            scene.contains("R.string.browse_remove_bookmark")
        )
    }

    @Test
    fun theSceneUsesTheRealBookmarksListCopy() {
        val scene = source()
        // The Bookmarks screen title and row affordances come from the real
        // screen.
        assertTrue("the scene must show the Bookmarks screen title", scene.contains("R.string.bookmarks"))
        assertTrue(
            "the scene must show bookmark provenance like the real list",
            scene.contains("R.string.bookmark_provenance")
        )
        assertTrue(
            "the scene must use the real remove-bookmark icon",
            scene.contains("Icons.Default.BookmarkRemove")
        )
        assertTrue(
            "the scene must use the real remove-bookmark copy",
            scene.contains("R.string.remove_bookmark")
        )
    }

    @Test
    fun theSceneMirrorsTheBrowseTopBarIconOnlyActions() {
        val scene = source()
        // Browse's normal (non-selection) top bar is icon-only, in this order:
        // Add, Duplicates (a stack of documents), Select (a checklist). The
        // labels survive only as content descriptions; a visible label for
        // any of them would crowd the title (see BrowseScreen).
        assertTrue(
            "Browse Add must use the real add-question icon",
            scene.contains("Icons.Default.Add")
        )
        assertTrue(
            "Browse Add must be named by its add-question copy",
            scene.contains("R.string.add_question")
        )
        assertTrue(
            "Browse Duplicates must use the real copy-all icon",
            scene.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "Browse Duplicates must be named by the duplicates-title copy",
            scene.contains("R.string.duplicates_title")
        )
        assertTrue(
            "Browse Select must use the real checklist icon",
            scene.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "Browse Select must be named by the select copy",
            scene.contains("R.string.select)")
        )
        val addIndex = scene.indexOf("Icons.Default.Add")
        val duplicatesIndex = scene.indexOf("Icons.Default.CopyAll")
        val selectIndex = scene.indexOf("Icons.Default.Checklist")
        assertTrue(
            "the Browse top bar must run Add, then Duplicates, then Select",
            addIndex >= 0 && addIndex < duplicatesIndex && duplicatesIndex < selectIndex
        )
        // None of the three may come back as a visible text label.
        assertFalse(
            "Browse Duplicates must not be a visible text label",
            Regex("""text\s*=\s*stringResource\(R\.string\.duplicates_title\)""")
                .containsMatchIn(scene)
        )
        assertFalse(
            "Browse Select must not be a visible text label",
            Regex("""text\s*=\s*stringResource\(R\.string\.select\)""")
                .containsMatchIn(scene)
        )
        // The overflow icon is selection-mode-only in the real screen; the
        // normal Browse top bar the demo shows never carries it.
        assertFalse(
            "the normal Browse top bar must not carry the selection-mode overflow icon",
            scene.contains("Icons.Default.MoreVert")
        )
    }

    @Test
    fun theSceneMirrorsTheBookmarksTopBarIconOnlyActions() {
        val scene = source()
        // The Bookmarks top bar is icon-only too, in this order: Study (a
        // play icon, its string now reading just "Study"), Select (the same
        // checklist Browse uses), then Share. Labels are content
        // descriptions only (see BookmarksScreen).
        assertTrue(
            "Bookmarks Study must use the real play icon",
            scene.contains("Icons.Default.PlayArrow")
        )
        assertTrue(
            "Bookmarks Study must be named by the bookmarks-study copy",
            scene.contains("R.string.bookmarks_study")
        )
        assertTrue(
            "Bookmarks Select must use the real checklist icon",
            scene.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "Bookmarks Select must be named by the bookmarks-select copy",
            scene.contains("R.string.bookmarks_select")
        )
        assertTrue(
            "Bookmarks Share must use the real share icon",
            scene.contains("Icons.Default.Share")
        )
        assertTrue(
            "Bookmarks Share must keep its export-bookmarks copy",
            scene.contains("R.string.export_bookmarks")
        )
        val studyIndex = scene.indexOf("Icons.Default.PlayArrow")
        val selectIndex = scene.indexOf("Icons.Default.Checklist", studyIndex)
        val shareIndex = scene.indexOf("Icons.Default.Share", studyIndex)
        assertTrue(
            "the Bookmarks top bar must run Study, then Select, then Share",
            studyIndex >= 0 && studyIndex < selectIndex && selectIndex < shareIndex
        )
        // Study and Select are icons now; neither may return as visible text.
        assertFalse(
            "Bookmarks Study must not be a visible text label",
            Regex("""text\s*=\s*stringResource\(R\.string\.bookmarks_study\)""")
                .containsMatchIn(scene)
        )
        assertFalse(
            "Bookmarks Select must not be a visible text label",
            Regex("""text\s*=\s*stringResource\(R\.string\.bookmarks_select\)""")
                .containsMatchIn(scene)
        )
    }

    @Test
    fun theBrowseRowsDrawTheRealQuestionCard() {
        val scene = source()
        // The Browse rows carry the category title the real card draws at its
        // top, in tertiary, and the option lines with their text and the real
        // correct/other marker.
        assertTrue(
            "the Browse row must draw its category title",
            scene.contains("R.string.demo_bookmark_browse_category")
        )
        assertTrue(
            "the category title must be tertiary",
            scene.contains("MaterialTheme.colorScheme.tertiary")
        )
        assertTrue(
            "the option rows must use the app's verdict colour",
            scene.contains("verdictColors().correctBorder")
        )
        assertTrue(
            "the option rows must draw the option text",
            scene.contains("TARGET_ROW_OPTIONS")
        )
        assertFalse(
            "the Browse card must not pin its own container colour",
            scene.contains("surfaceContainerLow")
        )
        // The target row is q-sci-1, whose correctOptionIds are ["b", "c"]:
        // both B and C must be marked correct, in that exact pattern.
        val optionsBlock = scene.substringAfter("private val TARGET_ROW_OPTIONS")
            .substringBefore("\n)\n")
        assertEquals(
            "q-sci-1 must mark B and C correct (correctOptionIds [b, c])",
            listOf(false, true, true, false),
            Regex("""correct = (true|false)""").findAll(optionsBlock)
                .map { it.groupValues[1] == "true" }.toList()
        )
        // The full card draws its explanation under the lightbulb.
        assertTrue(
            "the full Browse card must draw the explanation",
            scene.contains("Icons.Default.Lightbulb") &&
                scene.contains("R.string.demo_bookmark_browse_explanation")
        )
        // The two rows are their own questions, not one question twice.
        assertTrue(
            "the second Browse row must be a second question",
            scene.contains("R.string.demo_bookmark_browse_card_question_2")
        )
    }

    @Test
    fun theBrowseBarTitlesThePaperAndTheFieldHasNoLeadingIcon() {
        val scene = source()
        // The real top bar shows the paper's own title; browse_title is only
        // its fallback, so the generic string must not be the title here.
        assertFalse(
            "the Browse bar must not title itself with the generic Browse string",
            Regex("""text\s*=\s*stringResource\(R\.string\.browse\)""").containsMatchIn(scene)
        )
        assertTrue(
            "the Browse bar must show the sample paper's own title",
            scene.contains("R.string.demo_bookmark_browse_paper_name")
        )
        // Browse's search field carries no leading icon.
        assertFalse(
            "the Browse search field must not draw a leading Search icon",
            scene.contains("Icons.Default.Search")
        )
        assertFalse(
            "the scene must not declare a leadingIcon slot",
            scene.contains("leadingIcon")
        )
    }

    @Test
    fun theBookmarksPhaseDrawsTheScopeTriggerAndAGatedStudyAction() {
        val scene = source()
        // The scope trigger sits above the real list in every state, so the
        // scene draws the real control rather than a hand-drawn pill.
        assertTrue(
            "the Bookmarks phase must draw the real scope trigger",
            scene.contains("ScopeTrigger(")
        )
        // Study is gated on the scope holding bookmarks in a known paper, as
        // the real screen gates it, not drawn unconditionally.
        assertTrue(
            "the Study action must be gated on the list holding rows",
            scene.contains("if (BOOKMARK_ROWS.isNotEmpty())")
        )
        // The list holds more than one row, so it reads as a list.
        assertTrue(
            "the Bookmarks list must hold two rows",
            scene.contains("BOOKMARK_ROWS.forEachIndexed")
        )
    }

    @Test
    fun theOpenedPhaseDrawsTheRealBrowseCardAndBar() {
        val scene = source()
        val opened = scene.substringAfter("private fun OpenedBookmarkPhase(")
        // The highlight is Browse's own tertiary container, not the secondary
        // one the scene used before.
        assertFalse(
            "the opened card must not use the secondary container",
            opened.contains("secondaryContainer")
        )
        assertTrue(
            "the opened card must use the tertiary highlight container",
            opened.contains("tertiaryContainer")
        )
        // The opened bar is Browse's own: Add, Duplicates and Select.
        assertTrue(opened.contains("Icons.Default.Add"))
        assertTrue(opened.contains("Icons.Default.CopyAll"))
        assertTrue(opened.contains("Icons.Default.Checklist"))
        // No invented hint line and no provenance line of the scene's own.
        assertFalse(
            "the opened card must not invent its own hint line",
            scene.contains("R.string.demo_bookmark_browse_opened_hint")
        )
        assertFalse(
            "the opened card must not invent its own provenance line",
            opened.contains("R.string.bookmark_provenance")
        )
    }

    @Test
    fun theSceneCoversBookmarkThenListThenOpen() {
        val scene = source()
        assertTrue(
            "the browse bookmark must be a demo target",
            scene.contains("demoTarget(targets, TARGET_BROWSE_BOOKMARK)")
        )
        assertTrue(
            "the bookmark list row must be a demo target",
            scene.contains("demoTarget(targets, TARGET_BOOKMARK_ROW)")
        )
        // Leaving Browse is shown, not teleported: the finger taps Browse's
        // back arrow (to Library), the Library menu button (drawer), then
        // the drawer's Bookmarks row, in that order, before the list phase.
        val script = scene.substringAfter("script = {").substringBefore("Box(modifier")
        val backAt = script.indexOf("targets.center(TARGET_BACK)")
        val libraryAt = script.indexOf("phase = BookmarkBrowsePhase.LIBRARY")
        val menuAt = script.indexOf("targets.center(TARGET_LIBRARY_MENU)")
        val drawerAt = script.indexOf("phase = BookmarkBrowsePhase.DRAWER")
        val drawerRowAt = script.indexOf("targets.center(TARGET_DRAWER_BOOKMARKS)")
        val listAt = script.indexOf("phase = BookmarkBrowsePhase.BOOKMARKS")
        assertTrue(
            "the script must leave Browse via its back arrow to Library",
            backAt >= 0 && libraryAt > backAt
        )
        assertTrue(
            "the script must open the drawer from the Library menu button",
            menuAt > libraryAt && drawerAt > menuAt
        )
        assertTrue(
            "the script must tap the drawer's Bookmarks row before the list",
            drawerRowAt > drawerAt && listAt > drawerRowAt
        )
        assertTrue(
            "the back arrow must be a demo target",
            scene.contains("demoTarget(targets, TARGET_BACK)")
        )
        assertTrue(
            "the Library menu button must be a demo target",
            scene.contains("demoTarget(targets, TARGET_LIBRARY_MENU)")
        )
        assertTrue(
            "the drawer Bookmarks row must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DRAWER_BOOKMARKS)")
        )
        // The final frame is the explanatory frame: it must end on the opened
        // question with the finger hidden.
        assertTrue(
            "final frame must show the opened question",
            scene.contains("phase = BookmarkBrowsePhase.OPENED")
        )
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The script must move through the bookmarks list before opening.
        assertTrue(
            "the script must show the Bookmarks list",
            scene.contains("phase = BookmarkBrowsePhase.BOOKMARKS")
        )
    }

    @Test
    fun theBrowsePhasesKeepTheBulkActionAndStickySearch() {
        val scene = source()
        // Real Browse keeps the bulk action above its sticky search row,
        // with the filter toggle beside the field — in the starting Browse
        // phase and again in the opened-in-Browse phase.
        val browse = scene.substringAfter("private fun BrowseBookmarkPhase(")
            .substringBefore("private fun BrowseQuestionRow(")
        assertTrue(
            "the Browse phase must draw the bulk action above the search row",
            browse.contains("MatchInBulkBookmarkActions(") &&
                browse.indexOf("MatchInBulkBookmarkActions(") <
                    browse.indexOf("R.string.search_text_tags_options")
        )
        assertTrue(
            "the Browse phase must draw the filter toggle beside the field",
            browse.contains("R.string.r2_browse_show_filters")
        )
        val opened = scene.substringAfter("private fun OpenedBookmarkPhase(")
        assertTrue(
            "the opened phase must keep the search row above the focused card",
            opened.contains("R.string.search_text_tags_options") &&
                opened.indexOf("R.string.search_text_tags_options") <
                    opened.indexOf("tertiaryContainer")
        )
    }

    @Test
    fun theListsScrollInViewportsAndTheToggleIsScrolledTo() {
        val scene = source()
        // The Browse and Bookmarks lists are DemoScroll viewports under
        // fixed chrome, and the script scrolls the bookmark toggle into
        // view before tapping it (it sits below the fold at small heights).
        assertTrue(
            "the scene must own DemoScrolls for its lists",
            scene.contains("val browseScroll = remember { DemoScroll() }") &&
                scene.contains("val bookmarksScroll = remember { DemoScroll() }")
        )
        assertTrue(
            "the lists must sit in scroll viewports",
            scene.contains(".viewport(scroll)")
        )
        val script = scene.substringAfter("script = {").substringBefore("Box(modifier")
        val scrollAt = script.indexOf(
            "browseScroll.scrollToTarget(targets, TARGET_BROWSE_BOOKMARK)"
        )
        assertTrue(
            "the script must scroll to the bookmark toggle before tapping it",
            scrollAt >= 0 &&
                script.indexOf("targets.center(TARGET_BROWSE_BOOKMARK)", scrollAt) > scrollAt
        )
    }

    @Test
    fun theDrawerHeaderIsTheRealMenuTitle() {
        val scene = source()
        // The drawer phase header is the real drawer's own Menu title
        // (LibraryDrawer), not the Library top-bar title the phase before
        // it correctly draws.
        val drawer = scene.substringAfter("private fun DrawerStubPhase(")
            .substringBefore("/** The opened question")
        assertTrue(
            "the drawer header must be the real Menu title",
            drawer.contains("R.string.menu")
        )
        assertFalse(
            "the drawer header must not draw the Library top-bar title",
            drawer.contains("R.string.demo_bookmark_browse_library_title")
        )
        // The Library home phase keeps its top-bar title and menu-button
        // description on the demo mirrors pinned below.
        val library = scene.substringAfter("private fun LibraryStubPhase(")
            .substringBefore("private fun DrawerStubPhase(")
        assertTrue(
            "the Library phase must keep its top-bar title mirror",
            library.contains("R.string.demo_bookmark_browse_library_title")
        )
        assertTrue(
            "the Library phase must keep its open-menu mirror",
            library.contains("R.string.demo_bookmark_browse_open_menu")
        )
    }

    @Test
    fun theKeptLibraryMirrorsMatchTheRealCopyInBothLocales() {
        // LibraryScreen owns mcq_app/open_menu, but this scene shows Browse,
        // Bookmarks and the Library drawer — not the Library screen — so
        // the Library top-bar phase keeps demo mirrors. Pin both byte-for-
        // byte against the real copy so they cannot drift silently.
        val enDemo = "src/main/res/values/strings_demo_bookmark_browse.xml"
        val hiDemo = "src/main/res/values-hi/strings_demo_bookmark_browse_hi.xml"
        assertEquals(
            "the EN library title must match the real mcq_app copy",
            stringWord("src/main/res/values/strings.xml", "mcq_app"),
            stringWord(enDemo, "demo_bookmark_browse_library_title")
        )
        // mcq_app is translatable=false with no Hindi override, so the
        // Hindi demo word is the English app name itself.
        assertEquals(
            "the HI library title must be the untranslated app name",
            stringWord("src/main/res/values/strings.xml", "mcq_app"),
            stringWord(hiDemo, "demo_bookmark_browse_library_title")
        )
        assertEquals(
            "the EN open-menu mirror must match the real open_menu copy",
            stringWord("src/main/res/values/strings.xml", "open_menu"),
            stringWord(enDemo, "demo_bookmark_browse_open_menu")
        )
        assertEquals(
            "the HI open-menu mirror must match the real open_menu copy",
            stringWord("src/main/res/values-hi/strings_hi_2.xml", "open_menu"),
            stringWord(hiDemo, "demo_bookmark_browse_open_menu")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_bookmark_browse.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_bookmark_browse_hi.xml")
        val expected = setOf(
            "demo_bookmark_browse_title",
            "demo_bookmark_browse_body",
            "demo_bookmark_browse_demo_description",
            "demo_bookmark_browse_card_question",
            "demo_bookmark_browse_card_question_2",
            "demo_bookmark_browse_category",
            "demo_bookmark_browse_opt_a",
            "demo_bookmark_browse_opt_b",
            "demo_bookmark_browse_opt_c",
            "demo_bookmark_browse_opt_d",
            "demo_bookmark_browse_paper_name",
            "demo_bookmark_browse_explanation",
            "demo_bookmark_browse_library_title",
            "demo_bookmark_browse_open_menu"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
