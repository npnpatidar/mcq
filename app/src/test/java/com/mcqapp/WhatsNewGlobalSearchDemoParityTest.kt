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
        assertTrue(scene.contains("R.string.demo_global_search_focused_label"))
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
            "demo_global_search_result_count",
            "demo_global_search_result_question",
            "demo_global_search_paper_title",
            "demo_global_search_browse_subtitle",
            "demo_global_search_focused_label",
            "demo_global_search_opt_a",
            "demo_global_search_opt_b",
            "demo_global_search_opt_c",
            "demo_global_search_opt_d"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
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
        assertTrue(hi.contains("Browse"))
        assertTrue(hi.contains("फ़ोकस"))
        assertTrue(hi.contains("हाइलाइट"))
        // The sample is q-sci-2 (molecule / water atoms).
        assertTrue(en.contains("one molecule of water"))
        assertTrue(hi.contains("अणु"))
    }
}
