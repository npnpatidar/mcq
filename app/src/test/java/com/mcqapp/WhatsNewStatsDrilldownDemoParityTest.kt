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
        // The real sheet is a modal bottom sheet with its default drag handle.
        assertTrue(
            "the sheet must draw the modal drag handle",
            scene.contains("width = 32.dp") && scene.contains("height = 4.dp")
        )
        // The sheet body scrolls in its own viewport, like the real sheet.
        assertTrue(
            "the sheet body must scroll in a DemoScroll viewport",
            scene.contains(".viewport(scroll)")
        )
        assertTrue(
            "the one drawn review must be captioned as such",
            scene.contains("R.string.demo_stats_drilldown_one_review_shown")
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
        // The Overview preview is the real headline whole, with today's card.
        val overview = scene.substringAfter("private fun OverviewPreview(")
            .substringBefore("private fun RetentionPreview(")
        assertTrue(
            "the Overview headline value must be titleMedium",
            overview.contains("MaterialTheme.typography.titleMedium")
        )
        assertTrue(
            "the Overview headline must carry gap, reviews and help lines",
            overview.contains("R.string.stats_honest_headline_gap") &&
                overview.contains("R.string.stats_honest_headline_reviews") &&
                overview.contains("R.string.stats_honest_headline_help")
        )
        assertTrue(
            "the Overview preview must show today's numbers",
            overview.contains("R.string.period_today")
        )
        // Fixed stage: each list scrolls in its own DemoScroll viewport and
        // the script scrolls the acted-on part into view before tapping.
        assertTrue(
            "the tab contents must scroll in DemoScroll viewports",
            scene.contains(".viewport(scroll)")
        )
        assertTrue(
            "the script must scroll the category row into view first",
            scene.contains("scrollToTarget(targets, TARGET_CATEGORY_ROW)")
        )
        // The scoped retention subtitle is the group help, not the
        // across-every-paper help the all-papers slice uses.
        assertTrue(
            "the scoped card must use the by-group subtitle",
            scene.contains("R.string.stats_by_group_help")
        )
        assertFalse(
            "the scoped card must not use the across-every-paper subtitle",
            scene.contains("stats_by_category_all_help")
        )
        // Trend and calibration cards sit above the category card, in order.
        val trendIndex = scene.indexOf("R.string.stats_retention_trend")
        val calibrationIndex = scene.indexOf("R.string.stats_calibration,")
        val categoryIndex = scene.indexOf("R.string.stats_by_category_all")
        assertTrue(
            "Retention must open on trend, then calibration, then categories",
            trendIndex in 0 until calibrationIndex && calibrationIndex < categoryIndex
        )
        // Study/Retest actions are drawn only on the targeted row, as buttons.
        assertTrue(
            "the row actions must be gated on the targeted row",
            scene.contains("if (showActions)")
        )
        assertTrue(
            "the row actions must carry the real spoken labels",
            scene.contains("R.string.stats_action_study_these_a11y")
        )
        assertFalse(
            "the weak row must not carry an invented highlight wash",
            scene.contains("primaryContainer.copy")
        )
        // Formats match the real helpers.
        assertTrue(
            "retention values must use the real percent formatter",
            scene.contains("formatPct(retention)")
        )
        assertTrue(
            "mean time must use the real seconds formatter",
            scene.contains("formatSeconds(9.2)")
        )
        assertFalse(
            "mean time must not invent a decimal-seconds format",
            scene.contains("\"9.2s\"")
        )
        assertFalse(
            "the Overview value must not hard-code its percent",
            scene.contains("\"71%\"")
        )
        // The Again KPI carries its delta against the previous window, from
        // this demo's own localised format — never a hard-coded literal.
        assertTrue(
            "the Again tile must carry its delta from the demo string",
            scene.contains("delta = stringResource(R.string.demo_stats_drilldown_again_delta, \"+2\")")
        )
        assertFalse(
            "the Again delta must not be hard-coded English",
            scene.contains("\"+2 pts\"")
        )
        // The tab row is scrolled to Progress before the finger is shown.
        val scrollIndex = scene.indexOf("tabScroll.animateScrollTo(Int.MAX_VALUE)")
        val fingerIndex = scene.indexOf("targets.center(TARGET_TAB_PROGRESS)")
        assertTrue(
            "the tab row must scroll to Progress before the finger points at it",
            scrollIndex in 1 until fingerIndex
        )
    }

    /**
     * The Again delta mirrors the real Progress tab's signed-points format.
     *
     * The real Again delta (ProgressSection.kt, `signedPoints` on
     * `againRateDelta`) is a hard-coded Kotlin template — `"+N pts"` — with
     * no string resource behind it. The only localised points resource,
     * `stats_honest_headline_points`, renders "+2 points" in English, which
     * would change the drawn text, so the demo carries its own format key
     * (`demo_stats_drilldown_again_delta`, declared only in this demo's two
     * files). Its Hindi template must stay byte-for-byte the real localised
     * points template, and its English template must keep the real Again
     * template's " pts" suffix, so rendering "+2" draws exactly "+2 pts" in
     * English and "+2 अंक" in Hindi instead of mixing English into Hindi.
     */
    @Test
    fun theAgainDeltaMatchesTheRealSignedPointsFormat() {
        fun stringValue(path: String, name: String): String? =
            Regex("""name="$name">([^<]*)<""").find(File(path).readText())?.groupValues?.get(1)

        val demoEn = stringValue(
            "src/main/res/values/strings_demo_stats_drilldown.xml",
            "demo_stats_drilldown_again_delta"
        )
        val demoHi = stringValue(
            "src/main/res/values-hi/strings_demo_stats_drilldown_hi.xml",
            "demo_stats_drilldown_again_delta"
        )
        // English: the real Again template's suffix, pinned against its source.
        val progress = File(
            "src/main/java/com/mcqapp/ui/stats/sections/ProgressSection.kt"
        ).readText()
        assertTrue(
            "the real Again delta must keep its hard-coded pts template",
            progress.contains("roundToInt()} pts\"")
        )
        assertEquals(
            "the English demo delta must mirror the real signedPoints template",
            "%1\$s pts",
            demoEn
        )
        assertEquals(
            "rendering the English demo delta must draw the unchanged text",
            "+2 pts",
            demoEn?.replace("%1\$s", "+2")
        )
        // Hindi: byte-for-byte the real localised points template.
        assertEquals(
            "the Hindi demo delta must match the real localised points copy",
            stringValue(
                "src/main/res/values-hi/strings_stats_honesty_hi.xml",
                "stats_honest_headline_points"
            ),
            demoHi
        )
        assertEquals(
            "rendering the Hindi demo delta must draw the localised text",
            "+2 अंक",
            demoHi?.replace("%1\$s", "+2")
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
            "demo_stats_drilldown_card_question",
            "demo_stats_drilldown_one_review_shown",
            "demo_stats_drilldown_again_delta"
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
