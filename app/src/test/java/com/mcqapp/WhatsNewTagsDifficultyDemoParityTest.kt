package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the tags + difficulty/marks what's-new demo.
 *
 * The scene redraws the editor's tag, difficulty and marks controls out of its
 * own composables, so nothing structural pins that redraw to what actually
 * ships. These read the source and the string resources instead and anchor on
 * stable names: the real string ids the editor uses, the demo-target ids the
 * script taps, and the two fidelity points the review found (the chip keeps the
 * typed spelling; the scene fits the stage without scrolling).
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
    fun theSceneShowsTheRealEditorTopBarContext() {
        val scene = source("TagsDifficultyDemo.kt")
        // The editor's top bar carries the queue position and Prev/Next.
        assertTrue(scene.contains("R.string.edit_question_title"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        assertTrue(scene.contains("R.string.prev"))
        assertTrue(scene.contains("R.string.next"))
        assertTrue("the scene must show the save row", scene.contains("R.string.save"))
        assertTrue("the scene must show the delete action", scene.contains("R.string.delete_question"))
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
    fun theChipKeepsTheSpellingThatWasTyped() {
        val scene = source("TagsDifficultyDemo.kt")
        // EditorViewModel.addTag stores the trimmed draft and TagLabel keeps the
        // typed spelling, so the chip is drawn from the same word as the draft.
        // No lower-casing happens anywhere in the scene.
        assertFalse(
            "the scene must not lower-case a typed tag",
            scene.contains(".lowercase(")
        )
        val en = res("values/strings_demo_tags_difficulty.xml")
        val hi = res("values-hi/strings_demo_tags_difficulty_hi.xml")
        val draft = Regex(""""demo_tags_difficulty_tag_draft"[^>]*>([^<]*)<""")
            .find(en)!!.groupValues[1]
        val added = Regex(""""demo_tags_difficulty_tag_added"[^>]*>([^<]*)<""")
            .find(en)!!.groupValues[1]
        assertEquals("the chip must carry the typed spelling", draft, added)
        // The card copy no longer claims the app tidies the tag up, and the
        // description no longer claims a scroll.
        assertFalse("the copy must not claim the app tidies a tag", en.contains("tidies it up"))
        assertFalse("the description must not claim a scroll", en.contains("scrolls"))
        // The Hindi sample tag is a Hindi word, not the English sample, and
        // the Hindi chip carries the same word as the Hindi draft.
        val hiDraft = Regex("""demo_tags_difficulty_tag_draft"[^>]*>([^<]*)<""")
            .find(hi)!!.groupValues[1]
        val hiAdded = Regex("""demo_tags_difficulty_tag_added"[^>]*>([^<]*)<""")
            .find(hi)!!.groupValues[1]
        assertFalse(
            "the Hindi draft must not be the English sample word",
            hiDraft == "Algebra"
        )
        assertEquals("the Hindi chip must carry the typed Hindi spelling", hiDraft, hiAdded)
    }

    @Test
    fun theSceneFitsTheStageWithoutScrolling() {
        val scene = source("TagsDifficultyDemo.kt")
        // A scrolling scene hands FittedDemo its full content height, so the
        // scene must not scroll: it is cut to this part of the form.
        assertFalse("the scene must not scroll", scene.contains("verticalScroll"))
        assertFalse("the scene must not drive a scroll state", scene.contains("animateScrollTo"))
        // The cut parts of the form are gone.
        assertFalse("the question field is cut", scene.contains("R.string.question"))
        assertFalse("the options section is cut", scene.contains("R.string.options"))
        assertFalse("the card-type picker is cut", scene.contains("R.string.r2_editor_card_type"))
        assertFalse("the explanation is cut", scene.contains("R.string.explanation"))
        // The menu opens under the field, and the script closes it on pick.
        assertTrue("the picker is drawn under the field", scene.contains("DifficultyPicker(selectedRes = difficultyRes)"))
        assertTrue("picking closes the menu", scene.contains("difficultyOpen = false"))
    }

    @Test
    fun theAddTagActionIsEnabledOnlyWithADraft() {
        val scene = source("TagsDifficultyDemo.kt")
        // The real Add tag action is enabled only while the draft is not blank,
        // so the script taps the field first and types a draft.
        assertTrue(
            "the Add tag action must be enabled by the draft",
            scene.contains("enabled = !draft")
        )
        assertTrue("the script must tap the field before Add", scene.contains("finger.tap()"))
    }

    @Test
    fun theMarksFieldIsTypedNotTapped() {
        val scene = source("TagsDifficultyDemo.kt")
        // The real marks field is typed in and reports an invalid entry, so the
        // script types the value instead of tapping a read-only field.
        val script = scene.substringAfter("script = {", "")
        val marksStep = script.substringAfter("TARGET_MARKS").substringBefore("delay(900)")
        assertFalse(
            "the marks step must not tap the field",
            marksStep.contains("finger.tap()")
        )
        assertTrue("the script must set the marks value", script.contains("marks = \"2\""))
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
        assertTrue("final frame must hide the finger", finalFrame.contains("finger.hide()"))
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_tags_difficulty.xml"))
        val hi = stringNames(res("values-hi/strings_demo_tags_difficulty_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        val expected = listOf(
            "demo_tags_difficulty_title",
            "demo_tags_difficulty_body",
            "demo_tags_difficulty_demo_description",
            "demo_tags_difficulty_tag_draft",
            "demo_tags_difficulty_tag_added"
        )
        assertEquals("demo string keys must match the known keys", expected, en)
        assertTrue(
            "demo string prefix must be demo_tags_difficulty_",
            en.isNotEmpty() && en.all { it.startsWith("demo_tags_difficulty_") }
        )
    }
}