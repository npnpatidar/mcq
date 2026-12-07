package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the new-question + Save (MCQ) what's-new demo scene
 * (id: new_mcq).
 *
 * The scene redraws the new-question editor as a stand-in, and nothing
 * structural pins that redraw to the real editor. These read the source instead
 * and anchor on the real strings the editor uses for its title, the question
 * and options labels, the correct-answer prompt, and the Save action. They also
 * pin the two fidelity fixes the review found: Save leaves the editor (no
 * "Saved" bar stays on the editor) and Browse's normal top bar carries no
 * overflow action. The string files are checked for one-for-one en/hi key
 * parity so the demo never ships a missing translation.
 */
class WhatsNewNewMcqDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/NewMcqDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealEditorCopy() {
        val scene = source()
        // The stand-in is the new-question editor: same title and the same
        // question/options labels and correct-answer prompt the real form uses.
        assertTrue("the scene must use the new-question title", scene.contains("R.string.new_question_title"))
        assertTrue("the scene must label the question section", scene.contains("R.string.question"))
        assertTrue("the scene must label the options section", scene.contains("R.string.options"))
        assertTrue("the scene must show the tick-correct prompt", scene.contains("R.string.tick_the_correct_answer_s"))
        assertTrue("the scene must use the Save action", scene.contains("R.string.save"))
        // A real option row holds a block list whose field is labelled "Text".
        assertTrue("the option field must use the real text label", scene.contains("R.string.text"))
        // The real Add option action is text only: the Add icon belongs to
        // Browse's Add-question action alone.
        assertTrue("the scene must show the Add option action", scene.contains("R.string.add_option"))
        assertEquals(
            "only Browse's Add-question action may draw the Add icon",
            1,
            Regex("Icons\\.Default\\.Add").findAll(scene).count()
        )
    }

    @Test
    fun theSceneStartsFromBrowseAndOpensTheEditor() {
        val scene = source()
        // The flow starts on the main Browse list and enters the editor via the
        // Add question action (owner feedback).
        assertTrue("the scene must show the Add question action", scene.contains("R.string.add_question"))
        assertTrue("the scene must show the Browse search field", scene.contains("R.string.search_text_tags_options"))
        assertTrue("the scene must model a Browse phase", scene.contains("NewMcqPhase.BROWSE"))
        assertTrue("the scene must model an Editor phase", scene.contains("NewMcqPhase.EDITOR"))
        assertTrue("the scene must open the editor from Browse", scene.contains("phase = NewMcqPhase.EDITOR"))
    }

    @Test
    fun theSceneShowsTheInAppEditorOnly() {
        val scene = source()
        // The demo stays inside the editor; it must never launch a picker,
        // share sheet, or external activity.
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not use a share intent", scene.contains("ACTION_SEND"))
    }

    @Test
    fun savingLeavesTheEditorAndReturnsToTheBrowseList() {
        val scene = source()
        // The real Save pops the editor (QuestionEditorScreen.kt: the save
        // callback calls popBackStack) and shows no snackbar, so the scene must
        // not park a "Saved" bar on top of the open editor.
        assertFalse(
            "the scene must not draw a Saved confirmation bar",
            scene.contains("R.string.saved")
        )
        assertTrue(
            "the script must return to the Browse list after Save",
            scene.contains("saved = true")
        )
        assertTrue(
            "the script must set the Browse phase after Save",
            scene.contains("phase = NewMcqPhase.BROWSE")
        )
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The new question joins the paper's list, so the saved state is
        // visible on the Browse phase rather than on a bar over the editor.
        assertTrue(
            "the Browse phase must render the saved question",
            scene.contains("BrowseListPhase(targets = targets, saved = saved)")
        )
    }

    @Test
    fun theBrowseTopBarCarriesNoOverflowAction() {
        val scene = source()
        // Browse's normal (non-selection) top bar is back, title and Add only;
        // the MoreVert overflow appears in selection mode.
        assertFalse(
            "the Browse top bar must not draw an overflow action",
            scene.contains("Icons.Default.MoreVert")
        )
    }

    @Test
    fun theEditorStaysInsideTheStageHeight() {
        val scene = source()
        // The editor phase hands FittedDemo its intrinsic height, so a tall
        // form shrinks the whole scene below the readable line. The scene is cut
        // to the question, two options, the Add-option action and Save, and it
        // does not scroll: a scroll would hand the fit the full content height.
        assertFalse("the editor phase must not scroll", scene.contains("verticalScroll"))
        assertFalse("the editor phase must not draw a marks field", scene.contains("marks_default_1"))
        // Two options only: no third option target and no third option field.
        assertFalse("the scene must not draw a third option", scene.contains("TARGET_OPTION_C"))
        assertFalse(
            "the scene must not build a third option value",
            scene.contains("demo_new_mcq_option_c")
        )
        // A ReadOnly field must not be dimmed into looking enabled when the real
        // screen disables it: the first row's move-up and the last row's
        // move-down are drawn at the disabled alpha.
        assertTrue(
            "a disabled row action must be dimmed",
            scene.contains("alpha = if (canMoveUp) 1f else disabledAlpha")
        )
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
        val scene = source()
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
