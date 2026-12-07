package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the stats scope/tabs + card drill-down what's-new demo.
 *
 * The scene redraws pieces of the Statistics screen out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the real scope/tab labels, the
 * real retention drill hint and card-detail labels the feature uses. The string
 * files are also checked for one-for-one en/hi key parity so the demo never
 * ships a missing translation.
 */
class WhatsNewStatsDrilldownDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/StatsDrilldownDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealStatsLabels() {
        val scene = source()
        // The full Statistics screen chrome and labels come from the real screen.
        assertTrue(
            "the top bar must use the real Statistics title",
            scene.contains("R.string.stats")
        )
        assertTrue(
            "the scope row must use the real all-papers label",
            scene.contains("R.string.stats_all_papers")
        )
        assertTrue(
            "the tab row must use the real Progress tab label",
            scene.contains("R.string.tab_progress")
        )
        assertTrue(
            "the tab row must use the real Retention tab label",
            scene.contains("R.string.tab_retention")
        )
        // The drill affordance and the detail sheet use the real feature strings.
        assertTrue(
            "the retention bars must use the real drill hint",
            scene.contains("R.string.stats_group_bar_hint")
        )
        assertTrue(
            "the detail sheet must use the real card-state label",
            scene.contains("R.string.stats_state")
        )
        assertTrue(
            "the detail sheet must use the real history label",
            scene.contains("R.string.stats_history")
        )
        assertTrue(
            "the detail sheet must offer the real Study action",
            scene.contains("R.string.stats_action_study")
        )
        assertTrue(
            "the detail sheet must offer the real Retest action",
            scene.contains("R.string.stats_action_retest")
        )
    }

    @Test
    fun theSceneDrillsDownAndEndsOnTheDetailSheet() {
        val scene = source()
        // The script starts on the Overview tab (the real default), then switches
        // to Progress, narrows scope, opens Retention, taps a category row, and
        // shows details.
        assertTrue(
            "the scene must start on the Overview tab",
            scene.contains("var tab by remember { mutableIntStateOf(TAB_OVERVIEW) }")
        )
        assertTrue("the script must switch to the Progress tab", scene.contains("tab = TAB_PROGRESS"))
        assertTrue("the scene must switch to the paper scope", scene.contains("scopePaperSelected = true"))
        assertTrue("the scene must open the Retention tab", scene.contains("tab = TAB_RETENTION"))
        assertTrue("the scene must open the detail sheet", scene.contains("showSheet = true"))
        assertTrue(
            "the scene must point at the scope chip target",
            scene.contains("TARGET_SCOPE_PAPER")
        )
        assertTrue(
            "the scene must point at the Retention tab target",
            scene.contains("TARGET_TAB_RETENTION")
        )
        assertTrue(
            "the scene must point at the category row target",
            scene.contains("TARGET_CATEGORY_ROW")
        )
        // The tab row lists all nine Statistics tabs.
        val tabs = listOf(
            "tab_overview", "tab_retention", "tab_workload", "tab_sessions",
            "tab_memory", "tab_cards", "tab_guessing", "tab_tests", "tab_progress"
        )
        tabs.forEach { tab ->
            assertTrue("the tab row must list $tab", scene.contains("R.string.$tab"))
        }
        // The tab row keeps its default divider, like the real screen.
        assertFalse(
            "the tab row must not drop its divider",
            scene.contains("divider = {}")
        )
        // The final frame is the explanatory frame: the detail sheet stays open
        // with the finger hidden.
        val finalFrame = scene.substringAfter("finalFrame = {").substringBefore("script = {")
        assertTrue("final frame must select the paper scope", finalFrame.contains("scopePaperSelected = true"))
        assertTrue("final frame must select the Retention tab", finalFrame.contains("tab = TAB_RETENTION"))
        assertTrue("final frame must show the detail sheet", finalFrame.contains("showSheet = true"))
        assertTrue("final frame must hide the finger", finalFrame.contains("finger.hide()"))
    }

    @Test
    fun theSceneAndItsSheetMatchTheRealScreen() {
        val scene = source()
        // The detail sheet carries the three lines the real sheet shows: the
        // fast stability and the two history summary lines.
        assertTrue(
            "the sheet must show the real fast-stability label",
            scene.contains("R.string.stats_stability_fast_label")
        )
        assertTrue(
            "the sheet must show the real again-rate summary line",
            scene.contains("R.string.stats_card_again_rate")
        )
        assertTrue(
            "the sheet must show the real mean-time summary line",
            scene.contains("R.string.stats_card_mean_time")
        )
        // The real sheet is a modal bottom sheet: no drag handle.
        assertFalse(
            "the sheet must not draw a drag handle",
            scene.contains("width(32.dp)") && scene.contains("height(4.dp)")
        )
        // The KPI tile keeps the real shape: no two-line cap, and the delta row.
        assertFalse(
            "the KPI tile must not cap its label at two lines",
            scene.contains("maxLines = 2")
        )
        // The Overview tab shows a real stats string, not the what's-new body.
        assertFalse(
            "the Overview preview must not re-use the what's-new card body",
            scene.contains("R.string.demo_stats_drilldown_body")
        )
        assertTrue(
            "the Overview preview must use a real stats string",
            scene.contains("R.string.stats_honest_headline_title")
        )
        // Height rule: the stage measures the scene's full content height, so an
        // inner scroll hands the fit everything and the whole scene shrinks.
        assertFalse(
            "the scene must not scroll an inner block",
            scene.contains("verticalScroll")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_stats_drilldown.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_stats_drilldown_hi.xml")
        val expected = setOf(
            "demo_stats_drilldown_title",
            "demo_stats_drilldown_body",
            "demo_stats_drilldown_demo_description",
            "demo_stats_drilldown_paper_name",
            "demo_stats_drilldown_category_strong",
            "demo_stats_drilldown_category_weak",
            "demo_stats_drilldown_category_mid",
            "demo_stats_drilldown_card_question"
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
