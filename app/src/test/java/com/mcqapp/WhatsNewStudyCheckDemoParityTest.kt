package com.mcqapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the simplified Answer + Check what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real Study check flow, so these
 * read the source and pin the stable markers: the scene structure, the real
 * Check/Next strings it echoes, the real footer shape it draws, and the
 * demo-string keys in both locales.
 */
class WhatsNewStudyCheckDemoParityTest {

    private fun demoSource(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/StudyCheckDemo.kt").readText()

    private fun enStrings(): String =
        File("src/main/res/values/strings_demo_study_check.xml").readText()

    private fun hiStrings(): String =
        File("src/main/res/values-hi/strings_demo_study_check_hi.xml").readText()

    @Test
    fun sceneUsesTheRealCheckFlowMarkers() {
        val scene = demoSource()
        assertTrue("scene must define StudyCheckDemo", scene.contains("fun StudyCheckDemo("))
        assertTrue("scene must run through DemoLoop", scene.contains("DemoLoop("))
        assertTrue("scene must anchor targets with demoRoot", scene.contains(".demoRoot(targets)"))
        assertTrue(
            "scene must show the sample question via its string resource",
            scene.contains("R.string.demo_study_check_question")
        )
        assertTrue(
            "scene must use the real Check string",
            scene.contains("R.string.check")
        )
        assertTrue(
            "scene must use the real Next string",
            scene.contains("R.string.next")
        )
        assertTrue(
            "scene must show a correct verdict using the real string",
            scene.contains("R.string.correct")
        )
    }

    @Test
    fun sceneLooksLikeMainStudyScreen() {
        val scene = demoSource()
        // The demo must open on the main Study screen, not a popup/result-only card.
        assertTrue("scene must show the study top bar back action", scene.contains("R.string.back"))
        assertTrue("scene must show the Done for now action", scene.contains("R.string.done_for_now"))
        assertTrue("scene must show the bookmark control", scene.contains("R.string.bookmark_question"))
        assertTrue("scene must show session reviewed count", scene.contains("R.string.reviewed_this_session"))
        assertTrue("scene must show the paper title stand-in", scene.contains("R.string.demo_study_check_paper_title"))
        // The scope label under the title is the real Study header's own copy:
        // StudyScreen.kt:1126-1130 shows the paper title and a Study scope
        // label, and of_scope_whole ("Whole paper") is that label. Browse's
        // category-filter chip (all_categories) belongs to another screen.
        assertTrue(
            "scene must show the real Study scope label",
            scene.contains("R.string.of_scope_whole")
        )
        assertFalse(
            "the Study header must not carry Browse's category-filter chip",
            scene.contains("R.string.all_categories")
        )
        assertFalse(
            "the Study header must not retype a scope label as a demo string",
            scene.contains("R.string.demo_study_check_scope")
        )
    }

    @Test
    fun theFooterMatchesTheRealSimplifiedFooter() {
        val scene = demoSource()
        // Pre-reveal: the Guess row sits above Check, exactly as StudyScreen.kt:885 does.
        assertTrue(
            "the footer must draw the real Guess row before the reveal",
            scene.contains("R.string.guessing") && scene.contains("R.string.guessing_this_is_a_guess")
        )
        assertTrue("the Guess row must carry the Study Casino icon", scene.contains("Icons.Filled.Casino"))
        // Post-check: Change grade sits beside Next, like StagedResultActions.
        assertTrue(
            "the footer must offer Change grade beside Next",
            scene.contains("R.string.change_grade")
        )
        val changeGrade = scene.indexOf("R.string.change_grade")
        val next = scene.indexOf("R.string.next")
        assertTrue("Change grade must come before Next", changeGrade in 0 until next)
        // Check is enabled with no selection, like the real button.
        assertFalse("Check must not be gated on a selection", scene.contains("enabled = hasSelection"))
    }

    @Test
    fun theResultCardCarriesTheAnsweredInLineAndTheRealNextIn() {
        val scene = demoSource()
        // The real simplified result card prints "Answered in Xs — grade" above
        // the next-in line (StudyScreen.kt:986-994).
        assertTrue(
            "the result card must show the real answered-in line",
            scene.contains("R.string.answered_in_xs")
        )
        assertTrue(
            "the result card must show the grade label from Study",
            scene.contains("studyGradeLabelRes(")
        )
        assertTrue(
            "the next-in line must use the real resource",
            scene.contains("R.string.study_next_in")
        )
        val nextIn = scene.indexOf("R.string.study_next_in")
        val sample = scene.indexOf("R.string.demo_study_check_next_in_sample")
        assertTrue(
            "the real next-in label must be built from the demo interval string",
            nextIn in 0 until sample
        )
    }

    @Test
    fun theOptionRowsDrawStudyMarksNotLetters() {
        val scene = demoSource()
        // The shared mark vocabulary, never letters.
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("\"▢\""))
        assertTrue(scene.contains("\"▣\""))
        assertTrue(scene.contains("\"✓\""))
        assertFalse("a Study option row never prints a letter", scene.contains("text = \"\$key.\""))
        // A pick changes the mark only: the container stays surface until the reveal.
        assertTrue(
            "the unanswered row must keep the plain surface colour",
            scene.contains("checked && isCorrect -> MaterialTheme.colorScheme.primaryContainer")
        )
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        // The Test screen's multi-correct hint never appears on a Study card.
        assertFalse(
            "Study never draws the Test screen's select-all hint",
            scene.contains("R.string.multiple_correct_select_all_that_apply")
        )
    }

    @Test
    fun theClockReadsLikeTheRealClock() {
        val scene = demoSource()
        // m:ss from the real formatter, never "0s".
        assertTrue("the clock must be formatted by Dwell.format", scene.contains("Dwell.format("))
        assertFalse("the clock must not read \"0s\"", scene.contains("\"0s\""))
        // The description sits on the clock column, not on the icon.
        assertTrue(
            "the clock column must carry the content description",
            scene.contains("contentDescription = clockStateDescription")
        )
        assertTrue(
            "the timer icon itself must carry no description",
            scene.contains("contentDescription = null")
        )
    }

    @Test
    fun theNextTapShowsTheRealAdvance() {
        val scene = demoSource()
        // The real Next writes the review and pulls the next card
        // (StudyViewModel.next()). The scene must answer the tap with the
        // same effect: the result card clears, the footer flips back to the
        // pre-reveal Guess + Check state, and the reviewed tally grows.
        assertTrue(
            "the Next tap must clear the result state",
            scene.contains("selected = emptySet()") && scene.contains("checked = false")
        )
        assertTrue(
            "the Next tap must grow the reviewed tally, like the real next()",
            scene.contains("reviewed = 1")
        )
        assertTrue(
            "the stats row must read the real tally string with its state",
            scene.contains("SessionStatsRow(reviewed = reviewed)") &&
                scene.contains("stringResource(R.string.reviewed_this_session, reviewed)")
        )
        // The advance must be given time to read, in the scenes' 900-2000 ms band.
        assertTrue(
            "the frame after Next must stay long enough to read",
            Regex("""reviewed = 1\s*\n\s*delay\((\d+)\)""").find(scene)
                ?.groupValues?.get(1)?.toInt()?.let { it in 900..2000 } == true
        )
    }

    @Test
    fun demoStringKeysExistInBothLocales() {
        val en = enStrings()
        val hi = hiStrings()
        val required = listOf(
            "demo_study_check_title",
            "demo_study_check_body",
            "demo_study_check_demo_description",
            "demo_study_check_paper_title",
            "demo_study_check_question",
            "demo_study_check_option_a",
            "demo_study_check_option_b",
            "demo_study_check_option_c",
            "demo_study_check_option_d",
            "demo_study_check_next_in_sample"
        )
        required.forEach { key ->
            assertTrue("en strings must contain $key", en.contains("name=\"$key\""))
            assertTrue("hi strings must contain $key", hi.contains("name=\"$key\""))
        }
        // The sample string is the interval half only: the label is the real resource.
        assertTrue("the sample must hold an interval, not a full line", en.contains(">1 day<"))
        assertTrue("the Hindi sample must hold an interval, not a full line", hi.contains(">1 दिन<"))
        // The scope label moved to the real of_scope_whole copy, so the demo
        // string is gone in both locales. An unused demo string is a lint error.
        assertFalse("en must not declare the removed scope string", en.contains("demo_study_check_scope"))
        assertFalse("hi must not declare the removed scope string", hi.contains("demo_study_check_scope"))
    }
}