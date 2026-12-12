package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the selection-and-bulk-action what's-new demo scene.
 *
 * The scene redraws Browse's selection mode out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the real icon-only top-bar
 * affordances that enter selection mode, the real overflow/bulk-action copy,
 * the real selection bar's text actions, and the real selection count label.
 * The string files are also checked for one-for-one en/hi key parity so the
 * demo never ships a missing translation.
 */
class WhatsNewSelectionBulkDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/SelectionBulkDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneEntersSelectionThroughTheRealSelectAffordance() {
        val scene = source()
        // Browse's normal top bar is icon-only after the paper title: Add,
        // Duplicates (CopyAll) and Select (Checklist), in that order. The
        // finger enters selection mode through the Checklist icon, never via
        // a long-press gesture, and neither Duplicates nor Select carries a
        // visible text label any more.
        assertTrue(
            "the scene must use Browse's real Select action",
            scene.contains("R.string.select")
        )
        assertTrue(
            "the scene must use the real Checklist icon for Select",
            scene.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "the scene must use the real CopyAll icon for Duplicates",
            scene.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "the scene must label Duplicates with the real copy",
            scene.contains("R.string.duplicates_title")
        )
        assertTrue(
            "the scene must show the real Add action in the normal bar",
            scene.contains("Icons.Default.Add") && scene.contains("R.string.add_question")
        )
        val addIndex = scene.indexOf("Icons.Default.Add")
        val duplicatesIndex = scene.indexOf("Icons.Default.CopyAll")
        val checklistIndex = scene.indexOf("Icons.Default.Checklist")
        assertTrue(
            "the normal bar must read Add, then Duplicates, then Select",
            addIndex >= 0 && addIndex < duplicatesIndex && duplicatesIndex < checklistIndex
        )
        assertFalse(
            "the scene must not show a visible Select text label",
            scene.contains("Text(stringResource(R.string.select))")
        )
        assertFalse(
            "the scene must not show a visible Duplicates text label",
            scene.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "the scene must show the real selected-count title",
            scene.contains("R.string.n_selected")
        )
        assertTrue(
            "selection mode must close through the real Close icon",
            scene.contains("Icons.Default.Close")
        )
        assertFalse(
            "the scene must not invent a long-press affordance",
            scene.contains("onLongClick") || scene.contains("detectTapGestures")
        )
    }

    @Test
    fun theSceneShowsRealBulkActionsInTheOverflowMenu() {
        val scene = source()
        // The overflow is the real bulk-action menu entry point in selection mode.
        assertTrue(
            "the scene must use the real overflow action icon",
            scene.contains("Icons.Default.MoreVert")
        )
        assertTrue(
            "the scene must label the overflow with the real copy",
            scene.contains("R.string.of_more_actions")
        )
        // Browse's selection bar keeps Select all as an icon and Edit, Move,
        // Export and Delete as (visible) text actions after the overflow.
        assertTrue(
            "the scene must use the real Select-all icon",
            scene.contains("Icons.Default.SelectAll") && scene.contains("R.string.select_all")
        )
        listOf(
            "R.string.edit",
            "R.string.move",
            "R.string.export",
            "R.string.delete"
        ).forEach { ref ->
            assertTrue("selection-bar action $ref must appear as text", scene.contains(ref))
        }
        val selectAllIndex = scene.indexOf("Icons.Default.SelectAll")
        // The four text buttons are the real TextButton actions, in the real
        // bar order after the overflow and Select all.
        listOf("R.string.edit", "R.string.move", "R.string.export", "R.string.delete")
            .forEach { ref ->
                assertTrue(
                    "$ref must be a real text button",
                    scene.contains("DemoSelectionBarAction($ref)")
                )
            }
        val editIndex = scene.indexOf("DemoSelectionBarAction(R.string.edit)")
        val moveIndex = scene.indexOf("DemoSelectionBarAction(R.string.move)")
        val exportIndex = scene.indexOf("DemoSelectionBarAction(R.string.export)")
        val deleteIndex = scene.indexOf("DemoSelectionBarAction(R.string.delete)")
        assertTrue(
            "the selection bar must read overflow, Select all, Edit, Move, Export, Delete",
            selectAllIndex >= 0 &&
                selectAllIndex < editIndex &&
                editIndex < moveIndex &&
                moveIndex < exportIndex &&
                exportIndex < deleteIndex
        )
        // The menu shows real Browse bulk actions.
        listOf(
            "R.string.browse_select_range",
            "R.string.browse_invert_selection",
            "R.string.browse_bulk_bookmark",
            "R.string.r2_browse_add_tag",
            "R.string.browse_bulk_duplicate",
            "R.string.browse_bulk_assign_passage",
            "R.string.browse_bulk_unassign_passage"
        ).forEach { ref ->
            assertTrue("bulk action $ref must appear in the menu", scene.contains(ref))
        }
    }

    @Test
    fun theQuestionCardFollowsTheRealSelectionBehaviour() {
        val scene = source()
        val card = scene.substringAfter("private fun DemoBrowseQuestionCard(")
        // The option rows carry the real option text, not a bare letter: the
        // real card draws each option's text beside its glyph.
        assertTrue(
            "the option rows must draw their text",
            scene.contains("ROW_ONE_OPTIONS") && scene.contains("ROW_TWO_OPTIONS")
        )
        assertFalse(
            "the option rows must not be letter-only stand-ins",
            scene.contains("DemoOptionRow(label = \"")
        )
        // The correct marker is the app's own verdict colour.
        assertTrue(
            "the correct-option glyph must use the app's verdict colour",
            scene.contains("verdictColors().correctBorder")
        )
        // The row's action row is hidden while selecting, as Browse hides it.
        assertTrue(
            "the action row must be hidden while selecting",
            card.contains("if (!selectionMode)")
        )
        // In normal mode the card draws the real six actions through the
        // shared drawing, start-aligned — never three end-aligned icons.
        assertTrue(
            "normal mode must draw the shared six row actions",
            card.contains("DrawnRowActions()")
        )
        assertFalse(
            "the action row must not be end-aligned",
            card.contains("Arrangement.End")
        )
        assertFalse(
            "the action icons must not be the shrunken 18 dp stand-ins",
            card.contains("Modifier.size(18.dp)")
        )
        // Only the Checkbox toggles selection in real Browse (the card has
        // no click), so only the checkbox carries the finger target.
        assertTrue(
            "the checkbox itself must be the finger target",
            card.contains("modifier = Modifier.demoTarget(targets, targetName)")
        )
        assertFalse(
            "the stem row must not carry the finger target",
            card.contains(".fillMaxWidth()\n                    .demoTarget(targets, targetName)")
        )
        // The card starts with the real category header row and draws each
        // row's explanation under its lightbulb.
        assertTrue(
            "the card must draw its category header",
            card.contains("R.string.demo_selection_bulk_category") &&
                card.contains("MaterialTheme.colorScheme.tertiary")
        )
        assertTrue(
            "each card must draw its own explanation",
            scene.contains("explanationRes = EXPLANATION_ONE") &&
                scene.contains("explanationRes = EXPLANATION_TWO") &&
                card.contains("Icons.Default.Lightbulb")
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
        // The checkbox is the real one at its own size, not a 36 dp stand-in.
        assertFalse(
            "the checkbox must not be drawn below its own size",
            card.contains(".size(36.dp)")
        )
        // The index is labelLarge at the real weight, not semi-bold.
        assertFalse(
            "the row index must not be semi-bold",
            card.contains("fontWeight = FontWeight.SemiBold")
        )
    }

    @Test
    fun theSearchRowIsBrowsesOwnFieldAndTheMenuIsAnchored() {
        val scene = source()
        // The search row is Browse's OutlinedTextField with its floating label
        // and a clear button that clears it, not a drawn 44 dp box.
        assertTrue(
            "the search row must be an OutlinedTextField",
            scene.contains("OutlinedTextField(")
        )
        assertTrue(
            "the clear action must be a real IconButton that clears the field",
            scene.contains("IconButton(onClick = { typed = \"\" })")
        )
        assertFalse(
            "the scene must not draw a rounded 44 dp search box",
            scene.contains("height(44.dp)")
        )
        // The overflow menu hangs under the button that opened it.
        assertFalse(
            "the menu must not be pinned by a guessed dp offset",
            scene.contains("top = 48.dp")
        )
        assertTrue(
            "the scene must measure the overflow button",
            scene.contains("overflowBounds")
        )
        assertTrue(
            "the menu must be placed from the button's measured bounds",
            scene.contains("overflowBounds.bottom - rootBounds.top")
        )
        // The menu is end-aligned and width-bounded so its longest label
        // cannot run past the stage's right clip, and it carries no dead
        // scale arithmetic (the fixed stage draws at scale 1).
        assertTrue(
            "the menu must be width-bounded",
            scene.contains("widthIn(max = 272.dp)")
        )
        assertFalse(
            "the menu placement must not divide by a root scale",
            scene.contains("rootWidth") || scene.contains("/ scale")
        )
    }

    @Test
    fun theBodyCopyNamesTheRealMenuAndBarActions() {
        val en = File("src/main/res/values/strings_demo_selection_bulk.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_selection_bulk_hi.xml").readText()
        // Move is a top-bar text button, never a menu item, so the copy must not
        // say the menu moves them together.
        assertFalse(
            "the copy must not say the menu moves them together",
            en.contains("move them together")
        )
        assertTrue("the copy must name bookmarking", en.contains("bookmark"))
        assertTrue("the copy must name adding a tag", en.contains("add a tag"))
        assertTrue("the copy must name duplicating", en.contains("duplicate"))
        assertTrue(
            "the copy must name the bar's move action",
            en.contains("move")
        )
        assertTrue(
            "the copy must name the bar's export action",
            en.contains("export")
        )
        assertFalse(
            "the Hindi copy must not say the menu takes them together",
            hi.contains("\u0938\u093e\u0925 \u092e\u0947\u0902 \u0932\u0947 \u091c\u093e\u090f\u0901")
        )
        assertTrue(
            "the Hindi copy must name the bar's move action",
            hi.contains("\u0938\u094d\u0925\u093e\u0928\u093e\u0902\u0924\u0930\u093f\u0924")
        )
    }

    @Test
    fun theSceneEndsWithTwoSelectedAndTheMenuOpen() {
        val scene = source()
        // The final frame is the explanatory frame: two questions selected and
        // the bulk-action menu open, with the finger hidden.
        assertTrue("final frame must enter selection mode", scene.contains("selectionMode = true"))
        assertTrue("final frame must select the first question", scene.contains("selectedOne = true"))
        assertTrue("final frame must select the second question", scene.contains("selectedTwo = true"))
        assertTrue("final frame must show the bulk-action menu", scene.contains("menuOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
    }

    @Test
    fun theBulkActionSitsAboveTheSearchAndTheCardsScroll() {
        val scene = source()
        // Real Browse keeps the bulk action above the sticky search row.
        assertTrue(
            "the bulk action must sit above the search row",
            scene.indexOf("MatchInBulkBookmarkActions(") <
                scene.indexOf("DemoSearchRow()")
        )
        // The cards sit in the list's DemoScroll viewport, and the script
        // scrolls each checkbox into view before tapping it.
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
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_selection_bulk.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_selection_bulk_hi.xml")
        val expected = setOf(
            "demo_selection_bulk_title",
            "demo_selection_bulk_body",
            "demo_selection_bulk_demo_description",
            "demo_selection_bulk_paper_title",
            "demo_selection_bulk_question_one",
            "demo_selection_bulk_question_two",
            "demo_selection_bulk_q1_a",
            "demo_selection_bulk_q1_b",
            "demo_selection_bulk_q1_c",
            "demo_selection_bulk_q1_d",
            "demo_selection_bulk_q2_a",
            "demo_selection_bulk_q2_b",
            "demo_selection_bulk_q2_c",
            "demo_selection_bulk_q2_d",
            "demo_selection_bulk_category",
            "demo_selection_bulk_explanation_q1",
            "demo_selection_bulk_explanation_q2"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        // The copy names the icon the finger taps: Select has no visible
        // label in Browse any more, so the body and the spoken description
        // must say "checklist icon" in both locales, not a tap on "Select".
        val enText = File("src/main/res/values/strings_demo_selection_bulk.xml").readText()
        val hiText = File("src/main/res/values-hi/strings_demo_selection_bulk_hi.xml").readText()
        assertTrue(
            "the English copy must name the checklist icon",
            enText.contains("checklist icon")
        )
        assertTrue(
            "the Hindi copy must name the checklist icon",
            hiText.contains("चेकलिस्ट आइकन")
        )
    }
}
