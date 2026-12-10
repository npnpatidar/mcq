package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the session-summary / stopped-early what's-new demo.
 *
 * The scene redraws Study's stop-and-summary flow out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read
 * the source and the string resources instead and anchor on stable names: the
 * real string ids the Study summary uses, and the demo-target ids the script
 * taps.
 */
class WhatsNewSessionSummaryDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealStudySummaryStrings() {
        val scene = source("SessionSummaryDemo.kt")
        // The flow the scene shows is Study's own: "Done for now" stops the
        // sitting, the summary names the sitting complete, shows the reviewed/
        // again/remembered counts and the time split, and offers "Study again"
        // / "Done". Use the same string ids the real screen uses.
        assertTrue(scene.contains("R.string.done_for_now"))
        assertTrue(scene.contains("R.string.session_complete"))
        assertTrue(scene.contains("R.string.study_session_summary"))
        assertTrue(scene.contains("R.string.session_time_split"))
        assertTrue(scene.contains("R.string.study_again"))
        assertTrue(scene.contains("R.string.done"))
    }

    @Test
    fun theSceneTargetsDoneForNowAndStudyAgain() {
        val scene = source("SessionSummaryDemo.kt")
        // The script taps "Done for now" to stop, then points at "Study again"
        // on the summary — the two actions the feature teaches.
        assertTrue(
            "Done for now must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DONE_FOR_NOW)")
        )
        assertTrue(
            "Study again must be a demo target",
            scene.contains("demoTarget(targets, TARGET_STUDY_AGAIN)")
        )
    }

    @Test
    fun theSceneShowsTheRecallShareItCanReport() {
        val scene = source("SessionSummaryDemo.kt")
        // This sitting holds no self-graded card, so there is a correctness
        // score to report: six remembered of eight reviewed. The guard used to
        // pin the line's absence, which kept the summary less faithful than the
        // real screen for exactly these counts.
        assertTrue(
            "the summary must show the real recall line",
            scene.contains("R.string.session_accuracy")
        )
        assertTrue(
            "the recall share must be six of eight reviewed",
            scene.contains("session_accuracy, 6 * 100 / 8")
        )
    }

    @Test
    fun theTimeSplitIsFormattedLikeTheRealSummary() {
        val scene = source("SessionSummaryDemo.kt")
        // The real summary formats each value with Dwell.format, so the split
        // reads 1:20 / 0:40 / 2:00 — never "1m 20s".
        assertTrue(scene.contains("R.string.session_time_split"))
        assertTrue(
            "the split must be formatted by the real clock formatter",
            scene.contains("Dwell.format(80L)") &&
                scene.contains("Dwell.format(40L)") &&
                scene.contains("Dwell.format(120L)")
        )
        assertFalse(
            "the split must not use demo time labels",
            scene.contains("demo_session_summary_time_")
        )
    }

    @Test
    fun theInProgressScreenUsesTheRealHeaderAndCard() {
        val scene = source("SessionSummaryDemo.kt")
        // The header's first line is the paper title, under a Surface with the
        // real 48 dp actions named by their own content descriptions.
        assertTrue(
            "the header must show the paper title",
            scene.contains("R.string.demo_session_summary_deck_name")
        )
        assertFalse(
            "the header must not be titled with the mode name",
            scene.contains("stringResource(R.string.study)")
        )
        assertTrue(scene.contains("tonalElevation = 2.dp"))
        assertTrue(
            "the back action must be named by the real back string",
            scene.contains("contentDescription = stringResource(R.string.back)")
        )
        assertTrue(
            "the overflow must be named by the card-actions string",
            scene.contains("contentDescription = stringResource(R.string.suspend_card_actions)")
        )
        assertTrue(scene.contains("Modifier.size(48.dp)"))
        // The clock carries the real clock-state line, not invented copy.
        assertTrue(scene.contains("R.string.r2_study_clock_state"))
        assertTrue(scene.contains("Study.dwellBand("))
        assertTrue(scene.contains("Dwell.format(24L)"))
        assertFalse(
            "the clock hint must not be invented copy",
            scene.contains("demo_session_summary_clock_hint")
        )
        // The card carries a real reason chip and Study's option rows.
        assertTrue(scene.contains("R.string.new_question"))
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        assertFalse(
            "the question label must not number the card",
            scene.contains("demo_session_summary_question_label")
        )
    }

    /**
     * The finished frame carries the real back-only bar above a scrolling
     * summary body with the real summary's padding and text styles, and the
     * script scrolls Study again into view before pointing at it.
     */
    @Test
    fun theSummaryFrameHasTheBackBarAndScrolls() {
        val scene = source("SessionSummaryDemo.kt")
        val summary = scene.substringAfter("private fun SummaryFrame(")
        assertTrue(
            "the summary must draw the back-only bar",
            scene.contains("private fun BackOnlyBar(") && summary.contains("BackOnlyBar()")
        )
        val bar = scene.substringAfter("private fun BackOnlyBar(")
            .substringBefore("private fun SummaryFrame(")
        assertTrue(
            "the back bar must draw the real back arrow",
            bar.contains("Icons.AutoMirrored.Filled.ArrowBack") &&
                bar.contains("contentDescription = stringResource(R.string.back)")
        )
        assertTrue(scene.contains("val summaryScroll = remember { DemoScroll() }"))
        assertTrue(summary.contains(".viewport(scroll)"))
        assertTrue(scene.contains("val progressScroll = remember { DemoScroll() }"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        // Real summary padding and styles, not the old 16/12 bodyLarge frame.
        assertTrue("the summary must pad by the real 24 dp", summary.contains(".padding(24.dp)"))
        assertTrue(
            "the summary line must be bodyMedium",
            summary.contains("study_session_summary, 8, 2, 6") &&
                summary.contains("MaterialTheme.typography.bodyMedium")
        )
        assertFalse(
            "the old summary padding must be gone",
            summary.contains("padding(horizontal = 16.dp, vertical = 12.dp)")
        )
        // The script scrolls to Study again before re-reading its centre.
        val scroll = scene.indexOf("scrollToTarget(targets, TARGET_STUDY_AGAIN)")
        val tap = scene.indexOf("targets.center(TARGET_STUDY_AGAIN)", scroll)
        assertTrue(
            "the script must scroll to Study again before pointing at it",
            scroll >= 0 && tap > scroll
        )
        // Type drift fixed in the in-progress frame.
        val clockLine = scene.substringAfter("R.string.r2_study_clock_state").take(300)
        assertTrue(
            "the clock second line must wear labelMedium",
            clockLine.contains("MaterialTheme.typography.labelMedium")
        )
        val question = scene.substringAfter("demo_session_summary_question").take(220)
        assertFalse("the question must not be SemiBold", question.contains("FontWeight.SemiBold"))
        // The footer mode is stated, not implied.
        assertTrue(
            "the scene must state it draws Classic mode in progress",
            scene.contains("drawn in Classic mode")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_session_summary.xml"))
        val hi = stringNames(res("values-hi/strings_demo_session_summary_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_session_summary_",
            en.isNotEmpty() && en.all { it.startsWith("demo_session_summary_") }
        )
        val expected = setOf(
            "demo_session_summary_title",
            "demo_session_summary_body",
            "demo_session_summary_demo_description",
            "demo_session_summary_deck_name",
            "demo_session_summary_question",
            "demo_session_summary_option_a",
            "demo_session_summary_option_b",
            "demo_session_summary_option_c",
            "demo_session_summary_option_d"
        )
        assertEquals("the dead demo keys must be gone", expected, en.toSet())
    }
}
