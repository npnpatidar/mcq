package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the practice-reveal what's-new demo.
 *
 * The scene redraws the practice reveal out of its own composables, and nothing
 * structural pins that redraw to what actually ships. These read the source and
 * anchor on the stable string names the real practice screen uses, plus the
 * en/hi key parity for the demo's own strings.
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
        // The real practice screen uses these labels for reveal and explanation.
        assertTrue(
            "the scene must use the real Show answer label",
            scene.contains("R.string.show_answer")
        )
        assertTrue(
            "the scene must use the real Explanation label",
            scene.contains("R.string.explanation")
        )
        assertTrue(
            "the scene must use the real correct-answer description",
            scene.contains("R.string.correct_answer")
        )
        assertTrue(
            "the scene must use the real verdict colours",
            scene.contains("verdictColors()")
        )
    }

    @Test
    fun theSceneTargetsShowAnswerAndDeclaresAFinalFrame() {
        val scene = source("PracticeRevealDemo.kt")
        assertTrue(
            "Show answer must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SHOW_ANSWER)")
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
