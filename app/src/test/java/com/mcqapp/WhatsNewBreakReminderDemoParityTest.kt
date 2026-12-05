package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the break-reminder what's-new demo scene.
 *
 * The scene redraws Study's break reminder on a slice of the main Study screen,
 * so these anchor the demo to the real feature's strings and structure. They
 * also pin the English/Hindi string keys one-for-one, because a missing
 * translation silently falls back at runtime.
 */
class WhatsNewBreakReminderDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/BreakReminderDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): Set<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

    @Test
    fun theSceneUsesTheRealBreakReminderAndStudyStrings() {
        val scene = source()
        // The suggestion and its actions are the real Study strings, not literals.
        assertTrue(
            "the break suggestion must use the real break_suggestion plural",
            scene.contains("R.plurals.break_suggestion")
        )
        assertTrue(
            "the take-break action must use the real Study string",
            scene.contains("R.string.study_polish_take_break")
        )
        assertTrue(
            "the dismiss action must use the real dismiss string",
            scene.contains("R.string.dismiss")
        )
        assertTrue(
            "the paused break state must use the real on-break string",
            scene.contains("R.string.study_polish_on_break")
        )
        assertTrue(
            "the paused break state must use the real resume string",
            scene.contains("R.string.study_polish_resume")
        )
        // The scene sits on the main Study screen, so it reuses the real
        // session/clock strings rather than inventing a parallel UI.
        assertTrue(
            "the header must show the real reviewed-this-session count",
            scene.contains("R.string.reviewed_this_session")
        )
        assertTrue(
            "the header must show the real session-elapsed minutes",
            scene.contains("R.plurals.session_elapsed_minutes")
        )
        assertTrue(
            "the header must show the real Done for now action",
            scene.contains("R.string.done_for_now")
        )
        assertTrue(
            "the clock must use the real clock-state strings",
            scene.contains("R.string.r2_study_clock_state") &&
                scene.contains("R.string.r2_study_clock_state_paused")
        )
        assertTrue(
            "the clock must show the real pause/resume and band labels",
            scene.contains("R.string.r2_study_pause") &&
                scene.contains("R.string.r2_study_resume") &&
                scene.contains("R.string.r2_study_band_good")
        )
    }

    @Test
    fun theSceneStartsOnTheMainStudyScreenAndEndsOnBreakState() {
        val scene = source()
        // The suggestion is staged after a 10-card stretch, as the feature behaves.
        assertTrue("scene must stage the 10-card break moment", scene.contains("REVIEWED_COUNT = 10"))
        assertTrue("scene must register a Take a break target", scene.contains("TARGET_TAKE_BREAK"))
        // The break reminder appears during the sitting (not shown from the start).
        assertTrue("scene must model the break reminder appearing", scene.contains("showBreak"))
        assertTrue("script must reveal the break reminder after the sitting starts", scene.contains("showBreak = true"))
        // The final frame holds the paused break state with Resume visible.
        assertTrue("final frame must show the break state", scene.contains("onBreak = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("scene must model the on-break state", scene.contains("var onBreak"))
        // Nitty-gritty: the header carries the study clock icon like the real screen.
        assertTrue("scene must draw the study timer icon", scene.contains("Icons.Outlined.Timer"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_break_reminder.xml"))
        val hi = stringNames(res("values-hi/strings_demo_break_reminder_hi.xml"))
        val expected = setOf(
            "demo_break_reminder_title",
            "demo_break_reminder_body",
            "demo_break_reminder_demo_description",
            "demo_break_reminder_paper_subtitle",
            "demo_break_reminder_clock_time",
            "demo_break_reminder_card_question",
            "demo_break_reminder_option_a",
            "demo_break_reminder_option_b",
            "demo_break_reminder_option_c",
            "demo_break_reminder_option_d",
            "demo_break_reminder_check_hint"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
