package com.mcqapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the timed-warning what's-new demo scene.
 *
 * The scene redraws the test session's one-minute warning on a faithful
 * stand-in of the main timed test screen, so these anchor the demo to the real
 * feature's strings and structure. They also pin the English/Hindi string keys
 * one-for-one, because a missing translation silently falls back at runtime.
 */
class WhatsNewTimedWarningDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/TimedWarningDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): Set<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

    @Test
    fun theSceneUsesTheRealTimedWarningStrings() {
        val scene = source()
        // The warning copy is the real threshold plurals, not literals: both
        // real thresholds (300 s and 60 s) are staged.
        assertTrue(
            "the warning must use the real one-minute warning plural",
            scene.contains("R.plurals.r2_test_warning_one_minute")
        )
        assertTrue(
            "the warning must use the real five-minutes warning plural",
            scene.contains("R.plurals.r2_test_warning_minutes")
        )
        assertTrue(
            "the dismiss action must use the real dismiss string",
            scene.contains("R.string.dismiss")
        )
        // The countdown is drawn like the real test timer.
        assertTrue(
            "the timer readout must use the real time-remaining label",
            scene.contains("R.string.r2_test_time_remaining")
        )
        assertTrue(
            "the timer readout must use the real mm:ss format",
            scene.contains("R.string.l_02d_02d")
        )
    }

    @Test
    fun theSceneFitsTheStageWithTheRealShapes() {
        val scene = source()
        // Height rule (fixed stage): the question body is a height-bounded
        // scroll viewport; the warning card sits above it and the bottom rows
        // stay pinned, so a warning appearing never rescales the scene.
        assertTrue(
            "the question body must scroll in a DemoScroll viewport",
            scene.contains("DemoScroll()") &&
                scene.contains(".viewport(scroll)") &&
                scene.contains(".weight(1f)")
        )
        val script = scene.substringAfter("script = {")
        assertTrue(
            "the script must scroll the tapped option into view first",
            script.indexOf("scrollToTarget(targets, TARGET_OPTION_B)") in
                0 until script.indexOf("finger.tap()")
        )
        // The stem is titleMedium, as on the real screen.
        assertTrue(
            "the stem must use the real titleMedium style",
            scene.contains("MaterialTheme.typography.titleMedium")
        )
        assertFalse(
            "the stem must not shrink to titleSmall",
            scene.contains("typography.titleSmall")
        )
        // The option text uses the theme default style, like the real row.
        assertFalse(
            "the option text must not pin bodyMedium",
            scene.contains("typography.bodyMedium")
        )
        // The warning card carries the real vertical 4 dp outer padding; the
        // horizontal 16 dp inset is the outer column's.
        val warningCard = scene.substringAfter("private fun WarningCard(")
            .substringBefore("private fun QuestionHeaderLine(")
        assertTrue(
            "the warning card must carry the real vertical inset",
            warningCard.contains(".padding(vertical = 4.dp)")
        )
        assertFalse(
            "the warning card must not add a second horizontal inset",
            warningCard.contains(".padding(horizontal = 16.dp)")
        )
        // The timer uses the real default icon size and text style.
        val timer = scene.substringAfter("private fun TimerReadout(")
            .substringBefore("private fun WarningCard(")
        assertFalse(
            "the timer icon must use the real default size",
            timer.contains("size(18.dp)")
        )
        assertFalse(
            "the timer text must use the real default style",
            timer.contains("labelLarge")
        )
        // TW-3: the question clock speaks the real TestSessionScreen semantics
        // (TestSessionScreen.kt's QuestionHeader: contentDescription =
        // question_clock, stateDescription = clock_running), assigned inside
        // QuestionHeaderLine's own semantics block. The pre-fix scene spoke
        // the whole visible "question · marks · here" label as its
        // contentDescription instead; pin the assignments slice-locally and
        // the old pattern's absence, so dropping the semantics block (while
        // keeping the vals) fails.
        val clock = scene.substringAfter("private fun QuestionHeaderLine()")
            .substringBefore("private fun DemoOptionRow(")
        assertTrue(
            "the clock label must be the real question_clock string",
            clock.contains("val clockLabel = stringResource(R.string.question_clock)")
        )
        assertTrue(
            "the clock state must be the real clock_running string",
            clock.contains("val clockState = stringResource(R.string.clock_running)")
        )
        assertTrue(
            "the clock must assign the question_clock label as its contentDescription",
            clock.contains("contentDescription = clockLabel")
        )
        assertTrue(
            "the clock must assign the running state as its stateDescription",
            clock.contains("stateDescription = clockState")
        )
        assertFalse(
            "the clock must not speak the whole visible label (the old pattern)",
            clock.contains("contentDescription = label")
        )
        assertFalse(
            "the clock must not build the old whole-label val",
            clock.contains("val label =")
        )
        assertTrue(
            "the dwell must be formatted with the real Dwell.format",
            clock.contains("Dwell.format(DEMO_DWELL_SECONDS.toLong())")
        )
        assertFalse(
            "the scene must not hand-roll the dwell formatting",
            scene.contains("formatDemoDwell")
        )
    }

    @Test
    fun theSceneShowsAFullTimedTestScreenAndCountsDownToTheWarning() {
        val scene = source()
        // The scene is the main timed test screen (top bar actions + navigation),
        // not a snippet.
        assertTrue("scene must show the Save & exit action", scene.contains("R.string.test_ux_save_and_exit"))
        assertTrue("scene must show the flag action", scene.contains("R.string.flag_question"))
        assertTrue("scene must show the bookmark action", scene.contains("R.string.bookmark_question"))
        assertTrue("scene must show the question progress label", scene.contains("R.string.question_progress_text"))
        assertTrue("scene must show answered progress", scene.contains("R.string.answered_progress_text"))
        assertTrue("scene must show Previous navigation", scene.contains("R.string.previous"))
        assertTrue("scene must show Next navigation", scene.contains("R.string.next"))
        assertTrue("scene must show Submit test action", scene.contains("R.string.submit_test_2"))

        // The options are selectable: a tap highlights the row exactly as the
        // real screen does, and the row border thickens with the selection.
        assertTrue(
            "the option row must drive a local selection state",
            scene.contains("var selectedKey by remember") &&
                scene.contains("selectedKey = \"B\"")
        )
        assertTrue(
            "the selected option row must use the real 2 dp border rule",
            scene.contains("if (selected || revealed) 2.dp else 1.dp")
        )
        // Show answer only appears in a mode that can reveal, and it is enabled
        // until the question is revealed.
        assertTrue(
            "Show answer must follow the real reveal rule",
            scene.contains("ExamMode.canReveal(")
        )
        assertTrue(
            "Show answer must be enabled until the reveal",
            scene.contains("enabled = !revealed")
        )

        // The timer counts down in steps across both real thresholds.
        assertTrue("scene must stage a pre-warning start time", scene.contains("SECONDS_START = 312"))
        assertTrue("scene must stage a mid countdown step", scene.contains("SECONDS_MID = 306"))
        assertTrue("scene must stage the five-minute warning time", scene.contains("SECONDS_AT_FIVE_MINUTES = 299"))
        assertTrue("scene must stage a near-one-minute step", scene.contains("SECONDS_NEAR_ONE_MINUTE = 72"))
        assertTrue("scene must stage the one-minute warning time", scene.contains("SECONDS_AT_WARNING = 59"))
        assertTrue(
            "the script must fire the five-minute warning at 300 s",
            scene.contains("warningMinutes = 5")
        )
        assertTrue(
            "the script must fire the one-minute warning at 60 s",
            scene.contains("warningMinutes = 1")
        )
        assertTrue("timer must turn urgent at 60 seconds like the real test", scene.contains("secondsLeft <= 60"))
        assertTrue("scene must register a dismiss-warning target", scene.contains("TARGET_DISMISS_WARNING"))
        // The final frame holds the one-minute warning visible, so a parked
        // stage explains the feature.
        assertTrue("final frame must show the warning", scene.contains("warningMinutes = 1"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
    }

    @Test
    fun theCopyNamesBothRealWarnings() {
        val en = res("values/strings_demo_timed_warning.xml")
        val hi = res("values-hi/strings_demo_timed_warning_hi.xml")
        // The real thresholds are 300 s and 60 s; the copy must name both, not
        // present the one-minute warning as the only warning.
        assertTrue(
            "the English body must name the 5-minute warning",
            en.contains("5 minutes") && en.contains("1 minute")
        )
        assertTrue(
            "the Hindi body must name both warnings",
            hi.contains("5 मिनट") && hi.contains("1 मिनट")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_timed_warning.xml"))
        val hi = stringNames(res("values-hi/strings_demo_timed_warning_hi.xml"))
        val expected = setOf(
            "demo_timed_warning_title",
            "demo_timed_warning_body",
            "demo_timed_warning_demo_description",
            "demo_timed_warning_question",
            "demo_timed_warning_paper_title",
            "demo_timed_warning_option_a",
            "demo_timed_warning_option_b",
            "demo_timed_warning_option_c"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }

    /**
     * The repair of the dead Dismiss tap. The real warning card's dismiss
     * action clears the warning (`dismissTimeWarning`) and leaves the test
     * running, so the script's tap must clear the scene's own warning state:
     * the card goes away on the next frame. The parked frame still holds the
     * warning, so a stage that is not running explains the feature.
     */
    @Test
    fun theDismissTapClearsTheWarningLikeTheRealAction() {
        val scene = source()
        val script = scriptBlock(scene)
        assertTrue(
            "the dismiss action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DISMISS_WARNING)")
        )
        assertTrue(
            "the script must move the finger to the dismiss action before the tap",
            script.contains("finger.moveTo(targets.center(TARGET_DISMISS_WARNING))")
        )
        assertTrue(
            "the dismiss tap must clear the warning state, as the real dismiss action does",
            Regex("""finger\.tap\(\)\s*\n\s*warningMinutes = 0""").containsMatchIn(script)
        )
        val finalFrame = scene.substringAfter("finalFrame = {")
        assertTrue(
            "the parked frame must keep the one-minute warning visible",
            finalFrame.contains("warningMinutes = 1")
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
        val scene = source()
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
