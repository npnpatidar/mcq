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
 * Test option row (radio button, verdict colours, trailing check/close — not
 * Study's row), the Test ExplanationCard, and the real pinned two-row bottom
 * chrome. Practice feedback is instant: there is no Show answer tap, and the
 * copy must not promise one.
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
        // Real practice is live, not tap-to-reveal: the instantly-shown banner
        // is drawn and no Show answer control exists in the scene.
        assertTrue(
            "the scene must draw the real instantly-shown practice banner",
            scene.contains("R.string.practice_answers_shown_instantly")
        )
        assertFalse(
            "practice has no Show answer button (ExamMode.canReveal is false)",
            scene.contains("R.string.show_answer")
        )
        assertTrue(
            "the scene must use the real Explanation label",
            scene.contains("R.string.explanation")
        )
        // The pinned bottom chrome: Previous, the answered-count toggle, Next,
        // and Submit test alone in the second row.
        assertTrue(
            "the bottom row must use the real Previous label",
            scene.contains("R.string.previous")
        )
        assertTrue(
            "the bottom row must use the real answered-progress label",
            scene.contains("R.string.answered_progress_text")
        )
        assertTrue(
            "the bottom row must use the real Next button label",
            scene.contains("R.string.next")
        )
        assertTrue(
            "the second row must draw Submit test",
            scene.contains("R.string.submit_test_2")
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
     * This guard reads only the `R.string` names the scene draws itself; the
     * option row is Test's own row, so every name it draws is Test copy.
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
        // One tap: the option the learner picks. Practice feedback is instant,
        // so there is no Show answer tap to answer.
        assertEquals("the script taps only the option", 1, taps.size)
        taps.forEachIndexed { index, after ->
            assertTrue(
                "tap ${index + 1} must be followed by a state change: a tap the " +
                    "scene does not answer is a dead tap",
                Regex("""^            \w+ = """, RegexOption.MULTILINE).containsMatchIn(after)
            )
        }
        // The selection is the effect of the option tap, and the script must
        // never tap a Show answer control that practice does not have.
        assertFalse(
            "the script must not set a manual reveal state",
            script.contains("revealed = true")
        )
        assertFalse(
            "the script must not tap Show answer in practice",
            script.contains("TARGET_SHOW_ANSWER")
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
    fun thePinnedBottomChromeIsDrawnInEveryFrame() {
        val scene = source("PracticeRevealDemo.kt")
        // The real two-row chrome is unconditional: no frame swaps it for an
        // invented position+Next row, and no bare position text stands alone.
        assertFalse(
            "the bottom chrome must not swap rows on a reveal state",
            scene.contains("if (!revealed)")
        )
        assertFalse(
            "the bottom row must not be a bare position + Next row",
            scene.contains("R.string.position_progress_text")
        )
        assertTrue(
            "the scene must draw the real Previous button",
            scene.contains("R.string.previous")
        )
        assertTrue(
            "the scene must draw the real answered-count toggle",
            scene.contains("R.string.answered_progress_text")
        )
        assertTrue(
            "the Next button must be a demo target",
            scene.contains("demoTarget(targets, TARGET_NEXT)")
        )
        assertTrue(
            "the second row must follow the real canReveal gate",
            scene.contains("ExamMode.canReveal(practiceMode = true, strictMode = false)")
        )
        assertTrue(
            "the second row must draw Submit test",
            scene.contains("R.string.submit_test_2")
        )
    }

    @Test
    fun theOptionRowIsTheTestRowNotTheStudyRow() {
        val scene = source("PracticeRevealDemo.kt")
        // The real Test option row: a radio button, verdict containers and
        // borders, and a trailing check/close icon when revealed. Study's
        // OptionMark glyph row does not belong here.
        assertTrue(
            "the option row must draw the real Test radio button",
            scene.contains("RadioButton(")
        )
        assertTrue(
            "the option row must use the real verdict colours",
            scene.contains("verdictColors()") && scene.contains("correctContainer")
        )
        assertTrue(
            "the revealed correct option must draw a trailing Check icon",
            scene.contains("Icons.Default.Check")
        )
        assertTrue(
            "the revealed wrong option must draw a trailing Close icon",
            scene.contains("Icons.Default.Close")
        )
        assertTrue(
            "the trailing icons must use the real test strings",
            scene.contains("R.string.correct_answer") && scene.contains("R.string.wrong_answer")
        )
        assertTrue(
            "the row must follow the real feedback reveal rule",
            scene.contains("Feedback.liveReveal(") && scene.contains("Feedback.revealMarker(")
        )
        assertFalse(
            "the Test option row must not reuse Study's OptionMark",
            scene.contains("OptionMark(")
        )
        assertFalse(
            "the Test option row must not use Study's option-state helper",
            scene.contains("studyOptionStateRes(")
        )
        assertFalse(
            "the scene must not import Study components",
            scene.contains("com.mcqapp.ui.study")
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
            "Icons.Default.MoreVert"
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
        // The real Test ExplanationCard: secondary container, titleSmall bold
        // heading, bodyMedium body — shown always in practice.
        val card = scene.substringAfter("private fun ExplanationCard(")
        assertTrue(
            "the explanation card must use the secondary container",
            card.contains("MaterialTheme.colorScheme.secondaryContainer")
        )
        assertTrue(
            "the explanation heading must be titleSmall",
            card.contains("MaterialTheme.typography.titleSmall")
        )
        assertTrue(
            "the explanation body must be bodyMedium, as on the real card",
            card.contains("MaterialTheme.typography.bodyMedium")
        )
        assertFalse(
            "the explanation body must not pin bodyLarge (that was Study's card)",
            card.contains("MaterialTheme.typography.bodyLarge")
        )
        assertTrue(
            "practice must always show the explanation",
            scene.contains("Feedback.showExplanation(practiceMode = true")
        )
        assertTrue(
            "the body must start with the real 48 dp question clock",
            scene.contains("R.string.question_clock") && scene.contains(".height(48.dp)")
        )
    }

    @Test
    fun theSceneFitsTheStageWithoutClippingOrScrolling() {
        val scene = source("PracticeRevealDemo.kt")
        // Height rule (fixed stage): the body is a height-bounded scroll
        // viewport between the pinned top bar and bottom rows, and no fixed
        // maxLines clips the longer Hindi strings.
        assertTrue(
            "the body must scroll in a DemoScroll viewport",
            scene.contains("DemoScroll()") &&
                scene.contains(".viewport(scroll)") &&
                scene.contains(".weight(1f)")
        )
        val script = scriptBlock(scene)
        assertTrue(
            "the script must scroll the tapped option into view before touching it",
            script.indexOf("scrollToTarget(targets, TARGET_OPTION_B)") in
                0 until script.indexOf("targets.center(TARGET_OPTION_B)")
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
        assertFalse(
            "practice has no Show answer target",
            scene.contains("TARGET_SHOW_ANSWER")
        )
        assertTrue(
            "the Next button must be a demo target",
            scene.contains("demoTarget(targets, TARGET_NEXT)")
        )
        assertTrue(
            "the explanation card must be a demo target",
            scene.contains("demoTarget(targets, TARGET_EXPLANATION)")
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
        // The final frame must leave the option picked, its live tick and the
        // explanation visible, scrolled into view.
        val finalFrame = scene.substringAfter("finalFrame = {").substringBefore("script = {")
        assertTrue(
            "final frame must pick the correct option",
            finalFrame.contains("selectedKey = \"B\"")
        )
        assertTrue(
            "final frame must scroll the correct option into view",
            finalFrame.contains("scrollToTarget(targets, TARGET_OPTION_B)")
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
        // The copy must teach the real workflow: instant feedback, no tap.
        val body = en.substringAfter("\"demo_practice_reveal_body\"")
            .substringAfter(">")
            .substringBefore("</string>")
        assertTrue(
            "the English body must say answers are shown instantly",
            body.contains("instantly")
        )
        assertFalse(
            "the English body must not tell the learner to tap Show answer",
            body.contains("tap Show answer to see")
        )
        val hi = File(paths.getValue("hi")).readText()
        assertTrue(
            "the Hindi body must say answers are shown immediately",
            hi.contains("तुरंत दिखते हैं")
        )
    }

    /**
     * The sample is bundled asset question q-math-3 (sample_paper.json),
     * which has four options a–d with only "b" correct. The demo used to trim
     * it to three options; the fourth row is restored (the scrolling body
     * absorbs the height, the script is unchanged), so pin all four shipped
     * option values in both locales, the a–d draw order, and the B-correct
     * mark. Fails on the old three-option scene (no option_d at all).
     */
    @Test
    fun theSampleOptionsAreTheAssetQuestionFourOptionsWithBCorrect() {
        val scene = source("PracticeRevealDemo.kt")
        val optionsBlock = scene.substringAfter("private val DEMO_OPTIONS = listOf(")
            .substringBefore("\n)")
        val drawnKeys = Regex("""PracticeRevealOption\("([A-D])\"""")
            .findAll(optionsBlock).map { it.groupValues[1] }.toList()
        assertEquals(
            "the scene must draw the asset's four options in order",
            listOf("A", "B", "C", "D"),
            drawnKeys
        )
        assertTrue(
            "the drawn options must include the restored fourth option",
            optionsBlock.contains("R.string.demo_practice_reveal_option_d")
        )
        // The asset's only correct option is "b": the scene marks B correct.
        assertTrue(
            "option B must be the correct-marked option, as in the asset",
            scene.contains("isCorrectOption = option.key == \"B\"") &&
                optionsBlock.contains(
                    "PracticeRevealOption(\"B\", R.string.demo_practice_reveal_option_b, TARGET_OPTION_B)"
                )
        )
        val en = File("src/main/res/values/strings_demo_practice_reveal.xml").readText()
        val enOptions = Regex("""<string name="demo_practice_reveal_option_[abcd]">([^<]+)<""")
            .findAll(en).map { it.groupValues[1] }.toList()
        assertEquals(
            "the English options must be the asset q-math-3 options a–d verbatim",
            listOf("60 km/h", "65 km/h", "70 km/h", "75 km/h"),
            enOptions
        )
        val hi = File("src/main/res/values-hi/strings_demo_practice_reveal_hi.xml").readText()
        val hiOptions = Regex("""<string name="demo_practice_reveal_option_[abcd]">([^<]+)<""")
            .findAll(hi).map { it.groupValues[1] }.toList()
        assertEquals(
            "the Hindi options must mirror the asset q-math-3 options a–d",
            listOf("60 किमी/घंटा", "65 किमी/घंटा", "70 किमी/घंटा", "75 किमी/घंटा"),
            hiOptions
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
        assertTrue(
            "expected demo_practice_reveal fourth option (asset q-math-3 option d)",
            en.contains("demo_practice_reveal_option_d") &&
                hi.contains("demo_practice_reveal_option_d")
        )
    }
}