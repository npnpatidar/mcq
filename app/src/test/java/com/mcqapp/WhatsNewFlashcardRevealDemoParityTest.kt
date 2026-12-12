package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the flashcard / self-graded reveal what's-new demo.
 *
 * The scene redraws the Study reveal-and-grade flow out of its own composables,
 * so these anchor the demo to the real feature's strings and structure. They
 * also pin the English/Hindi string keys one-for-one, because a missing
 * translation silently falls back at runtime.
 */
class WhatsNewFlashcardRevealDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): Set<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

    @Test
    fun theSceneUsesTheRealRevealAndGradeStrings() {
        val scene = source("FlashcardRevealDemo.kt")
        // Reveal uses the same Show answer action the real Study screen uses.
        assertTrue(
            "the reveal action must use the real Show answer string",
            scene.contains("R.string.show_answer")
        )
        // The four self-grade choices are the real grade labels, not literals.
        assertTrue("must use the real Again grade label", scene.contains("R.string.grade_again"))
        assertTrue("must use the real Hard grade label", scene.contains("R.string.grade_hard"))
        assertTrue("must use the real Good grade label", scene.contains("R.string.grade_good"))
        assertTrue("must use the real Easy grade label", scene.contains("R.string.grade_easy"))
        // The prompt above the grades is the real Study prompt.
        assertTrue(
            "must use the real recall prompt",
            scene.contains("R.string.how_well_did_you_recall_it")
        )
    }

    @Test
    fun theSceneShowsRevealThenGradesWithNoVerdict() {
        val scene = source("FlashcardRevealDemo.kt")
        // The flow is reveal -> grade row. No correctness verdict and no
        // Guess/Check controls belong in a self-graded card.
        assertTrue("scene must model the revealed state", scene.contains("revealed"))
        assertTrue("scene must register a Show answer target", scene.contains("TARGET_SHOW_ANSWER"))
        assertTrue("scene must register a Good grade target", scene.contains("TARGET_GRADE_GOOD"))
        assertTrue("final frame must show the revealed state", scene.contains("finalFrame"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // Comments and KDoc name the absent verdict, so the check reads the
        // scene's code with comments stripped, not the whole file.
        val code = scene
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("//.*"), "")
        assertTrue("scene must not show a Correct/Incorrect verdict", !code.contains("verdict"))
        assertTrue("scene must not draw a Correct or Incorrect label", !code.contains("Correct") && !code.contains("Incorrect"))
        assertTrue("scene must not show Guess", !scene.contains("guessing", ignoreCase = true))
    }

    @Test
    fun theGradeTapShowsTheRealAdvance() {
        val scene = source("FlashcardRevealDemo.kt")
        // The real grade writes the review and pulls the next card
        // (StudyViewModel.grade). The scene must answer the Good tap with
        // the same effect: the next card arrives unrevealed, the footer
        // offers Show answer again, and the reviewed tally grows by one.
        assertTrue(scene.contains("revealed = false"))
        assertTrue(
            "the Good tap must grow the reviewed tally, like the real grade()",
            scene.contains("reviewed = 1")
        )
        assertTrue(
            "the header must read the real tally string with its state",
            scene.contains("stringResource(R.string.reviewed_this_session, reviewed)")
        )
        // The real grade row has no selected state (StudyScreen.kt,
        // GradeButton): every button wears its palette container solid. The
        // scene must not invent a selection tint the real row does not draw.
        assertFalse("no invented selection state", scene.contains("selectedGrade"))
        assertFalse("no invented selection tint", scene.contains("copy(alpha = 0.88f)"))
        assertTrue(
            "the buttons wear the real palette container",
            scene.contains("containerColor = palette.container")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_flashcard_reveal.xml"))
        val hi = stringNames(res("values-hi/strings_demo_flashcard_reveal_hi.xml"))
        assertEquals("English and Hindi demo string keys must match one-for-one", en, hi)
        // The card needs the three user-facing strings the registry/screen read.
        assertTrue(en.contains("demo_flashcard_reveal_title"))
        assertTrue(en.contains("demo_flashcard_reveal_body"))
        assertTrue(en.contains("demo_flashcard_reveal_demo_description"))
    }

    @Test
    fun theDemoStringsCoverTheSampleCard() {
        val en = res("values/strings_demo_flashcard_reveal.xml")
        assertTrue("must include the sample question", en.contains("demo_flashcard_reveal_card_question"))
        assertTrue("must include the sample answer", en.contains("demo_flashcard_reveal_card_answer"))
        // The sample is the real q-fc-table flashcard.
        assertTrue("sample answer must name newtons", en.contains("newtons"))
        // The invented "Answer shown" label is gone: the revealed card shows
        // the real answer heading alone.
        assertFalse("the invented answer label must be gone", en.contains("demo_flashcard_reveal_answer_label"))
        assertFalse("the dead whole-paper scope string must be gone", en.contains("demo_flashcard_reveal_scope"))
    }

    @Test
    fun theRevealedCardShowsOnlyTheRealHeading() {
        val scene = source("FlashcardRevealDemo.kt")
        // The heading is Study's own, and nothing else labels the answer.
        assertTrue(scene.contains("R.string.r2_study_answer_heading"))
        assertFalse(
            "the scene must not draw an invented answer label",
            scene.contains("demo_flashcard_reveal_answer_label")
        )
        // No divider between question and answer, like StudyScreen.kt:1544-1560.
        assertFalse("the revealed card must not draw a divider", scene.contains("HorizontalDivider"))
        // The overflow is named by the real card-actions string.
        assertTrue(scene.contains("contentDescription = stringResource(R.string.suspend_card_actions)"))
    }

    @Test
    fun theIntervalPreviewsAreFormatterShaped() {
        val scene = source("FlashcardRevealDemo.kt")
        // The previews come from the app's own formatter, so no spelling the
        // real grade row cannot produce can appear (IntervalFormat.kt:32-46).
        assertTrue("previews must come from IntervalFormat", scene.contains("IntervalFormat.format("))
        assertFalse("a preview must not carry a \"<\" prefix", scene.contains("\"<1m\""))
        assertFalse("previews must not be bare literals", scene.contains("preview = \"2d\""))
    }

    /**
     * The previews are computed once from a named new-card state via
     * `Study.previewDelays` at a fixed study-day boundary, and GradeIntervalsDemo
     * reads that same shared set: the two demos show the same SI-force card, so
     * they can never again disagree about its Hard/Good/Easy previews. The old
     * day literals (10m/2d/4d/7d here, 10m/2d/5d/12d there) are gone.
     */
    @Test
    fun thePreviewsComeFromTheOneSharedComputedSet() {
        val scene = source("FlashcardRevealDemo.kt")
        val intervals = source("GradeIntervalsDemo.kt")
        assertTrue(
            "the set must be computed by Study.previewDelays",
            scene.contains("Study.previewDelays(")
        )
        assertTrue(
            "the set must be for the named demo card state",
            scene.contains("DEMO_GRADE_PREVIEW_CARD_STATE") &&
                scene.contains("CardState(questionId = \"q-fc-table\")")
        )
        for (grade in listOf("AGAIN", "HARD", "GOOD", "EASY")) {
            val read = "demoGradePreviewDelays.getValue(ReviewGrade.$grade)"
            assertTrue("this demo must read the shared $grade delay", scene.contains(read))
            assertTrue("grade_intervals must read the same shared $grade delay", intervals.contains(read))
        }
        // No invented day literals survive in either scene.
        for (literal in listOf(
            "IntervalFormat.format(10 *", "IntervalFormat.format(2 *",
            "IntervalFormat.format(4 *", "IntervalFormat.format(5 *",
            "IntervalFormat.format(7 *", "IntervalFormat.format(12 *"
        )) {
            assertFalse("no invented preview literal may remain: $literal", scene.contains(literal))
            assertFalse("no invented preview literal may remain: $literal", intervals.contains(literal))
        }
    }

    /**
     * The revealed heading and answer wear the real styles (plain labelMedium
     * heading, bodyLarge answer in the default colour), neither stem nor
     * answer is capped with an ellipsis, and the card body is a DemoScroll
     * viewport bounded by its weight, with the footer fixed below it.
     */
    @Test
    fun theRevealedCardUsesRealStylesAndAScrollingBody() {
        val scene = source("FlashcardRevealDemo.kt")
        val revealed = scene.substringAfter("R.string.r2_study_answer_heading")
            .substringBefore("DemoGradeButton(")
        assertTrue("the answer must be bodyLarge", revealed.contains("MaterialTheme.typography.bodyLarge"))
        assertFalse("the heading must not be bolded", revealed.contains("FontWeight.SemiBold"))
        assertFalse("the heading must not be primary-coloured", revealed.contains("colorScheme.primary"))
        assertFalse("the answer must not be the variant colour", revealed.contains("onSurfaceVariant"))
        assertFalse("the question must not be line-capped", scene.contains("maxLines = 4"))
        assertFalse("the answer must not be line-capped", scene.contains("maxLines = 3"))
        assertTrue(
            "the card body must be a DemoScroll viewport",
            scene.contains("val bodyScroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(bodyScroll)")
        )
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
    }

    @Test
    fun theHindiBodyDoesNotLeaveEnglishControlNames() {
        val hi = res("values-hi/strings_demo_flashcard_reveal_hi.xml")
        val body = Regex("""<string name="demo_flashcard_reveal_body">([^<]*)</string>""")
            .find(hi)?.groupValues?.get(1).orEmpty()
        assertTrue("the Hindi body must name guessing in Hindi", body.contains("अनुमान"))
        assertTrue("the Hindi body must name check in Hindi", body.contains("जाँच"))
        assertFalse("the Hindi body must not leave Guess in Latin", body.contains("Guess"))
        assertFalse("the Hindi body must not leave Check in Latin", body.contains("Check"))
    }
}
