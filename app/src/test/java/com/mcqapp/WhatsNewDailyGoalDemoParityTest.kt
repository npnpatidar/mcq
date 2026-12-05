package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the daily-goal what's-new demo scene.
 *
 * The scene redraws the daily goal gauge and its Settings control using the
 * app's own composables and strings, so these anchor the demo to the real
 * feature. They also pin the English/Hindi string keys one-for-one, because a
 * missing translation silently falls back at runtime.
 */
class WhatsNewDailyGoalDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/DailyGoalDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): Set<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

    @Test
    fun theSceneUsesTheRealDailyGoalGaugeAndSettingsStrings() {
        val scene = source()
        // The "x / y reviews today" gauge is the real composable, which renders
        // the real daily_goal_progress string.
        assertTrue(
            "the scene must use the real DailyGoalIndicator gauge",
            scene.contains("DailyGoalIndicator(")
        )
        assertTrue(
            "the scene must use the real DailyGoal.Progress model",
            scene.contains("DailyGoal.Progress(")
        )
        // The goal setting is rendered with the real Settings strings.
        assertTrue(
            "the scene must use the real daily goal title string",
            scene.contains("R.string.daily_goal_title")
        )
        assertTrue(
            "the scene must use the real daily goal switch help string",
            scene.contains("R.string.daily_goal_switch_help")
        )
        assertTrue(
            "the scene must use the real daily goal count label string",
            scene.contains("R.string.daily_goal_count_label")
        )
        assertTrue(
            "the scene must use the real daily goal count help string",
            scene.contains("R.string.daily_goal_count_help")
        )
    }

    @Test
    fun theSceneShowsReviewsTodayAndGoalSettingAndEndsOnFinalFrame() {
        val scene = source()
        // The gauge shows a concrete "x / y reviews today" moment (12 / 20).
        assertTrue("scene must stage the final review count", scene.contains("FINAL_REVIEWS = 12"))
        assertTrue("scene must stage the goal count", scene.contains("GOAL_COUNT = 20"))
        assertTrue("scene must register the progress target", scene.contains("TARGET_PROGRESS"))
        assertTrue("scene must register the goal-count target", scene.contains("TARGET_GOAL_COUNT"))
        // The goal is reporting-only and enabled in the scene.
        assertTrue("scene must show the goal as enabled", scene.contains("enabled = true"))
        // The final frame holds the settled gauge and hides the finger.
        assertTrue("final frame must show the final review count", scene.contains("reviews = FINAL_REVIEWS"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_daily_goal.xml"))
        val hi = stringNames(res("values-hi/strings_demo_daily_goal_hi.xml"))
        val expected = setOf(
            "demo_daily_goal_title",
            "demo_daily_goal_body",
            "demo_daily_goal_demo_description"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
