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
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_bookmark_browse.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_bookmark_browse_hi.xml")
        val expected = setOf(
            "demo_bookmark_browse_title",
            "demo_bookmark_browse_body",
            "demo_bookmark_browse_demo_description",
            "demo_bookmark_browse_card_question",
            "demo_bookmark_browse_paper_name",
            "demo_bookmark_browse_opened_hint"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
