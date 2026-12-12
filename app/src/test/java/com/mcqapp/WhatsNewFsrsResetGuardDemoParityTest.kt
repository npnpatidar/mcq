package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the FSRS reset guardrail what's-new demo scene
 * (id: fsrs_reset_guard).
 *
 * The scene redraws the FSRS restore-defaults confirmation out of its own
 * composables, so these anchor it to the real Settings strings and guardrails.
 * The string files are also checked for one-for-one en/hi key parity so the
 * demo never ships a missing translation.
 */
class WhatsNewFsrsResetGuardDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/FsrsResetGuardDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealFsrsResetGuardrailCopy() {
        val scene = source()
        // The confirmation is the real one from Settings: the Restore defaults
        // action/title and the warning that fitted FSRS weights are discarded.
        assertTrue("the scene must use the restore-defaults action", scene.contains("R.string.restore_defaults"))
        assertTrue(
            "the scene must show the FSRS reset confirmation warning",
            scene.contains("R.string.restore_fsrs_defaults_confirm")
        )
        assertTrue("the scene must show the cancel action", scene.contains("R.string.cancel"))
        // The scene sits in the real Study / FSRS settings area.
        assertTrue(
            "the scene must place the guardrail in the Study settings section",
            scene.contains("R.string.settings_section_study")
        )
        assertTrue(
            "the scene must show the FSRS optimization context",
            scene.contains("R.string.optimize_fsrs_parameters")
        )
        // The demo starts on the main Settings screen (not a lone dialog/fragment).
        assertTrue("the scene must show the main Settings screen title", scene.contains("R.string.settings"))
        assertTrue(
            "the scene must show the Settings top-bar back affordance",
            scene.contains("Icons.AutoMirrored.Filled.ArrowBack")
        )
    }

    @Test
    fun theSceneShowsGuardrailWithoutPerformingAReset() {
        val scene = source()
        // The demo explains the guardrail only; it must never perform the
        // destructive reset or trigger any real settings action.
        assertFalse("the scene must not call restoreFsrsDefaults", scene.contains("restoreFsrsDefaults("))
        assertFalse("the scene must not call resetSchedulerConfig", scene.contains("resetSchedulerConfig("))
        assertFalse("the scene must not call a ViewModel", scene.contains("ViewModel"))
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
    }

    @Test
    fun theSceneTeachesTheRealGateAndAReachableFit() {
        val scene = source()
        val normalized = scene.replace(Regex("\\s+"), " ")
        // The help line and the button's enabled state read the real gate.
        assertTrue(
            "the help line must pass the real MIN_REVIEWS gate",
            normalized.contains("R.string.optimize_fsrs_parameters_help, FsrsOptimizer.MIN_REVIEWS")
        )
        assertTrue(
            "the button must be enabled by the real gate",
            scene.contains("DEMO_REVIEW_COUNT >= FsrsOptimizer.MIN_REVIEWS")
        )
        // A fitted result the real screen can actually produce sits above the
        // gate; 120 review points from 45 cards is below it and unreachable.
        assertTrue(
            "the fitted result must sit above the gate",
            scene.contains("private const val DEMO_FIT_POINTS = 1240") &&
                scene.contains("private const val DEMO_FIT_CARDS = 180")
        )
        assertFalse(
            "the scene must not show a fit below the gate",
            normalized.contains("R.string.optimize_fsrs_done, 120, 45")
        )
        // Help text renders in full, like the real row.
        assertFalse(
            "the scene must not cut help text at two lines",
            scene.contains("maxLines = 2")
        )
        // The Study card carries the daily goal block, and the real controls are
        // drawn, not stand-ins.
        assertTrue(
            "the Study card must carry the daily goal block",
            scene.contains("R.string.daily_goal_title") &&
                scene.contains("R.string.daily_goal_count_label")
        )
        assertTrue(
            "the retention control must be the real Slider",
            scene.contains("Slider(")
        )
        assertTrue(
            "the ranking controls must be the real FilterChips",
            scene.contains("FilterChip(")
        )
        // Fixed stage: the settings list scrolls in its own DemoScroll region
        // under the top bar; the script scrolls the FSRS area into view.
        assertTrue(
            "the settings list must scroll in a DemoScroll viewport",
            scene.contains(".viewport(scroll)")
        )
        assertFalse(
            "the scene must not use a fixed-height clip viewport",
            scene.contains("SETTINGS_VIEWPORT") || scene.contains("clipToBounds()")
        )
        assertTrue(
            "the script must scroll the restore action into view first",
            scene.contains("scrollToTarget(targets, TARGET_RESTORE_DEFAULTS)")
        )
        // With correctness-only grading shown off, the real section draws the
        // Easy/Hard response-time cut rows at the domain defaults.
        assertTrue(
            "the Easy threshold row must be drawn",
            scene.contains("R.string.easy_answer_threshold")
        )
        assertTrue(
            "the Hard threshold row must be drawn",
            scene.contains("R.string.hard_answer_threshold")
        )
        assertTrue(
            "the thresholds help must be drawn",
            scene.contains("R.string.response_time_thresholds_help")
        )
        assertTrue(
            "the threshold values must be the domain defaults",
            scene.contains("SchedulerConfig().fastSeconds") &&
                scene.contains("SchedulerConfig().slowSeconds")
        )
        // No invented dividers, and the section help texts keep the real
        // default colour.
        val code = scene.replace(Regex("//[^\n]*"), " ")
        assertFalse(
            "the scene must not invent dividers",
            code.contains("HorizontalDivider")
        )
    }

    @Test
    fun theCopyDisclosesTheCollapsedStandIns() {
        val en = File("src/main/res/values/strings_demo_fsrs_reset_guard.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_fsrs_reset_guard_hi.xml").readText()
        assertTrue(en.contains("already open in the real Settings"))
        assertTrue(en.contains("shown shut to save space"))
        assertTrue(hi.contains("पहले से खुले होते हैं"))
        assertTrue(hi.contains("बंद दिखाए गए हैं"))
    }

    @Test
    fun theSceneEndsOnTheGuardrailDialog() {
        val scene = source()
        // The final frame is the explanatory frame: confirmation dialog open,
        // finger hidden, and no destructive action taken.
        assertTrue("final frame must open the confirmation dialog", scene.contains("dialogOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the script must target the restore-defaults action", scene.contains("TARGET_RESTORE_DEFAULTS"))
        assertTrue("the scene must register the restore-defaults target", scene.contains("demoTarget(targets, TARGET_RESTORE_DEFAULTS)"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_fsrs_reset_guard.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_fsrs_reset_guard_hi.xml")
        val expected = setOf(
            "demo_fsrs_reset_guard_title",
            "demo_fsrs_reset_guard_body",
            "demo_fsrs_reset_guard_demo_description"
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
