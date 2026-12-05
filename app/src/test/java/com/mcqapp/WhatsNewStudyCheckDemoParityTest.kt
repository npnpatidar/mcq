package com.mcqapp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the simplified Answer + Check what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real Study check flow, so these
 * read the source and pin the stable markers: the scene structure, the real
 * Check/Next strings it echoes, and the demo-string keys in both locales.
 */
class WhatsNewStudyCheckDemoParityTest {

    private fun demoSource(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/StudyCheckDemo.kt").readText()

    private fun enStrings(): String =
        File("src/main/res/values/strings_demo_study_check.xml").readText()

    private fun hiStrings(): String =
        File("src/main/res/values-hi/strings_demo_study_check_hi.xml").readText()

    @Test
    fun sceneUsesTheRealCheckFlowMarkers() {
        val scene = demoSource()
        assertTrue("scene must define StudyCheckDemo", scene.contains("fun StudyCheckDemo("))
        assertTrue("scene must run through DemoLoop", scene.contains("DemoLoop("))
        assertTrue("scene must anchor targets with demoRoot", scene.contains(".demoRoot(targets)"))
        assertTrue(
            "scene must show the sample question via its string resource",
            scene.contains("R.string.demo_study_check_question")
        )
        assertTrue(
            "scene must use the real Check string",
            scene.contains("R.string.study_check") || scene.contains("R.string.check")
        )
        assertTrue(
            "scene must use the real Next string",
            scene.contains("R.string.next")
        )
        assertTrue(
            "scene must show a correct verdict using the real string",
            scene.contains("R.string.correct")
        )
    }

    @Test
    fun sceneLooksLikeMainStudyScreen() {
        val scene = demoSource()
        // The demo must open on the main Study screen, not a popup/result-only card.
        assertTrue("scene must show the study top bar back action", scene.contains("R.string.back"))
        assertTrue("scene must show the Done for now action", scene.contains("R.string.done_for_now"))
        assertTrue("scene must show the bookmark control", scene.contains("R.string.bookmark_question"))
        assertTrue("scene must show session reviewed count", scene.contains("R.string.reviewed_this_session"))
        assertTrue("scene must show the question clock", scene.contains("R.string.question_clock"))
        assertTrue("scene must show the paper title stand-in", scene.contains("R.string.demo_study_check_paper_title"))
        assertTrue("scene must show the scope stand-in", scene.contains("R.string.demo_study_check_scope"))
    }

    @Test
    fun demoStringKeysExistInBothLocales() {
        val en = enStrings()
        val hi = hiStrings()
        val required = listOf(
            "demo_study_check_title",
            "demo_study_check_body",
            "demo_study_check_demo_description",
            "demo_study_check_paper_title",
            "demo_study_check_scope",
            "demo_study_check_question",
            "demo_study_check_option_a",
            "demo_study_check_option_b",
            "demo_study_check_option_c",
            "demo_study_check_option_d",
            "demo_study_check_next_in_sample"
        )
        required.forEach { key ->
            assertTrue("en strings must contain $key", en.contains("name=\"$key\""))
            assertTrue("hi strings must contain $key", hi.contains("name=\"$key\""))
        }
    }
}
