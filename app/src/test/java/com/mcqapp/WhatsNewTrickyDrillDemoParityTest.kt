package com.mcqapp

import org.junit.Assert.assertEquals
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
        // The drill is labelled as tricky, the same concept the real study/test
        // surfaces use for leech cards.
        assertTrue(
            "the drill scope must use the real tricky type string",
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
