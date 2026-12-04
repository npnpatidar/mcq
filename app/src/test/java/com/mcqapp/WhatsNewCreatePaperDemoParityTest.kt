package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the create-paper / add-first-question what's-new demo.
 *
 * The scene redraws the empty-paper nudge and the editor it opens out of its
 * own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source and the string resources instead and anchor on
 * stable names: the real string ids the nudge and editor use, and the demo-
 * target id the script taps.
 */
class WhatsNewCreatePaperDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealAddFirstQuestionStrings() {
        val scene = source("CreatePaperDemo.kt")
        // The flow the scene shows is the real library nudge: an empty paper
        // explains it has no questions yet and offers the add-first-question
        // button that opens the new-question editor.
        assertTrue(scene.contains("R.string.of_empty_paper_hint"))
        assertTrue(scene.contains("R.string.of_add_first_question"))
        assertTrue(scene.contains("R.string.new_question_title"))
        assertTrue(scene.contains("R.string.question"))
    }

    @Test
    fun theSceneTargetsTheAddFirstQuestionButton() {
        val scene = source("CreatePaperDemo.kt")
        // The script taps the add-first-question button — the action the
        // feature teaches.
        assertTrue(
            "add-first-question button must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ADD_FIRST)")
        )
    }

    @Test
    fun theFinalFrameShowsTheEditorOpen() {
        val scene = source("CreatePaperDemo.kt")
        // The parked/explanatory frame must leave the editor visible, not the
        // empty paper card.
        assertTrue(
            "final frame must show the editor open",
            scene.contains("editorOpen = true")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_create_paper.xml"))
        val hi = stringNames(res("values-hi/strings_demo_create_paper_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_create_paper_",
            en.isNotEmpty() && en.all { it.startsWith("demo_create_paper_") }
        )
    }
}
