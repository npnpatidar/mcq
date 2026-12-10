package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new dwell-clock pause/resume demo.
 *
 * The scene redraws Study's clock affordance with its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and string resources instead and anchor on stable markers: the real
 * clock strings the Study screen uses, the filled Timer icon it draws, the band
 * the real rule gives the readings the scene shows, and the string keys the
 * demo defines.
 */
class WhatsNewDwellPauseDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealClockAffordanceStrings() {
        val scene = source("DwellPauseDemo.kt")
        // The clock's action and state copy come from the real Study strings,
        // not demo-local literals, so the scene stays faithful to what ships.
        assertTrue(scene.contains("R.string.r2_study_pause"))
        assertTrue(scene.contains("R.string.r2_study_resume"))
        assertTrue(scene.contains("R.string.r2_study_clock_state"))
        assertTrue(scene.contains("R.string.r2_study_clock_state_paused"))
        assertTrue(scene.contains("R.string.clock_paused"))
        // The scene draws 8 s, 13 s and 18 s readings, and every one of them is
        // the Good band under the real rule (6 s Easy cut, 60 s Hard cut). The
        // scene used to label 8 s and 18 s as Easy, which the rule never gives.
        assertTrue(
            "the band must come from the real rule",
            scene.contains("Study.dwellBand(") && scene.contains("studyDwellBandRes(")
        )
        assertTrue(
            "the clock must use Study's filled Timer icon",
            scene.contains("Icons.Default.Timer")
        )
        assertFalse(
            "the clock must not draw Study's outlined Timer variant",
            scene.contains("Icons.Outlined.Timer")
        )
        // The finger must target the clock control.
        assertTrue(scene.contains("demoTarget(targets, TARGET_CLOCK)"))
        // The clock column carries the real semantics: the question-clock
        // description plus the running/paused state and band, exactly as
        // StudyScreen.kt:1305-1308 draws them.
        assertTrue(scene.contains("contentDescription = clockContentDescription"))
        assertTrue(scene.contains("stateDescription = clockStateDescription"))
        assertTrue(scene.contains("R.string.question_clock"))
        assertTrue(scene.contains("R.string.clock_running"))
        assertTrue(scene.contains("R.string.clock_paused"))
        assertFalse(
            "the old band-only state description must be gone",
            scene.contains("stateDescription = bandLabel")
        )
    }

    /**
     * The reading ticks while running and freezes on pause: a LaunchedEffect
     * ticker advances it one second at a time, and no script tap ever jumps
     * it to a new reading. The old teleport assignments (13 s, 18 s on tap)
     * are gone.
     */
    @Test
    fun theClockTicksWhileRunningAndFreezesOnPause() {
        val scene = source("DwellPauseDemo.kt")
        assertTrue(
            "the reading must be driven by a ticker keyed on running",
            scene.contains("LaunchedEffect(running)") && scene.contains("clockSeconds += 1")
        )
        assertTrue(
            "the ticker must tick once a second",
            scene.contains("delay(1000)")
        )
        assertFalse("no tap may teleport the reading to 13 s", scene.contains("clockSeconds = 13L"))
        assertFalse("no tap may teleport the reading to 18 s", scene.contains("clockSeconds = 18L"))
        // The band is read at the default cuts, and the scene says so.
        assertTrue(
            "the KDoc must state the default cuts",
            scene.contains("default cuts (6 s / 60 s")
        )
    }

    @Test
    fun theCardDrawsStudysOwnCopy() {
        val scene = source("DwellPauseDemo.kt")
        // The Test session screen's multi-correct hint never appears on a Study
        // card; Study shows no such line.
        assertFalse(
            "Study never draws the Test screen's select-all hint",
            scene.contains("R.string.multiple_correct_select_all_that_apply")
        )
        // Study's shared option marks in the 32 dp slot with bodyLarge text.
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        // Study always keeps a footer below the card.
        assertTrue("the card must carry Study's Check footer", scene.contains("R.string.check"))
        // The Simplified footer carries its inert Guess row above Check.
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
        assertTrue(scene.contains("Icons.Filled.Casino"))
        assertTrue(scene.contains("Switch("))
        // The card body scrolls through the kit viewport.
        assertTrue(scene.contains("val bodyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(bodyScroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
    }

    @Test
    fun theClockReadsFromTheRealFormatter() {
        val scene = source("DwellPauseDemo.kt")
        assertTrue("the clock must be formatted by Dwell.format", scene.contains("Dwell.format("))
        assertFalse("the readings must not be literals", scene.contains("\"0:08\""))
        assertFalse("the readings must not be literals", scene.contains("\"0:18\""))
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("DwellPauseDemo.kt")
        assertTrue(scene.contains("internal fun DwellPauseDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_dwell_pause.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_dwell_pause_hi.xml")
        val expected = setOf(
            "demo_dwell_pause_title",
            "demo_dwell_pause_body",
            "demo_dwell_pause_demo_description",
            "demo_dwell_pause_paper_title",
            "demo_dwell_pause_card_question",
            "demo_dwell_pause_option_a",
            "demo_dwell_pause_option_b",
            "demo_dwell_pause_option_c",
            "demo_dwell_pause_option_d"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}