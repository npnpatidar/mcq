package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the result review what's-new demo.
 *
 * The scene redraws the result summary and review list out of its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and the string resources instead and anchor on stable
 * names: the real string ids the result/review screens use, the review filter
 * keys the real chip row is built from, and the demo-target ids the script taps.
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
        // (score, next step, meaning), the review filters, and the review list
        // with its question markers.
        assertTrue(scene.contains("R.string.results"))
        assertTrue(scene.contains("R.string.attempt_review"))
        assertTrue(scene.contains("R.string.report_score_line"))
        assertTrue(scene.contains("R.string.time_taken_02d_02d"))
        assertTrue(scene.contains("R.string.report_study_unchanged"))
        assertTrue(scene.contains("R.string.questions"))
        assertTrue(scene.contains("R.string.correct"))
        assertTrue(scene.contains("R.string.wrong"))
        assertTrue(scene.contains("R.string.skipped"))
        assertTrue(scene.contains("R.string.bookmark_question"))
        assertTrue(scene.contains("R.string.explanation"))
        assertTrue(scene.contains("R.string.report_time_spent"))
        assertTrue(scene.contains("R.string.l_1f_0f"))
        assertTrue(scene.contains("R.string.editor_index"))
        // The header card now carries the same hero and meaning cards the real
        // screen puts under it.
        assertTrue(scene.contains("R.string.test_ux_next_step"))
        assertTrue(scene.contains("R.string.report_meaning_title"))
        assertTrue(scene.contains("R.string.report_answered_line"))
        // The meta line is built from the real header pieces, not demo copy.
        assertTrue(scene.contains("R.string.report_mock"))
        assertTrue(scene.contains("R.plurals.report_header_questions"))
        assertTrue(scene.contains("R.string.report_comparable"))
        // The overflow icon is announced as the export action, like the real bar.
        assertTrue(scene.contains("R.string.report_export"))
        // The date is formatted through the device locale, like the real header.
        assertTrue(scene.contains("SimpleDateFormat(\"dd MMM yyyy, HH:mm\""))
    }

    @Test
    fun theSceneEntersTheReviewThroughTheRealFilterChips() {
        val scene = source("ResultReviewDemo.kt")
        // The chip row is built from the real ReviewFilters keys, in the real
        // order, with the optional chips behind their data conditions.
        assertTrue(
            "the chip row must be built from the real ReviewFilters keys",
            scene.contains("add(ReviewFilters.ALL)") &&
                scene.contains("add(ReviewFilters.CORRECT)") &&
                scene.contains("add(ReviewFilters.WRONG)") &&
                scene.contains("add(ReviewFilters.SKIPPED)")
        )
        assertTrue(
            "the optional chips must follow the real data conditions",
            scene.contains("add(ReviewFilters.UNGRADED)") &&
                scene.contains("add(ReviewFilters.SLOW)") &&
                scene.contains("add(ReviewFilters.SAVED)")
        )
        // The result screen has no "Review answers" control at all: the string
        // lives only in the test submit dialog, so the scene must not draw it.
        assertFalse(
            "the scene must not draw a Review answers button",
            scene.contains("R.string.review_answers")
        )
        assertTrue(
            "the Wrong chip must be the way into the review",
            scene.contains("TARGET_REVIEW_ANSWERS")
        )
        assertTrue(
            "Wrong filter must be a demo target",
            scene.contains("demoTarget(targets, TARGET_WRONG_FILTER)")
        )
    }

    @Test
    fun theFinalFrameShowsTheWrongFilterReview() {
        val scene = source("ResultReviewDemo.kt")
        // The parked frame must leave the review list open with the Wrong
        // filter applied, so the stage shows the review the flow leads to.
        assertTrue(scene.contains("DemoScreen.REVIEW"))
        assertTrue(scene.contains("selectedFilter = ReviewFilters.WRONG"))
        val finalFrame = scene.substringAfter("finalFrame = {").substringBefore("script = {")
        assertTrue("final frame must apply the Wrong filter", finalFrame.contains("ReviewFilters.WRONG"))
        assertTrue("final frame must hide the finger", finalFrame.contains("finger.hide()"))
    }

    @Test
    fun theWrongAnswerShowsFourDistinctOptions() {
        val en = res("values/strings_demo_result_review.xml")
        // Q2's four options must all be distinct demo strings: the old scene
        // showed "24" twice, one from a string and one hardcoded.
        for (key in listOf("q2_opt_a", "q2_opt_b", "q2_opt_c", "q2_opt_d")) {
            assertTrue(
                "expected demo_result_review_$key",
                en.contains("<string name=\"demo_result_review_$key\">")
            )
        }
        val values = Regex("""<string name="demo_result_review_q2_opt_[abcd]">([^<]+)<""")
            .findAll(en).map { it.groupValues[1] }.toList()
        assertEquals("q2 must show four distinct options", 4, values.size)
        assertEquals("no option may repeat", 4, values.toSet().size)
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

    /**
     * The owner's animated-tap ruling: the finger is theatre and never
     * dispatches a touch, so every tap in the script must be answered by a
     * visible state change. A tap the scene does not answer is a defect — the
     * finger taps a control and nothing moves on screen.
     */
    @Test
    fun everyTapInTheScriptAnswersWithAStateChange() {
        val scene = source("ResultReviewDemo.kt")
        val script = scriptBlock(scene)
        val taps = script.split("finger.tap()").drop(1)
        assertTrue("the script must tap at least once", taps.isNotEmpty())
        taps.forEachIndexed { index, after ->
            assertTrue(
                "tap ${index + 1} must be followed by a state change: a tap the " +
                    "scene does not answer is a dead tap",
                Regex("""^            \w+ = """, RegexOption.MULTILINE).containsMatchIn(after)
            )
        }
    }

    /** The scene's script block: the lambda DemoLoop runs, up to its own closing brace. */
    private fun scriptBlock(scene: String): String {
        val after = scene.substringAfter("script = {")
        val end = Regex("""^        \}$""", RegexOption.MULTILINE).find(after)
        return if (end != null) after.substring(0, end.range.first) else after
    }
}