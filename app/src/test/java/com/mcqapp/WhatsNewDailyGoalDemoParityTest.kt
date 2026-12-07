package com.mcqapp

import org.junit.Assert.assertFalse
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
    fun theStatisticsScreenMatchesTheRealOverview() {
        val scene = source()
        // The real tab row is scrollable and carries all nine tabs.
        assertTrue(
            "the tab row must be the real scrollable row",
            scene.contains("PrimaryScrollableTabRow(")
        )
        val tabs = listOf(
            "tab_overview", "tab_retention", "tab_workload", "tab_sessions",
            "tab_memory", "tab_cards", "tab_guessing", "tab_tests", "tab_progress"
        )
        tabs.forEach { tab ->
            assertTrue("the tab row must list $tab", scene.contains("R.string.$tab"))
        }
        // The KPI blocks are laid out two per row, like the real KpiGrid.
        assertTrue(
            "the Today card must use the real KpiGrid",
            scene.contains("KpiGrid(")
        )
        // The honest headline sits directly under the gauge, as on Overview.
        assertTrue(
            "the gauge must be followed by the honest headline card",
            scene.contains("R.string.stats_honest_headline_title")
        )
        // Neither the gauge nor the settings row carries a highlight border.
        assertFalse(
            "the scene must not draw highlight borders",
            scene.contains("BorderStroke(2.dp")
        )
        // The scope selector appears only with more than one paper.
        assertTrue(
            "the scope selector must be gated on the paper count",
            scene.contains("DEMO_PAPERS.size > 1")
        )
    }

    @Test
    fun theSettingsRedrawMatchesTheRealStudySection() {
        val scene = source()
        // The section chevrons are the real expand icons, not text glyphs.
        assertTrue(
            "the expanded section must use the real chevron-down icon",
            scene.contains("Icons.Default.KeyboardArrowDown")
        )
        assertTrue(
            "the collapsed section must use the real chevron-right icon",
            scene.contains("Icons.AutoMirrored.Filled.KeyboardArrowRight")
        )
        assertFalse(
            "the scene must not draw chevrons as text glyphs",
            scene.contains("\"\u25be\"") || scene.contains("\"\u25b8\"")
        )
        // The Spaced repetition heading, its Reset button and the Simplified
        // study switch sit above the goal.
        assertTrue(
            "the heading row must use the real spaced-repetition title",
            scene.contains("R.string.spaced_repetition")
        )
        assertTrue(
            "the heading row must offer the real Reset action",
            scene.contains("R.string.reset")
        )
        assertTrue(
            "the simplified study switch must be shown",
            scene.contains("R.string.simplified_study")
        )
        // The stepper is the real shape: 88 dp field between an Add and a
        // Remove IconButton, each with its content description.
        assertTrue(
            "the stepper must use the real 88 dp field",
            scene.contains("Modifier.width(88.dp)")
        )
        assertTrue(
            "the stepper buttons must carry their real descriptions",
            scene.contains("R.string.decrease_label") &&
                scene.contains("R.string.increase_label")
        )
        // One tap moves the target by one step.
        listOf("goalCount = 21", "goalCount = 22", "goalCount = 23", "goalCount = 24", "goalCount = 25")
            .forEach { step ->
                assertTrue("the stepper must move one step at a time: $step", scene.contains(step))
            }
        // The plus target is registered once, on the Add button.
        val normalized = scene.replace(Regex("\\s+"), " ")
        assertEquals(
            "TARGET_GOAL_PLUS must be registered exactly once",
            1,
            normalized.split("demoTarget(targets, TARGET_GOAL_PLUS)").size - 1
        )
        // Appearance is the collapsed peek above the Study card.
        val appearanceIndex = scene.indexOf("R.string.settings_section_appearance")
        val studyIndex = scene.indexOf("R.string.settings_section_study")
        assertTrue(
            "the collapsed Appearance peek must sit above the Study card",
            appearanceIndex in 0 until studyIndex
        )
    }

    @Test
    fun theSceneStartsOnTheMainStatisticsScreenAndShowsAdjustAndCelebrate() {
        val scene = source()
        // Initial screen is the main Statistics screen (full screen), not a snippet.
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
        // Height rule: the stage measures the scene's full content height, so
        // an inner scroll hands the fit everything and the whole scene shrinks.
        assertFalse(
            "the scene must not scroll an inner block",
            scene.contains("verticalScroll")
        )
        // The KPIs peek card is gone: the Overview shows the gauge, the honest
        // headline and the Today card only.
        assertFalse(
            "the scene must not draw the extra KPIs peek card",
            scene.contains("KpisPeekCard")
        )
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
