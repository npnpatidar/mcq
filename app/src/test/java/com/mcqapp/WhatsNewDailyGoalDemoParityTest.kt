package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the daily-goal what's-new demo scene.
 *
 * The scene redraws the main Progress/Statistics screen and the Settings daily-goal
 * control using the app's own composables and strings, so these anchor the demo to
 * the real feature. They also pin the English/Hindi string keys one-for-one, because
 * a missing translation silently falls back at runtime.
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
    fun theSceneStartsOnTheMainProgressScreenAndShowsAdjustAndCelebrate() {
        val scene = source()
        // Initial screen is the main Progress/Statistics screen (full screen), not a snippet.
        assertTrue("scene must show the Statistics screen title", scene.contains("R.string.stats"))
        assertTrue("scene must show the Overview tab", scene.contains("R.string.tab_overview"))
        assertTrue("scene must use the real range chips", scene.contains("StatsRangeChips("))
        assertTrue("scene must show the Today card", scene.contains("R.string.period_today"))
        assertTrue("scene must model the Stats screen", scene.contains("DailyGoalScreen.STATS"))
        assertTrue("scene must model the Settings screen for adjustment", scene.contains("DailyGoalScreen.SETTINGS"))
        // Script starts on the Progress/Stats screen.
        assertTrue(
            "script must start on the Progress screen",
            scene.contains("screen = DailyGoalScreen.STATS")
        )
        // Shows progress climbing and then reaching/celebrating the goal.
        assertTrue("scene must show progress building", scene.contains("reviews = 14"))
        assertTrue("scene must celebrate the goal being reached", scene.contains("reviews = 20"))
        // Adjusts the goal target in Settings.
        assertTrue("scene must adjust the goal count", scene.contains("goalCount = 25"))
        // Targets register the gauge and the settings controls.
        assertTrue("scene must register the goal gauge target", scene.contains("TARGET_GOAL_GAUGE"))
        assertTrue("scene must register the goal setting target", scene.contains("TARGET_GOAL_SETTING"))
        assertTrue("scene must register the goal plus target", scene.contains("TARGET_GOAL_PLUS"))
        // The goal is reporting-only and enabled in the scene.
        assertTrue("scene must show the goal as enabled", scene.contains("goalEnabled = true"))
        // The final frame rests on the Progress screen with a meaningful state and hides the finger.
        assertTrue("final frame must return to the Progress screen", scene.contains("screen = DailyGoalScreen.STATS"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_daily_goal.xml"))
        val hi = stringNames(res("values-hi/strings_demo_daily_goal_hi.xml"))
        val expected = setOf(
            "demo_daily_goal_title",
            "demo_daily_goal_body",
            "demo_daily_goal_demo_description",
            "demo_daily_goal_paper_name"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
