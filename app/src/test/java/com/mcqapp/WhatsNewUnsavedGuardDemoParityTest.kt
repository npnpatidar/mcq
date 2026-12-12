package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new unsaved-changes guard demo.
 *
 * The scene redraws the editor's leave-with-unsaved-changes flow with its own
 * composables, so nothing structural pins that redraw to what actually ships.
 * These read the source and string resources instead and anchor on stable
 * markers: the real unsaved-changes dialog strings the editor uses, the
 * editor's own copy for the fields it drew with demo strings before, and the
 * height cut that keeps the scene on the stage.
 */
class WhatsNewUnsavedGuardDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealUnsavedChangesDialogStrings() {
        val scene = source("UnsavedGuardDemo.kt")
        // The dialog copy and actions come from the real editor strings, not
        // demo-local literals, so the scene stays faithful to what ships.
        assertTrue(scene.contains("R.string.unsaved_changes_title"))
        assertTrue(scene.contains("R.string.unsaved_changes_message"))
        assertTrue(scene.contains("R.string.save"))
        assertTrue(scene.contains("R.string.cancel"))
        assertTrue(scene.contains("R.string.discard"))
        // This form can save: both options are filled and a correct tick is
        // not part of canSave, so the real dialog shows only its message and
        // an enabled Save — no invalid-draft line, no blocked Save.
        assertFalse(
            "the dialog must not show the invalid-draft line for a savable form",
            scene.contains("R.string.unsaved_changes_invalid")
        )
        // Scoped to the dialog itself: the top bar's Prev button is rightly
        // disabled at 1/3 and carries the same literal.
        val dialog = scene.substringAfter("private fun UnsavedChangesDialogCard")
        assertFalse(
            "the dialog must not block Save for a savable form",
            dialog.contains("enabled = false")
        )
    }

    @Test
    fun theSceneStartsOnTheMainEditorScreen() {
        val scene = source("UnsavedGuardDemo.kt")
        // The scene is anchored in the real editor: back affordance, editor
        // title, queue position, and the main editor sections/actions.
        assertTrue(scene.contains("R.string.back"))
        assertTrue(scene.contains("R.string.edit_question_title"))
        assertTrue(scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        assertTrue(scene.contains("R.string.prev"))
        assertTrue(scene.contains("R.string.next"))
        assertTrue(scene.contains("R.string.question"))
        assertTrue(scene.contains("R.string.options"))
        assertTrue(scene.contains("R.string.r2_editor_card_type_multiple_choice"))
        // The finger must target the edited question and the back control, and
        // the dialog must be shown as the guard.
        assertTrue(scene.contains("demoTarget(targets, TARGET_BACK)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_QUESTION)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_DIALOG)"))
        assertTrue(scene.contains("showLeaveDialog"))
    }

    @Test
    fun theSceneUsesTheRealEditorCopyForWhatItDraws() {
        val scene = source("UnsavedGuardDemo.kt")
        // Category and difficulty copy now come from the real app strings, so
        // the demo cannot drift from the app.
        assertTrue(
            "the editor's own strings replace the demo-local copies",
            !scene.contains("demo_unsaved_guard_edited_hint") &&
                !scene.contains("demo_unsaved_guard_category_label") &&
                !scene.contains("demo_unsaved_guard_category_value") &&
                !scene.contains("demo_unsaved_guard_difficulty_value")
        )
        // The edited state is pointed out by the finger, not by an invented
        // hint under the field.
        assertFalse("no invented hint may sit under the field", scene.contains("edited_hint"))
        // BlockListEditor chrome is drawn through the real resources, not
        // demo-local mirrors, so a real-copy change reaches this scene.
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
        assertFalse(scene.contains("demo_unsaved_guard_block_label"))
        assertFalse(scene.contains("demo_unsaved_guard_text"))
        assertFalse(scene.contains("demo_unsaved_guard_move_block_up"))
        assertFalse(scene.contains("demo_unsaved_guard_move_block_down"))
        assertFalse(scene.contains("demo_unsaved_guard_remove_block"))
        // And from the string files, in both locales: the old
        // "Move block %1$d down" <string> was a PluralsCandidate, and the
        // real move_block_down_named string above replaces it, so no
        // demo-local mirror may return to either file.
        val en = File("src/main/res/values/strings_demo_unsaved_guard.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_unsaved_guard_hi.xml").readText()
        assertFalse(
            "the English file must not redeclare the demo move-block mirrors",
            en.contains("demo_unsaved_guard_move_block_down") ||
                en.contains("demo_unsaved_guard_move_block_up") ||
                en.contains("demo_unsaved_guard_block_label")
        )
        assertFalse(
            "the Hindi file must not redeclare the demo move-block mirrors",
            hi.contains("demo_unsaved_guard_move_block_down") ||
                hi.contains("demo_unsaved_guard_move_block_up") ||
                hi.contains("demo_unsaved_guard_block_label")
        )
        // Delete stays an icon with the real string as its accessible name.
        assertTrue(
            "the delete action must name itself with the real string",
            scene.contains("contentDescription = stringResource(R.string.delete_question)")
        )
        assertFalse(
            "the delete action must not carry a visible text label",
            scene.contains("Text(stringResource(R.string.delete_question))")
        )
        // No answer is ticked, so the warning line shows — but it does not
        // block Save: the form's Save button carries no disabled gate.
        assertTrue(
            "the editor must show the no-answer warning",
            scene.contains("R.string.no_correct_answer_warning")
        )
        assertTrue(
            "the form must rely on the filled options, not a tick",
            scene.contains("is not required to save")
        )
        // Option rows are the real header + Text field, never the invented
        // tinted strip with keyboard-arrow icons.
        assertTrue(scene.contains("Icons.Default.ArrowUpward"))
        assertTrue(scene.contains("Icons.Default.ArrowDownward"))
        assertFalse(scene.contains("surfaceContainerLow"))
        assertFalse(scene.contains("KeyboardArrowUp"))
        // The card-type chips wrap in a FlowRow, as the real picker does.
        assertTrue(scene.contains("FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp))"))
    }

    @Test
    fun theSceneFitsTheStage() {
        val scene = source("UnsavedGuardDemo.kt")
        // The trimmed editor body scrolls in its own DemoScroll viewport,
        // inside the fixed stage; the top bar and the dialog stay fixed.
        assertTrue("the editor body must scroll", scene.contains(".viewport(scroll)"))
        // The preview section is cut from this scene.
        assertFalse("the scene must not draw a preview section", scene.contains("R.string.preview"))
        // A disabled row action is drawn dimmed, as the real editor's are.
        assertTrue(
            "a disabled row action must be dimmed",
            scene.contains("alpha = if (canMoveUp) 1f else 0.38f")
        )
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("UnsavedGuardDemo.kt")
        assertTrue(scene.contains("internal fun UnsavedGuardDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_unsaved_guard.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_unsaved_guard_hi.xml")
        val expected = setOf(
            "demo_unsaved_guard_title",
            "demo_unsaved_guard_body",
            "demo_unsaved_guard_demo_description",
            "demo_unsaved_guard_question_text",
            "demo_unsaved_guard_option_a",
            "demo_unsaved_guard_option_b"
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
        val scene = source("UnsavedGuardDemo.kt")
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
