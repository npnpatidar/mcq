package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new dwell-clock pause/resume demo.
 *
 * The scene redraws Study's clock affordance with its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and string resources instead and anchor on stable markers: the real
 * clock strings the Study screen uses and the string keys the demo defines.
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
        assertTrue(scene.contains("R.string.r2_study_band_easy"))
        assertTrue(scene.contains("Icons.Default.Timer"))
        // The finger must target the clock control.
        assertTrue(scene.contains("demoTarget(targets, TARGET_CLOCK)"))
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
