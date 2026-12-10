package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the test-setup what's-new demo.
 *
 * The scene redraws the test setup sheet out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real setup sheet uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewTestSetupDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealTestSetupLabels() {
        val scene = source("TestSetupDemo.kt")
        // The real setup sheet uses these labels for its title, type, count and options.
        assertTrue(
            "the scene must use the real Start a test title",
            scene.contains("R.string.test_setup_title")
        )
        assertTrue(
            "the scene must use the real Test type label",
            scene.contains("R.string.test_setup_type")
        )
        assertTrue(
            "the scene must use the real Random type label",
            scene.contains("R.string.test_setup_type_random")
        )
        assertTrue(
            "the scene must use the real Start a test sheet's chips",
            scene.contains("groupedTestTypes().mocks.forEach") &&
                scene.contains("testTypeLabelRes(candidate)")
        )
        assertTrue(
            "the scene must use the real Length label",
            scene.contains("R.string.test_setup_length")
        )
        assertTrue(
            "the scene must use the real Time label",
            scene.contains("R.string.test_setup_time")
        )
        assertTrue(
            "the scene must use the real Minutes label",
            scene.contains("R.string.test_setup_minutes")
        )
        assertTrue(
            "the scene must use the real Start action",
            scene.contains("R.string.test_setup_start")
        )
    }

    @Test
    fun theSheetHeaderMatchesTheRealSheet() {
        val scene = source("TestSetupDemo.kt")
        // The real sheet is a ModalBottomSheet whose top is the title and the
        // paper name, with no back affordance (TestSetupSheet.kt:767-781);
        // Library screens draw no back arrow anywhere. The scene's sheet
        // header is the same, so the demo cannot show a control the sheet
        // does not have. The guard is read over the sheet header alone: the
        // TEST pane that Start opens draws the real test screen, whose own
        // top bar does carry a back arrow (TestSessionScreen.kt:472), and
        // that frame is pinned separately below.
        val sheetHeader = scene.substringAfter("SetupScreen(").substringBefore("when (pane)")
        assertTrue(
            "the sheet header must carry the real title",
            scene.contains("R.string.test_setup_title")
        )
        assertFalse(
            "the sheet header must not draw a back arrow",
            sheetHeader.contains("ArrowBack")
        )
        assertFalse(
            "the sheet header must not draw any icon",
            sheetHeader.contains("imageVector =")
        )
    }

    /**
     * Round 9: the Start tap must play its real effect. The real action
     * begins the run on the test screen, so the scene opens that screen's
     * frame instead of leaving the tap unanswered.
     */
    @Test
    fun theStartTapOpensTheRealTestScreen() {
        val scene = source("TestSetupDemo.kt")
        // The script: the Start tap is answered with the test screen's frame.
        assertTrue(
            "the Start tap must open the test screen",
            scene.indexOf("pane = SetupPane.TEST") >
                scene.indexOf("finger.moveTo(targets.center(TARGET_START))")
        )
        // The frame is the real test screen: its top bar, its question header,
        // its options and its bottom row.
        assertTrue(
            "the test frame must draw the real back arrow",
            scene.contains("Icons.AutoMirrored.Filled.ArrowBack")
        )
        assertTrue(
            "the test frame must draw the real Save & exit action",
            scene.contains("R.string.test_ux_save_and_exit")
        )
        assertTrue(
            "the test frame must draw the real countdown readout",
            scene.contains("R.string.l_02d_02d") && scene.contains("Icons.Default.Timer")
        )
        assertTrue(
            "the test frame must draw the real flag and bookmark toggles",
            scene.contains("R.string.flag_question") &&
                scene.contains("R.string.bookmark_question")
        )
        assertTrue(
            "the test frame must draw the real question header",
            scene.contains("R.string.question_progress_text")
        )
        // The bottom row's middle slot is exclusive (TestSessionScreen.kt:
        // 1022-1050): this run is non-strict, so the answered-progress button
        // shows alone and the position text of the strict/jump branches must
        // never be drawn beside it.
        assertTrue(
            "the test frame must draw the real bottom row",
            scene.contains("R.string.previous") &&
                scene.contains("R.string.answered_progress_text") &&
                scene.contains("R.string.next")
        )
        assertFalse(
            "the non-strict bottom row must not also draw the position text",
            scene.contains("R.string.position_progress_text")
        )
        // The parked frame stays on the sheet, ready to start.
        assertTrue(
            "the final frame must park the pane on the conditions half",
            scene.contains("pane = SetupPane.CONDITIONS")
        )
    }

    @Test
    fun theLengthControlMatchesTheRealSheet() {
        val scene = source("TestSetupDemo.kt")
        // The real control is the sheet's slider over its own presets. The
        // invented "10" chip offered a length the app cannot select.
        assertTrue(
            "the length control must be driven by the real TestPlan presets",
            scene.contains("TestPlan.PRESETS.forEach")
        )
        assertTrue(
            "the length control must draw the real slider",
            scene.contains("Slider(")
        )
        assertTrue(
            "the slider must run over the sheet's selectable lengths",
            scene.contains("TestPlan.LENGTHS.indexOf(count)")
        )
        assertFalse(
            "the scene must not offer the invented 10-question length",
            scene.contains("""Text("10")""") || scene.contains("""count == 10""")
        )
        // A preset is a real demo target, so the finger picks a real length.
        assertTrue(
            "a real length preset must be a demo target",
            scene.contains("demoTarget(targets, TARGET_COUNT_PRESET)")
        )
    }

    @Test
    fun thePracticeRowIsEmptyOnEntry() {
        val scene = source("TestSetupDemo.kt")
        // The real practice row shows no chip unless the practice types are
        // expanded or one of them is the selected type.
        assertFalse(
            "the practice row must not show an unselected Mistakes chip",
            scene.contains("FilterChip(\n                    selected = false")
        )
        assertTrue(
            "the scene must keep the practice group label and its More action",
            scene.contains("R.string.test_ux_group_practice") &&
                scene.contains("R.string.test_ux_practice_more")
        )
    }

    @Test
    fun theConditionsPreviewAndActionsMatchTheRealSheet() {
        val scene = source("TestSetupDemo.kt")
        // The five condition lines come from the real sheet's own helper.
        assertTrue(
            "the conditions must come from the real examConditionLines helper",
            scene.contains("examConditionLines(")
        )
        assertTrue(
            "the scene must render every line the helper returns",
            scene.contains(".forEach { line ->")
        )
        assertTrue(
            "the sheet title must use the real conditions title",
            scene.contains("R.string.test_ux_conditions_title")
        )
        // The preview sentence: type · count · minutes · comparability.
        assertTrue(
            "the preview sentence must use the real count plural",
            scene.contains("R.plurals.test_setup_count_label")
        )
        assertTrue(
            "the preview sentence must use the real minutes label",
            scene.contains("R.string.test_setup_minutes_label")
        )
        assertTrue(
            "the preview sentence must name the comparability",
            scene.contains("R.string.test_preview_comparable")
        )
        // The two actions the real sheet shows at the bottom, in order.
        assertTrue(
            "Start must come before Cancel in the sheet",
            scene.indexOf("demoTarget(targets, TARGET_START)") <
                scene.indexOf("R.string.cancel")
        )
        assertTrue(
            "the sheet must offer the settings link",
            scene.contains("R.string.test_ux_condition_settings")
        )
    }

    @Test
    fun theTitleUsesTheRealTitleMediumStyle() {
        val scene = source("TestSetupDemo.kt")
        // The real sheet's title is titleMedium, not titleLarge with a weight.
        // Matched on the call and its style argument, not on a fixed source
        // indentation: the header no longer nests inside a Row, so the title
        // sits one level out and indentation is not a contract.
        assertTrue(
            "the title must use titleMedium",
            Regex(
                "stringResource\\(R\\.string\\.test_setup_title\\),\\s*" +
                    "style = MaterialTheme\\.typography\\.titleMedium"
            ).containsMatchIn(scene)
        )
        assertFalse(
            "the title must not stay titleLarge with a SemiBold weight",
            scene.contains("MaterialTheme.typography.titleLarge") ||
                scene.contains("FontWeight.SemiBold")
        )
    }

    @Test
    fun theSceneTargetsStartAndDeclaresAFinalFrame() {
        val scene = source("TestSetupDemo.kt")
        assertTrue(
            "Start must be a demo target",
            scene.contains("demoTarget(targets, TARGET_START)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
        assertTrue(
            "the script must play the choices half first",
            scene.contains("pane = SetupPane.CHOICES")
        )
        assertTrue(
            "the script must then play the conditions half",
            scene.contains("pane = SetupPane.CONDITIONS")
        )
    }

    /**
     * TS-1/TS-2/TS-4: the chip selection, the run clock and the question
     * header must be the real screen's combinations, not source-text
     * coincidences. The old scene lit Blueprint beside Balanced, hardcoded
     * a 50:00 clock against its own 25-minute start, and dropped the header's
     * marks and dwell time; each pin here fails on that scene.
     */
    @Test
    fun theTypeSelectionClockAndHeaderAreRealCombinations() {
        val scene = source("TestSetupDemo.kt")
        // Exactly one chip lit: the selected type compared to the candidate,
        // as the real sheet does (TestSetupSheet.kt:799). The old boolean
        // expression lit Blueprint together with Balanced.
        assertTrue(
            "a chip must be selected exactly when it is the selected type",
            scene.contains("selected = selectedType == candidate")
        )
        assertFalse(
            "the old two-chips-lit boolean selection must not return",
            scene.contains("randomSelected == (candidate == TestType.RANDOM)")
        )
        assertTrue(
            "the scene must track the selected TestType, not a boolean",
            scene.contains("var selectedType by remember") &&
                scene.contains("mutableStateOf(TestType.RANDOM)")
        )
        // The help line resolves per selected type, Blueprint included.
        assertTrue(
            "the help line must resolve per selected type",
            scene.contains("TestType.BLUEPRINT -> R.string.test_setup_type_blueprint_help")
        )
        // The run clock is the setup's minutes, passed into the test frame.
        assertTrue(
            "the test frame must be told the start minutes",
            scene.contains("TestRunFrame(count, minutesForStart)") &&
                scene.contains("R.string.l_02d_02d).format(minutes, 0)")
        )
        assertFalse(
            "the clock must not hardcode 50:00 against a 25-minute start",
            scene.contains("format(50, 0)")
        )
        // The question header composes progress · marks · dwell here with
        // the real screen's own helper.
        assertTrue(
            "the header must compose the full progress label",
            scene.contains("questionProgressLabel(") &&
                scene.contains("R.string.marks_one") &&
                scene.contains("R.string.dwell_here")
        )
    }

    /**
     * TS-5/TS-6/TS-7/TS-8: the sheet scrolls like the real one, the minutes
     * are typed digit by digit, "Practice more" is the real toggle button,
     * and the sheet padding is the real 24dp.
     */
    @Test
    fun theSheetScrollsTypesProgressivelyAndPadsLikeTheRealOne() {
        val scene = source("TestSetupDemo.kt")
        // Both sheet halves draw in the height-bounded scroll viewport.
        assertEquals(
            "both sheet halves must scroll in the DemoScroll viewport",
            2,
            Regex("""\.viewport\(sheetScroll\)""").findAll(scene).count()
        )
        // The finger scrolls to each below-fold target before re-reading it.
        listOf("TARGET_COUNT_PRESET", "TARGET_MINUTES", "TARGET_START").forEach { target ->
            assertTrue(
                "the script must scroll to $target before tapping it",
                scene.contains("sheetScroll.scrollToTarget(targets, $target)")
            )
        }
        // The minutes field is typed progressively, digit by digit.
        val firstDigit = scene.indexOf("minutesOverride = \"2\"")
        val fullValue = scene.indexOf("minutesOverride = \"25\"")
        assertTrue(
            "the minutes must be typed progressively, not replaced by magic",
            firstDigit > 0 && fullValue > firstDigit
        )
        // "Practice more" is a TextButton, the real toggle.
        assertTrue(
            "Practice more must be a TextButton",
            scene.contains("TextButton(onClick = {}) {\n                            Text(stringResource(R.string.test_ux_practice_more))")
        )
        // The sheet's own horizontal padding.
        assertTrue(
            "the sheet must use the real 24dp horizontal padding",
            scene.contains(".padding(horizontal = 24.dp, vertical = 8.dp)")
        )
        assertFalse(
            "the sheet must not keep the old 14dp padding",
            scene.contains(".padding(horizontal = 14.dp")
        )
        // The canonical demo paper: 120-question pool, -0.25 negative marking,
        // shared with the other Library demos' General Science card.
        assertTrue(
            "the demo paper must be the canonical 120 / -0.25 spec",
            scene.contains("private const val POOL_QUESTIONS = 120") &&
                scene.contains("private const val NEGATIVE_MARKING = 0.25")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_test_setup.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_test_setup_hi.xml")
        assertEquals("en/hi demo_test_setup key sets must match", en, hi)
        assertTrue("expected demo_test_setup title", en.contains("demo_test_setup_title"))
        assertTrue("expected demo_test_setup body", en.contains("demo_test_setup_body"))
        assertTrue(
            "expected demo_test_setup description",
            en.contains("demo_test_setup_demo_description")
        )
        assertTrue(
            "expected demo_test_setup paper name",
            en.contains("demo_test_setup_paper_name")
        )
    }
}