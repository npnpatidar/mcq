package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new Browse search demo scene.
 *
 * The scene redraws Browse's search row and filter toggle out of its own
 * composables, so these read the source and the string files to anchor the
 * redraw to the real controls and to keep the en/hi copies paired.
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
            "demo_browse_search_title"
        )
        assertEquals("the demo string set must be the known keys", expected, en)
    }
}
