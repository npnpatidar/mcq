package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the History resume/weakest/hardest/trends what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real History screen, so these pin
 * it to the real section labels and actions: trends, weakest categories that
 * open a scoped Study, and hardest questions that retest a mistakes pool (not
 * the one exact question). Resource key parity is checked so the en/hi pair
 * stays 1:1.
 */
class WhatsNewHistoryTrendsDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/HistoryTrendsDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealHistorySectionsAndActions() {
        val scene = demo()
        assertTrue("history title must use the real history string", scene.contains("R.string.history"))
        assertTrue("trends section must use the real trends string", scene.contains("R.string.trends"))
        assertTrue(
            "weakest section must use the real weakest-categories string",
            scene.contains("R.string.weakest_categories")
        )
        assertTrue(
            "hardest section must use the real hardest-questions string",
            scene.contains("R.string.hardest_questions")
        )
        // The weakest row opens a scoped Study; the hardest row retests a mistakes pool.
        assertTrue(
            "weakest action must use the real study-weakest label",
            scene.contains("R.string.r2_res_study_weakest_category")
        )
        assertTrue(
            "hardest action must use the real retest-hardest label",
            scene.contains("R.string.r2_res_retest_hardest_question")
        )
        assertTrue("scoped result must land on the real Study screen label", scene.contains("R.string.study"))
    }

    @Test
    fun theSceneScriptsTapWeakestToOpenStudyScopedCue() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        assertTrue("final frame must show the scoped study cue", scene.contains("showStudyScope = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The finger lands on the weakest row.
        assertTrue(scene.contains("demoTarget(targets, TARGET_WEAKEST)"))
        // The result explains the scoped study.
        assertTrue(scene.contains("R.string.demo_history_trends_study_cue"))
    }

    @Test
    fun theSceneStartsOnMainHistoryScreenAndHighlightsTrendThenScrolls() {
        val scene = demo()
        // Full-screen main History chrome: back + title + stats icon, like the real screen.
        assertTrue("must show back icon", scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue("must show stats icon", scene.contains("Icons.Default.QueryStats"))
        // Starts on the main History view (not the scoped study cue).
        assertTrue("initial state shows history overview", scene.contains("HistoryOverview("))
        // Trend is a real target that gets highlighted.
        assertTrue("trend must be a demo target", scene.contains("demoTarget(targets, TARGET_TREND)"))
        assertTrue("trend must be highlighted", scene.contains("trendHighlighted = true"))
        // Scrolls down to reveal weaker areas.
        assertTrue("scene must simulate scroll", scene.contains("scrollStep"))
        assertTrue("scene must animate scroll offset", scene.contains("animateDpAsState"))
        // Shows the history/attempts list too.
        assertTrue("attempts section must use real attempts label", scene.contains("R.string.attempts"))
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_history_trends.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_history_trends_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_history_trends_title",
            "demo_history_trends_body",
            "demo_history_trends_demo_description",
            "demo_history_trends_trend_title",
            "demo_history_trends_trend_meta",
            "demo_history_trends_trend_latest",
            "demo_history_trends_trend_avg",
            "demo_history_trends_trend_delta",
            "demo_history_trends_weakest_category",
            "demo_history_trends_weakest_meta",
            "demo_history_trends_hardest_question",
            "demo_history_trends_hardest_meta",
            "demo_history_trends_attempt_title",
            "demo_history_trends_attempt_meta",
            "demo_history_trends_attempt_date",
            "demo_history_trends_attempt_score",
            "demo_history_trends_study_scope",
            "demo_history_trends_study_paper",
            "demo_history_trends_study_cue"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
    }

    @Test
    fun demoCopyNamesResumeWeakestScopedStudyHardestMistakesPoolAndTrends() {
        val en = File("src/main/res/values/strings_demo_history_trends.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_history_trends_hi.xml").readText()
        // The copy must explain the core behaviours named in the task.
        assertTrue(en.contains("tap an attempt"))
        assertTrue(en.contains("trends"))
        assertTrue(en.contains("weakest categories"))
        assertTrue(en.contains("study just that category"))
        assertTrue(en.contains("mistakes pool"))
        assertTrue(en.contains("not that one exact question"))
        assertTrue(hi.contains("प्रयास"))
        assertTrue(hi.contains("रुझान"))
        assertTrue(hi.contains("सबसे कमज़ोर श्रेणियाँ"))
        assertTrue(hi.contains("सिर्फ उसी श्रेणी"))
        assertTrue(hi.contains("गलतियों के पूल"))
        assertTrue(hi.contains("वही एक सवाल नहीं"))
    }
}
