package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for the editor-queue Prev/Next what's-new demo.
 *
 * The scene is a hand-drawn stand-in for the real editor top bar and question,
 * so these pin it to the real queue controls and position string, and to the
 * scripted move-to-next behaviour. They also pin the fidelity fixes the review
 * found: the editor body scrolls in its viewport, the passage/difficulty fields
 * that drifted are gone, the option label is drawn as the real row draws it,
 * the Add option action is enabled, and the card copy uses the counter's own
 * shape (2/5). Resource key parity is checked so the en/hi pair stays 1:1.
 */
class WhatsNewEditorQueueDemoParityTest {

    private fun demo(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/EditorQueueDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""").findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealEditorQueueControls() {
        val scene = demo()
        assertTrue(
            "editor title must use the real edit_question_title string",
            scene.contains("R.string.edit_question_title")
        )
        assertTrue(
            "position must use the real editor_queue_position string",
            scene.contains("R.string.editor_queue_position")
        )
        assertTrue("Prev must use the real prev string", scene.contains("R.string.prev"))
        assertTrue("Next must use the real next string", scene.contains("R.string.next"))
        // BlockListEditor / EditorViewModel copy is drawn through the real
        // resources, not demo-local mirrors.
        assertTrue("the block field must use the real text string", scene.contains("R.string.text"))
        assertTrue(
            "a blocked move must use the real editor_move_invalid string",
            scene.contains("R.string.editor_move_invalid")
        )
        assertFalse(scene.contains("demo_editor_queue_text"))
        assertFalse(scene.contains("demo_editor_queue_move_invalid"))
    }

    @Test
    fun theSceneFitsTheStageWithTheQueueControlsInContext() {
        val scene = demo()
        // The editor body scrolls in its own DemoScroll viewport, as the real
        // form scrolls; the queue top bar stays fixed above it.
        assertTrue("the editor body must scroll", scene.contains(".viewport(scroll)"))
        assertTrue("the script must scroll to targets", scene.contains("scrollToTarget(targets, TARGET_QUESTION)"))
        assertTrue("must show question label", scene.contains("R.string.question"))
        assertTrue("must show options section", scene.contains("R.string.options"))
        assertTrue("must show correct-answer hint", scene.contains("R.string.tick_the_correct_answer_s"))
        assertTrue("must show save action", scene.contains("R.string.save"))
        assertTrue("must show delete action", scene.contains("R.string.delete_question"))
        // The drifting fields the review found are no longer drawn, so their
        // copy cannot drift: no "Passage" label that the real screen spells
        // "Assign to passage", and no hardcoded English difficulty value.
        assertFalse(
            "the scene must not label the passage field with the short string",
            scene.contains("stringResource(R.string.passage)")
        )
        assertFalse(
            "the scene must not draw a hardcoded English difficulty value",
            scene.contains("\"Medium\"")
        )
    }

    @Test
    fun theSceneScriptsNextToMoveToTheNextQuestion() {
        val scene = demo()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        // Starts on question 2/5 and moves through the queue.
        assertTrue("script must start at queue index 1 (2/5)", scene.contains("index = 1"))
        assertTrue("tapping Next must advance to queue index 2 (3/5)", scene.contains("index = 2"))
        assertTrue("script must continue to queue index 3 (4/5)", scene.contains("index = 3"))
        // The finger lands on the Next control.
        assertTrue("Next must be a demo target", scene.contains("demoTarget(targets, TARGET_NEXT)"))
        assertTrue("script must move the finger to Next", scene.contains("targets.center(TARGET_NEXT)"))
        // Shows save/move feedback: the real screen names an in-flight move
        // and reports a saved move as a snackbar.
        assertTrue("must show moving/saving progress", scene.contains("R.string.moving_progress"))
        assertTrue("must show saved feedback", scene.contains("R.string.saved"))
        assertTrue(
            "the moving label must be the real operation label string",
            scene.contains("stringResource(R.string.moving_progress)")
        )
        // The saved move is shown as the real screen shows it: a snackbar, not
        // an inline line of coloured text.
        assertTrue(
            "the saved flash must be drawn as a snackbar",
            scene.contains("inverseSurface")
        )
        // Final frame shows the next question.
        assertTrue("final frame must show the next question", scene.contains("finalFrame"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The three real move outcomes are all played: a clean Next just moves
        // (no save, no snackbar), a dirty invalid Next is refused with the
        // real blocked-move line, and only the corrected form saves on Next.
        assertTrue("a blocked move must show the real message", scene.contains("R.string.editor_move_invalid"))
        assertTrue("the script must clear the question to make it invalid", scene.contains("questionBlanked = true"))
        assertTrue("the script must show the blocked message", scene.contains("moveError = true"))
        assertTrue("the script must correct the question", scene.contains("questionEdited = true"))
        // Question 3/5's ticked answer is option B, and B reads "7".
        assertTrue("q3 must tick option B", scene.contains("2 -> 1 // 7 continents (option B)"))
        val enStrings = File("src/main/res/values/strings_demo_editor_queue.xml").readText()
        assertTrue(
            "q3 option B must read 7, the ticked answer",
            enStrings.contains("demo_editor_queue_q3_opt_b\">7<")
        )
        assertFalse("the unlabelled field box must be gone", scene.contains("OutlinedFieldBox"))
    }

    @Test
    fun theOptionRowIsDrawnAsTheRealRowDrawsIt() {
        val scene = demo()
        // The real label is a plain text that takes the row width, not a
        // secondaryContainer chip.
        assertTrue(
            "the option label must use the real option_label string",
            scene.contains("R.string.option_label")
        )
        assertFalse(
            "the option label must not be drawn as a chip",
            scene.contains("secondaryContainer")
        )
        // The real Add option action is always enabled.
        assertFalse("Add option must not be drawn disabled", scene.contains("enabled = false"))
        // A disabled row action is drawn dimmed, as the real editor's are.
        assertTrue(
            "a disabled row action must be dimmed",
            scene.contains("alpha = 0.38f")
        )
    }

    @Test
    fun demoStringsHaveOneToOneEnHiParity() {
        val en = stringNames("src/main/res/values/strings_demo_editor_queue.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_editor_queue_hi.xml")
        assertEquals("en and hi demo string keys must match 1:1", en, hi)

        val required = setOf(
            "demo_editor_queue_title",
            "demo_editor_queue_body",
            "demo_editor_queue_demo_description",
            "demo_editor_queue_question_two",
            "demo_editor_queue_q2_opt_a",
            "demo_editor_queue_q2_opt_b",
            "demo_editor_queue_question_three",
            "demo_editor_queue_q3_question_edited",
            "demo_editor_queue_q3_opt_a",
            "demo_editor_queue_q3_opt_b",
            "demo_editor_queue_question_four",
            "demo_editor_queue_q4_opt_a",
            "demo_editor_queue_q4_opt_b"
        )
        assertEquals("demo string key set must match the known keys", required, en)
    }

    @Test
    fun demoCopyNamesQueuePositionAndNextMove() {
        val en = File("src/main/res/values/strings_demo_editor_queue.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_editor_queue_hi.xml").readText()
        // The copy must explain the core behaviour: position in queue, Next
        // saves and moves to the next question, Prev goes back, no return to list.
        // It uses the counter's own shape (2/5), not a spelled-out "2 of 5".
        assertTrue("en must mention position like 2/5", en.contains("2/5"))
        assertFalse("en must not spell the position out", en.contains("2 of 5"))
        assertTrue("en must mention Next", en.contains("Next"))
        assertTrue("en must mention save and move", en.contains("save your change and move to the next question"))
        assertTrue("en must mention Prev", en.contains("Prev"))
        assertTrue("en must mention without returning to the list", en.contains("without returning to the list"))
        assertTrue("hi must mention Next", hi.contains("Next"))
        assertTrue("hi must mention Prev", hi.contains("Prev"))
        assertTrue("hi must mention 2/5", hi.contains("2/5"))
        assertTrue("hi must mention लिस्ट", hi.contains("लिस्ट"))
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
        val scene = demo()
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
