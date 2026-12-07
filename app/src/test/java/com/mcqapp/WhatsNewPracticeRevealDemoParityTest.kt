package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the practice-reveal what's-new demo.
 *
 * The scene redraws the real Test practice question card out of its own
 * composables, so these pin it to the real Test strings and shape: the shared
 * Study `OptionMark`, the Study option-state description, the revealed
 * explanation, and the real Test bottom row — the question position and the
 * Next button — never the Study recall question and grade row.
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
        // The real Test practice screen uses these labels for reveal and
        // explanation.
        assertTrue(
            "the scene must use the real Show answer label",
            scene.contains("R.string.show_answer")
        )
        assertTrue(
            "the scene must use the real Explanation label",
            scene.contains("R.string.explanation")
        )
        // Practice is a Test mode: after the reveal the real screen shows the
        // question position and the button that advances to the next question.
        assertTrue(
            "the revealed frame must use the real position progress text",
            scene.contains("R.string.position_progress_text")
        )
        assertTrue(
            "the revealed frame must use the real Next button label",
            scene.contains("R.string.next")
        )
    }

    @Test
    fun theRevealedFrameNeverOffersAStudyGrade() {
        val scene = source("PracticeRevealDemo.kt")
        // A test is never graded, so the scene carries no recall question, no
        // grade labels and no grade machinery.
        listOf(
            "R.string.how_well_did_you_recall_it",
            "R.string.grade_again",
            "R.string.grade_hard",
            "R.string.grade_good",
            "R.string.grade_easy",
            "ReviewGrade",
            "IntervalFormat",
            "gradePaletteFor",
            "TARGET_GRADE_GOOD"
        ).forEach { token ->
            assertFalse(
                "the scene must not carry the Study grade row ($token)",
                scene.contains(token)
            )
        }
        // The script must not tap a grade either: the finger taps Next.
        assertFalse(
            "the script must not move the finger to a grade button",
            scene.contains("targets.center(TARGET_GRADE_GOOD)")
        )
    }

    @Test
    fun theBottomRowShowsARealPositionAndCount() {
        val scene = source("PracticeRevealDemo.kt")
        // The position text is formatted with a real-looking index and count,
        // the way the real row formats state.currentIndex + 1 and
        // state.questionCount.
        assertTrue(
            "the position text must be formatted with two arguments",
            Regex("""R\.string\.position_progress_text,\s*[A-Z_]+\s*,\s*[A-Z_]+""")
                .containsMatchIn(scene)
        )
        // The revealed frame's action is the real next-question button.
        assertTrue(
            "the revealed frame must draw the Next button as a demo target",
            scene.contains("demoTarget(targets, TARGET_NEXT)")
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
    fun theSceneTargetsShowAnswerAndNext() {
        val scene = source("PracticeRevealDemo.kt")
        assertTrue(
            "Show answer must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SHOW_ANSWER)")
        )
        assertTrue(
            "the Next button must be a demo target",
            scene.contains("demoTarget(targets, TARGET_NEXT)")
        )
        assertTrue(
            "the script must move the finger to the Next button",
            scene.contains("targets.center(TARGET_NEXT)")
        )
        assertTrue(
            "the selected option must be a demo target",
            scene.contains("TARGET_OPTION_B") &&
                scene.contains("Modifier.demoTarget(targets, option.target)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
        // The final frame must leave the answer revealed, the explanation
        // visible and the real bottom row in place.
        assertTrue(
            "final frame must reveal the answer",
            scene.contains("revealed = true")
        )
    }

    @Test
    fun theDemoDescriptionNamesTheTestScreenNotTheStudyGradeRow() {
        val paths = mapOf(
            "en" to "src/main/res/values/strings_demo_practice_reveal.xml",
            "hi" to "src/main/res/values-hi/strings_demo_practice_reveal_hi.xml"
        )
        paths.forEach { (locale, path) ->
            val description = File(path).readText()
                .substringAfter("\"demo_practice_reveal_demo_description\"")
                .substringAfter(">")
                .substringBefore("</string>")
            // Practice is a Test mode: no copy may promise the Study screen or
            // a grade.
            listOf("Study", "grade", "Grade", "grading", "Good", "recall", "Recall").forEach { word ->
                assertFalse(
                    "$locale description must not claim Study or grading ($word)",
                    description.contains(word)
                )
            }
        }
        val en = File(paths.getValue("en")).readText()
        assertTrue(
            "the English description must name the Test practice screen",
            en.contains("Test practice screen")
        )
        assertTrue(
            "the English description must name the real next-question button",
            en.contains("Next")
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