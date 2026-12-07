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
 * composables, so these pin it to the real Test strings and shape: the Test
 * top bar (Save & exit, the countdown, the flag and bookmark toggles), the
 * shared Study `OptionMark`, the Study option-state description, the revealed
 * explanation, and the real Test bottom row — the question position and the
 * Next button — never the Study recall question, grade row, Study chrome or
 * any other string only the Study screen draws.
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

    /**
     * The question card is Test's, so it draws no string only the Study screen
     * draws.
     *
     * `learning_step` — the "Learning step" chip that sat above the question —
     * came back once already: the scene used to draw it while its top bar was
     * a slice of the Study screen, and the Study entry in the ownership
     * guard's map let it pass. The top bar is now the real Test bar, so that
     * scene is held to `TestSessionScreen.kt` alone; this pins the same rule on
     * this scene's own card, next to the copy it owns.
     *
     * The Study `OptionMark` and the `studyOptionStateRes` helper the option
     * row reuses are code, not string names, so this guard reads only the
     * `R.string` names the scene draws itself.
     */
    @Test
    fun theQuestionCardDrawsNoStringOnlyTheStudyScreenDraws() {
        val scene = File("src/main/java/com/mcqapp/ui/settings/whatsnew/PracticeRevealDemo.kt")
        val study = File("src/main/java/com/mcqapp/ui/study/StudyScreen.kt")
        val test = File("src/main/java/com/mcqapp/ui/test/TestSessionScreen.kt")
        assertTrue("the real Study screen must exist", study.isFile)
        assertTrue("the real Test screen must exist", test.isFile)
        // The copy only the Study screen draws: names StudyScreen draws and
        // TestSessionScreen does not.
        val studyOnly = stringRefsIn(study) - stringRefsIn(test)
        val drawn = stringRefsIn(scene)
        // The step labels are the chip's own copy. Name them, so a failure
        // says what came back.
        listOf("learning_step", "study_polish_relearning_step").forEach { name ->
            assertTrue("$name must be Study-only copy", studyOnly.contains(name))
            assertFalse("the scene must not draw $name", drawn.contains(name))
        }
        val offenders = drawn
            .filter { it in studyOnly && !it.startsWith("demo_practice_reveal_") }
            .sorted()
        assertEquals(
            "the scene draws copy only the Study screen draws:\n" +
                offenders.joinToString("\n"),
            emptyList<String>(),
            offenders
        )
    }

    /**
     * The owner's animated-tap ruling: the finger is theatre, so every tap in
     * the script must be answered by a visible state change — otherwise the
     * finger taps a control and the scene does not move. Each tap is followed
     * by one of the scene's own state assignments.
     */
    @Test
    fun everyTapInTheScriptAnswersWithAStateChange() {
        val scene = source("PracticeRevealDemo.kt")
        val script = scriptBlock(scene)
        val taps = script.split("finger.tap()").drop(1)
        assertTrue("the script must tap at least once", taps.isNotEmpty())
        // Two taps: the option the learner picks, then Show answer.
        assertEquals("the script taps the option and Show answer", 2, taps.size)
        taps.forEachIndexed { index, after ->
            assertTrue(
                "tap ${index + 1} must be followed by a state change: a tap the " +
                    "scene does not answer is a dead tap",
                Regex("""^            \w+ = """, RegexOption.MULTILINE).containsMatchIn(after)
            )
        }
        // The reveal is the effect the Show answer tap must draw, and the
        // selection is the effect of the option tap: both use the scene's own
        // state keys, never a Study grade key.
        assertTrue(
            "the Show answer tap must set the reveal state",
            script.contains("revealed = true")
        )
        assertTrue(
            "the option tap must set the selection state",
            script.contains("selectedKey = \"B\"")
        )
    }

    /** The scene's script block: the lambda [com.mcqapp.ui.settings.whatsnew.DemoLoop] runs. */
    private fun scriptBlock(scene: String): String {
        val after = scene.substringAfter("script = {")
        val end = Regex("""^        \}$""", RegexOption.MULTILINE).find(after)
        return if (end != null) after.substring(0, end.range.first) else after
    }

    /** The `R.string` names a Kotlin file draws, with its comments removed. */
    private fun stringRefsIn(file: File): Set<String> =
        Regex("""R\.string\.(\w+)""")
            .findAll(
                file.readText()
                    .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), " ")
                    .replace(Regex("""//[^\n]*"""), " ")
            )
            .map { it.groupValues[1] }
            .toSet()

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
    fun theTopBarIsTheRealTestBarNotTheStudyBar() {
        val scene = source("PracticeRevealDemo.kt")
        // The Test session bar's own controls, drawn with the strings the real
        // bar draws them with: Save & exit, the countdown readout and the two
        // toggles in their unchecked state.
        assertTrue(
            "the bar must draw the Test save-and-exit action",
            scene.contains("R.string.test_ux_save_and_exit")
        )
        assertTrue(
            "the bar must draw the Test time-remaining label",
            scene.contains("R.string.r2_test_time_remaining")
        )
        assertTrue(
            "the countdown must format its value like the real timer",
            scene.contains("R.string.l_02d_02d")
        )
        assertTrue(
            "the countdown must draw the real Timer icon",
            scene.contains("Icons.Default.Timer")
        )
        assertTrue(
            "the bar must draw the flag toggle's unchecked state",
            scene.contains("R.string.r2_test_unflagged")
        )
        assertTrue(
            "the bar must draw the bookmark toggle's unchecked state",
            scene.contains("R.string.r2_test_not_bookmarked")
        )
        // The bar keeps the back arrow and the paper title, one ellipsized line.
        assertTrue(
            "the bar must keep the back navigation icon",
            scene.contains("Icons.AutoMirrored.Filled.ArrowBack")
        )
        assertTrue(
            "the bar title must be the demo's own paper title",
            scene.contains("R.string.demo_practice_reveal_paper_title")
        )
        assertTrue(
            "the bar title must cap to one ellipsized line",
            scene.contains("maxLines = 1")
        )
        // No Study chrome: no "Done for now", no overflow, no session stats row
        // and no Study clock state, wherever it appears in the scene.
        listOf(
            "R.string.done_for_now",
            "R.string.reviewed_this_session",
            "R.plurals.session_elapsed_minutes",
            "R.string.r2_study_clock_state",
            "R.string.r2_study_pause",
            "R.string.r2_study_band_neutral",
            "R.string.demo_practice_reveal_scope",
            "Icons.Default.MoreVert",
            "Dwell.format("
        ).forEach { token ->
            assertFalse(
                "the scene must not draw Study chrome ($token)",
                scene.contains(token)
            )
        }
    }

    @Test
    fun theExplanationBodyMatchesTheRealCard() {
        val scene = source("PracticeRevealDemo.kt")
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
        // The real Next button opens the next question. This scene draws one
        // question, so it cannot show that question, and the script does not tap
        // the button: a tap the scene cannot answer is a defect, so the tap is
        // gone from the script while the real bottom row stays on screen.
        assertFalse(
            "the script must not move the finger to the Next button",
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
        // The description names the Test bar's own controls too, not Study's.
        // The raw file holds the XML-escaped ampersand of the real button copy.
        assertTrue(
            "the English description must name the Test save-and-exit action",
            en.contains("Save &amp; exit")
        )
        assertTrue(
            "the English description must name the countdown readout",
            en.contains("time remaining")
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