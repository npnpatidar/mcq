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
        assertTrue(
            "the marked-tricky notice must use Study's real leech notice string",
            scene.contains("R.string.study_polish_leech_notice")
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
            "result must use the real verdict string",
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
        // No inner scroll roots: the scene reports its content height to the fit.
        assertFalse("the drill body must not scroll", scene.contains("verticalScroll"))
        assertFalse("the summary must not scroll", scene.contains("rememberScrollState"))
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
            "demo_tricky_drill_option_d",
            "demo_tricky_drill_interval"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
