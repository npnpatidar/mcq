package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the practice-reveal what's-new demo.
 *
 * The scene redraws the Study question card out of its own composables, so
 * these pin it to the real Study strings and shape: the option row's own
 * `OptionMark`, the Study option-state description, the grade previews, and the
 * height rule (no inner scroll, no clipping maxLines).
 */
class WhatsNewPracticeRevealDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealPracticeRevealLabels() {
        val scene = source("PracticeRevealDemo.kt")
        // The real Study screen uses these labels for reveal and explanation.
        assertTrue(
            "the scene must use the real Show answer label",
            scene.contains("R.string.show_answer")
        )
        assertTrue(
            "the scene must use the real Explanation label",
            scene.contains("R.string.explanation")
        )
        assertTrue(
            "the scene must use the real recall question",
            scene.contains("R.string.how_well_did_you_recall_it")
        )
        assertTrue(
            "the scene must grade with the real grade labels",
            scene.contains("R.string.grade_again") &&
                scene.contains("R.string.grade_hard") &&
                scene.contains("R.string.grade_good") &&
                scene.contains("R.string.grade_easy")
        )
    }

    @Test
    fun theOptionRowIsTheStudyRowNotTheTestRow() {
        val scene = source("PracticeRevealDemo.kt")
        // The real Study option row draws the shared OptionMark (titleLarge in a
        // 32 dp column) and speaks the Study option state — the test screen's
        // correct_answer mark does not belong here.
        assertTrue(
            "the option row must use the real Study OptionMark",
            scene.contains("OptionMark(")
        )
        assertTrue(
            "the option row must carry the Study option state description",
            scene.contains("studyOptionStateRes(")
        )
        assertFalse(
            "the Study option row must not draw a trailing Check icon",
            scene.contains("Icons.Default.Check")
        )
        assertFalse(
            "the Study option row must not use the test screen's correct_answer string",
            scene.contains("R.string.correct_answer")
        )
    }

    @Test
    fun theGradeButtonsPreviewTheirInterval() {
        val scene = source("PracticeRevealDemo.kt")
        // The real grade buttons show the interval the grade would schedule.
        assertTrue(
            "the grade buttons must preview the interval through the real formatter",
            scene.contains("IntervalFormat.format(")
        )
        assertTrue(
            "the grade buttons must take their colours from the real grade palette",
            scene.contains("gradePaletteFor(")
        )
    }

    @Test
    fun theClockAndExplanationMatchTheRealStudyScreen() {
        val scene = source("PracticeRevealDemo.kt")
        // The clock value is formatted with the real dwell formatter.
        assertTrue(
            "the clock must be formatted by the real dwell formatter",
            scene.contains("Dwell.format(")
        )
        // The explanation body is bodyLarge, as on the real card.
        val explanation = scene.substringAfter("R.string.demo_practice_reveal_explanation")
        assertTrue(
            "the explanation body must use bodyLarge",
            explanation.contains("MaterialTheme.typography.bodyLarge")
        )
    }

    @Test
    fun theSceneFitsTheStageWithoutClippingOrScrolling() {
        val scene = source("PracticeRevealDemo.kt")
        // Height rule: no inner scroll, and no fixed maxLines that would clip
        // the longer Hindi strings once the stage scales the scene down.
        assertFalse(
            "the scene must not scroll an inner block",
            scene.contains("verticalScroll")
        )
        assertFalse(
            "the scene must not cap the question with maxLines",
            scene.contains("maxLines = 4")
        )
        assertFalse(
            "the scene must not cap the explanation with maxLines",
            scene.contains("maxLines = 5")
        )
        assertFalse(
            "the scene must not cap the option labels with maxLines",
            scene.contains("maxLines = 2")
        )
    }

    @Test
    fun theSceneTargetsShowAnswerAndGrade() {
        val scene = source("PracticeRevealDemo.kt")
        assertTrue(
            "Show answer must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SHOW_ANSWER)")
        )
        assertTrue(
            "the Good grade button must be a demo target",
            scene.contains("demoTarget(targets, TARGET_GRADE_GOOD)")
        )
        assertTrue(
            "the selected option must be a demo target",
            scene.contains("TARGET_OPTION_B") &&
                scene.contains("Modifier.demoTarget(targets, option.target)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
        // The final frame must leave the answer revealed.
        assertTrue(
            "final frame must reveal the answer",
            scene.contains("revealed = true")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_practice_reveal.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_practice_reveal_hi.xml")
        assertEquals("en/hi demo_practice_reveal key sets must match", en, hi)
        assertTrue("expected demo_practice_reveal title", en.contains("demo_practice_reveal_title"))
        assertTrue("expected demo_practice_reveal body", en.contains("demo_practice_reveal_body"))
        assertTrue(
            "expected demo_practice_reveal description",
            en.contains("demo_practice_reveal_demo_description")
        )
        assertTrue(
            "expected demo_practice_reveal question",
            en.contains("demo_practice_reveal_question")
        )
        assertTrue(
            "expected demo_practice_reveal explanation",
            en.contains("demo_practice_reveal_explanation")
        )
    }
}