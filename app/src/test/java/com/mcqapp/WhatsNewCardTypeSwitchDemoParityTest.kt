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
        // The Browse top bar's own function: the marker must be the name the
        // scene declares, or the slice below returns the whole file and every
        // assertion in this test passes vacuously.
        assertTrue(
            "the scene must declare the Browse top bar helper this test slices",
            scene.contains("private fun DrawnBrowseTopBar()")
        )
        val topBar = scene.substringAfter("private fun DrawnBrowseTopBar()")
            .substringBefore("private fun DrawnBrowseSearchRow()")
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
    fun theEditorTopBarDisablesPrevAtTheFirstQuestion() {
        val scene = source("CardTypeSwitchDemo.kt")
        assertTrue(
            "the scene must declare the editor top bar helper this test slices",
            scene.contains("private fun DrawnEditorTopBar()")
        )
        val topBar = scene.substringAfter("private fun DrawnEditorTopBar()")
            .substringBefore("private fun DrawnOptionRow(")
        // At 1/3 the real Prev TextButton is disabled (prevId == null).
        assertTrue("Prev must be a disabled TextButton", topBar.contains("enabled = false"))
        assertTrue("Prev must use the real prev string", topBar.contains("R.string.prev"))
    }

    @Test
    fun theSwitchedBackIsNotPrefilledWithAClearedOption() {
        val scene = source("CardTypeSwitchDemo.kt")
        // The editor clears the options and the back is the explanation, which
        // starts empty (EditorViewModel: options = emptyList()). The scene must
        // not copy a cleared option's text into the back field. The back
        // section stands after difficulty and marks, as the real answer block
        // list does, so slice from its heading to the save row.
        val backBlock = scene.substringAfter("R.string.r2_editor_flashcard_back", "")
            .substringBefore("R.string.r2_editor_save_blocked_flashcard_back")
        assertTrue("the scene must draw the flashcard back section", backBlock.isNotEmpty())
        assertFalse(
            "the flashcard back section must not carry a cleared option's text",
            backBlock.contains("demo_card_type_switch_option_")
        )
        assertTrue(
            "the flashcard back field must be drawn empty",
            backBlock.contains("value = \"\",")
        )
        // An empty back cannot save a flashcard: Save is disabled after the
        // switch and the real hint says why. (The stage is fixed-size now, so
        // no row is padded to keep phases at one height — that pin is gone.)
        assertTrue(
            "Save must be disabled for the switched flashcard",
            scene.contains("enabled = !isFlashcard")
        )
        assertTrue(
            "the empty-back save hint must be the real string",
            scene.contains("R.string.r2_editor_save_blocked_flashcard_back")
        )
        // Difficulty and marks are stacked full-width controls: no shared
        // half-width drawn field remains, and the editor body scrolls.
        assertFalse("the side-by-side drawn fields must be gone", scene.contains("DrawnEditorField"))
        assertTrue("the editor body must scroll", scene.contains(".viewport(scroll)"))
        assertTrue(scene.contains("scrollToTarget(targets, TARGET_FLASHCARD)"))
        // Browse rows mirror the real card: editor index plus glyph options.
        assertTrue(scene.contains("R.string.editor_index"))
    }

    @Test
    fun theEditorDrawsTheRealBlockChromeStringsNotDemoMirrors() {
        val scene = source("CardTypeSwitchDemo.kt")
        // BlockListEditor / EditorViewModel copy is drawn through the real
        // resources, so a real-copy change reaches this scene instead of a
        // demo-local mirror drifting silently.
        assertTrue("block header must use the real block_label string", scene.contains("R.string.block_label"))
        assertTrue("the block field must use the real text string", scene.contains("R.string.text"))
        assertTrue(
            "move up must use the real move_block_up_named string",
            scene.contains("R.string.move_block_up_named")
        )
        assertTrue(
            "move down must use the real move_block_down_named string",
            scene.contains("R.string.move_block_down_named")
        )
        assertTrue(
            "remove must use the real remove_block_named string",
            scene.contains("R.string.remove_block_named")
        )
        assertTrue(
            "the save-blocked hint must use the real string",
            scene.contains("R.string.r2_editor_save_blocked_flashcard_back")
        )
        // The demo-local mirrors are gone from both the scene and the files.
        assertFalse(scene.contains("demo_card_type_switch_block_label"))
        assertFalse(scene.contains("demo_card_type_switch_text"))
        assertFalse(scene.contains("demo_card_type_switch_move_block_up"))
        assertFalse(scene.contains("demo_card_type_switch_move_block_down"))
        assertFalse(scene.contains("demo_card_type_switch_remove_block"))
        assertFalse(scene.contains("demo_card_type_switch_save_blocked_back"))
        // And from the string files, in both locales: the old
        // "Move block %1$d down" <string> was a PluralsCandidate, and the
        // real move_block_down_named string above replaces it, so no
        // demo-local mirror may return to either file.
        val en = File("src/main/res/values/strings_demo_card_type_switch.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_card_type_switch_hi.xml").readText()
        assertFalse(
            "the English file must not redeclare the demo move-block mirrors",
            en.contains("demo_card_type_switch_move_block_down") ||
                en.contains("demo_card_type_switch_move_block_up") ||
                en.contains("demo_card_type_switch_block_label")
        )
        assertFalse(
            "the Hindi file must not redeclare the demo move-block mirrors",
            hi.contains("demo_card_type_switch_move_block_down") ||
                hi.contains("demo_card_type_switch_move_block_up") ||
                hi.contains("demo_card_type_switch_block_label")
        )
    }

    @Test
    fun theEditorSliceDrawsOptionBTheTickHintAndAddOption() {
        val scene = source("CardTypeSwitchDemo.kt")
        // CT-7: the options section must not end at option A. In the editor
        // slice (not the Browse list), option B is drawn ticked, under the
        // real tick hint ("Tick the correct answer(s)") and above Add option.
        assertTrue(
            "the scene must declare the editor slice this test reads",
            scene.contains("private fun DrawnEditorScreen(")
        )
        val editor = scene.substringAfter("private fun DrawnEditorScreen(")
            .substringBefore("private fun DrawnEditorTopBar()")
        assertTrue("the editor slice must not be empty", editor.isNotEmpty())
        assertTrue(
            "the tick hint must be the real tick_the_correct_answer_s string",
            editor.contains("R.string.tick_the_correct_answer_s")
        )
        assertTrue("option B must be drawn in the editor", editor.contains("label = \"B\""))
        val optionB = editor.substringAfter("label = \"B\"")
            .substringBefore("Spacer(Modifier.height(8.dp))")
        assertTrue(
            "option B must draw its own text in the editor",
            optionB.contains("R.string.demo_card_type_switch_option_two")
        )
        assertTrue("option B must be drawn ticked correct", optionB.contains("correct = true"))
        assertTrue(
            "Add option must use the real add_option string in the editor",
            editor.contains("R.string.add_option")
        )
        val tickHint = editor.indexOf("R.string.tick_the_correct_answer_s")
        val optionBIndex = editor.indexOf("label = \"B\"")
        val addOption = editor.indexOf("R.string.add_option")
        assertTrue("the tick hint must come before option B", tickHint in 0 until optionBIndex)
        assertTrue("Add option must come after option B", optionBIndex in 0 until addOption)
    }

    @Test
    fun theSwitchConfirmIsACustomCardInsideTheStageNotAnAlertDialog() {
        val scene = source("CardTypeSwitchDemo.kt")
        // CT-10, pinned by decision: the confirm is a custom Card on a scrim
        // inside the fixed clipped stage, not a real AlertDialog. A real
        // AlertDialog opens in a separate dialog window outside the stage,
        // escaping the bounds-tracked finger targets and the fixed-stage
        // size contract; the custom card keeps the real dialog's copy,
        // Cancel-then-Switch order, and scrim. This rationale is also on
        // SwitchConfirmDialog's KDoc in the scene.
        assertTrue(
            "the scene must declare the switch-confirm helper this test slices",
            scene.contains("private fun SwitchConfirmDialog(targets: DemoTargets)")
        )
        val dialog = scene.substringAfter("private fun SwitchConfirmDialog(targets: DemoTargets)")
        assertTrue("the confirm must draw the custom Card", dialog.contains("Card("))
        assertFalse(
            "the confirm must not draw a real AlertDialog",
            dialog.contains("AlertDialog(")
        )
        assertFalse(
            "the confirm must not import a real AlertDialog",
            scene.contains("import androidx.compose.material3.AlertDialog")
        )
        // The host draws the dialog's scrim behind the custom card.
        assertTrue(
            "the dialog must sit on the real scrim",
            scene.contains("MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)")
        )
        assertTrue(dialog.contains("R.string.r2_editor_switch_to_flashcard_title"))
        assertTrue(dialog.contains("R.string.r2_editor_switch_to_flashcard_message"))
        val cancel = dialog.indexOf("R.string.cancel")
        val confirm = dialog.indexOf("R.string.r2_editor_switch_confirm")
        assertTrue("Cancel must come before Switch, as in the real dialog", cancel in 0 until confirm)
        assertTrue(
            "the custom-card rationale must stay pinned in the scene KDoc",
            scene.contains("separate dialog window outside the") &&
                scene.contains("fixed, clipped stage")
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

    /**
     * Round 9: every tap the finger makes must answer with a visible state
     * change, and must land on a registered demo target.
     *
     * The finger is theatre — it dispatches no touch — so the scene's own
     * script is what has to produce the real control's effect. A tap the script
     * does not answer with a state change, or a tap the finger makes without
     * first moving onto the control it stands for, is a defect
     * (SCRIPT_FIDELITY_BRIEF.md, round 9).
     */
    @Test
    fun everyScriptTapMovesOntoARegisteredTargetAndChangesTheState() {
        val scene = source("CardTypeSwitchDemo.kt")
        // The target names the scene registers: a constant, a named argument
        // that binds a parameter to one (`fieldTarget = TARGET_OPTION_A`), or a
        // literal at the call site.
        val bindings = HashMap<String, MutableSet<String>>()
        fun bind(name: String, value: String) {
            bindings.getOrPut(name) { mutableSetOf() }.add(value)
        }
        Regex("""(?:const )?val (\w+)\s*(?::\s*String\s*)?=\s*("[^"]*"|\w+)""")
            .findAll(scene)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        Regex("""(?<![.\w])(\w+)\s*=\s*(TARGET_\w+)""").findAll(scene)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        Regex("""(?<![.\w])(\w+)\s*=\s*("[^"]*")""").findAll(scene)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        fun resolve(token: String, depth: Int = 0): Set<String> {
            if (depth > 4) return emptySet()
            if (token.startsWith("\"")) return setOf(token.removeSurrounding("\""))
            return bindings[token]?.flatMap { resolve(it, depth + 1) }?.toSet() ?: emptySet()
        }
        val registered = Regex("""demoTarget\([^)]*\)""")
            .findAll(scene)
            .flatMap { match ->
                val token = match.value.split(",").last().trim().removeSuffix(")")
                resolve(token)
            }
            .toSet()

        // The script body only: the final frame parks a state without any tap,
        // so its assignments are not answers to a tap.
        val script = scene.substringAfter("script = {").substringBefore("\n    )")
        val statements = script.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") }
        val tapIndexes = statements.withIndex().filter { it.value == "finger.tap()" }.map { it.index }
        assertTrue("the script must tap the scene's controls", tapIndexes.isNotEmpty())
        tapIndexes.forEachIndexed { position, tap ->
            // The finger must have moved onto a registered target since the
            // previous tap (or since the script began).
            val previous = if (position == 0) 0 else tapIndexes[position - 1] + 1
            val movedOntoTarget = statements.subList(previous, tap).any { line ->
                val target = Regex("""finger\.moveTo\(targets\.center\((\w+)\)\)""").find(line)?.groupValues?.get(1)
                target != null && resolve(target).any { it in registered }
            }
            assertTrue(
                "tap $position: the finger must move onto a registered target before it taps",
                movedOntoTarget
            )
            // And the script must answer it with a state change before the next
            // tap (or before the script ends).
            val nextTap = tapIndexes.getOrNull(position + 1) ?: statements.size
            val answered = statements.subList(tap + 1, nextTap).any { line ->
                !line.startsWith("val ") && !line.startsWith("var ") &&
                    Regex("""^[a-zA-Z_][\w.]*\s*=\s*[^=]""").containsMatchIn(line)
            }
            assertTrue("tap $position: the script must change the scene's state", answered)
        }
    }
}
