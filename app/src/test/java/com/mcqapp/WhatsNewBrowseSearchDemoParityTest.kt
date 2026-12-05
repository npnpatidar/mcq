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
    fun theSceneStartsOnTheMainBrowseScreen() {
        val scene = source()
        // The initial state is the normal Browse screen: full list, filters
        // tucked away, no query typed yet.
        assertTrue("the scene must draw a Browse top bar title", scene.contains("R.string.browse_title"))
        assertTrue("the scene must draw a back action", scene.contains("R.string.back"))
        assertTrue("the script must start with filters collapsed", scene.contains("filtersExpanded = false"))
        assertTrue("the script must start with an empty query", scene.contains("query = \"\""))
        assertTrue("the script must type the query progressively", scene.contains("substring(0, i)"))
    }

    @Test
    fun theFinalFrameShowsTheNarrowedResult() {
        val scene = source()
        // The resting frame is the point of the scene: filters open, the query
        // typed, so only the matching question remains.
        assertTrue(
            "the final frame must open the filters",
            scene.contains("filtersExpanded = true")
        )
        assertTrue(
            "the final frame must keep the search query",
            scene.contains("query = DEMO_QUERY")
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
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(values("values/strings_demo_browse_search.xml"))
        val hi = stringNames(values("values-hi/strings_demo_browse_search_hi.xml"))
        assertEquals("en and hi demo string names must match one-for-one", en, hi)
        val expected = listOf(
            "demo_browse_search_body",
            "demo_browse_search_card_match",
            "demo_browse_search_card_other",
            "demo_browse_search_demo_description",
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
