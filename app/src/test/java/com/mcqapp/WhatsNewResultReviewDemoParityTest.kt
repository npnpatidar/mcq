package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the result review what's-new demo.
 *
 * The scene redraws the result summary and review list out of its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and the string resources instead and anchor on stable
 * names: the real string ids the result/review screens use, and the demo-target
 * ids the script taps.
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
        // The flow the scene shows is the real result screen's own: the summary
        // (score, time, study-unchanged note), the review entry, and the review
        // list with its filter chips and question markers.
        assertTrue(scene.contains("R.string.results"))
        assertTrue(scene.contains("R.string.attempt_review"))
        assertTrue(scene.contains("R.string.review_answers"))
        assertTrue(scene.contains("R.string.report_score_line"))
        assertTrue(scene.contains("R.string.time_taken_02d_02d"))
        assertTrue(scene.contains("R.string.report_study_unchanged"))
        assertTrue(scene.contains("R.string.questions"))
        assertTrue(scene.contains("R.string.correct"))
        assertTrue(scene.contains("R.string.wrong"))
        assertTrue(scene.contains("R.string.skipped"))
        assertTrue(scene.contains("R.string.r2_res_filter_all"))
        assertTrue(scene.contains("R.string.r2_res_filter_wrong"))
        assertTrue(scene.contains("R.string.r2_res_filter_saved"))
        assertTrue(scene.contains("R.string.bookmark_question"))
        assertTrue(scene.contains("R.string.explanation"))
        assertTrue(scene.contains("R.string.report_time_spent"))
        assertTrue(scene.contains("R.string.l_1f_0f"))
        assertTrue(scene.contains("R.string.editor_index"))
    }

    @Test
    fun theSceneTargetsReviewAnswersAndWrongFilter() {
        val scene = source("ResultReviewDemo.kt")
        // The script taps "Review answers" to enter the review, then taps the
        // Wrong filter chip — the two actions the feature teaches.
        assertTrue(
            "Review answers must be a demo target",
            scene.contains("demoTarget(targets, TARGET_REVIEW_ANSWERS)")
        )
        assertTrue(
            "Wrong filter must be a demo target",
            scene.contains("demoTarget(targets, TARGET_WRONG_FILTER)")
        )
    }

    @Test
    fun theFinalFrameShowsTheWrongFilterReview() {
        val scene = source("ResultReviewDemo.kt")
        // The parked frame must leave the review screen open with the Wrong
        // filter applied, so the stage shows the review the flow leads to.
        assertTrue(scene.contains("DemoScreen.REVIEW"))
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
