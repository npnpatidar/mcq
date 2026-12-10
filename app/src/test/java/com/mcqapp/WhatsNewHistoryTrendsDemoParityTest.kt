package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the History resume/weakest/hardest/trends what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real History screen, so these pin
 * it to the real section labels, the real row copy and the real clickable
 * semantics: trends, weakest categories that open a scoped Study, and hardest
 * questions that retest a mistakes pool (not the one exact question). Resource
 * key parity is checked so the en/hi pair stays 1:1.
 */
class WhatsNewHistoryTrendsDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/HistoryTrendsDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    /**
     * The scene's source with its line comments dropped. A comment that names
     * a resource draws nothing, so a "no such string" check that read comments
     * would fail on prose that only explains the rule.
     */
    private fun codeOnly(scene: String): String =
        scene.replace(Regex("//[^\n]*"), " ")

    @Test
    fun theSceneUsesTheRealHistorySectionsAndActions() {
        val scene = demo()
        assertTrue("history title must use the real history string", scene.contains("R.string.history"))
        assertTrue("trends section must use the real trends string", scene.contains("R.string.trends"))
        assertTrue(
            "weakest section must use the real weakest-categories string",
            scene.contains("R.string.weakest_categories")
        )
        assertTrue(
            "hardest section must use the real hardest-questions string",
            scene.contains("R.string.hardest_questions")
        )
        // The weakest row opens a scoped Study; the hardest row retests a mistakes pool.
        assertTrue(
            "weakest action must use the real study-weakest label",
            scene.contains("R.string.r2_res_study_weakest_category")
        )
        assertTrue(
            "hardest action must use the real retest-hardest label",
            scene.contains("R.string.r2_res_retest_hardest_question")
        )
    }

    @Test
    fun theScopedStudyCueReadsLikeTheRealStudyHeader() {
        val scene = codeOnly(demo())
        // The cue's Study screen carries the real header shape: the paper title
        // in the title slot and the scope label under it (StudyScreen.kt:1104-1140).
        // Study's top bar has no "Study" title, so the Library paper card's
        // action label (R.string.study, LibraryPaperCard.kt:305) never appears
        // on this frame.
        val cue = scene.substringAfter("private fun DestinationCue(")
        assertFalse(
            "the Study cue must not title the screen with the Library button label",
            cue.contains("R.string.study\"") || cue.contains("R.string.study)")
        )
        assertTrue(
            "the destination header title slot must hold the paper title",
            scene.contains("R.string.demo_history_trends_study_paper")
        )
        assertTrue(
            "the Study cue must carry the scoped category name as its scope label",
            scene.contains("R.string.demo_history_trends_study_scope")
        )
        // The scoped category the cue names is the weakest row's own category.
        assertTrue(
            "the scoped category must be the weakest row's category",
            scene.contains("R.string.demo_history_trends_weakest_category")
        )
        // No invented banner card: the cue is header + sample card, and the
        // sample card is a question from the weakest category, not the
        // hardest row's question.
        val studyCall = scene.substringAfter("HistoryPhase.STUDY ->")
            .substringBefore("HistoryPhase.MISTAKES")
        assertTrue(
            "the Study card must show a weakest-category question",
            studyCall.contains("R.string.demo_history_trends_study_card_question")
        )
        assertFalse(
            "the Study cue must not draw a banner card",
            studyCall.contains("secondaryContainer")
        )
    }

    @Test
    fun theRowsCarryTheRealRowCopy() {
        val scene = demo()
        // The trend's meta, attempts/best and delta lines are the real ones.
        assertTrue(
            "the trend meta must be built from the real family and type labels",
            scene.contains("familyLabel(ReportFamily.MOCK)") &&
                scene.contains("testTypeLabel(TestType.RANDOM)")
        )
        assertTrue(
            "the trend meta must carry the real pool plural and scope suffix",
            scene.contains("R.plurals.test_setup_pool_questions") &&
                scene.contains("R.string.stats_trend_scope_whole")
        )
        assertTrue(
            "the trend second line must be the real attempts/best line",
            scene.contains("R.string.history_trend_attempts_best")
        )
        assertTrue(
            "the trend delta must be the real history delta line",
            scene.contains("R.string.test_ux_history_delta_line")
        )
        assertTrue(
            "the trend percentages must come from the real formatter",
            scene.contains("formatPercent(72.0)")
        )
        // The weakest and hardest rows use the real row lines.
        assertTrue(
            "the weakest row must use the real mastery line",
            scene.contains("R.string.history_mastery_line")
        )
        assertTrue(
            "the hardest row must use the real wrong/skipped line",
            scene.contains("R.string.history_wrong_skipped_line")
        )
        // The attempt row uses the real family label, type label and correct count.
        assertTrue(
            "the attempt row must use the real family label",
            scene.contains("familyLabel(ReportFamily.PRACTICE)")
        )
        assertTrue(
            "the attempt row must name the fixed-panel type",
            scene.contains("R.string.report_type_fixed_panel")
        )
        assertTrue(
            "the attempt row must use the real correct line",
            scene.contains("R.string.history_correct_line")
        )
    }

    @Test
    fun theActionLabelsStaySemanticsNotVisibleText() {
        val scene = demo()
        // The real screen passes these two labels as onClickLabel, so they must
        // never be drawn as visible row text.
        assertTrue(
            "the weakest action must be a clickable action label",
            scene.contains("onClickLabel = studyLabel")
        )
        assertTrue(
            "the hardest action must be a clickable action label",
            scene.contains("onClickLabel = retestLabel")
        )
        val visibleText = Regex("""Text\(\s*text = stringResource\(R\.string\.r2_res_""").findAll(scene).count()
        assertEquals("no action label may be drawn as visible text", 0, visibleText)
        // The trend card has no tap: the real one is not clickable.
        val trendCard = scene.substringAfter("private fun TrendCardDemo(")
            .substringBefore("private fun WeakestRowDemo(")
        assertFalse(
            "the trend card must not be clickable",
            trendCard.contains("clickable(")
        )
    }

    @Test
    fun theChromeMatchesTheRealHistoryScreen() {
        val scene = demo()
        // The real bar is a TopAppBar: 48 dp icon buttons and a titleLarge title.
        assertTrue("must show back icon", scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue("must show stats icon", scene.contains("Icons.Default.QueryStats"))
        assertTrue(
            "the bar icons must hold the real 48 dp touch targets",
            scene.contains("Modifier.size(48.dp)")
        )
        assertTrue("the title must use titleLarge", scene.contains("MaterialTheme.typography.titleLarge"))
        assertTrue(
            "the stats action must be announced with the real label",
            scene.contains("contentDescription = stringResource(R.string.stats)")
        )
        // Section headers are titleSmall, as on the real screen.
        assertTrue(
            "section headers must use the real titleSmall style",
            scene.contains("MaterialTheme.typography.titleSmall")
        )
        assertFalse(
            "section headers must not use the old labelMedium style",
            scene.contains("style = MaterialTheme.typography.labelMedium")
        )
        // Real headers take the default colour, the real top bar has no
        // divider under it, and the list/card padding is the real 16 dp.
        val label = codeOnly(scene).substringAfter("private fun SectionLabel(")
            .substringBefore("private fun DestinationCue(")
        assertFalse(
            "section headers must not be tinted primary",
            label.contains("colorScheme.primary")
        )
        assertFalse(
            "the scene must not invent a divider under the top bar",
            codeOnly(scene).contains("HorizontalDivider")
        )
        assertTrue(
            "the list and cards must use the real 16 dp padding",
            scene.contains(".padding(16.dp)")
        )
    }

    @Test
    fun theAttemptDateIsFormattedPerLocaleAndCarriesRealSemantics() {
        val scene = codeOnly(demo())
        // The real row formats its instant with the configuration locale and
        // speaks the attempt title as its state description.
        assertTrue(
            "the attempt date must be formatted with SimpleDateFormat",
            scene.contains("SimpleDateFormat(")
        )
        assertTrue(
            "the attempt date must use the configuration locale",
            scene.contains("locales[0]")
        )
        assertFalse(
            "the scene must not draw a hard-coded date string",
            scene.contains("R.string.demo_history_trends_attempt_date")
        )
        assertTrue(
            "the attempt row must carry the real row semantics",
            scene.contains("stateDescription = attemptTitle")
        )
        // The trend meta wraps like the real row, with no two-line cap.
        val trend = scene.substringAfter("private fun TrendCardDemo(")
            .substringBefore("private fun WeakestRowDemo(")
        assertFalse(
            "the trend meta must not be capped at two lines",
            trend.contains("maxLines = 2")
        )
    }

    @Test
    fun theSceneScriptsResumeWeakestHardestAndAttemptTaps() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        assertTrue("final frame must show the scoped study cue", scene.contains("phase = HistoryPhase.STUDY"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // Every promised action is played: resume, weakest, hardest, attempt.
        assertTrue(scene.contains("demoTarget(targets, TARGET_RESUME)"))
        assertTrue("the script must tap Resume", scene.contains("phase = HistoryPhase.RESUMED"))
        assertTrue(
            "the unfinished card must be the real card",
            scene.contains("UnfinishedTestCard(")
        )
        // The finger lands on the weakest row.
        assertTrue(scene.contains("demoTarget(targets, TARGET_WEAKEST)"))
        // The hardest row and the attempt row are finger targets too.
        assertTrue(scene.contains("demoTarget(targets, TARGET_HARDEST)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_ATTEMPT)"))
        assertTrue("the script must open the mistakes retest", scene.contains("phase = HistoryPhase.MISTAKES"))
        assertTrue("the script must reopen the attempt result", scene.contains("phase = HistoryPhase.RESULTS"))
        // The result explains the scoped study.
        assertTrue(scene.contains("R.string.demo_history_trends_study_cue"))
        // The trend is marked, never tapped.
        assertTrue("trend must be a demo target", scene.contains("demoTarget(targets, TARGET_TREND)"))
        assertTrue("trend must be highlighted", scene.contains("trendHighlighted = true"))
        // The list scrolls in a DemoScroll viewport; the script scrolls each
        // acted-on row into view before the finger points at it.
        assertTrue("the list must use a DemoScroll viewport", scene.contains(".viewport(scroll)"))
        listOf("TARGET_RESUME", "TARGET_TREND", "TARGET_WEAKEST", "TARGET_HARDEST", "TARGET_ATTEMPT")
            .forEach { target ->
                assertTrue(
                    "the script must scroll $target into view first",
                    scene.contains("scrollToTarget(targets, $target)")
                )
            }
        // Shows the history/attempts list too.
        assertTrue("attempts section must use real attempts label", scene.contains("R.string.attempts"))
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_history_trends.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_history_trends_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_history_trends_title",
            "demo_history_trends_body",
            "demo_history_trends_demo_description",
            "demo_history_trends_trend_title",
            "demo_history_trends_weakest_category",
            "demo_history_trends_weakest_paper",
            "demo_history_trends_hardest_question",
            "demo_history_trends_attempt_title",
            "demo_history_trends_study_scope",
            "demo_history_trends_study_paper",
            "demo_history_trends_study_cue",
            "demo_history_trends_study_card_question",
            "demo_history_trends_resumed_line",
            "demo_history_trends_mistakes_line"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
        // The row copy that the real screen owns must not have a demo stand-in.
        val gone = setOf(
            "demo_history_trends_trend_meta",
            "demo_history_trends_trend_avg",
            "demo_history_trends_trend_delta",
            "demo_history_trends_trend_latest",
            "demo_history_trends_weakest_meta",
            "demo_history_trends_hardest_meta",
            "demo_history_trends_attempt_meta",
            "demo_history_trends_attempt_score"
        )
        assertTrue("demo stand-ins for real row copy must be gone: ${gone intersect en}", gone.none { it in en })
    }

    @Test
    fun demoCopyNamesResumeWeakestScopedStudyHardestMistakesPoolAndTrends() {
        val en = File("src/main/res/values/strings_demo_history_trends.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_history_trends_hi.xml").readText()
        // The copy must explain the core behaviours named in the task.
        assertTrue(en.contains("tap an attempt"))
        assertTrue(en.contains("trends"))
        assertTrue(en.contains("weakest categories"))
        assertTrue(en.contains("study just that category"))
        assertTrue(en.contains("mistakes pool"))
        assertTrue(en.contains("not that one exact question"))
        // The gated rows and the one-row-per-list cut are stated in the copy.
        assertTrue(en.contains("still exist"))
        assertTrue(en.contains("the demo shows one row of each"))
        assertTrue(hi.contains("अभी मौजूद हो"))
        assertTrue(hi.contains("एक-एक पंक्ति"))
        assertTrue(hi.contains("प्रयास"))
        assertTrue(hi.contains("रुझान"))
        assertTrue(hi.contains("सबसे कमज़ोर श्रेणियाँ"))
        assertTrue(hi.contains("सिर्फ उसी श्रेणी"))
        assertTrue(hi.contains("गलतियों के पूल"))
        assertTrue(hi.contains("वही एक सवाल नहीं"))
    }

    /**
     * The owner's animated-tap ruling: the finger is theatre and never
     * dispatches a touch, so every tap in the script must be answered by a
     * visible state change. A tap the scene does not answer is a defect — the
     * finger taps a control and nothing moves on screen.
     */
    @Test
    fun everyTapInTheScriptAnswersWithAStateChange() {
        val scene = demo()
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