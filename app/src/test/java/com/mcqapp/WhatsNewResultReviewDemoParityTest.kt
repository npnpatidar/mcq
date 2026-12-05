package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the result score / next step / review-filters what's-new demo.
 *
 * The scene redraws the result screen's score card, next-step action and review
 * filter chips out of its own composables, and nothing structural pins that
 * redraw to what actually ships. These read the source and the string
 * resources instead and anchor on stable names: the real string ids the result
 * screen uses, and the demo-target ids the script taps.
 */
class WhatsNewResultReviewDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealResultStrings() {
        val scene = source("ResultReviewDemo.kt")
        // The flow the scene shows is the result screen's own: the score line,
        // the "Next step" / "Do it" action, the review-wrong action text, the
        // question heading, and the All/Wrong/Saved filter chips.
        assertTrue(scene.contains("R.string.report_score_line"))
        assertTrue(scene.contains("R.string.test_ux_next_step"))
        assertTrue(scene.contains("R.string.test_ux_next_step_go"))
        assertTrue(scene.contains("R.string.report_action_review_wrong"))
        assertTrue(scene.contains("R.string.report_action_review_wrong_evidence_plain"))
        assertTrue(scene.contains("R.string.questions"))
        assertTrue(scene.contains("R.string.correct"))
        assertTrue(scene.contains("R.string.wrong"))
        assertTrue(scene.contains("R.string.skipped"))
        assertTrue(scene.contains("R.string.r2_res_filter_all"))
        assertTrue(scene.contains("R.string.r2_res_filter_wrong"))
        assertTrue(scene.contains("R.string.r2_res_filter_saved"))
    }

    @Test
    fun theSceneTargetsDoItAndWrongFilter() {
        val scene = source("ResultReviewDemo.kt")
        // The script taps "Do it" to follow the next step, then points at the
        // Wrong filter chip — the two actions the feature teaches.
        assertTrue(
            "Do it must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DO_IT)")
        )
        assertTrue(
            "Wrong filter must be a demo target",
            scene.contains("demoTarget(targets, TARGET_WRONG_FILTER)")
        )
    }

    @Test
    fun theFinalFrameShowsTheWrongFilterApplied() {
        val scene = source("ResultReviewDemo.kt")
        // The next step leads to the Wrong review filter, and the parked frame
        // must leave that filtered view visible.
        assertTrue(scene.contains("selectedFilter = \"wrong\""))
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_result_review.xml"))
        val hi = stringNames(res("values-hi/strings_demo_result_review_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_result_review_",
            en.isNotEmpty() && en.all { it.startsWith("demo_result_review_") }
        )
    }
}
