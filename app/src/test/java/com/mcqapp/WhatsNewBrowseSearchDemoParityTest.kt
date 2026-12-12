package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new Browse search demo scene.
 *
 * The scene redraws Browse's top bar, search row and collapsible filter
 * panel out of its own composables, so these read the source and the string
 * files to anchor the redraw to the real controls and to keep the en/hi
 * copies paired.
 */
class WhatsNewBrowseSearchDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/BrowseSearchDemo.kt").readText()

    private fun values(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.sorted().toList()

    private fun demoWord(path: String, name: String): String? =
        Regex("""name="$name">([^<]*)<""").find(values(path))?.groupValues?.get(1)

    @Test
    fun theSceneUsesBrowsesOwnSearchAndFilterControls() {
        val scene = source()
        // The field label, the clear action and the filter toggle all name the
        // same strings Browse names, so the scene reads like the real screen.
        assertTrue(
            "the search field must use Browse's own label",
            scene.contains("R.string.search_text_tags_options")
        )
        assertTrue(
            "the clear action must use Browse's own label",
            scene.contains("R.string.clear_search")
        )
        assertTrue(
            "the filter toggle must use Browse's own show label",
            scene.contains("R.string.r2_browse_show_filters")
        )
        assertTrue(
            "the filter toggle must use Browse's own hide label",
            scene.contains("R.string.r2_browse_hide_filters")
        )
    }

    @Test
    fun theSceneShowsRealFilterChips() {
        val scene = source()
        assertTrue(
            "the filter row must show the All filter",
            scene.contains("R.string.r2_browse_filter_all")
        )
        assertTrue(
            "the filter row must show the No answer filter",
            scene.contains("R.string.r2_browse_filter_no_answer")
        )
        assertTrue(
            "the filter row must show the No explanation filter",
            scene.contains("R.string.r2_browse_filter_no_explanation")
        )
        assertTrue(
            "the filter row must show the Uncategorized filter",
            scene.contains("R.string.uncategorized")
        )
    }

    @Test
    fun theTopBarActionsAreIconOnlyInBrowseOrder() {
        val scene = source()
        val topBar = scene.substringAfter("private fun FakeBrowseTopBar()")
        // Add, Duplicates, Select, in that order, as icons only: each names
        // its action for TalkBack through its content description, and none
        // of them is drawn as visible text.
        assertTrue("the Add action must be the Add icon", topBar.contains("Icons.Default.Add"))
        assertTrue(
            "the Add action must name itself for TalkBack",
            topBar.contains("R.string.add_question")
        )
        assertTrue(
            "the Duplicates action must be the CopyAll icon",
            topBar.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "the Duplicates action must name itself for TalkBack",
            topBar.contains("R.string.duplicates_title")
        )
        assertTrue(
            "the Select action must be the Checklist icon",
            topBar.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "the Select action must name itself for TalkBack",
            topBar.contains("R.string.select")
        )
        val add = topBar.indexOf("Icons.Default.Add")
        val duplicates = topBar.indexOf("Icons.Default.CopyAll")
        val select = topBar.indexOf("Icons.Default.Checklist")
        assertTrue("Add must come before Duplicates", add in 0 until duplicates)
        assertTrue("Duplicates must come before Select", duplicates in 0 until select)
        assertFalse(
            "Duplicates must not be visible text",
            topBar.contains("Text(stringResource(R.string.duplicates_title))")
        )
        assertFalse(
            "Select must not be visible text",
            topBar.contains("Text(stringResource(R.string.select))")
        )
        assertFalse(
            "Add must not be visible text",
            topBar.contains("Text(stringResource(R.string.add_question))")
        )
    }

    @Test
    fun theMatchChipsSitInsideThePanelAtTheFreshDefault() {
        val scene = source()
        val panel = scene.substringAfter("if (filtersExpanded) {")
        // The panel holds the shared field-scope control itself, seeded from
        // Browse's fresh-search default (question text + correct option), so
        // the All-six chip starts unticked and selects every field when used.
        assertTrue(
            "the panel must draw the shared field-scope chips",
            scene.contains("MatchInFilterChips(")
        )
        assertTrue(
            "the field scope must start at Browse's fresh-search default",
            scene.contains("mutableStateOf(MatchField.Default)")
        )
        assertTrue(
            "the All-six chip must use Browse's shared toggle",
            scene.contains("toggledAllSix(matchFields)")
        )
        assertTrue(
            "the field-scope chips must sit inside the collapsible panel",
            panel.indexOf("MatchInFilterChips(") in 0 until panel.indexOf("R.string.r2_browse_filter_all")
        )
        assertFalse(
            "the panel must carry no leading heading for the field chips",
            scene.contains("\"Match in\"")
        )
    }

    @Test
    fun theCardFiltersAreMultiSelectWithAnAllReset() {
        val scene = source()
        // No restrictive filter at the start (the empty set), the All chip
        // ticked exactly while that set is empty, and each restrictive chip
        // ticked from its own membership — the OR combination Browse applies.
        assertTrue(
            "the card filters must start from the empty (unfiltered) set",
            scene.contains("emptySet<BrowseListFilter>()")
        )
        assertTrue(
            "the All chip must be the reset, ticked only while unfiltered",
            scene.contains("selected = cardFilters.isEmpty()")
        )
        assertTrue(
            "No answer must tick from its own membership",
            scene.contains("BrowseListFilter.NO_ANSWER in cardFilters")
        )
        assertTrue(
            "No explanation must tick from its own membership",
            scene.contains("BrowseListFilter.NO_EXPLANATION in cardFilters")
        )
        assertTrue(
            "Uncategorized must tick from its own membership",
            scene.contains("BrowseListFilter.UNCATEGORIZED in cardFilters")
        )
    }

    @Test
    fun theTagStripSitsAboveTheCategoryScopeWithItsModeChip() {
        val scene = source()
        val panel = scene.substringAfter("if (filtersExpanded) {")
        // Panel order is field scope, card filters, tag strip, category
        // scope — the tag strip above the category field, as Browse draws it.
        val match = panel.indexOf("MatchInFilterChips(")
        val card = panel.indexOf("R.string.r2_browse_filter_all")
        val tag = panel.indexOf("R.string.r2_browse_tag_all")
        val category = panel.indexOf("R.string.category")
        assertTrue("field scope must come first in the panel", match in 0 until card)
        assertTrue("card filters must follow the field scope", card in 0 until tag)
        assertTrue("the tag strip must sit above the category scope", tag in 0 until category)
        // The strip names tags in Browse's own chip format, with counts.
        assertTrue(
            "tag chips must use Browse's tag-chip format",
            scene.contains("R.string.r2_browse_tag_chip")
        )
        // The any/all mode chip exists for two or more ticked tags, labelled
        // with Browse's own mode strings; unticked here, it stays hidden.
        assertTrue(
            "the tag strip must carry the match-any mode label",
            scene.contains("R.string.r2_browse_tag_mode_or")
        )
        assertTrue(
            "the tag strip must carry the match-all mode label",
            scene.contains("R.string.r2_browse_tag_mode_and")
        )
        assertTrue(
            "the mode chip must appear only from two ticked tags",
            scene.contains("selectedTags.size >= 2")
        )
        // The category scope is Browse's read-only dropdown field at its
        // fresh "all" value.
        assertTrue(
            "the category scope must be a dropdown-style field",
            scene.contains("OutlinedTextField(")
        )
        assertTrue(
            "the category scope must start at All categories",
            scene.contains("R.string.all_categories")
        )
    }

    @Test
    fun theRowDrawsTheRealBrowseCardHeaderAndActions() {
        val scene = source()
        val row = scene.substringAfter("private fun FakeQuestionRow(")
        // The card pads 16 dp, as Browse's own card does, not the 10 dp the
        // scene used before the review.
        assertTrue(
            "the question card must use Browse's own 16 dp padding",
            row.contains("Modifier.padding(16.dp)")
        )
        // The header row: the match pill on a search hit, then the category
        // title in tertiary — the row the real card draws above the stem.
        assertTrue(
            "a search hit must carry Browse's own match pill",
            scene.contains("MatchKindPill(")
        )
        assertTrue(
            "the pill must name the field the term matched",
            row.contains("MatchField.QUESTION_TEXT")
        )
        assertTrue(
            "the header row must draw the row's category title",
            scene.contains("R.string.demo_browse_search_category_science")
        )
        assertTrue(
            "the category title must be tertiary",
            row.contains("MaterialTheme.colorScheme.tertiary")
        )
        assertTrue(
            "the category row must come above the index row",
            row.indexOf("demo_browse_search_category_science") <
                row.indexOf("R.string.editor_index")
        )
        // The six row actions, in Browse's own order, each named for TalkBack
        // with Browse's own string.
        assertTrue("move up must be drawn", row.contains("R.string.move_up"))
        assertTrue("move down must be drawn", row.contains("R.string.move_down"))
        assertTrue(
            "edit must be drawn",
            row.contains("R.string.edit_question")
        )
        assertTrue(
            "move to position must be drawn",
            row.contains("R.string.browse_move_to_position")
        )
        assertTrue(
            "bookmark must be drawn",
            row.contains("R.string.browse_add_bookmark")
        )
        assertTrue(
            "delete must be drawn",
            row.contains("R.string.delete_question")
        )
        val up = row.indexOf("R.string.move_up")
        val down = row.indexOf("R.string.move_down")
        val edit = row.indexOf("R.string.edit_question")
        val toPosition = row.indexOf("R.string.browse_move_to_position")
        val bookmark = row.indexOf("R.string.browse_add_bookmark")
        val delete = row.indexOf("R.string.delete_question")
        assertTrue("move up precedes move down", up in 0 until down)
        assertTrue("move down precedes edit", down in 0 until edit)
        assertTrue("edit precedes move to position", edit in 0 until toPosition)
        assertTrue("move to position precedes bookmark", toPosition in 0 until bookmark)
        assertTrue("bookmark precedes delete", bookmark in 0 until delete)
        // The option lines carry the real option text at Browse's own size and
        // the app's own correct-answer colour.
        assertTrue(
            "option lines must use Browse's bodyMedium size",
            row.contains("MaterialTheme.typography.bodyMedium")
        )
        assertTrue(
            "the correct-option glyph must use the app's verdict colour",
            row.contains("verdictColors().correctBorder")
        )
        // The full card draws the explanation under its lightbulb, with each
        // row's own sample explanation (q-sci-1, q-sci-2).
        assertTrue(
            "the full card must draw the explanation lightbulb",
            scene.contains("Icons.Default.Lightbulb")
        )
        assertTrue(
            "each row must carry its own explanation",
            scene.contains("R.string.demo_browse_search_explanation_q1") &&
                scene.contains("R.string.demo_browse_search_explanation_q2") &&
                scene.contains("result.explanationRes")
        )
        // Two rows on the stage: the second is the compact row, below the
        // full card in the scrolling list.
        assertTrue(
            "the second row must be the compact row",
            scene.contains("compact = position > 0")
        )
    }

    @Test
    fun theSceneDrawsTheBulkBookmarkActionAboveTheList() {
        val scene = source()
        // Browse keeps the bulk action above the sticky search row (between
        // the top bar and the search field), so a learner can bookmark the
        // whole result set at once.
        assertTrue(
            "the scene must draw the shared bulk bookmark action",
            scene.contains("MatchInBulkBookmarkActions(")
        )
        val list = scene.substringAfter("MatchInBulkBookmarkActions(")
        assertTrue(
            "the bulk action must count the rows the scope shows",
            scene.contains("total = visible.size")
        )
        assertTrue(
            "the bulk action must sit above the question rows",
            list.contains("DrawnQuestionRow(")
        )
        assertTrue(
            "the bulk action must sit above the search row (real Browse order)",
            scene.indexOf("MatchInBulkBookmarkActions(") <
                scene.indexOf("DrawnSearchField(")
        )
    }

    @Test
    fun theSearchFieldAndCategoryScopeAreBrowsesOwnControls() {
        val scene = source()
        // The field is Browse's read-only OutlinedTextField, so the label is the
        // field's own and the clear action is the real trailing IconButton.
        assertTrue(
            "the search field must be an OutlinedTextField",
            scene.contains("OutlinedTextField(")
        )
        assertTrue(
            "the field label must be Browse's own",
            scene.contains("R.string.search_text_tags_options")
        )
        // The category scope is the menu-anchored exposed dropdown, with the
        // real trailing icon and no title row of its own.
        assertTrue(
            "the category scope must be an ExposedDropdownMenuBox",
            scene.contains("ExposedDropdownMenuBox(")
        )
        assertTrue(
            "the category scope must use the real trailing icon",
            scene.contains("ExposedDropdownMenuDefaults.TrailingIcon")
        )
        assertTrue(
            "the category scope must be menu-anchored",
            scene.contains("ExposedDropdownMenuAnchorType.PrimaryNotEditable")
        )
        // The clear action appears only with text to clear, as Browse's does.
        assertTrue(
            "the clear action must be an IconButton",
            scene.contains("IconButton(")
        )
    }

    @Test
    fun theSceneStartsOnTheMainBrowseScreen() {
        val scene = source()
        // The initial state is the normal Browse screen: full list, filters
        // tucked away, no query typed yet.
        assertTrue(
            "the scene must draw the paper's own top bar title",
            scene.contains("R.string.demo_browse_search_paper_title")
        )
        val topBar = scene.substringAfter("private fun DrawnBrowseTopBar()")
            .substringBefore("private fun DrawnSearchField(")
        assertFalse(
            "the top bar must not title itself with the generic fallback string",
            topBar.contains("R.string.browse_title")
        )
        assertTrue("the scene must draw a back action", scene.contains("R.string.back"))
        assertTrue("the script must start with filters collapsed", scene.contains("filtersExpanded = false"))
        assertTrue("the script must start with an empty query", scene.contains("query = \"\""))
        assertTrue("the script must type the query progressively", scene.contains("substring(0, i)"))
    }

    @Test
    fun thePaperTitleIsTheBundledPapersOwnTitle() {
        // F25: the drawn top-bar title is the bundled paper's own stored
        // title (sample_paper.json papers[0]), shown as-is in both locales
        // — never the generic browse_title fallback.
        val expected = "Sample Bank — English + हिन्दी"
        assertEquals(
            "the EN paper title must be the bundled paper's title",
            expected,
            demoWord("values/strings_demo_browse_search.xml", "demo_browse_search_paper_title")
        )
        assertEquals(
            "the HI paper title must be the bundled paper's title as stored",
            expected,
            demoWord(
                "values-hi/strings_demo_browse_search_hi.xml",
                "demo_browse_search_paper_title"
            )
        )
        assertTrue(
            "the pinned title must be sample_paper.json's paper title",
            File("src/main/assets/sample_paper.json").readText().contains(expected)
        )
    }

    @Test
    fun theExplanationsAreTheSampleQuestionsOwnSnapshots() {
        // F28: pin the exact explanation texts the two sample rows draw
        // (q-sci-1, q-sci-2), so swapping in another question's explanation
        // fails here instead of passing silently.
        val en = "values/strings_demo_browse_search.xml"
        val hi = "values-hi/strings_demo_browse_search_hi.xml"
        assertEquals(
            "q-sci-1 explanation EN",
            "Liquids and solids both have definite volume, and only solids have a definite shape.",
            demoWord(en, "demo_browse_search_explanation_q1")
        )
        assertEquals(
            "q-sci-2 explanation EN",
            "One water molecule has one oxygen atom and two hydrogen atoms — three atoms in total.",
            demoWord(en, "demo_browse_search_explanation_q2")
        )
        assertEquals(
            "q-sci-1 explanation HI",
            "द्रव और ठोस दोनों का आयतन निश्चित होता है, और केवल ठोस की आकृति निश्चित होती है।",
            demoWord(hi, "demo_browse_search_explanation_q1")
        )
        assertEquals(
            "q-sci-2 explanation HI",
            "पानी के एक अणु में एक ऑक्सीजन परमाणु और दो हाइड्रोजन परमाणु होते हैं — कुल तीन परमाणु।",
            demoWord(hi, "demo_browse_search_explanation_q2")
        )
    }

    @Test
    fun theFinalFrameShowsTheNarrowedResult() {
        val scene = source()
        // The resting frame is the point of the scene: the query typed, so only
        // the matching question remains. The filter panel stays tucked away —
        // it is the tallest part of the scene, and the script shows it open at
        // its first step, so the parked frame reads at the app's own size.
        val finalFrame = scene.substringAfter("finalFrame = {").substringBefore("script = {")
        assertTrue(
            "the final frame must leave the filters collapsed",
            finalFrame.contains("filtersExpanded = false")
        )
        assertTrue(
            "the final frame must keep the search query",
            finalFrame.contains("query = DEMO_QUERY")
        )
        assertTrue(
            "the script must narrow by typing the query",
            scene.contains("query = DEMO_QUERY")
        )
        assertTrue(
            "the script must clear the query",
            scene.contains("query = \"\"")
        )
    }

    @Test
    fun theListCommitsTheQueryOnlyAfterTheRealDebounce() {
        val scene = source()
        val script = scene.substringAfter("script = {").substringBefore("Box(modifier")
        // Browse commits typed text to the list query after delay(300): the
        // field text changes per keystroke, the committed query (which the
        // visible list and the bulk count follow) only after the wait, for
        // both typing and clearing.
        assertTrue(
            "the visible list must follow the committed query, not the field text",
            scene.contains("val visible = if (committedQuery.isBlank())")
        )
        assertFalse(
            "the visible list must not follow the raw field text at once",
            scene.contains("val visible = if (query.isBlank())")
        )
        assertTrue(
            "typing must commit after the 300 ms debounce",
            script.contains("delay(300)") &&
                script.indexOf("committedQuery = query") > script.indexOf("DEMO_QUERY.substring(0, i)")
        )
        assertTrue(
            "clearing must commit after the debounce too",
            script.contains("committedQuery = \"\"")
        )
    }

    @Test
    fun theNarrowedRowHidesItsMoveArrows() {
        val scene = source()
        // With a committed query, real Browse disables question moves, so the
        // arrows are not drawn at all on the narrowed row.
        assertTrue(
            "the row must hide its move arrows while a query is committed",
            scene.contains("showMoveArrows = committedQuery.isBlank()")
        )
        assertTrue(
            "the shared row actions must omit both arrows when asked",
            scene.contains("includeMoveArrows = showMoveArrows") &&
                scene.contains("if (includeMoveArrows)")
        )
    }

    @Test
    fun theCategoryMenuListsARealCategoryTitle() {
        val scene = source()
        val menu = scene.substringAfter("ExposedDropdownMenu(expanded = expanded")
        // The menu's second item is a sample category title (depth 0), never
        // the literal field label "Category".
        assertTrue(
            "the menu must list the sample category title",
            menu.contains("R.string.demo_browse_search_category_science")
        )
        assertFalse(
            "the menu must not list the literal Category label as an item",
            menu.contains("Text(stringResource(R.string.category))")
        )
    }

    @Test
    fun thePanelAndResultsScrollInOneViewport() {
        val scene = source()
        // The result list is the real scrolling region: the scene owns a
        // DemoScroll, the panel and rows sit in its viewport under the fixed
        // search row, and the script scrolls to the first row before pointing
        // at it.
        assertTrue(
            "the scene must own a DemoScroll for its list region",
            scene.contains("val scroll = remember { DemoScroll() }")
        )
        assertTrue(
            "the panel and rows must sit in the scroll viewport",
            scene.contains(".viewport(scroll)")
        )
        val script = scene.substringAfter("script = {").substringBefore("Box(modifier")
        val scrollAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_FIRST_ROW)")
        assertTrue(
            "the script must scroll to the first row before pointing at it",
            scrollAt >= 0 &&
                script.indexOf("targets.center(TARGET_FIRST_ROW)", scrollAt) > scrollAt
        )
        assertTrue(
            "the script must reset the list scroll at the top of each pass",
            script.contains("scroll.state.animateScrollTo(0)")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(values("values/strings_demo_browse_search.xml"))
        val hi = stringNames(values("values-hi/strings_demo_browse_search_hi.xml"))
        assertEquals("en and hi demo string names must match one-for-one", en, hi)
        val expected = listOf(
            "demo_browse_search_body",
            "demo_browse_search_card_match",
            "demo_browse_search_card_other",
            "demo_browse_search_category_science",
            "demo_browse_search_demo_description",
            "demo_browse_search_explanation_q1",
            "demo_browse_search_explanation_q2",
            "demo_browse_search_paper_title",
            "demo_browse_search_q1_a",
            "demo_browse_search_q1_b",
            "demo_browse_search_q1_c",
            "demo_browse_search_q1_d",
            "demo_browse_search_q2_a",
            "demo_browse_search_q2_b",
            "demo_browse_search_q2_c",
            "demo_browse_search_q2_d",
            "demo_browse_search_tag_atoms",
            "demo_browse_search_tag_image_question",
            "demo_browse_search_tag_multi_correct",
            "demo_browse_search_tag_states_of_matter",
            "demo_browse_search_title"
        )
        assertEquals("the demo string set must be the known keys", expected, en)
    }
}
