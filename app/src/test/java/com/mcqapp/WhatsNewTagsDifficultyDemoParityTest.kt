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
 * script taps, and the fidelity points the review found (the chip keeps the
 * typed spelling; difficulty, marks and tags keep the real order inside a
 * scrolling form; the difficulty menu is a popup, not inline content).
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
    fun theSceneScrollsInTheRealFormOrderWithAPopupMenu() {
        val scene = source("TagsDifficultyDemo.kt")
        // The trimmed form body scrolls in its own DemoScroll viewport, as
        // the real editor's column scrolls; the top bar stays fixed.
        assertTrue("the form body must scroll", scene.contains(".viewport(scroll)"))
        assertTrue("the script must scroll to targets", scene.contains("scrollToTarget(targets, TARGET_MARKS)"))
        // The cut parts of the form are gone.
        assertFalse("the question field is cut", scene.contains("R.string.question"))
        assertFalse("the options section is cut", scene.contains("R.string.options"))
        assertFalse("the card-type picker is cut", scene.contains("R.string.r2_editor_card_type"))
        assertFalse("the explanation is cut", scene.contains("R.string.explanation"))
        // Shown parts keep the real relative order: difficulty, marks, tags.
        val difficulty = scene.indexOf("stringResource(R.string.difficulty)")
        val marks = scene.indexOf("stringResource(R.string.marks_default_1)")
        val tags = scene.indexOf("stringResource(R.string.tags_comma_separated)")
        assertTrue("difficulty must come before marks", difficulty in 0 until marks)
        assertTrue("marks must come before tags", marks in 0 until tags)
        // The menu is a popup overlay anchored below the field (never an
        // inline card pushing the form down), plain rows with the real
        // exposed-dropdown trailing icon, and picking closes it.
        assertTrue(
            "the picker is drawn as a popup",
            scene.contains("DifficultyPicker(") &&
                scene.contains("selectedRes = difficultyRes") &&
                scene.contains("scroll = menuScroll")
        )
        assertTrue("the picker must hang below the measured field", scene.contains("fieldBounds.bottom - rootBounds.top"))
        assertTrue("the field must use the real trailing icon", scene.contains("ExposedDropdownMenuDefaults.TrailingIcon"))
        assertFalse("menu rows must not be highlighted", scene.contains("secondaryContainer"))
        assertTrue("picking closes the menu", scene.contains("difficultyOpen = false"))
    }

    @Test
    fun theDifficultyPickerIsBoundedToTheRemainingStageSpace() {
        val scene = source("TagsDifficultyDemo.kt")
        // The picker rows scroll in their own bounded DemoScroll viewport
        // and the picker height is capped to the stage space remaining
        // below the field (mirroring CategoryScopeDemo), so HI/large-font
        // labels fit every stage height from the 260 dp floor to 480 dp.
        assertTrue(
            "the picker must own a DemoScroll",
            scene.contains("val menuScroll = remember { DemoScroll() }")
        )
        val picker = scene.substringAfter("private fun DifficultyPicker(")
        assertTrue(
            "the picker rows must scroll inside the bound",
            picker.contains(".viewport(scroll)") && scene.contains("scroll = menuScroll")
        )
        assertTrue(
            "the picker must be bounded to the space below the field",
            scene.contains("(rootBounds.bottom - fieldBounds.bottom).coerceAtLeast(0f)")
        )
        assertTrue(
            "the picker height must stay bounded to the remaining space",
            scene.contains("heightIn(") && scene.contains("maxMenuHeightPx")
        )
        // The script scrolls Hard into view inside the bounded picker
        // before the finger moves onto and taps it.
        val script = scene.substringAfter("script = {")
        val menuScrollStep = script.indexOf("menuScroll.scrollToTarget(targets, TARGET_HARD)")
        assertTrue(
            "the script must scroll to Hard inside the picker before tapping it",
            menuScrollStep >= 0 &&
                script.indexOf("targets.center(TARGET_HARD)", menuScrollStep) > menuScrollStep
        )
    }

    @Test
    fun theAddTagActionIsEnabledOnlyWithADraft() {
        val scene = source("TagsDifficultyDemo.kt")
        // The real Add tag action is enabled only while the draft is not blank,
        // so the script taps the field first and types a draft.
        assertTrue(
            "the Add tag action must be enabled by the draft",
            scene.contains("enabled = draftFraction > 0f")
        )
        assertTrue("the script must tap the field before Add", scene.contains("finger.tap()"))
    }

    @Test
    fun theMarksFieldIsTappedThenTyped() {
        val scene = source("TagsDifficultyDemo.kt")
        // The real marks field is tapped to focus it, then typed in: the
        // script taps the field first and only then sets the value.
        val script = scene.substringAfter("script = {", "")
        val marksStep = script.substringAfter("TARGET_MARKS").substringBefore("delay(900)")
        val tap = marksStep.indexOf("finger.tap()")
        val typed = marksStep.indexOf("marks = \"2\"")
        assertTrue("the marks step must tap the field", tap >= 0)
        assertTrue("the marks value must be typed after the tap", typed > tap)
    }

    @Test
    fun theFinalFrameShowsTheAddedTagAndAdjustedDifficultyAndMarks() {
        val scene = source("TagsDifficultyDemo.kt")
        val finalFrame = scene.substringAfter("finalFrame = {", "").substringBefore("script = {")
        assertTrue("final frame must clear the draft", finalFrame.contains("draftFraction = 0f"))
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

    /**
     * Round 9 repair: the difficulty pick is a tap on the menu's own row.
     *
     * The real field opens an ExposedDropdownMenu and the learner taps the
     * level's row, which writes it and closes the menu. The scene used to change
     * the difficulty with no finger action at all, so the pick had no tap to
     * answer: the Hard row is now a registered target the script moves onto,
     * taps, and answers with the real Hard label and a closed menu.
     */
    @Test
    fun theDifficultyPickIsATapOnTheMenusOwnHardRow() {
        val scene = source("TagsDifficultyDemo.kt")
        val script = scene.substringAfter("script = {")
        assertTrue(
            "the picker must take the scene's targets",
            scene.contains("DifficultyPicker(") &&
                scene.contains("selectedRes = difficultyRes") &&
                scene.contains("targets = targets") &&
                scene.contains("scroll = menuScroll")
        )
        assertTrue(
            "the Hard row must be a demo target",
            scene.contains("demoTarget(targets, TARGET_HARD)")
        )
        assertTrue(
            "the Hard row must carry the real difficulty label",
            scene.contains("optionRes == R.string.r2_editor_difficulty_hard")
        )
        val pickStep = script.substringAfter("difficultyOpen = true").substringBefore("marks = \"2\"")
        assertTrue(
            "the script must move onto the Hard row",
            pickStep.contains("finger.moveTo(targets.center(TARGET_HARD))")
        )
        assertTrue("the script must tap the Hard row", pickStep.contains("finger.tap()"))
        assertTrue(
            "the pick must set the real Hard label",
            pickStep.contains("difficultyRes = R.string.r2_editor_difficulty_hard")
        )
        assertTrue("the pick must close the menu", pickStep.contains("difficultyOpen = false"))
    }

    /**
     * Round 9 repair: the first tap lands on the Add tag field itself.
     *
     * The field is the control the learner taps before typing, so it carries
     * the demo target and the finger moves onto its centre. Aiming the tap at an
     * offset from the Add button left it pointing beside the control.
     */
    @Test
    fun theTagFieldTapLandsOnTheFieldItself() {
        val scene = source("TagsDifficultyDemo.kt")
        assertTrue(
            "the Add tag field must be a demo target",
            scene.contains("demoTarget(targets, TARGET_TAG_FIELD)")
        )
        val tagStep = scene.substringAfter("script = {").substringAfter("TARGET_TAG_FIELD")
            .substringBefore("finger.tap()")
        assertTrue(
            "the script must move onto the field",
            tagStep.contains("finger.moveTo(targets.center(TARGET_TAG_FIELD))")
        )
        assertFalse(
            "the script must not aim the field tap at an offset",
            Regex("""finger\.moveTo\(.*Offset""").containsMatchIn(tagStep)
        )
        // The field stays blank until the draft is typed, exactly as the real
        // field does: the draft lands in the field, not in the chip.
        assertTrue(
            "the field must be drawn from the typing draft",
            scene.contains("value = draftText") && scene.contains("draftFraction = step / 10f")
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
        val scene = source("TagsDifficultyDemo.kt")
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
