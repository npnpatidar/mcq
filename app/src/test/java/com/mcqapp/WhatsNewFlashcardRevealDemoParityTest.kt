package com.mcqapp

import org.junit.Assert.assertEquals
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
        assertTrue("scene must not show a Correct/Incorrect verdict", !scene.contains("verdict"))
        assertTrue("scene must not show Guess", !scene.contains("guessing", ignoreCase = true))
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
        assertTrue("must include the answer label", en.contains("demo_flashcard_reveal_answer_label"))
        assertTrue("must include the sample answer", en.contains("demo_flashcard_reveal_card_answer"))
        // The sample is the real q-fc-table flashcard.
        assertTrue("sample answer must name newtons", en.contains("newtons"))
    }
}
