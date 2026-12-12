package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the bulk move/copy what's-new demo.
 *
 * The scene redraws Browse's move/copy flow out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and the string resources instead and anchor on stable names: the real
 * string ids the move dialog and confirmation use, and the demo-target ids the
 * script taps.
 */
class WhatsNewBulkMoveCopyDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealMoveCopyFlowStrings() {
        val scene = source("BulkMoveCopyDemo.kt")
        // The flow the scene shows is Browse's own: Move action opens the
        // picker (Move/Copy, paper, destination), the cross-paper move warns
        // and discloses the collision rule, and the confirmation names how
        // many questions moved.
        assertTrue(scene.contains("R.string.move"))
        assertTrue(scene.contains("R.string.copy"))
        assertTrue(scene.contains("R.string.paper"))
        assertTrue(scene.contains("R.string.cancel"))
        assertTrue(scene.contains("R.plurals.move_n_questions_to"))
        assertTrue(scene.contains("R.plurals.questions_moved_count"))
        assertTrue(scene.contains("R.string.move_cross_paper_warning"))
        assertTrue(scene.contains("R.string.r2_browse_move_collision_warning"))
        assertTrue(scene.contains("R.string.r2_browse_move_collision_toast"))
    }

    @Test
    fun theSceneMirrorsTheBrowseTopBars() {
        val scene = source("BulkMoveCopyDemo.kt")
        // Normal Browse top bar (BrowseScreen): icon-only Add, Duplicates and
        // Select. Each keeps its spoken name as the icon's content
        // description; neither Duplicates nor Select may come back as a
        // visible top-bar label. The script still enters selection mode by
        // tapping the Select (Checklist) icon, so it stays a demo target.
        assertTrue(
            "normal top bar must draw the Add icon",
            scene.contains("Icons.Default.Add") &&
                scene.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertTrue(
            "normal top bar must draw the Duplicates (CopyAll) icon",
            scene.contains("Icons.Default.CopyAll") &&
                scene.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "normal top bar must draw the Select (Checklist) icon",
            scene.contains("Icons.Default.Checklist") &&
                scene.contains("contentDescription = stringResource(R.string.select)")
        )
        assertFalse(
            "the Select label must not be rendered as visible text in the top bar",
            scene.contains("Text(stringResource(R.string.select))")
        )
        assertFalse(
            "the Duplicates label must not be rendered as visible text in the top bar",
            scene.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "the finger must still tap Select to enter selection mode",
            scene.contains("demoTarget(targets, TARGET_SELECT)")
        )
        // Selection-mode top bar (BrowseScreen): Close navigation, the
        // selected-count title, the MoreVert overflow and SelectAll icons,
        // then the labelled Edit, Move, Export and Delete actions.
        assertTrue(
            "selection top bar must keep the Close navigation icon",
            scene.contains("Icons.Default.Close")
        )
        assertTrue(
            "selection top bar title must name the selected count",
            scene.contains("R.string.n_selected")
        )
        assertTrue(
            "selection top bar must keep the overflow (MoreVert) icon",
            scene.contains("Icons.Default.MoreVert") &&
                scene.contains("contentDescription = stringResource(R.string.of_more_actions)")
        )
        assertTrue(
            "selection top bar must keep the SelectAll icon",
            scene.contains("Icons.Default.SelectAll") &&
                scene.contains("contentDescription = stringResource(R.string.select_all)")
        )
        // The four labelled actions are the real TextButtons, and their labels
        // clip to one line instead of wrapping the bar taller.
        listOf("R.string.edit", "R.string.move", "R.string.export", "R.string.delete")
            .forEach { ref ->
                assertTrue(
                    "$ref must be a labelled action of the bar",
                    scene.contains("DemoSelectionBarAction($ref)") ||
                        scene.contains("TextButton(") && scene.contains(ref)
                )
            }
        assertTrue(
            "the labelled actions must be real TextButtons",
            scene.contains("TextButton(")
        )
        assertFalse(
            "the selection-bar labels must not wrap: plain Text is not the real button",
            Regex("""Text\(\s*text = stringResource\(R\.string\.(edit|export|delete)\b""")
                .containsMatchIn(scene)
        )
    }

    @Test
    fun theQuestionCardDrawsTheRealOptionTextAndTheSixActions() {
        val scene = source("BulkMoveCopyDemo.kt")
        val card = scene.substringAfter("private fun DemoQuestionCard(")
        // The option rows carry the real option text, not a bare letter.
        assertTrue(
            "the option rows must draw their text",
            scene.contains("ROW_ONE_OPTIONS") && scene.contains("ROW_TWO_OPTIONS")
        )
        assertFalse(
            "the option rows must not be letter-only stand-ins",
            scene.contains("DemoOptionRow(label = \"")
        )
        // The correct marker is the app's own verdict colour, not primary.
        assertTrue(
            "the correct-option glyph must use the app's verdict colour",
            card.contains("verdictColors().correctBorder")
        )
        assertFalse(
            "the correct-option glyph must not use the primary colour (the explanation lightbulb's tint aside)",
            card.contains("MaterialTheme.colorScheme.primary") &&
                !card.contains("tint = MaterialTheme.colorScheme.primary")
        )
        // The six row actions, in Browse's own order.
        assertTrue(card.contains("R.string.move_up"))
        assertTrue(card.contains("R.string.move_down"))
        assertTrue(card.contains("R.string.edit_question"))
        assertTrue(card.contains("R.string.browse_move_to_position"))
        assertTrue(card.contains("R.string.browse_add_bookmark"))
        assertTrue(card.contains("R.string.delete_question"))
        val up = card.indexOf("R.string.move_up")
        val down = card.indexOf("R.string.move_down")
        val edit = card.indexOf("R.string.edit_question")
        val toPosition = card.indexOf("R.string.browse_move_to_position")
        val bookmark = card.indexOf("R.string.browse_add_bookmark")
        val delete = card.indexOf("R.string.delete_question")
        assertTrue("move up precedes move down", up in 0 until down)
        assertTrue("move down precedes edit", down in 0 until edit)
        assertTrue("edit precedes move to position", edit in 0 until toPosition)
        assertTrue("move to position precedes bookmark", toPosition in 0 until bookmark)
        assertTrue("bookmark precedes delete", bookmark in 0 until delete)
        // The action row is hidden in selection mode, as real Browse hides
        // it (the options stay): both picked rows must lose their actions.
        assertTrue(
            "the action row must be gated on not selecting",
            card.contains("if (!selectionMode)")
        )
        // Only the Checkbox toggles selection, so only it is the finger target.
        assertTrue(
            "the checkbox itself must be the finger target",
            card.contains("modifier = Modifier.demoTarget(targets, targetName)")
        )
        assertFalse(
            "the stem row must not carry the finger target",
            card.contains(".fillMaxWidth()\n                    .demoTarget(targets, targetName)")
        )
        // The full card draws its explanation under the lightbulb.
        assertTrue(
            "the full card must draw the explanation",
            card.contains("Icons.Default.Lightbulb") &&
                card.contains("R.string.demo_bulk_move_copy_explanation")
        )
        // Only the correct glyph is coloured; the option text stays onSurface.
        val optionRow = scene.substringAfter("private fun DemoOptionRow(")
        assertTrue(
            "only the glyph must take the verdict colour",
            optionRow.contains("color = glyphColor")
        )
        assertFalse(
            "the option label must not take the verdict colour",
            optionRow.contains("color = color")
        )
        // The category title the real card draws at its top, in tertiary.
        assertTrue(
            "the card must draw its category title",
            card.contains("R.string.demo_bulk_move_copy_category")
        )
        assertTrue(
            "the category title must be tertiary",
            card.contains("MaterialTheme.colorScheme.tertiary")
        )
        // One full card and one compact row, so the two-row scene fits.
        assertTrue(
            "the second row must be the compact row",
            scene.contains("compact = true")
        )
        // The checkbox is the real one at its own size.
        assertFalse(
            "the checkbox must not be drawn below its own size",
            card.contains(".size(36.dp)")
        )
        // The search row is Browse's own field.
        assertTrue(
            "the search row must be an OutlinedTextField",
            scene.contains("OutlinedTextField(")
        )
        assertFalse(
            "the scene must not draw a rounded 44 dp search box",
            scene.contains("height(44.dp)")
        )
    }

    @Test
    fun theSceneTargetsMoveActionAndDestination() {
        val scene = source("BulkMoveCopyDemo.kt")
        // The script taps Move to open the picker, then taps a destination
        // category to confirm — the two actions the feature teaches.
        assertTrue(
            "Move action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_MOVE_ACTION)")
        )
        assertTrue(
            "a destination category must be a demo target",
            scene.contains("demoTarget(targets, TARGET_DESTINATION)")
        )
    }

    @Test
    fun theFinalFrameShowsTheMovedConfirmation() {
        val scene = source("BulkMoveCopyDemo.kt")
        // The parked/explanatory frame must leave the moved confirmation
        // visible, not the picker mid-way.
        assertTrue(
            "final frame must show the moved confirmation",
            scene.contains("showConfirmation = true")
        )
        assertTrue(
            "final frame must hide the picker",
            scene.contains("showDialog = false")
        )
    }

    @Test
    fun theMoveLeavesTheSelectionTheWayBrowseDoes() {
        val scene = source("BulkMoveCopyDemo.kt")
        // Confirming the move empties the selection and leaves selection mode on
        // the real screen (BrowseScreen: `selectedIds = emptySet()` then
        // `selectionMode = false`), so the scene must show the normal, icon-only
        // Browse bar over the moved confirmation — not a selection bar with the
        // two picked rows still ticked after they have moved away.
        val afterDestination =
            scene.substringAfter("TARGET_DESTINATION))\n            finger.tap()")
        assertTrue(
            "the destination tap must clear the first picked row",
            afterDestination.contains("selectedOne = false")
        )
        assertTrue(
            "the destination tap must clear the second picked row",
            afterDestination.contains("selectedTwo = false")
        )
        assertTrue(
            "the destination tap must leave selection mode",
            afterDestination.contains("selectionMode = false")
        )
        // The parked frame ends in the same state: the move is done, so the
        // explanatory frame carries no selection the move already emptied.
        val finalFrame =
            scene.substringAfter("finalFrame = {").substringBefore("        script = {")
        assertTrue(
            "the final frame must not hold a selection the move already emptied",
            finalFrame.contains("selectionMode = false") &&
                finalFrame.contains("selectedOne = false") &&
                finalFrame.contains("selectedTwo = false")
        )
    }

    @Test
    fun thePaperMenuOverlaysAndTheDialogBodyScrolls() {
        val scene = source("BulkMoveCopyDemo.kt")
        val dialog = scene.substringAfter("private fun MoveDialogFrame(")
        // The paper field carries the real exposed-dropdown trailing icon,
        // not a static arrow, and its menu overlays under the field instead
        // of expanding the dialog inline.
        assertTrue(
            "the paper field must use the real trailing icon",
            dialog.contains("ExposedDropdownMenuDefaults.TrailingIcon(expanded = showPaperMenu)")
        )
        assertFalse(
            "the paper field must not draw a static arrow icon",
            dialog.contains("Icons.Default.KeyboardArrowDown")
        )
        assertTrue(
            "the paper menu must be positioned from the field's measured bounds",
            dialog.contains("fieldBounds.bottom - boxBounds.top")
        )
        // The dialog body is a bounded scrolling column under its fixed
        // title and Cancel row.
        assertTrue(
            "the dialog body must scroll in a bounded viewport",
            dialog.contains("val dialogScroll") || scene.contains("dialogScroll = remember { DemoScroll() }")
        )
        assertTrue(
            "the dialog content must sit in the scroll viewport",
            dialog.contains(".viewport(dialogScroll)")
        )
        // The script scrolls to the destination before tapping it (the
        // warnings above it may have pushed it below the fold).
        val script = scene.substringAfter("script = {")
        val scrollAt = script.indexOf("dialogScroll.scrollToTarget(targets, TARGET_DESTINATION)")
        assertTrue(
            "the script must scroll to the destination before tapping it",
            scrollAt >= 0 &&
                script.indexOf("targets.center(TARGET_DESTINATION)", scrollAt) > scrollAt
        )
    }

    @Test
    fun theBulkActionSitsAboveTheSearchAndTheCardsScroll() {
        val scene = source("BulkMoveCopyDemo.kt")
        assertTrue(
            "the bulk action must sit above the search row",
            scene.indexOf("MatchInBulkBookmarkActions(") <
                scene.indexOf("DemoSearchRow()")
        )
        assertTrue(
            "the scene must own a DemoScroll for its card list",
            scene.contains("val scroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(scroll)")
        )
        val script = scene.substringAfter("script = {")
        val oneAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_ROW_ONE)")
        val twoAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_ROW_TWO)")
        assertTrue(
            "the script must scroll to each checkbox before tapping it",
            oneAt >= 0 && twoAt > oneAt &&
                script.indexOf("targets.center(TARGET_ROW_ONE)", oneAt) > oneAt &&
                script.indexOf("targets.center(TARGET_ROW_TWO)", twoAt) > twoAt
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_bulk_move_copy.xml"))
        val hi = stringNames(res("values-hi/strings_demo_bulk_move_copy_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_bulk_move_copy_",
            en.isNotEmpty() && en.all { it.startsWith("demo_bulk_move_copy_") }
        )
    }
}
