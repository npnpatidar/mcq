package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the test navigation / flag / bookmark / submit summary
 * what's-new demo.
 *
 * The scene redraws the test flow out of its own composables, so these read the
 * source and anchor on the stable string names the real test screen uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewTestNavFlagDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealTestFlowLabels() {
        val scene = source("TestNavFlagDemo.kt")
        assertTrue("scene must define TestNavFlagDemo", scene.contains("fun TestNavFlagDemo("))
        assertTrue("scene must run through DemoLoop", scene.contains("DemoLoop("))
        assertTrue("scene must anchor targets with demoRoot", scene.contains(".demoRoot(targets)"))
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
        // Real test controls/labels the scene echoes.
        assertTrue(
            "the scene must use the real flag-question label",
            scene.contains("R.string.flag_question")
        )
        assertTrue(
            "the scene must use the real bookmark-question label",
            scene.contains("R.string.bookmark_question")
        )
        assertTrue(
            "the scene must use the real question-palette heading",
            scene.contains("R.string.questions")
        )
        assertTrue(
            "the scene must use the real answered-progress label",
            scene.contains("R.string.answered_progress_text")
        )
        assertTrue(
            "the scene must use the real Submit label",
            scene.contains("R.string.submit")
        )
        assertTrue(
            "the scene must use the real question-progress label",
            scene.contains("R.string.question_progress_text")
        )
        assertTrue(
            "the scene must show a summary using the real score line",
            scene.contains("R.string.report_score_line")
        )
        assertTrue(
            "the scene must show a summary using the real answered line",
            scene.contains("R.string.report_answered_line")
        )
    }

    @Test
    fun theSceneTargetsFlagPaletteJumpAndSubmit() {
        val scene = source("TestNavFlagDemo.kt")
        assertTrue("flag must be a demo target", scene.contains("demoTarget(targets, TARGET_FLAG)"))
        assertTrue(
            "palette toggle must be a demo target",
            scene.contains("demoTarget(targets, TARGET_PALETTE)")
        )
        assertTrue(
            "jump target must be a demo target",
            scene.contains("demoTarget(targets, TARGET_JUMP_Q2)")
        )
        assertTrue(
            "submit must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SUBMIT)")
        )
    }

    @Test
    fun theReportAnsweredLinePassesAllFiveArguments() {
        // R.string.report_answered_line is "Answered %1$d of %2$d · %3$d correct
        // · %4$d wrong · %5$d skipped" (en and hi), so every call in the scene
        // must pass all five arguments — with only two, opening the demo crashed
        // with MissingFormatArgumentException for %3$d. Pure-JVM tests cannot
        // format Android resources, so this guards the call by source parity:
        // both call sites (submit confirmation and summary) must pass
        // answeredCount, questionCount, correctCount, wrongCount, skippedCount.
        val scene = source("TestNavFlagDemo.kt")
        val normalized = scene.replace(Regex("\\s+"), " ")
        val call =
            "R.string.report_answered_line, answeredCount, questionCount, " +
                "correctCount, wrongCount, skippedCount"
        assertEquals(
            "both report_answered_line calls must pass all 5 arguments",
            2,
            normalized.split(call).size - 1
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_test_nav_flag.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_test_nav_flag_hi.xml")
        assertEquals("en/hi demo_test_nav_flag key sets must match", en, hi)
        assertTrue("expected demo_test_nav_flag title", en.contains("demo_test_nav_flag_title"))
        assertTrue("expected demo_test_nav_flag body", en.contains("demo_test_nav_flag_body"))
        assertTrue(
            "expected demo_test_nav_flag description",
            en.contains("demo_test_nav_flag_demo_description")
        )
        assertTrue(
            "expected demo_test_nav_flag paper title",
            en.contains("demo_test_nav_flag_paper_title")
        )
        assertTrue("expected demo_test_nav_flag q1", en.contains("demo_test_nav_flag_q1"))
        assertTrue("expected demo_test_nav_flag q2", en.contains("demo_test_nav_flag_q2"))
    }
}
