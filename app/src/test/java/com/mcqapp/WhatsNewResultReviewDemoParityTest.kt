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
        // The unreachable review route's title is never drawn copy: it may be
        // mentioned in prose, but the scene must not render it.
        assertFalse(
            "the scene must not draw the attempt_review title",
            scene.contains("stringResource(R.string.attempt_review")
        )
        assertTrue(scene.contains("R.string.report_score_line"))
        assertTrue(scene.contains("R.string.report_accuracy_line"))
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
        // One screen only: the chips filter the list in place, so there is no
        // SUMMARY/REVIEW screen swap in the scene.
        assertFalse(
            "the scene must not swap between two screens",
            scene.contains("DemoScreen")
        )
        assertTrue(scene.contains("selectedFilter = ReviewFilters.WRONG"))
        val finalFrame = scene.substringAfter("finalFrame = {").substringBefore("script = {")
        assertTrue("final frame must apply the Wrong filter", finalFrame.contains("ReviewFilters.WRONG"))
        assertTrue("final frame must hide the finger", finalFrame.contains("finger.hide()"))
        assertTrue(
            "final frame must scroll the wrong card into view",
            finalFrame.contains("scrollToTarget(targets, TARGET_WRONG_CARD)")
        )
    }

    @Test
    fun theListScrollsInsideTheFixedStage() {
        val scene = source("ResultReviewDemo.kt")
        // The real screen is one LazyColumn; the demo mirrors its scroll
        // region with a height-bounded scrolling Column under a pinned bar.
        assertTrue(
            "the list must live in a DemoScroll viewport",
            scene.contains("DemoScroll()") &&
                scene.contains(".viewport(scroll)") &&
                scene.contains(".weight(1f)")
        )
        val script = scriptBlock(scene)
        assertTrue(
            "the script must scroll the Wrong chip into view before tapping it",
            script.indexOf("scrollToTarget(targets, TARGET_REVIEW_ANSWERS)") in
                0 until script.indexOf("finger.tap()")
        )
        assertTrue(
            "the script must scroll the wrong card into view after filtering",
            script.indexOf("scrollToTarget(targets, TARGET_WRONG_CARD)") >
                script.indexOf("selectedFilter = ReviewFilters.WRONG")
        )
        assertTrue(
            "the sample wrong card must be a scroll target",
            scene.contains("demoTarget(targets, TARGET_WRONG_CARD)")
        )
    }

    @Test
    fun theHeaderCardsUseTheRealTypographyAndTheAccuracyLine() {
        val scene = source("ResultReviewDemo.kt")
        val header = scene.substringAfter("private fun SummaryScoreCard()")
            .substringBefore("private fun NextStepHeroCard()")
        assertTrue(
            "the paper title must be titleMedium, as on the real header",
            header.contains("MaterialTheme.typography.titleMedium")
        )
        assertTrue(
            "the raw score must be headlineMedium, as on the real header",
            header.contains("MaterialTheme.typography.headlineMedium")
        )
        assertFalse(
            "the raw score must not shrink to headlineSmall",
            header.contains("headlineSmall")
        )
        assertTrue(
            "the header card must use the real 16 dp padding",
            header.contains("Modifier.padding(16.dp)")
        )
        // The section cards under it carry the same real 16 dp inner padding
        // (ReportSection / NextStepHero in ResultsScreen.kt).
        val hero = scene.substringAfter("private fun NextStepHeroCard()")
            .substringBefore("private fun MeaningCard()")
        assertTrue(
            "the next-step card must use the real 16 dp padding",
            hero.contains("Column(modifier = Modifier.padding(16.dp))")
        )
        val meaning = scene.substringAfter("private fun MeaningCard()")
            .substringBefore("private fun FilterChipsRow(")
        assertTrue(
            "the meaning card must use the real 16 dp padding",
            meaning.contains("Column(modifier = Modifier.padding(16.dp))")
        )
        // 7 correct of 9 answered (7 + 2) is 78% on the real card's rounding.
        assertTrue(
            "the meaning card must draw the accuracy line for this attempt",
            scene.contains("R.string.report_accuracy_line, 78, 7, 9")
        )
    }

    @Test
    fun theWrongCardUsesTheRealVerdictPaletteAndBookmark() {
        val scene = source("ResultReviewDemo.kt")
        val card = scene.substringAfter("private fun WrongDetailCard(")
            .substringBefore("private fun Stat(")
        assertTrue(
            "the card must use the full verdict container",
            card.contains("verdictPaletteFor(Verdict.WRONG") &&
                card.contains("containerColor = palette.container")
        )
        assertFalse(
            "the card must not fade the verdict container",
            card.contains("copy(alpha")
        )
        assertTrue(
            "the verdict glyph and label must use the on-container colour",
            card.contains("color = palette.onContainer")
        )
        assertFalse(
            "option text must not be tinted by its mark",
            card.contains("color = if (option.mark")
        )
        assertTrue(
            "the bookmark must be drawn at the real 48 dp size",
            card.contains("Modifier.size(48.dp)") && card.contains("Icons.Default.Bookmark")
        )
        assertFalse(
            "the untapped bookmark must not be a focusable no-op IconButton",
            card.contains("IconButton(onClick = {})")
        )
        assertTrue(
            "the bookmarked card must use the remove-bookmark label",
            card.contains("R.string.remove_bookmark")
        )
        // RR-4 correction: the per-question result card is NOT a 16 dp section
        // card. The real ResultCard (ResultsScreen.kt:1530) pads its column
        // by 12 dp, and the demo card already matches it; "fixing" it to the
        // section cards' 16 dp would make it less faithful. Pin both values
        // so the two card kinds cannot be conflated again.
        assertTrue(
            "the wrong/result card must use the real ResultCard 12 dp padding",
            card.contains("Column(modifier = Modifier.padding(12.dp))")
        )
        assertFalse(
            "the wrong/result card must not take the section cards' 16 dp padding",
            card.contains("Modifier.padding(16.dp)")
        )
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