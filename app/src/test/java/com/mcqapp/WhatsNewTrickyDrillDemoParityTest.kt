package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the tricky-cards drill what's-new demo scene.
 *
 * The scene redraws a leeches-only drill pass and its summary out of its own
 * composables, so nothing structural pins it to what actually ships. These read
 * the source instead and anchor on stable strings the real Study screen uses.
 * The string files are also checked for one-for-one en/hi key parity so the
 * demo never ships a missing translation.
 */
class WhatsNewTrickyDrillDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/TrickyDrillDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealTrickyDrillStrings() {
        val scene = source()
        // A leeches-only sitting on the whole paper is ScopeLabel.WholePaper, so
        // the real Study header renders NO scope line under the paper title
        // (StudyViewModel.kt:661-669, StudyScreen.kt:1126). The scene used to
        // draw the Test screen's "Tricky" type label there.
        assertTrue(
            "the header must show the sitting's paper title",
            scene.contains("R.string.demo_tricky_drill_paper_title")
        )
        assertFalse(
            "the whole-paper header must not draw a scope line",
            scene.contains("R.string.test_setup_type_tricky")
        )
        // The card is a leech: the real chip and the real "flagged as tricky"
        // notice both appear.
        assertTrue(
            "the leech chip must use the real 'keep missing this one' string",
            scene.contains("R.string.you_keep_missing_this_one")
        )
        // No leech notice anywhere: it belongs to the main flow's next card
        // after an Again lapse crosses the threshold, never to this correct
        // answer on an already-flagged drill card.
        assertFalse(
            "the scene must not draw the leech notice on the checked card",
            scene.contains("study_polish_leech_notice") || scene.contains("LeechNoticeBlock")
        )
        // The pass ends on the real session summary and the one-pass note.
        assertTrue(
            "the summary must use the real session-complete string",
            scene.contains("R.string.session_complete")
        )
        assertTrue(
            "the summary must use the real session-summary string",
            scene.contains("R.string.study_session_summary")
        )
        assertTrue(
            "the summary must use the real one-pass drill note",
            scene.contains("R.string.study_polish_drill_one_pass")
        )
    }

    @Test
    fun theSceneShowsMainStudyChrome() {
        val scene = source()
        // The initial screen is the main Study screen in tricky-drill context,
        // so it carries the real study chrome (not a disconnected snippet).
        assertTrue("top bar must show back", scene.contains("R.string.back"))
        assertTrue("top bar must show Done for now", scene.contains("R.string.done_for_now"))
        assertTrue("top bar must show bookmark action", scene.contains("R.string.bookmark_question"))
        assertTrue("top bar must show card actions", scene.contains("R.string.suspend_card_actions"))
        assertTrue(
            "stats row must show reviewed-this-session",
            scene.contains("R.string.reviewed_this_session")
        )
        assertTrue(
            "stats row must show the question clock",
            scene.contains("R.string.question_clock")
        )
        assertTrue(
            "stats row must show the clock state",
            scene.contains("R.string.r2_study_clock_state")
        )
        assertTrue("footer must use Check", scene.contains("R.string.check"))
        assertTrue("footer must use Next", scene.contains("R.string.next"))
        assertTrue(
            "result must use the real visible verdict string",
            scene.contains("R.string.correct")
        )
        assertFalse(
            "result must not use the short spoken verdict string",
            scene.contains("R.string.r2_study_verdict_correct")
        )
        assertTrue(
            "result must use the real next-in string",
            scene.contains("R.string.study_next_in")
        )
    }

    @Test
    fun theFooterAndResultCardMatchTheRealSimplifiedFlow() {
        val scene = source()
        // After Check, the last-chance Change grade sits beside Next.
        assertTrue(scene.contains("R.string.change_grade"))
        val changeGrade = scene.indexOf("R.string.change_grade")
        val next = scene.indexOf("R.string.next")
        assertTrue("Change grade must come before Next", changeGrade in 0 until next)
        // Check stays enabled with no selection, like the real button.
        assertFalse("Check must not be gated on a selection", scene.contains("enabled = hasSelection"))
        // The result card also shows the real "Answered in Xs — grade" line.
        assertTrue(
            "the result card must show the real answered-in line",
            scene.contains("R.string.answered_in_xs")
        )
        assertTrue(scene.contains("studyGradeLabelRes("))
    }

    @Test
    fun theCardDrawsStudysOptionRowsNotLetters() {
        val scene = source()
        // Study's shared marks in their 32 dp slot, never letters.
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("\"○\""))
        assertTrue(scene.contains("\"●\""))
        assertTrue(scene.contains("\"✓\""))
        assertFalse("a Study option row never prints a letter", scene.contains("text = \"\$key.\""))
        // A pick changes the mark only: the container stays surface until the reveal.
        assertTrue(scene.contains("checked && isCorrect -> MaterialTheme.colorScheme.primaryContainer"))
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
    }

    @Test
    fun theClockReadsLikeTheRealClock() {
        val scene = source()
        // m:ss from the real formatter, and the band from the real rule on that
        // reading: 18 s is the Good band, never the Easy band.
        assertTrue(scene.contains("Dwell.format(18L)"))
        assertFalse("the clock must not read 18s", scene.contains("\"18s\""))
        assertTrue("the band must come from the real rule", scene.contains("Study.dwellBand("))
        assertFalse(
            "the scene must not hardcode the Easy band label",
            scene.contains("stringResource(R.string.r2_study_band_easy)")
        )
    }

    @Test
    fun theSummaryCarriesTheTimeSplitAndBothActions() {
        val scene = source()
        // The real summary prints the time split and offers Study again / Done.
        assertTrue(scene.contains("R.string.session_time_split"))
        assertTrue(scene.contains("Dwell.format(40L)"))
        assertTrue(scene.contains("R.string.study_again"))
        assertTrue(scene.contains("R.string.done"))
        // Both bodies scroll through the kit viewport, bounded as the real
        // Study body and summary are; no inline scroll state remains.
        assertTrue(scene.contains("val bodyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains("val summaryScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(scroll)"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        // The scene says which study mode it draws.
        assertTrue(scene.contains("StudyViewModel.kt:701"))
        assertTrue(scene.contains("classic"))
    }

    @Test
    fun theSceneEndsOnTheOnePassSummary() {
        val scene = source()
        // The final frame is the explanatory frame: it must leave the summary
        // (with the one-pass note) visible and the finger hidden.
        assertTrue(
            "final frame must show the one-pass summary",
            scene.contains("showSummary = true")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
    }

    /**
     * The summary is the real one-pass summary in the real order: back-only
     * bar, counts, one-pass note, recall accuracy (100 for one remembered of
     * one reviewed), then the time split.
     */
    @Test
    fun theSummaryCarriesTheAccuracyLineAndTheBackBar() {
        val scene = source()
        val summary = scene.substringAfter("private fun TrickyDrillSummary(")
        assertTrue(
            "the summary must draw the back-only bar",
            scene.contains("private fun BackOnlyBar(") && summary.contains("BackOnlyBar()")
        )
        val note = summary.indexOf("R.string.study_polish_drill_one_pass")
        val accuracy = summary.indexOf("R.string.session_accuracy, 100")
        val split = summary.indexOf("R.string.session_time_split")
        assertTrue(
            "accuracy must follow the drill note and precede the time split",
            note >= 0 && accuracy > note && split > accuracy
        )
        assertTrue(
            "the one-card drill must report 100% recall",
            summary.contains("stringResource(R.string.session_accuracy, 100)")
        )
    }

    /**
     * The pre-check footer is the real Simplified shape (inert Guess row
     * above Check), the clock semantics live on the column as the real
     * header draws them, the next-in interval is computed for the named
     * leech card state, and the description strings no longer claim a
     * flagged-tricky notice after answering.
     */
    @Test
    fun theFooterClockAndIntervalMatchTheRealFlow() {
        val scene = source()
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
        assertTrue(scene.contains("Icons.Filled.Casino"))
        // The script scrolls to the tapped option before re-reading it.
        val scroll = scene.indexOf("scrollToTarget(targets, TARGET_OPTION_B)")
        val tap = scene.indexOf("targets.center(TARGET_OPTION_B)", scroll)
        assertTrue(
            "the script must scroll to the option before tapping it",
            scroll >= 0 && tap > scroll
        )
        // Clock semantics on the column; the icon itself carries none.
        val icon = scene.substringAfter("Icons.Default.Timer").take(200)
        assertTrue("the timer icon must carry no description", icon.contains("contentDescription = null"))
        assertTrue(
            "the column must carry the question-clock description",
            scene.contains("val clockContentDescription = stringResource(R.string.question_clock)") &&
                scene.contains("contentDescription = clockContentDescription")
        )
        assertTrue(
            "the column state must name the running clock and band",
            scene.contains("stringResource(R.string.clock_running)") &&
                scene.contains("stateDescription = clockStateDescription")
        )
        // Type drift: clock line labelMedium, question regular.
        val clockLine = scene.substringAfter("R.string.r2_study_clock_state").take(300)
        assertTrue(
            "the clock second line must wear labelMedium",
            clockLine.contains("MaterialTheme.typography.labelMedium")
        )
        val question = scene.substringAfter("demo_tricky_drill_card_question").take(220)
        assertFalse("the question must not be SemiBold", question.contains("FontWeight.SemiBold"))
        // The interval is computed for the named leech state, never invented.
        assertTrue(scene.contains("Study.previewDelays("))
        assertTrue(scene.contains("CardState(") && scene.contains("questionId = \"q-math-3\""))
        assertTrue(scene.contains("IntervalFormat.format(demoGoodDelayMs)"))
        assertFalse(
            "no invented interval string may remain",
            scene.contains("demo_tricky_drill_interval")
        )
        // The descriptions no longer teach the wrong-card notice.
        val en = File("src/main/res/values/strings_demo_tricky_drill.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_tricky_drill_hi.xml").readText()
        val enDescription = Regex("""<string name="demo_tricky_drill_demo_description">([^<]*)</string>""")
            .find(en)?.groupValues?.get(1).orEmpty()
        val hiDescription = Regex("""<string name="demo_tricky_drill_demo_description">([^<]*)</string>""")
            .find(hi)?.groupValues?.get(1).orEmpty()
        assertFalse("the English description must not claim the notice", enDescription.contains("flagged as tricky"))
        assertTrue("the English description must name the verdict", enDescription.contains("verdict is shown"))
        assertFalse("the Hindi description must not claim the notice", hiDescription.contains("चिह्नित किया गया"))
        assertTrue("the Hindi description must name the result", hiDescription.contains("नतीजा दिखता है"))
        assertFalse("en must not declare the removed interval string", en.contains("demo_tricky_drill_interval"))
        assertFalse("hi must not declare the removed interval string", hi.contains("demo_tricky_drill_interval"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_tricky_drill.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_tricky_drill_hi.xml")
        val expected = setOf(
            "demo_tricky_drill_title",
            "demo_tricky_drill_body",
            "demo_tricky_drill_demo_description",
            "demo_tricky_drill_paper_title",
            "demo_tricky_drill_card_question",
            "demo_tricky_drill_option_a",
            "demo_tricky_drill_option_b",
            "demo_tricky_drill_option_c",
            "demo_tricky_drill_option_d"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
