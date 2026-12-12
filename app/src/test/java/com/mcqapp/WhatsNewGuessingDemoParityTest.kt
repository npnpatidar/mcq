package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun theNextTapShowsTheRealAdvance() {
        val scene = demo()
        // The real Next writes the review and pulls the next card
        // (StudyViewModel.next()). The scene must answer the tap with the
        // same effect: the result card clears, the guess flag resets, the
        // footer flips back to the pre-reveal Guess + Check state, and the
        // reviewed tally grows.
        assertTrue(
            "the Next tap must clear the result state",
            scene.contains("selected = emptySet()") && scene.contains("revealed = false")
        )
        assertTrue(
            "the Next tap must reset the guess flag, like a fresh card",
            scene.contains("guessOn = false")
        )
        assertTrue(
            "the Next tap must grow the reviewed tally, like the real next()",
            scene.contains("reviewed = 1")
        )
        assertTrue(
            "the stats row must read the real tally string with its state",
            scene.contains("StudyHeaderChrome(reviewed = reviewed)") &&
                scene.contains("stringResource(R.string.reviewed_this_session, reviewed)")
        )
    }

    @Test
    fun theResultIntervalIsPlausibleForAnAgainCard() {
        val scene = demo()
        val hi = File("src/main/res/values-hi/strings_demo_guessing_hi.xml").readText()
        val en = File("src/main/res/values/strings_demo_guessing.xml").readText()
        // An Again card comes back in minutes, and the line is built from the
        // real resource, so the sample interval must be minutes-scale.
        assertTrue(
            "the next-in line must use the real Study resource",
            scene.contains("R.string.study_next_in")
        )
        val nextIn = scene.indexOf("R.string.study_next_in")
        val sample = scene.indexOf("R.string.demo_guessing_next_in_sample")
        assertTrue("the real label must be built from the demo interval", nextIn in 0 until sample)
        assertTrue("an Again interval is minutes-scale", en.contains(">10m<"))
        assertTrue("the Hindi interval must match", hi.contains(">10m<"))
    }

    @Test
    fun theGuessRowIconKeepsTheRealSize() {
        val scene = demo()
        // The real footer icon draws at the default 24 dp, so the icon call
        // carries no size modifier (StudyScreen.kt:885-890).
        assertTrue(scene.contains("Icons.Filled.Casino"))
        val casinoBlock = Regex("""Icon\(\s*Icons\.Filled\.Casino.*?\)""", RegexOption.DOT_MATCHES_ALL)
            .find(scene)?.value ?: ""
        assertTrue("the footer must draw the Casino icon", casinoBlock.isNotEmpty())
        assertFalse(
            "the Casino icon must keep Study's default size",
            casinoBlock.contains(".size(")
        )
    }

    @Test
    fun theClockBandMatchesTheShownReading() {
        val scene = demo()
        // The clock reads 0:08 and the band comes from the real rule: 8 s is
        // past the 6 s Easy cut, so the band is Good, never Easy.
        assertTrue("the band must come from Study's rule", scene.contains("Study.dwellBand("))
        assertTrue(scene.contains("studyDwellBandRes("))
        assertFalse(
            "the scene must not hardcode the Easy band label",
            scene.contains("stringResource(R.string.r2_study_band_easy)")
        )
        assertFalse(
            "the scene must not hardcode the Easy clock colour",
            scene.contains("val clockColor = clockColors.easy")
        )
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
            "demo_guessing_paper_title",
            "demo_guessing_question",
            "demo_guessing_opt_a",
            "demo_guessing_opt_b",
            "demo_guessing_opt_c",
            "demo_guessing_opt_d",
            "demo_guessing_next_in_sample"
        )
        assertTrue("missing required demo string keys: ${required - en}", en.containsAll(required))
    }

    /**
     * The option rows are Study's own rows (shared OptionMark in its 32 dp
     * slot, 48 dp minimum height, bodyLarge text, no line caps), the overflow
     * is named by the real card-actions string, the Guess row wears the real
     * default text styles, the question is uncapped, and the body is a
     * DemoScroll viewport the script scrolls before tapping each option.
     */
    @Test
    fun theOptionRowsGuessRowAndBodyMatchStudy() {
        val scene = demo()
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark(mark = mark"))
        assertTrue("option rows must keep Study's 48 dp minimum", scene.contains("heightIn(min = 48.dp)"))
        assertFalse("the old 44 dp row height must be gone", scene.contains("heightIn(min = 44.dp)"))
        assertFalse("the mark must not be a raw Text in a 28 dp slot", scene.contains("Modifier.width(28.dp)"))
        assertTrue(
            "the overflow must be named by the real card-actions string",
            scene.contains("contentDescription = stringResource(R.string.suspend_card_actions)")
        )
        // The Guess row: default styles only, as StudyScreen draws it.
        val guessRow = scene.substringAfter("R.string.guessing)").take(500)
        assertFalse("the guess title must not wear labelMedium", guessRow.contains("labelMedium"))
        assertFalse(
            "the guess subtitle must not be recoloured",
            guessRow.contains("colorScheme.onSurfaceVariant")
        )
        // The question carries no line cap: the real card scrolls uncapped.
        val question = scene.substringAfter("R.string.demo_guessing_question").take(220)
        assertFalse("the question must not be line-capped", question.contains("maxLines"))
        assertFalse("option text must not be line-capped", scene.contains("maxLines = 2"))
        // The scrolling body and the script's scroll-before-tap order.
        assertTrue(scene.contains("val bodyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(bodyScroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        for (target in listOf("TARGET_OPT_B", "TARGET_OPT_C")) {
            val scroll = scene.indexOf("scrollToTarget(targets, $target)")
            val tap = scene.indexOf("targets.center($target)", scroll)
            assertTrue(
                "the script must scroll to $target before tapping it",
                scroll >= 0 && tap > scroll
            )
        }
    }

    @Test
    fun demoCopyNamesTheGuessingBehaviour() {
        val en = File("src/main/res/values/strings_demo_guessing.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_guessing_hi.xml").readText()
        // The copy must explain the core behaviour: a right guess is marked Again.
        assertTrue(en.contains("marks it as Again"))
        assertTrue(en.contains("right guess"))
        assertTrue(en.contains("comes back sooner"))
        assertTrue(hi.contains("सही अनुमान"))
        // The Hindi copy names Check and Again in Hindi (जाँचें / फिर से), not
        // in Latin: the real Hindi resources are check=जाँचें, grade_again=फिर से.
        val hiBody = Regex("""<string name="demo_guessing_body">([^<]*)</string>""")
            .find(hi)?.groupValues?.get(1).orEmpty()
        assertTrue("the Hindi body must say जाँचें", hiBody.contains("जाँचें"))
        assertTrue("the Hindi body must say फिर से", hiBody.contains("फिर से"))
        assertFalse("the Hindi body must not leave Check in Latin", hiBody.contains("Check"))
        assertFalse("the Hindi body must not leave Again in Latin", hiBody.contains("Again"))
        val hiDescription = Regex("""<string name="demo_guessing_demo_description">([^<]*)</string>""")
            .find(hi)?.groupValues?.get(1).orEmpty()
        assertFalse("the Hindi description must not leave Again in Latin", hiDescription.contains("Again"))
    }
}
