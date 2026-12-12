package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the global-search → open-in-Browse what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real Search and Browse screens, so
 * these pin it to the real strings and states that make the feature: a
 * committed query across all papers, a matching result, and opening that result
 * in Browse focused and highlighted. Resource key parity is checked so the
 * en/hi pair stays 1:1.
 */
class WhatsNewGlobalSearchDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/GlobalSearchDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    private fun demoWord(path: String, name: String): String? =
        Regex("""name="$name">([^<]*)<""")
            .find(File(path).readText())?.groupValues?.get(1)

    @Test
    fun theSceneUsesTheRealSearchEntryPoint() {
        val scene = demo()
        // The demo sits on the real global-search surface.
        assertTrue(
            "search screen title must use the real search-all-papers string",
            scene.contains("R.string.search_all_papers")
        )
        // The sample result is the real q-sci-2 question.
        assertTrue(scene.contains("R.string.demo_global_search_result_question"))
        assertTrue(scene.contains("R.string.demo_global_search_query"))
    }

    @Test
    fun theSceneUsesTheNewDefaultMatchInSelectionWithoutMatchInLabel() {
        val scene = demo()
        // New main (PR #163): a fresh search defaults to question text +
        // correct option only (MatchField.Default in SearchUiState, shared
        // with Browse); "All six" still resets to every field. The demo
        // must start from that same subset token, never all six.
        assertTrue(
            "match-in chips must start from the new default subset",
            scene.contains("selected = MatchField.Default")
        )
        assertFalse(
            "match-in chips must not default to all six fields",
            scene.contains("MatchField.entries.toSet()") || scene.contains("selected = MatchField.All")
        )
        // The shared MatchInFilterChips carries no leading "Match in" label
        // any more (the chips name their own fields), and the removed
        // string must not creep back into the scene.
        assertFalse(
            "the scene must not render the removed Match-in label",
            scene.contains("R.string.search_match_in")
        )
        assertTrue(scene.contains("MatchInFilterChips("))
        // Chip position as in SearchScreen: the horizontally scrolling chip
        // row sits directly under the search field (8 dp below it, in a
        // sibling Row) and before the scope trigger.
        val fieldIndex = scene.indexOf("demoTarget(targets, TARGET_FIELD)")
        val chipsIndex = scene.indexOf("MatchInFilterChips(")
        val scopeIndex = scene.indexOf("R.string.search_filter_all_papers")
        assertTrue("search field anchor must be present", fieldIndex >= 0)
        assertTrue("match-in chips anchor must be present", chipsIndex >= 0)
        assertTrue("scope trigger anchor must be present", scopeIndex >= 0)
        assertTrue(
            "chips must sit under the field and before the scope trigger",
            fieldIndex < chipsIndex && chipsIndex < scopeIndex
        )
        assertTrue(
            "chips must use the horizontally scrolling strip like SearchScreen",
            scene.contains("horizontalScroll(rememberScrollState())")
        )
        // The demo result still matches through the question text, which is
        // inside the new default subset, so the molecule story is unchanged.
        assertTrue(scene.contains("kind = MatchField.QUESTION_TEXT"))
    }

    @Test
    fun theSceneScriptsTapToOpenInBrowseHighlighted() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        assertTrue("final frame must show the Browse view", scene.contains("showBrowse = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The finger lands on the result card.
        assertTrue(scene.contains("demoTarget(targets, TARGET_RESULT)"))
        // The opened Browse view highlights the focused question.
        assertTrue(
            "focused Browse result must use the tertiary highlight container",
            scene.contains("tertiaryContainer")
        )
        // The opened Browse view draws Browse's own top bar: Add, Duplicates and
        // Select, in that order, and no search action of its own.
        val browse = scene.substringAfter("private fun BrowseFocusedResult(")
        assertTrue("Browse bar must draw Add", browse.contains("Icons.Default.Add"))
        assertTrue("Browse bar must draw Duplicates as CopyAll", browse.contains("Icons.Default.CopyAll"))
        assertTrue("Browse bar must draw Select as Checklist", browse.contains("Icons.Default.Checklist"))
        assertFalse(
            "Browse must not draw a search action",
            browse.contains("Icons.Default.Search")
        )
        val add = browse.indexOf("Icons.Default.Add")
        val duplicates = browse.indexOf("Icons.Default.CopyAll")
        val select = browse.indexOf("Icons.Default.Checklist")
        assertTrue("Add precedes Duplicates", add in 0 until duplicates)
        assertTrue("Duplicates precedes Select", duplicates in 0 until select)
        // The opened question card draws the real card's own parts and invents
        // nothing: no subtitle line, no "focused question" pill.
        assertFalse(
            "the opened view must not add a subtitle line",
            scene.contains("R.string.demo_global_search_browse_subtitle")
        )
        assertFalse(
            "the opened view must not invent a focused-question pill",
            scene.contains("R.string.demo_global_search_focused_label")
        )
        // Its options carry the option text with the real correct/other glyph,
        // not a filled box with a bare letter.
        assertFalse(
            "the option rows must not be letter-only filled boxes",
            scene.contains("BrowseOption(")
        )
        assertTrue(
            "the option rows must use the app's verdict colour",
            scene.contains("verdictColors().correctBorder")
        )
        assertTrue(
            "the option rows must draw the option text",
            scene.contains("FOCUSED_OPTIONS")
        )
        // The card's own header row and action row, as the real card draws them.
        assertTrue(
            "the opened card must draw its category row",
            browse.contains("R.string.demo_global_search_category")
        )
        assertTrue(
            "the opened card must draw Browse's six row actions",
            scene.contains("BrowseRowActions()")
        )
        // Arrival in Browse keeps its sticky chrome: the bulk action and a
        // search row with its filter toggle above the focused card.
        assertTrue(
            "the opened view must draw Browse's search row above the card",
            browse.contains("R.string.search_text_tags_options") &&
                browse.indexOf("R.string.search_text_tags_options") <
                    browse.indexOf("tertiaryContainer")
        )
        assertTrue(
            "the opened view must draw the bulk bookmark action",
            browse.contains("MatchInBulkBookmarkActions(")
        )
        assertTrue(
            "the opened view must draw the filter toggle beside the field",
            browse.contains("R.string.r2_browse_show_filters")
        )
        // The focused card draws its explanation under the lightbulb.
        assertTrue(
            "the opened card must draw the explanation",
            browse.contains("Icons.Default.Lightbulb") &&
                browse.contains("R.string.demo_global_search_explanation")
        )
    }

    @Test
    fun theSearchFieldOpensEmptyLikeTheRealScreen() {
        val scene = demo()
        // Real Search opens empty with its type-to-search hint; the scene
        // must not pre-fill the sample query before the script types it.
        assertTrue(
            "the typed query must start as the empty string",
            scene.contains("var typed by remember { mutableStateOf(\"\") }")
        )
        assertFalse(
            "the first frame must not show a pre-filled sample query",
            scene.contains("mutableStateOf<String?>(null)")
        )
    }

    @Test
    fun theResultsAndOpenedCardScrollInViewports() {
        val scene = demo()
        // Search results sit in a DemoScroll viewport below the fixed
        // field/chips/bulk/scope chrome, and the script scrolls the result
        // into view before tapping it. The opened Browse card sits in its
        // own viewport under the sticky search row.
        assertTrue(
            "the scene must own a DemoScroll for the results region",
            scene.contains("val searchScroll = remember { DemoScroll() }")
        )
        assertTrue(
            "the results must sit in the scroll viewport",
            scene.contains(".viewport(scroll)")
        )
        val script = scene.substringAfter("script = {").substringBefore("Box(modifier")
        val scrollAt = script.indexOf("searchScroll.scrollToTarget(targets, TARGET_RESULT)")
        assertTrue(
            "the script must scroll to the result before tapping it",
            scrollAt >= 0 &&
                script.indexOf("targets.center(TARGET_RESULT)", scrollAt) > scrollAt
        )
    }

    @Test
    fun theResultCountUsesTheRealPlural() {
        val scene = demo()
        // The count line is the real screen's own plural, never an invented
        // "1 result" copy, and the dead demo string is gone from both locales.
        assertTrue(
            "the count line must use the real result-count plural",
            scene.contains("R.plurals.search_result_count")
        )
        assertFalse(
            "the scene must not invent its own count copy",
            scene.contains("R.string.demo_global_search_result_count")
        )
        val en = File("src/main/res/values/strings_demo_global_search.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_global_search_hi.xml").readText()
        assertFalse("no dead English count string", en.contains("demo_global_search_result_count"))
        assertFalse("no dead Hindi count string", hi.contains("demo_global_search_result_count"))
    }

    @Test
    fun theBulkBookmarkActionSitsBetweenTheChipsAndTheScope() {
        val scene = demo()
        // The real search screen keeps the bulk action between the match-in strip
        // and the scope trigger, covering the whole result set.
        assertTrue(
            "the scene must draw the shared bulk bookmark action",
            scene.contains("MatchInBulkBookmarkActions(")
        )
        val chips = scene.indexOf("MatchInFilterChips(")
        val bulk = scene.indexOf("MatchInBulkBookmarkActions(")
        val scope = scene.indexOf("R.string.search_filter_all_papers")
        assertTrue("chips precede the bulk action", chips in 0 until bulk)
        assertTrue("the bulk action precedes the scope trigger", bulk in 0 until scope)
    }

    @Test
    fun theResultCardAndFieldCarryNoInventedEdges() {
        val scene = demo()
        // The result card is a plain Card, the same surface as the real one: no
        // container colour of its own.
        assertFalse(
            "the result card must not pin its own container colour",
            scene.contains("surfaceContainerLow")
        )
        // No zero-size semantics sink: the query is rendered by the field it is
        // typed into, not by a hidden box the stage clears anyway.
        assertFalse(
            "the scene must not sink the query in a hidden semantics box",
            scene.contains("size(0.dp)")
        )
        assertFalse(
            "the scene must not declare an unused semantics import",
            scene.contains("androidx.compose.ui.semantics.contentDescription")
        )
        assertTrue(
            "the field must clear its own text",
            scene.contains("IconButton(onClick = onClear)")
        )
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_global_search.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_global_search_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_global_search_title",
            "demo_global_search_body",
            "demo_global_search_demo_description",
            "demo_global_search_query",
            "demo_global_search_result_question",
            "demo_global_search_paper_title",
            "demo_global_search_category",
            "demo_global_search_opt_a",
            "demo_global_search_opt_b",
            "demo_global_search_opt_c",
            "demo_global_search_opt_d",
            "demo_global_search_explanation"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
    }

    @Test
    fun theExplanationIsTheSampleQuestionsOwnSnapshot() {
        // F28: pin the exact explanation text the focused q-sci-2 card
        // draws, so swapping in another question's explanation fails here
        // instead of passing silently.
        assertEquals(
            "q-sci-2 explanation EN",
            "One water molecule has one oxygen atom and two hydrogen atoms — three atoms in total.",
            demoWord(
                "src/main/res/values/strings_demo_global_search.xml",
                "demo_global_search_explanation"
            )
        )
        assertEquals(
            "q-sci-2 explanation HI",
            "पानी के एक अणु में एक ऑक्सीजन परमाणु और दो हाइड्रोजन परमाणु होते हैं — कुल तीन परमाणु।",
            demoWord(
                "src/main/res/values-hi/strings_demo_global_search_hi.xml",
                "demo_global_search_explanation"
            )
        )
    }

    @Test
    fun demoCopyNamesTheSearchAndFocusedBrowseBehaviour() {
        val en = File("src/main/res/values/strings_demo_global_search.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_global_search_hi.xml").readText()
        // The copy must explain the core behaviour: search across papers, tap a
        // result, open in Browse focused/highlighted.
        assertTrue(en.contains("Search across all your papers"))
        assertTrue(en.contains("open it in Browse"))
        assertTrue(en.contains("focused and highlighted"))
        assertTrue(en.contains("molecule"))
        assertTrue(hi.contains("सभी पेपर"))
        // The Hindi copy names Browse with the app's own word, not the English
        // one (values-hi/strings_hi_whats_new.xml:18).
        assertTrue(hi.contains("ब्राउज़"))
        assertTrue(hi.contains("फ़ोकस"))
        assertTrue(hi.contains("हाइलाइट"))
        // The sample is q-sci-2 (molecule / water atoms).
        assertTrue(en.contains("one molecule of water"))
        assertTrue(hi.contains("अणु"))
    }
}
