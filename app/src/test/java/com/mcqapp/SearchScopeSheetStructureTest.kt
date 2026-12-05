package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-level pins for the search scope sheet. The UI tests cover behaviour on
 * the CI emulator; these run everywhere and catch the structural regressions
 * that made the old chip rows unusable (two competing scope families, no
 * ellipsis, a Back that dismissed instead of stepping).
 */
class SearchScopeSheetStructureTest {

    private val screen = File("src/main/java/com/mcqapp/ui/search/SearchScreen.kt").readText()
    // The sheet lives in shared primitives now; the search file is a thin
    // wrapper. Guards read both so a regression on either side is caught.
    private val commonSheet = File("src/main/java/com/mcqapp/ui/common/ScopeSheet.kt").readText()
    private val searchSheet = File("src/main/java/com/mcqapp/ui/search/SearchScopeSheet.kt").readText()
    private val sheet = commonSheet + searchSheet

    private fun occurrences(haystack: String, needle: String): Int =
        Regex(Regex.escape(needle)).findAll(haystack).count()

    @Test
    fun oneTriggerReplacesBothOldChipRows() {
        assertEquals(
            "there must be exactly one scope entry point",
            1,
            occurrences(screen, "SearchScopeTrigger(")
        )
        assertEquals(1, occurrences(screen + sheet, "\"search-scope-button\""))
        assertTrue("the wrapping paper chip row is gone", "FlowRow" !in screen)
        assertTrue("the old paper toggle is gone", "togglePaper" !in screen)
        assertTrue("the old cross-paper chip list is gone", "viewModel.chips" !in screen)
        assertTrue(
            "the All/Questions/Options row is replaced by the six match-in ticks",
            "MatchInFilterChips(" in screen && "state.scope == scope" !in screen
        )
    }

    @Test
    fun matchInChipsUseTheOwnersDisplayOrderOnBothSurfaces() {
        val controls = File("src/main/java/com/mcqapp/ui/common/MatchInControls.kt").readText()
        val declaration = controls.substringAfter("internal val orderedMatchFields", "")
        assertTrue(
            "the chips need an explicit display order, not MatchField's priority codes",
            declaration.isNotEmpty()
        )
        val listBody = declaration.substringAfter("listOf(").substringBefore(")")
        val actual = Regex("MatchField\\.([A-Z_]+)")
            .findAll(listBody)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(
            "question, all options, correct option, explanation, tags, passage",
            listOf("QUESTION_TEXT", "OPTIONS", "CORRECT_OPTION", "BACK", "TAGS", "PASSAGE"),
            actual
        )
        assertTrue(
            "the chip loop must iterate the display-ordered list",
            "orderedMatchFields.forEachIndexed" in controls
        )
        assertTrue(
            "MatchField's declaration order is SQL priority, not chip order",
            "MatchField.entries.forEachIndexed" !in controls
        )
        val resetAt = controls.indexOf("R.string.search_match_all_six")
        val fieldsAt = controls.indexOf("orderedMatchFields.forEachIndexed")
        assertTrue(
            "the All-six reset chip must stay first",
            resetAt in 0 until fieldsAt
        )
        // Search and Browse share this one composable, so one order serves both.
        val browse = File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()
        assertTrue("Browse must use the shared chips", "MatchInFilterChips(" in browse)
        assertTrue("Search must use the shared chips", "MatchInFilterChips(" in screen)
    }

    /**
     * The "match in" chips are ONE horizontally scrolling strip on both search
     * surfaces, never a wrapping row: six chips plus "All six" took three lines
     * on a 320 dp phone (~150-190 dp) and pushed the bulk action and the first
     * result out of the viewport. The shared composable still wraps — how it
     * wraps is decided by the width constraint the CALLER passes — so the fix
     * belongs in both call sites: a strip measured with an infinite max width
     * lays out on one line (~48 dp) and scrolls sideways.
     *
     * The strip is never a row inside list items. Search keeps it as a
     * sibling above the list's lazy column, so the strip's scroll node lives
     * outside the list's scroll region. Browse places it inside the
     * collapsible filter area (the filtersExpanded block) in the sticky
     * header, so it appears with the other filters rather than as a permanent
     * top-level sibling above the list.
     */
    @Test
    fun bothSurfacesPutTheMatchInChipsInOneHorizontallyScrollingStrip() {
        val search = File("src/main/java/com/mcqapp/ui/search/SearchScreen.kt").readText()
        assertTrue(
            "Search must measure the chips with an infinite max width",
            "horizontalScroll(rememberScrollState())" in search
        )
        assertTrue("Search must tag its strip search-match-chips", "\"search-match-chips\"" in search)
        assertTrue("Search must keep its shared chips call inside that strip", "MatchInFilterChips(" in search)
        assertTrue(
            "Search must place the strip above the list, not inside it",
            search.indexOf("MatchInFilterChips(") < search.indexOf("LazyColumn(")
        )

        val browse = File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()
        assertTrue(
            "Browse must measure the chips with an infinite max width",
            "horizontalScroll(rememberScrollState())" in browse
        )
        assertTrue("Browse must tag its strip browse-match-chips", "\"browse-match-chips\"" in browse)
        assertTrue("Browse must keep its shared chips call inside that strip", "MatchInFilterChips(" in browse)
        val expandedBlock = browse.indexOf("if (filtersExpanded) {")
        val matchIn = browse.indexOf("MatchInFilterChips(")
        assertTrue("Browse must have a collapsible filter area", expandedBlock >= 0)
        assertTrue(
            "Browse must place the match-in strip inside the collapsible filter area, not as a top-level sibling above the list",
            expandedBlock in 0 until matchIn
        )
    }

    /**
     * "All six" is a TOGGLE, on both surfaces, through one pure transition.
     *
     * Tapping it with all six ticked must DESELECT all six (the owner's ask);
     * with a partial or empty selection it selects all six again. One shared
     * function keeps the chip from meaning one thing on Search and another on
     * Browse, and being pure it is pinned by a JVM test with no Application.
     */
    @Test
    fun allSixTogglesThroughOneSharedPureTransitionOnBothSurfaces() {
        val controls = File("src/main/java/com/mcqapp/ui/common/MatchInControls.kt").readText()
        assertTrue(
            "the shared control file must own the pure transition",
            "internal fun toggledAllSix(" in controls &&
                "selected == MatchField.All" in controls &&
                "emptySet()" in controls
        )
        listOf(
            "src/main/java/com/mcqapp/ui/search/SearchViewModel.kt",
            "src/main/java/com/mcqapp/ui/browse/BrowseViewModel.kt"
        ).forEach { path ->
            val source = File(path).readText()
            assertTrue("$path must go through the shared toggle", "toggledAllSix(" in source)
        }
    }

    /**
     * A bookmark read is the DATABASE's word for the ids it covered, so an id it
     * does NOT return loses its flag. `(current intersect ids) + found` re-kept
     * exactly those ids, and a bulk "Clear all bookmarks" therefore left every
     * row's icon filled — the owner's screenshot, "25 bookmarks removed" with
     * the rows still marked. Both surfaces must merge the same way or the two
     * search surfaces disagree about what an icon means.
     */
    @Test
    fun bothSurfacesTreatABookmarkReadAsTheTruthForTheIdsItCovered() {
        listOf(
            "src/main/java/com/mcqapp/ui/search/SearchViewModel.kt",
            "src/main/java/com/mcqapp/ui/browse/BrowseViewModel.kt"
        ).forEach { path ->
            val source = File(path).readText()
            val body = source.substringAfter("fun observeBookmarks")
                .substringBefore("fun toggleBookmark")
            assertTrue(
                "$path must read the flags in one chunked query",
                "getForQuestionsChunked" in body || "readBookmarks" in body
            )
            assertTrue(
                "$path must not re-keep ids the read did not return",
                "intersect ids" !in body
            )
            assertTrue(
                "$path must drop the cleared ids and add the ones it found",
                "(current - ids.toSet())" in body
            )
        }
    }

    /**
     * A failure in the id walk (a closed database, for instance) must not kill
     * the sharing coroutine: stateIn's docs make the last value stick forever
     * otherwise. Both surfaces emit an empty summary instead, so the bulk
     * action disappears until the next filter/epoch change rather than showing
     * counts for a set that may no longer exist.
     */
    @Test
    fun derivedBulkSummariesCatchUpstreamErrorsBeforeStateIn() {
        listOf(
            "src/main/java/com/mcqapp/ui/browse/BrowseViewModel.kt",
            "src/main/java/com/mcqapp/ui/search/SearchViewModel.kt"
        ).forEach { path ->
            val source = File(path).readText()
            val body = source.substringAfter("val bulkSummary")
                .substringBefore("private suspend fun summaryOf")
            assertTrue(
                "$path must catch an upstream failure before stateIn",
                ".catch { emit(BulkBookmarkSummary()) }" in body
            )
            assertTrue(
                "$path must still share only while observed",
                "WhileSubscribed(5000)" in body
            )
        }
    }

    @Test
    fun sheetHasEveryContractTagAndTheTriStateSource() {
        listOf(
            "search-scope-sheet", "search-scope-back", "search-scope-title-papers",
            "search-scope-title-categories", "search-scope-papers-list",
            "search-scope-all-papers", "search-scope-paper-", "search-scope-categories-list",
            "search-scope-all-categories", "search-scope-category-"
        ).forEach { tag -> assertTrue("missing tag $tag", "\"$tag" in sheet) }
        assertTrue("explicit Done would contradict immediate apply", "search-scope-apply" !in sheet)
        assertTrue("rememberModalBottomSheetState(skipPartiallyExpanded = true)" in sheet)
        assertTrue("ModalBottomSheet(" in sheet)
        assertTrue("CategorySelection.states(" in sheet)
        assertTrue("CategorySelection.flatten(" in sheet)
        assertTrue("TriStateCheckbox(" in sheet)
    }

    @Test
    fun backHandlerLivesInsideTheModalDialogDispatcher() {
        val sheetIndex = sheet.indexOf("ModalBottomSheet(")
        val backIndex = sheet.indexOf("BackHandler(enabled = showCategories)")
        assertTrue("the modal host exists", sheetIndex >= 0)
        assertTrue("Back must register on the dialog dispatcher", backIndex > sheetIndex)
        assertTrue(
            "the Activity dispatcher cannot see a modal dialog's back press",
            "BackHandler" !in screen
        )
        assertTrue(
            "a frozen dialog property would break Back after stepping back",
            "ModalBottomSheetProperties" !in sheet &&
                "shouldDismissOnBackPress" !in sheet
        )
        assertTrue(
            "the step-2 handler must be enabled by the current step",
            "BackHandler(enabled = showCategories)" in sheet
        )
    }

    @Test
    fun openingEventSeedsStepAndRotationDoesNotReseedIt() {
        assertTrue("no open-keyed effect to re-seed the step", "LaunchedEffect(showScopeSheet)" !in screen)
        assertTrue("the opening event seeds the paper", "chosenPaperId = appliedPaper" in screen)
        assertTrue(
            "the opening event seeds the step",
            "scopeStep = if (appliedPaper != null)" in screen
        )
        assertTrue("reopen starts from the applied paper", "paperFilterIds.singleOrNull()" in screen)
    }

    @Test
    fun rowsExposeCheckboxSemanticsAndPathQualifiedLabels() {
        assertTrue("checkbox role", "role = Role.Checkbox" in sheet)
        assertTrue("localised check state", "stateDescription = checkLabel" in sheet)
        assertTrue("tri-state value", "toggleableState = when (checkState)" in sheet)
        assertTrue("partial state string", "R.string.search_scope_category_partial" in sheet)
        assertTrue("ancestor path helper", "internal fun categoryPath(" in sheet)
        assertTrue("path is the visible label", "text = path" in sheet)
        assertTrue("path is also spoken", "R.string.search_scope_category_with_paper, path, paper.title" in sheet)
        assertTrue("summary counts ticked rows", "CategorySelection.tickedIds(" in sheet)
    }

    @Test
    fun narrowLayoutKeepsTargetsAndEllipsisedTitles() {
        assertTrue("sheet padding", ".padding(horizontal = 24.dp)" in sheet)
        assertTrue("48 dp row targets", "heightIn(min = 48.dp)" in sheet)
        assertTrue("single-line titles", occurrences(sheet, "maxLines = 1") >= 4)
        assertTrue("ellipsis", occurrences(sheet, "TextOverflow.Ellipsis") >= 4)
        assertTrue("rows scroll", ".verticalScroll(rememberScrollState())" in sheet)
    }

    /**
     * The owner's follow-up on the 0.0.84 filter area: the tag strip now sits
     * BETWEEN the card filters and the category dropdown, and the redundant
     * "Match in" heading is gone from the shared chips row (it cost width the
     * chips need on a 320 dp phone, and the field names say the same thing).
     *
     * Both facts are pure SOURCE ORDER / SOURCE PRESENCE facts, so they are
     * pinned here rather than on the CI emulator: a re-order regression would
     * put the tags back under the category dropdown, and a re-added heading
     * would put the shared row back to needing a label it never had in the
     * owner's copy. The old shape fails every assertion below.
     */
    @Test
    fun tagStripSitsAboveTheCategoryDropdownAndTheMatchInHeadingIsGone() {
        val browse = File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()
        val filters = browse.substringAfter("if (filtersExpanded) {")
        val matchInAt = filters.indexOf("\"browse-match-chips\"")
        val cardFiltersAt = filters.indexOf("\"browse-filter-strip\"")
        val tagsAt = filters.indexOf("\"browse-tag-chips\"")
        val categoryAt = filters.indexOf("\"browse-category-filter\"")
        listOf(matchInAt, cardFiltersAt, tagsAt, categoryAt).forEach {
            assertTrue("the collapsible filter area must hold every strip", it >= 0)
        }
        assertTrue(
            "the tag strip must sit between the card filter strip and the category dropdown",
            cardFiltersAt < tagsAt && tagsAt < categoryAt
        )
        assertTrue(
            "the match-in chips stay above the card filters",
            matchInAt < cardFiltersAt
        )

        val controls = File("src/main/java/com/mcqapp/ui/common/MatchInControls.kt").readText()
        assertTrue(
            "the shared chips row must no longer render the \"Match in\" heading",
            "R.string.search_match_in" !in controls
        )
        // The removed label was a Text BEFORE the first chip, so a row that
        // renders any Text before its first FilterChip has a heading again.
        val chipsRow = controls.substringAfter("fun MatchInFilterChips(").substringAfter("FlowRow(")
        assertTrue(
            "the chips row must go straight to the All-six chip, not to a heading",
            chipsRow.indexOf("FilterChip(") in 0 until chipsRow.indexOf("Text(")
        )

        listOf(
            "src/main/res/values/strings.xml",
            "src/main/res/values-hi/strings_hi_4.xml"
        ).forEach { path ->
            val xml = File(path).readText()
            assertTrue(
                "$path must not define search_match_in",
                "name=\"search_match_in\"" !in xml
            )
            assertTrue(
                "$path must still define the chip labels it kept",
                "name=\"search_match_all_six\"" in xml
            )
        }
    }

    @Test
    fun newStringsAreDefinedInBothLocales() {
        val en = File("src/main/res/values/strings_search_scope.xml").readText()
        val hi = File("src/main/res/values-hi/strings_search_scope_hi.xml").readText()
        listOf(
            "search_scope_choose_paper", "search_scope_choose_categories",
            "search_scope_all_categories_in", "search_scope_category_with_paper",
            "search_scope_category_partial"
        ).forEach { name ->
            assertTrue("$name missing in English", "<string name=\"$name\">" in en)
            assertTrue("$name missing in Hindi", "<string name=\"$name\">" in hi)
        }
        listOf(en, hi).forEach { xml ->
            assertTrue("summary plural missing", "<plurals name=\"search_scope_summary_categories\">" in xml)
            assertTrue("plural one missing", "quantity=\"one\"" in xml)
            assertTrue("plural other missing", "quantity=\"other\"" in xml)
            assertTrue("format arguments missing", "%1\$s" in xml && "%2\$d" in xml)
        }
    }

    private fun stringValue(xml: String, name: String): String? =
        Regex("""<string name="$name">([^<]*)</string>""").find(xml)?.groupValues?.get(1)

    /**
     * The Browse top bar's Duplicates action is icon-only. A labelled
     * TextButton beside Add question and Select left the paper title with no
     * room on a 320 dp phone, so the label is gone — but an icon without a
     * spoken name says nothing to TalkBack, so the same string now travels as
     * the icon's content description.
     *
     * The top bar is the region between `topBar = {` and the Scaffold body's
     * first `) { padding ->`, the way `TopBarIconActionsGuardTest` reads it.
     * The finder dialog below keeps the same string as its visible title, so
     * the dialog half of the old shape is still correct and is pinned too: it
     * is the one place the string must still be rendered as text. Every
     * top-bar assertion below fails on the old labelled-button shape.
     */
    @Test
    fun theBrowseDuplicatesActionIsIconOnlyButStillNamedAndStillOpensTheFinder() {
        val browse = File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()
        assertTrue("the duplicate finder dialog is gone", "if (showDuplicatesDialog) {" in browse)
        assertTrue(
            "the duplicates dialog lost its visible title",
            "title = { Text(stringResource(R.string.duplicates_title)) }" in browse
        )
        val topBarAt = browse.indexOf("topBar = {")
        assertTrue("Browse needs a top bar", topBarAt >= 0)
        // Everything between the top bar and the Scaffold body is the top bar;
        // the duplicate finder dialog below keeps its own visible title.
        val topBar = browse.substring(topBarAt, browse.indexOf(") { padding ->", topBarAt))
        assertTrue(
            "the top-bar duplicates action must still open the finder",
            "showDuplicatesDialog = true" in topBar && "viewModel.loadDuplicates()" in topBar
        )
        assertTrue(
            "the top-bar duplicates action needs a stable test tag for the UI tests",
            "Modifier.testTag(\"browse-duplicates\")" in topBar
        )
        assertTrue(
            "the top-bar duplicates action is a labelled TextButton again",
            "Text(stringResource(R.string.duplicates_title))" !in topBar
        )
        assertTrue(
            "an icon-only action must still be named for TalkBack",
            "contentDescription = stringResource(R.string.duplicates_title)" in topBar
        )
    }

    /**
     * The Browse top bar's Select action is icon-only, exactly the way the
     * Duplicates action above it already is: a labelled TextButton beside Add
     * question and Duplicates left the paper title with no room on a 320 dp
     * phone. A checklist reads as "pick rows", and the same Select string now
     * travels as the icon's content description, so TalkBack still names the
     * action. The click target is unchanged — it drops range mode and enters
     * selection mode.
     *
     * The top bar is the region between `topBar = {` and the Scaffold body's
     * first `) { padding ->`, the way `TopBarIconActionsGuardTest` reads it.
     * The manage-mode Select all action keeps its own tag and its own string,
     * so a Select regression must not be able to hide behind that sibling.
     * Every assertion below fails on the old labelled-button shape.
     */
    @Test
    fun theBrowseSelectActionIsIconOnlyButStillNamedAndStillEntersSelectionMode() {
        val browse = File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()
        val topBarAt = browse.indexOf("topBar = {")
        assertTrue("Browse needs a top bar", topBarAt >= 0)
        // Everything between the top bar and the Scaffold body is the top bar;
        // the duplicate finder dialog below keeps its own visible title.
        val topBar = browse.substring(topBarAt, browse.indexOf(") { padding ->", topBarAt))
        assertTrue(
            "the top-bar select action needs a stable test tag for the UI tests",
            "Modifier.testTag(\"browse-select\")" in topBar
        )
        assertTrue(
            "the top-bar select action is a labelled TextButton again",
            "Text(stringResource(R.string.select))" !in topBar
        )
        assertTrue(
            "an icon-only action must still be named for TalkBack",
            "contentDescription = stringResource(R.string.select)" in topBar
        )
        assertTrue(
            "the top-bar select action must still enter selection mode out of range mode",
            "rangeMode = false" in topBar && "selectionMode = true" in topBar
        )
        assertTrue(
            "the manage-mode Select all action keeps its own tag and its own name",
            "Modifier.testTag(\"browse-select-all\")" in topBar &&
                "contentDescription = stringResource(R.string.select_all)" in topBar
        )
    }

    /**
     * The bookmarks screen's row said "Study bookmarks" / "बुकमार्क पढ़ें" on a
     * screen that is already bookmarks. The shorter label gives the row its
     * width back. The resource key is unchanged (tests and the screen refer to
     * it by id), so this pins the VALUE, and the redundant wording of both
     * locales going away.
     */
    @Test
    fun theBookmarksStudyLabelDropsTheRedundantWordInBothLocales() {
        val en = File("src/main/res/values/strings_library_scale.xml").readText()
        val hi = File("src/main/res/values-hi/strings_library_scale_hi.xml").readText()
        listOf(en, hi).forEach { xml ->
            val study = stringValue(xml, "bookmarks_study")
            assertTrue("bookmarks_study must stay defined in both locales", study != null)
            assertTrue("the short label must not be blank", study!!.isNotBlank())
        }
        assertEquals(
            "the English bookmark Study label",
            "Study",
            stringValue(en, "bookmarks_study")
        )
        assertEquals(
            "the Hindi bookmark Study label",
            "पढ़ें",
            stringValue(hi, "bookmarks_study")
        )
    }
}
