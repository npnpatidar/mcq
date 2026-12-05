package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the timed-warning what's-new demo scene.
 *
 * The scene redraws the test session's one-minute warning out of its own
 * composables, so these anchor the demo to the real feature's strings and
 * structure. They also pin the English/Hindi string keys one-for-one, because
 * a missing translation silently falls back at runtime.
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
    fun theSceneStagesTheOneMinuteWarningAndEndsOnIt() {
        val scene = source()
        // The scene crosses the 60-second mark: before the warning the timer is
        // not urgent, at the warning it is.
        assertTrue("scene must stage a pre-warning time", scene.contains("SECONDS_BEFORE_WARNING = 72"))
        assertTrue("scene must stage the one-minute warning time", scene.contains("SECONDS_AT_WARNING = 58"))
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
            "demo_timed_warning_question"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
