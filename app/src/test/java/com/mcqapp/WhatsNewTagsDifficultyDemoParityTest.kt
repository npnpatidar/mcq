package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the tags + difficulty/marks what's-new demo.
 *
 * The scene redraws the editor's tag, difficulty and marks controls out of its
 * own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source and the string resources instead and anchor on
 * stable names: the real string ids the editor uses, and the demo-target ids
 * the script taps.
 */
class WhatsNewTagsDifficultyDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealEditorTagDifficultyAndMarksStrings() {
        val scene = source("TagsDifficultyDemo.kt")
        // The real editor labels these controls with these strings.
        assertTrue(scene.contains("R.string.tags_comma_separated"))
        assertTrue(scene.contains("R.string.add_tag"))
        assertTrue(scene.contains("R.string.add_tag_button"))
        assertTrue(scene.contains("R.string.remove_tag"))
        assertTrue(scene.contains("R.string.difficulty"))
        assertTrue(scene.contains("R.string.marks_default_1"))
        // Difficulty values come from the real enum labels.
        assertTrue(scene.contains("R.string.r2_editor_difficulty_easy"))
        assertTrue(scene.contains("R.string.r2_editor_difficulty_medium"))
        assertTrue(scene.contains("R.string.r2_editor_difficulty_hard"))
    }

    @Test
    fun theSceneTargetsAddTagDifficultyAndMarks() {
        val scene = source("TagsDifficultyDemo.kt")
        assertTrue(
            "Add tag action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ADD_TAG)")
        )
        assertTrue(
            "difficulty field must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DIFFICULTY)")
        )
        assertTrue(
            "marks field must be a demo target",
            scene.contains("demoTarget(targets, TARGET_MARKS)")
        )
    }

    @Test
    fun theFinalFrameShowsTheAddedTagAndAdjustedDifficultyAndMarks() {
        val scene = source("TagsDifficultyDemo.kt")
        val finalFrame = scene.substringAfter("finalFrame = {", "").substringBefore("script = {")
        assertTrue("final frame must clear the draft", finalFrame.contains("draft = null"))
        assertTrue(
            "final frame must show the added tag chip",
            finalFrame.contains("tags = listOf(addedTag)")
        )
        assertTrue(
            "final frame must show the adjusted difficulty",
            finalFrame.contains("difficultyRes = R.string.r2_editor_difficulty_hard")
        )
        assertTrue("final frame must show the adjusted marks", finalFrame.contains("marks = \"2\""))
        assertTrue("final frame must close the picker", finalFrame.contains("difficultyOpen = false"))
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_tags_difficulty.xml"))
        val hi = stringNames(res("values-hi/strings_demo_tags_difficulty_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_tags_difficulty_",
            en.isNotEmpty() && en.all { it.startsWith("demo_tags_difficulty_") }
        )
        assertTrue("expected title string", en.contains("demo_tags_difficulty_title"))
        assertTrue("expected body string", en.contains("demo_tags_difficulty_body"))
        assertTrue("expected description string", en.contains("demo_tags_difficulty_demo_description"))
    }
}
