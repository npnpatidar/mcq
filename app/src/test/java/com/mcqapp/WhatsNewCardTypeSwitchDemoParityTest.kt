package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new card-type-switch (MCQ to flashcard) demo.
 *
 * The scene redraws the Browse list and the editor's card-type picker / switch
 * confirm with its own composables, and nothing structural pins that redraw to
 * what actually ships. These read the source and string resources instead and
 * anchor on stable markers: the real screen strings the flow uses and the
 * string keys the demo defines.
 */
class WhatsNewCardTypeSwitchDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneStartsOnBrowseThenSwitchesTypeInTheRealEditor() {
        val scene = source("CardTypeSwitchDemo.kt")
        // Starts on the Browse list (paper list) and opens a question into the editor.
        assertTrue(scene.contains("R.string.demo_card_type_switch_paper_name"))
        assertTrue(scene.contains("R.string.search_text_tags_options"))
        assertTrue(scene.contains("R.string.add_question"))
        assertTrue(scene.contains("R.string.duplicates_title"))
        assertTrue(scene.contains("R.string.select"))
        assertTrue(scene.contains("R.string.edit_question_title"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        // The type picker uses the real editor labels, not demo-local literals.
        assertTrue(scene.contains("R.string.r2_editor_card_type"))
        assertTrue(scene.contains("R.string.r2_editor_card_type_multiple_choice"))
        assertTrue(scene.contains("R.string.r2_editor_card_type_flashcard"))
        // The confirmation dialog uses the real switch-confirm copy.
        assertTrue(scene.contains("R.string.r2_editor_switch_to_flashcard_title"))
        assertTrue(scene.contains("R.string.r2_editor_switch_to_flashcard_message"))
        assertTrue(scene.contains("R.string.r2_editor_switch_confirm"))
        assertTrue(scene.contains("R.string.cancel"))
        // The scene shows the options being cleared and the flashcard back.
        assertTrue(scene.contains("R.string.options"))
        assertTrue(scene.contains("R.string.r2_editor_flashcard_back"))
        // The switched form keeps the rest of the editor: difficulty, marks and
        // the bottom Save/Delete row.
        assertTrue(scene.contains("R.string.difficulty"))
        assertTrue(scene.contains("R.string.marks_default_1"))
        assertTrue("delete must stay an icon with the real string as its name", scene.contains("Icons.Default.Delete"))
        assertTrue(
            "the delete action must name itself with the real string",
            scene.contains("contentDescription = stringResource(R.string.delete_question)")
        )
        assertFalse(
            "the delete action must not carry a visible text label",
            scene.contains("Text(stringResource(R.string.delete_question))")
        )
        // The finger targets the row, the Flashcard chip, and the confirm button.
        assertTrue(scene.contains("demoTarget(targets, TARGET_ROW)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_FLASHCARD)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_CONFIRM)"))
        // The flow moves Browse -> editor and shows dialog + switched state.
        assertTrue(scene.contains("showEditor"))
        assertTrue(scene.contains("showDialog"))
        assertTrue(scene.contains("isFlashcard"))
    }

    @Test
    fun theTopBarActionsAreIconOnlyInBrowseOrder() {
        val scene = source("CardTypeSwitchDemo.kt")
        val topBar = scene.substringAfter("private fun FakeBrowseTopBar()")
        // Browse's normal top bar is icon-only: Add, Duplicates and Select,
        // in that order, as icons only — each names its action for TalkBack
        // through its content description, and none is drawn as visible text.
        assertTrue("the Add action must be the Add icon", topBar.contains("Icons.Default.Add"))
        assertTrue(
            "the Add action must name itself for TalkBack",
            topBar.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertTrue(
            "the Duplicates action must be the CopyAll icon",
            topBar.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "the Duplicates action must name itself for TalkBack",
            topBar.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "the Select action must be the Checklist icon",
            topBar.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "the Select action must name itself for TalkBack",
            topBar.contains("contentDescription = stringResource(R.string.select)")
        )
        val add = topBar.indexOf("Icons.Default.Add")
        val duplicates = topBar.indexOf("Icons.Default.CopyAll")
        val select = topBar.indexOf("Icons.Default.Checklist")
        assertTrue("Add must come before Duplicates", add in 0 until duplicates)
        assertTrue("Duplicates must come before Select", duplicates in 0 until select)
        assertFalse(
            "Duplicates must not be visible text",
            topBar.contains("Text(stringResource(R.string.duplicates_title))") ||
                topBar.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertFalse(
            "Select must not be visible text",
            topBar.contains("Text(stringResource(R.string.select))") ||
                topBar.contains("text = stringResource(R.string.select)")
        )
        assertFalse(
            "Add must not be visible text",
            topBar.contains("Text(stringResource(R.string.add_question))") ||
                topBar.contains("text = stringResource(R.string.add_question)")
        )
    }

    @Test
    fun theSwitchedBackIsNotPrefilledWithAClearedOption() {
        val scene = source("CardTypeSwitchDemo.kt")
        // The editor clears the options and the back is the explanation, which
        // starts empty (EditorViewModel: options = emptyList()). The scene must
        // not copy a cleared option's text into the back field.
        val backBlock = scene.substringAfter("R.string.r2_editor_flashcard_back", "")
            .substringBefore("R.string.difficulty")
        assertTrue("the scene must draw the flashcard back section", backBlock.isNotEmpty())
        assertFalse(
            "the flashcard back section must not carry a cleared option's text",
            backBlock.contains("demo_card_type_switch_option_")
        )
        assertTrue(
            "the flashcard back field must be drawn empty",
            backBlock.contains("value = \"\",")
        )
        // Both phases stay near one height: the Browse list carries a third
        // question row so the stage does not rescale between the phases.
        assertTrue(
            "the Browse list must show a third question",
            scene.contains("demo_card_type_switch_third_question")
        )
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("CardTypeSwitchDemo.kt")
        assertTrue(scene.contains("internal fun CardTypeSwitchDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_card_type_switch.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_card_type_switch_hi.xml")
        val expected = setOf(
            "demo_card_type_switch_title",
            "demo_card_type_switch_body",
            "demo_card_type_switch_demo_description",
            "demo_card_type_switch_paper_name",
            "demo_card_type_switch_question",
            "demo_card_type_switch_option_one",
            "demo_card_type_switch_option_two",
            "demo_card_type_switch_other_question",
            "demo_card_type_switch_other_option_one",
            "demo_card_type_switch_other_option_two",
            "demo_card_type_switch_third_question",
            "demo_card_type_switch_third_option_one",
            "demo_card_type_switch_third_option_two"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
