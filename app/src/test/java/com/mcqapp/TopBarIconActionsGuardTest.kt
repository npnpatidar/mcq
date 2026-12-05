package com.mcqapp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * INCIDENT: the Bookmarks top bar carried two visible text labels — Study and
 * Select — beside the Share icon, while Browse's top bar had already gone
 * icon-only. Both actions are now `IconButton`s whose icons carry the same
 * strings as their content descriptions, so the pair reads the same on both
 * screens and TalkBack still names every action. Reverting either one to a
 * labelled button breaks the tag/content-description lookups the emulator
 * tests use, so the shape is pinned here rather than left to review.
 *
 * These guards run on every host — including the ARM64 ones that cannot open
 * SQLite — while the emulator tests (`BookmarksUiTest`) exercise the clicks.
 * The shape assertions below fail on the old labelled-button shape; the
 * selection-mode bar test (`theSelectionModeTopBarKeepsItsOwnLabelledBar`) is
 * instead a stability pin for the sibling that must survive it.
 */
class TopBarIconActionsGuardTest {

    private fun source(path: String): String {
        val file = File("src/main/java/com/mcqapp/$path")
        assertTrue("missing: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    /**
     * The non-selection half of the Bookmarks top bar. The bar branches on
     * selection mode, so "everything after the last `} else {` that precedes
     * the study tag, up to the Scaffold body" is exactly the ordinary bar:
     * Study, Select and Share. The selection-mode bar — its count Text and its
     * Remove-selected TextButton — is deliberately still labelled and stays
     * outside this region.
     */
    private fun bookmarksTopBar(): String {
        val bookmarks = source("ui/history/BookmarksScreen.kt")
        val studyAt = bookmarks.indexOf("testTag(\"bookmarks-study\")")
        assertTrue("the Study action needs the bookmarks-study test tag", studyAt >= 0)
        val elseAt = bookmarks.lastIndexOf("} else {", studyAt)
        assertTrue("the top bar must branch on selection mode", elseAt in 0 until studyAt)
        val bodyAt = bookmarks.indexOf(") { padding ->", studyAt)
        assertTrue("the Scaffold body must follow the top bar", bodyAt > studyAt)
        return bookmarks.substring(elseAt, bodyAt)
    }

    /**
     * One action must be an `IconButton`: whichever control opens closest
     * above the tag is the one the action uses. A `TextButton` opening closer
     * than the nearest `IconButton` means the labelled shape is back.
     */
    private fun assertActionIsAnIconButton(region: String, tag: String, name: String) {
        val at = region.indexOf(tag)
        assertTrue("$name needs the $tag test tag", at >= 0)
        val iconButtonAt = region.lastIndexOf("IconButton(", at)
        val textButtonAt = region.lastIndexOf("TextButton(", at)
        assertTrue(
            "$name must be an IconButton, not a labelled TextButton",
            iconButtonAt >= 0 && iconButtonAt > textButtonAt
        )
    }

    /**
     * The icon half of an action: the tag heads the modifier of the
     * `IconButton`, so everything the control draws follows the tag closely.
     */
    private fun assertIconCarries(region: String, tag: String, name: String, label: String, icon: String?) {
        val at = region.indexOf(tag)
        assertTrue("$name needs the $tag test tag", at >= 0)
        val body = region.substring(at, minOf(region.length, at + 600))
        assertTrue("$name must draw an icon", body.contains("Icon("))
        if (icon != null) {
            assertTrue("$name must draw $icon", body.contains(icon))
        }
        assertTrue(
            "$name must keep its spoken label as the icon's content description",
            body.contains("contentDescription = stringResource($label)")
        )
    }

    @Test
    fun bookmarksStudyActionIsIconOnlyButStillNamedForTalkBack() {
        val topBar = bookmarksTopBar()
        assertActionIsAnIconButton(topBar, "testTag(\"bookmarks-study\")", "Bookmarks Study")
        assertIconCarries(
            region = topBar,
            tag = "testTag(\"bookmarks-study\")",
            name = "Bookmarks Study",
            label = "R.string.bookmarks_study",
            icon = "Icons.Default.PlayArrow"
        )
        assertTrue(
            "the Study label must not be rendered as a visible Text in the top bar",
            "Text(stringResource(R.string.bookmarks_study))" !in topBar
        )
    }

    @Test
    fun bookmarksSelectActionIsIconOnlyButStillNamedForTalkBack() {
        val topBar = bookmarksTopBar()
        assertActionIsAnIconButton(topBar, "testTag(\"bookmarks-select\")", "Bookmarks Select")
        assertIconCarries(
            region = topBar,
            tag = "testTag(\"bookmarks-select\")",
            name = "Bookmarks Select",
            label = "R.string.bookmarks_select",
            icon = "Icons.Default.Checklist"
        )
        assertTrue(
            "the Select label must not be rendered as a visible Text in the top bar",
            "Text(stringResource(R.string.bookmarks_select))" !in topBar
        )
    }

    @Test
    fun bookmarksStudyStillStartsTheScopedBookmarksStudyRoute() {
        val topBar = bookmarksTopBar()
        assertTrue(
            "the Study action must still navigate the scoped bookmarks study route",
            topBar.contains("studyRoute(") && topBar.contains("bookmarks = true")
        )
    }

    @Test
    fun bookmarksSelectStillEntersSelectionModeWithNothingPreSelected() {
        val topBar = bookmarksTopBar()
        assertTrue(
            "the Select action must still enter selection mode with nothing pre-selected",
            topBar.contains("selectionMode = true") && topBar.contains("selectedIds = emptySet()")
        )
    }

    @Test
    fun theSelectionModeTopBarKeepsItsOwnLabelledBar() {
        val bookmarks = source("ui/history/BookmarksScreen.kt")
        assertTrue(
            "the selection-mode count must stay a rendered string",
            "stringResource(R.string.bookmarks_selected_count, selectedIds.size)" in bookmarks
        )
        assertTrue(
            "Remove selected stays the selection bar's action",
            "Text(stringResource(R.string.bookmarks_remove_selected))" in bookmarks
        )
    }

    /**
     * Browse's own guard (in [com.mcqapp.SearchScopeSheetStructureTest]) pins
     * the Text half of its top bar; this pins the pair so the two screens
     * cannot drift apart: the same two tags, the same icon-only shape, and the
     * same checklist for Select on both.
     */
    @Test
    fun theBrowsePairStaysIconOnlySoTheTwoTopBarsMatch() {
        val browse = source("ui/browse/BrowseScreen.kt")
        val topBarAt = browse.indexOf("topBar = {")
        assertTrue("Browse needs a top bar", topBarAt >= 0)
        // Everything between the topBar and the Scaffold body is the top bar;
        // the duplicate finder dialog below keeps its own visible title.
        val topBar = browse.substring(topBarAt, browse.indexOf(") { padding ->", topBarAt))
        assertActionIsAnIconButton(topBar, "testTag(\"browse-duplicates\")", "Browse Duplicates")
        assertActionIsAnIconButton(topBar, "testTag(\"browse-select\")", "Browse Select")
        assertIconCarries(
            region = topBar,
            tag = "testTag(\"browse-duplicates\")",
            name = "Browse Duplicates",
            label = "R.string.duplicates_title",
            icon = null
        )
        assertIconCarries(
            region = topBar,
            tag = "testTag(\"browse-select\")",
            name = "Browse Select",
            label = "R.string.select",
            icon = "Icons.Default.Checklist"
        )
        assertTrue(
            "neither label may come back as text in Browse's top bar",
            "Text(stringResource(R.string.duplicates_title))" !in topBar &&
                "Text(stringResource(R.string.select))" !in topBar
        )
        val bookmarksSelect = bookmarksTopBar()
        val at = bookmarksSelect.indexOf("testTag(\"bookmarks-select\")")
        assertTrue("Bookmarks Select needs its tag", at >= 0)
        assertTrue(
            "Bookmarks and Browse must share the checklist icon for Select",
            bookmarksSelect.contains("Icons.Default.Checklist") &&
                topBar.contains("Icons.Default.Checklist")
        )
    }

    @Test
    fun bothTopBarsStillNameTheirIconsForTalkBack() {
        val bookmarks = source("ui/history/BookmarksScreen.kt")
        val browse = source("ui/browse/BrowseScreen.kt")
        assertTrue(
            "Bookmarks Study must still be spoken",
            "contentDescription = stringResource(R.string.bookmarks_study)" in bookmarks
        )
        assertTrue(
            "Bookmarks Select must still be spoken",
            "contentDescription = stringResource(R.string.bookmarks_select)" in bookmarks
        )
        assertTrue(
            "Browse Duplicates must still be spoken",
            "contentDescription = stringResource(R.string.duplicates_title)" in browse
        )
        assertTrue(
            "Browse Select must still be spoken",
            "contentDescription = stringResource(R.string.select)" in browse
        )
    }
}