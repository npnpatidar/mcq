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
