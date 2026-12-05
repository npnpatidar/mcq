package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the "I'm guessing" what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real Study screen, so these pin it
 * to the real strings and states that make the feature: the pre-reveal guessing
 * toggle, Check, and the guessed-right result that is marked Again. Resource
 * key parity is checked so the en/hi pair stays 1:1.
 */
class WhatsNewGuessingDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/GuessingDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealGuessingAndResultStrings() {
        val scene = demo()
        // The toggle and its explanation come from Study, not demo-only copy.
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
        // The action and the outcome are the real Study strings.
        assertTrue(scene.contains("R.string.check"))
        assertTrue(scene.contains("R.string.correct"))
        assertTrue(
            "a right guess must show the real 'marked Again' result",
            scene.contains("R.string.guessed_right_marked_again")
        )
    }

    @Test
    fun theSceneScriptsTheToggleSelectionAndCheck() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        assertTrue("final frame must show the result state", scene.contains("finalFrame"))
        assertTrue("final frame must end with the finger hidden", scene.contains("finger.hide()"))
        // The finger must land on the toggle and the Check button.
        assertTrue(scene.contains("demoTarget(targets, TARGET_TOGGLE)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_CHECK)"))
        // Correct options for q-sci-1 are B and C.
        assertTrue(scene.contains("TARGET_OPT_B"))
        assertTrue(scene.contains("TARGET_OPT_C"))
        assertTrue(scene.contains("setOf(\"b\", \"c\")"))
    }

    @Test
    fun theSceneShowsTheMainStudyScreenChrome() {
        val scene = demo()
        // The demo starts on the main Study screen, not a popup-first view.
        assertTrue(scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue(scene.contains("Icons.Default.MoreVert"))
        assertTrue(scene.contains("Icons.Default.BookmarkBorder"))
        assertTrue(scene.contains("Icons.Default.Timer"))
        assertTrue(scene.contains("R.string.done_for_now"))
        assertTrue(scene.contains("R.string.reviewed_this_session"))
        assertTrue(scene.contains("R.string.r2_study_clock_state"))
        assertTrue(scene.contains("R.string.demo_guessing_paper_title"))
        // Post-check footer keeps the real simplified actions visible.
        assertTrue(scene.contains("R.string.change_grade"))
        assertTrue(scene.contains("R.string.next"))
    }

    @Test
    fun theSceneUsesTheRealSampleQuestion() {
        val scene = demo()
        assertTrue(scene.contains("R.string.demo_guessing_question"))
        assertTrue(scene.contains("R.string.demo_guessing_opt_a"))
        assertTrue(scene.contains("R.string.demo_guessing_opt_b"))
        assertTrue(scene.contains("R.string.demo_guessing_opt_c"))
        assertTrue(scene.contains("R.string.demo_guessing_opt_d"))
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_guessing.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_guessing_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_guessing_title",
            "demo_guessing_body",
            "demo_guessing_demo_description",
            "demo_guessing_question",
            "demo_guessing_opt_a",
            "demo_guessing_opt_b",
            "demo_guessing_opt_c",
            "demo_guessing_opt_d"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
    }

    @Test
    fun demoCopyNamesTheGuessingBehaviour() {
        val en = File("src/main/res/values/strings_demo_guessing.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_guessing_hi.xml").readText()
        // The copy must explain the core behaviour: a right guess is marked Again.
        assertTrue(en.contains("marks it as Again"))
        assertTrue(en.contains("right guess"))
        assertTrue(en.contains("comes back sooner"))
        assertTrue(hi.contains("Again"))
        assertTrue(hi.contains("सही अनुमान"))
    }
}
