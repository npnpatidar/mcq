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
        // The warning copy is the real one-minute threshold plural, not a literal.
        assertTrue(
            "the warning must use the real one-minute warning plural",
            scene.contains("R.plurals.r2_test_warning_one_minute")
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
        // Height rule: the stage measures the scene's full content height, so
        // an inner scroll hands the fit everything and the whole scene shrinks.
        assertFalse(
            "the scene must not scroll an inner block",
            scene.contains("verticalScroll")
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
        // The warning card carries the real inset inside the content padding.
        assertTrue(
            "the warning card must carry the real inset",
            scene.contains(".padding(horizontal = 16.dp)")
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

        // The timer counts down in steps, then crosses the 60-second mark.
        assertTrue("scene must stage a pre-warning start time", scene.contains("SECONDS_START = 72"))
        assertTrue("scene must stage a mid countdown step", scene.contains("SECONDS_MID = 66"))
        assertTrue("scene must stage a near-warning step", scene.contains("SECONDS_NEAR = 62"))
        assertTrue("scene must stage the one-minute warning time", scene.contains("SECONDS_AT_WARNING = 59"))
        assertTrue("timer must turn urgent at 60 seconds like the real test", scene.contains("secondsLeft <= 60"))
        assertTrue("scene must register a dismiss-warning target", scene.contains("TARGET_DISMISS_WARNING"))
        // The final frame holds the warning visible, so a parked stage explains
        // the feature.
        assertTrue("final frame must show the warning", scene.contains("warningVisible = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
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
}
