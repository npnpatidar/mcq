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
    fun theSceneDoesNotShowARecallPercentage() {
        val scene = source("SessionSummaryDemo.kt")
        // A self-graded card in the sitting means there is no honest
        // correctness score. The demo must not claim one.
        assertFalse(
            "the demo must not show the recall-percentage line",
            scene.contains("R.string.session_accuracy")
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
    }
}
