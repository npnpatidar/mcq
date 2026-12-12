package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the test navigation / flag / bookmark / submit summary
 * what's-new demo.
 *
 * The scene redraws the test flow out of its own composables, so these read the
 * source and anchor on the stable string names the real test screen uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewTestNavFlagDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealTestFlowLabels() {
        val scene = source("TestNavFlagDemo.kt")
        assertTrue("scene must define TestNavFlagDemo", scene.contains("fun TestNavFlagDemo("))
        assertTrue("scene must run through DemoLoop", scene.contains("DemoLoop("))
        assertTrue("scene must anchor targets with demoRoot", scene.contains(".demoRoot(targets)"))
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
        // Real test controls/labels the scene echoes.
        assertTrue(
            "the scene must use the real flag-question label",
            scene.contains("R.string.flag_question")
        )
        assertTrue(
            "the scene must use the real bookmark-question label",
            scene.contains("R.string.bookmark_question")
        )
        assertTrue(
            "the scene must use the real question-palette heading",
            scene.contains("R.string.questions")
        )
        assertTrue(
            "the scene must use the real answered-progress label",
            scene.contains("R.string.answered_progress_text")
        )
        assertTrue(
            "the scene must use the real Submit label",
            scene.contains("R.string.submit")
        )
        assertTrue(
            "the scene must use the real question-progress label",
            scene.contains("R.string.question_progress_text")
        )
        assertTrue(
            "the scene must show a summary using the real score line",
            scene.contains("R.string.report_score_line")
        )
        assertTrue(
            "the scene must show a summary using the real answered line",
            scene.contains("R.string.report_answered_line")
        )
    }

    @Test
    fun theSceneTargetsFlagPaletteJumpAndSubmit() {
        val scene = source("TestNavFlagDemo.kt")
        assertTrue("flag must be a demo target", scene.contains("demoTarget(targets, TARGET_FLAG)"))
        assertTrue(
            "palette toggle must be a demo target",
            scene.contains("demoTarget(targets, TARGET_PALETTE)")
        )
        assertTrue(
            "jump target must be a demo target",
            scene.contains("demoTarget(targets, TARGET_JUMP_Q2)")
        )
        assertTrue(
            "submit must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SUBMIT)")
        )
    }

    @Test
    fun theReportAnsweredLinePassesAllFiveArguments() {
        // R.string.report_answered_line is "Answered %1$d of %2$d · %3$d correct
        // · %4$d wrong · %5$d skipped" (en and hi), so every call in the scene
        // must pass all five arguments — with only two, opening the demo crashed
        // with MissingFormatArgumentException for %3$d. Pure-JVM tests cannot
        // format Android resources, so this guards the call by source parity:
        // the summary's call must pass answeredCount, questionCount,
        // correctCount, wrongCount, skippedCount.
        val scene = source("TestNavFlagDemo.kt")
        val normalized = scene.replace(Regex("\\s+"), " ")
        val call =
            "R.string.report_answered_line, answeredCount, questionCount, " +
                "correctCount, wrongCount, skippedCount"
        assertEquals(
            "the report_answered_line call must pass all 5 arguments",
            1,
            normalized.split(call).size - 1
        )
    }

    @Test
    fun theSubmitDialogUsesTheTestDialogsOwnLines() {
        val scene = source("TestNavFlagDemo.kt")
        // The real dialog builds its body from SubmitSummary.parts, so every
        // line string it can render is the dialog's own — not the result
        // screen's report_answered_line / report_score_line.
        assertTrue(
            "the dialog must render the dialog's own answered line",
            scene.contains("R.string.submit_answered_line")
        )
        assertTrue(
            "the dialog must render the dialog's own unanswered line",
            scene.contains("R.string.submit_unanswered_line")
        )
        assertTrue(
            "the dialog must render the dialog's own flagged line",
            scene.contains("R.string.submit_flagged_line")
        )
        assertTrue(
            "the dialog must render the dialog's own slowest line",
            scene.contains("R.string.submit_slowest_line")
        )
        assertTrue(
            "the dialog must build its lines from SubmitSummary.parts",
            scene.contains("SubmitSummary.parts(")
        )
        val dialog = scene.substringAfter("private fun SubmitConfirmCard(")
            .substringBefore("private fun SummaryFrame(")
        assertFalse(
            "the dialog must not borrow the result screen's answered line",
            dialog.contains("R.string.report_answered_line")
        )
        assertFalse(
            "the dialog must not borrow the result screen's score line",
            dialog.contains("R.string.report_score_line")
        )
    }

    @Test
    fun theDialogDismissOpensTheFlaggedReviewWhenAQuestionIsFlagged() {
        val scene = source("TestNavFlagDemo.kt")
        // The scene flags question 1, so the real dialog would dismiss with
        // "Review flagged" rather than a plain Cancel.
        assertTrue(
            "the dialog must offer the real review-flagged dismiss action",
            scene.contains("R.string.review_flagged")
        )
        assertTrue(
            "the dismiss choice must depend on the flagged count",
            scene.contains("if (flaggedCount > 0) R.string.review_flagged else R.string.cancel")
        )
        assertTrue(
            "the dialog must keep Review answers inside the dialog body",
            scene.contains("R.string.review_answers")
        )
    }

    @Test
    fun theSummaryFrameCarriesNoReviewAnswersControl() {
        val scene = source("TestNavFlagDemo.kt")
        // The real test screen navigates to the result screen on submit; the
        // result screen has no "Review answers" control at all (the string
        // lives only in the test submit dialog). The parked summary frame is a
        // stand-in for that result screen, so it must not invent the control.
        val summary = scene.substringAfter("private fun SummaryFrame(")
        assertTrue(
            "the summary frame must not draw a Review answers control",
            !summary.contains("R.string.review_answers")
        )
        assertTrue(
            "the summary frame must still show the real score line",
            summary.contains("R.string.report_score_line")
        )
        // The reverse of the same rule: the frame stands in for the Results
        // screen, so it draws the Results screen's own copy — the results
        // title, the score line and the answered line — and nothing the Test
        // submit dialog owns. `submit_flagged_line` is the dialog's line
        // (TestSessionScreen.kt:1142-1157); it was once printed inside this
        // frame, which put Test copy on a Results frame.
        assertFalse(
            "the Results stand-in must not draw the Test dialog's flagged line",
            summary.contains("R.string.submit_flagged_line")
        )
        assertFalse(
            "the Results stand-in must not draw any Test submit_* line",
            summary.contains("R.string.submit_")
        )
        assertTrue(
            "the Results stand-in must keep the results title",
            summary.contains("R.string.results")
        )
        // The stand-in draws the real header set, not just title + score: raw
        // marks, headlineMedium score, progress bar, stats, time and the
        // study-unchanged line (ResultsScreen ReportHeaderCard).
        assertTrue(
            "the stand-in must draw the raw score",
            summary.contains("R.string.l_1f_0f")
        )
        assertTrue(
            "the stand-in score must be headlineMedium",
            summary.contains("headlineMedium")
        )
        assertTrue(
            "the stand-in must draw the progress bar",
            summary.contains("LinearProgressIndicator(")
        )
        assertTrue(
            "the stand-in must draw the correct/wrong/skipped stats",
            summary.contains("R.string.correct") &&
                summary.contains("R.string.wrong") &&
                summary.contains("R.string.skipped")
        )
        assertTrue(
            "the stand-in must draw the time taken and study-unchanged lines",
            summary.contains("R.string.time_taken_02d_02d") &&
                summary.contains("R.string.report_study_unchanged")
        )
        assertFalse(
            "the score percent must be derived, not hard-coded",
            summary.contains("val scorePercent = 100")
        )
        // The dialog keeps its own flagged line, so the copy has a home.
        val dialog = scene.substringAfter("private fun SubmitConfirmCard(")
            .substringBefore("private fun SummaryFrame(")
        assertTrue(
            "the submit dialog must still draw the dialog's own flagged line",
            dialog.contains("R.string.submit_flagged_line")
        )
    }

    @Test
    fun theTopBarAndOptionsMatchTheRealTestScreen() {
        val scene = source("TestNavFlagDemo.kt")
        // A live sitting always shows Save & exit.
        assertTrue(
            "the top bar must show the real Save & exit action",
            scene.contains("R.string.test_ux_save_and_exit")
        )
        // The countdown is the real mm:ss format with the real timer semantics.
        assertTrue(
            "the timer must use the real mm:ss format",
            scene.contains("R.string.l_02d_02d")
        )
        assertTrue(
            "the timer must carry the real time-remaining description",
            scene.contains("R.string.r2_test_time_remaining")
        )
        // The real option row draws a radio button and the option text only;
        // letters live in the export writers, never on screen.
        assertFalse(
            "the scene must not prefix option rows with letters",
            scene.contains("text = \"\$key.\"")
        )
        // The real screen's second bottom row: Show answer + Submit test.
        assertTrue(
            "the in-progress view must show the real Show answer action",
            scene.contains("R.string.show_answer")
        )
        assertTrue(
            "the in-progress view must show the real Submit test action",
            scene.contains("R.string.submit_test_2")
        )
    }

    @Test
    fun theQuestionBodyScrollsInsideTheFixedStage() {
        val scene = source("TestNavFlagDemo.kt")
        // Height rule (fixed stage): the question body is a height-bounded
        // scroll viewport; the palette sits above it and the bottom rows stay
        // pinned outside it, so opening the palette moves neither.
        assertTrue(
            "the question body must scroll in a DemoScroll viewport",
            scene.contains("DemoScroll()") &&
                scene.contains(".viewport(scroll)") &&
                scene.contains(".weight(1f)")
        )
        val script = scene.substringAfter("script = {")
        assertTrue(
            "the script must scroll question 1's option into view before tapping it",
            script.indexOf("scrollToTarget(targets, TARGET_OPTION_Q1)") in
                0 until script.indexOf("finger.tap()")
        )
        assertTrue(
            "the script must scroll question 2's option into view before tapping it",
            script.indexOf("scrollToTarget(targets, TARGET_OPTION_Q2)") >
                script.indexOf("currentIndex = 1")
        )
    }

    @Test
    fun thePaletteIsTheRealPaletteCard() {
        val scene = source("TestNavFlagDemo.kt")
        val palette = scene.substringAfter("private fun PaletteCard(")
            .substringBefore("private fun SubmitConfirmCard(")
        // The real palette: labelLarge heading over an adaptive 44 dp grid in
        // a fixed 180 dp box, with borderless 48 dp cells.
        assertTrue(
            "the palette must use the real adaptive grid rule",
            palette.contains("GridCells.Adaptive(44.dp)")
        )
        assertTrue(
            "the palette grid must use the real fixed height",
            palette.contains(".height(180.dp)")
        )
        assertTrue(
            "the palette cells must be the real 48 dp cells",
            palette.contains("Modifier.size(48.dp)") ||
                palette.contains(".size(48.dp)")
        )
        assertFalse(
            "the palette cells must not shrink into an inner 36 dp surface",
            palette.contains("size(36.dp)")
        )
        assertFalse(
            "the palette cells must carry no invented border",
            palette.contains("BorderStroke")
        )
    }

    @Test
    fun theHeaderTimerAndFlagMatchTheRealTestScreen() {
        val scene = source("TestNavFlagDemo.kt")
        val header = scene.substringAfter("private fun QuestionClockHeader(")
            .substringBefore("private fun TimerReadout(")
        assertTrue(
            "the header must be the real 48 dp question clock",
            header.contains(".height(48.dp)") &&
                header.contains("R.string.question_clock") &&
                header.contains("R.string.clock_running")
        )
        assertTrue(
            "the header dwell must come from Dwell.format",
            header.contains("Dwell.format(dwellSeconds)")
        )
        val timer = scene.substringAfter("private fun TimerReadout(")
            .substringBefore("The current question")
        assertFalse(
            "the timer icon must use the real default size",
            timer.contains("size(16.dp)")
        )
        assertFalse(
            "the timer text must use the real default style",
            timer.contains("labelSmall")
        )
        assertTrue(
            "the flag toggle must carry its flagged/unflagged state",
            scene.contains("R.string.r2_test_flagged") &&
                scene.contains("R.string.r2_test_unflagged") &&
                scene.contains("stateDescription = flagState")
        )
    }

    @Test
    fun theSubmitDialogButtonsAndSlowestLineMatchTheRealDialog() {
        val scene = source("TestNavFlagDemo.kt")
        val dialog = scene.substringAfter("private fun SubmitConfirmCard(")
            .substringBefore("private fun SummaryFrame(")
        // Confirm and dismiss are both TextButtons on the real dialog: the
        // review-answers body action makes three, and no filled Button remains.
        assertEquals(
            "the dialog must draw three TextButtons (body, dismiss, confirm)",
            3,
            dialog.split("TextButton(").size - 1
        )
        assertFalse(
            "the confirm action must not be a filled Button",
            Regex("""(?<![A-Za-z])Button\(""").containsMatchIn(dialog)
        )
        // The slowest line is staged true: question 1's 95 s dwell is the same
        // constant the clock header draws for question 1.
        assertTrue(
            "the slowest line must use the staged question-1 dwell",
            dialog.contains("slowestSeconds = DWELL_Q1_SECONDS") &&
                scene.contains("DWELL_Q1_SECONDS = 95L")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_test_nav_flag.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_test_nav_flag_hi.xml")
        assertEquals("en/hi demo_test_nav_flag key sets must match", en, hi)
        assertTrue("expected demo_test_nav_flag title", en.contains("demo_test_nav_flag_title"))
        assertTrue("expected demo_test_nav_flag body", en.contains("demo_test_nav_flag_body"))
        assertTrue(
            "expected demo_test_nav_flag description",
            en.contains("demo_test_nav_flag_demo_description")
        )
        assertTrue(
            "expected demo_test_nav_flag paper title",
            en.contains("demo_test_nav_flag_paper_title")
        )
        assertTrue("expected demo_test_nav_flag q1", en.contains("demo_test_nav_flag_q1"))
        assertTrue("expected demo_test_nav_flag q2", en.contains("demo_test_nav_flag_q2"))
    }

    /**
     * The owner's animated-tap ruling: the finger is theatre and never
     * dispatches a touch, so every tap in the script must be answered by a
     * visible state change. A tap the scene does not answer is a defect — the
     * finger taps a control and nothing moves on screen.
     */
    @Test
    fun everyTapInTheScriptAnswersWithAStateChange() {
        val scene = source("TestNavFlagDemo.kt")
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