package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new rich-table-cell demo.
 *
 * The scene redraws the editor's table-cell editing flow with its own
 * composables, so nothing structural pins that redraw to the real editor.
 * These read the source and string resources instead and anchor on stable
 * markers: the real cell-editor labels/tokens the editor uses, and the fidelity
 * fixes the review found (the table toolbar and chip grid, the structure
 * dialog step, the bottom save/delete row, the cell field as a text field).
 */
class WhatsNewRichTableCellDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealTableCellEditorLabels() {
        val scene = source("RichTableCellDemo.kt")
        // The cell editor comes from the real editor strings, not demo-local
        // literals, so the scene stays faithful to the table-cell editor.
        assertTrue(scene.contains("R.string.table_dimensions"))
        assertTrue(scene.contains("R.string.table_cell_label"))
        assertTrue(scene.contains("R.string.chem_editor_cell_menu"))
        assertTrue(scene.contains("R.string.chem_editor_cell_text"))
        assertTrue(scene.contains("R.string.chem_editor_cell_formula"))
        assertTrue(scene.contains("R.string.chem_editor_cell_image"))
        assertTrue(scene.contains("R.string.chem_editor_cell_structure"))
        assertTrue(scene.contains("R.string.chem_editor_cell_token_structure"))
        assertTrue(scene.contains("R.string.done"))
        assertTrue(scene.contains("R.string.close"))
        // The structure dialog's own copy, and the template it seeds from.
        assertTrue(scene.contains("R.string.chem_editor_cell_structure_title"))
        assertTrue(scene.contains("R.string.chem_editor_cell_insert"))
        assertTrue(scene.contains("R.string.chem_editor_template"))
        assertTrue(scene.contains("R.string.chem_editor_smiles"))
        assertTrue(scene.contains("ChemTemplates.BENZENE"))
        // The finger must target the cell, the menu, the Structure option, the
        // dialog's Insert and Done.
        assertTrue(scene.contains("demoTarget(targets, TARGET_CELL)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_MENU)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_STRUCTURE_OPTION)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_INSERT)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_DONE)"))
        // The editor/menu/dialog/inserted states must be present.
        assertTrue(scene.contains("editorOpen"))
        assertTrue(scene.contains("menuOpen"))
        assertTrue(scene.contains("structureDialogOpen"))
        assertTrue(scene.contains("structureInserted"))
    }

    @Test
    fun theSceneOpensOnTheMainQuestionEditorScreen() {
        val scene = source("RichTableCellDemo.kt")
        // The demo must start on the full question editor, not an isolated
        // table snippet, so the real editor chrome is present.
        assertTrue(scene.contains("R.string.edit_question_title"))
        assertTrue(scene.contains("R.string.category"))
        assertTrue(scene.contains("R.string.question"))
        assertTrue(scene.contains("R.string.add_block"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        assertTrue(scene.contains("R.string.prev"))
        assertTrue(scene.contains("R.string.next"))
        assertTrue(scene.contains("R.string.save"))
    }

    @Test
    fun theTopBarCarriesNoSaveOrDeleteIcon() {
        val scene = source("RichTableCellDemo.kt")
        val topBar = scene.substringAfter("private fun EditorTopBar()").substringBefore("private fun BlockRow")
        assertTrue("the top bar must keep Back", topBar.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertFalse("the top bar must not draw a delete icon", topBar.contains("Icons.Default.Delete"))
        assertFalse("the top bar must not draw a save check icon", topBar.contains("Icons.Default.Check"))
        // Save and Delete are redrawn in the bottom row, as the real editor has
        // them, with the real string as the delete's accessible name.
        assertTrue(
            "the bottom row must keep the delete action",
            scene.contains("contentDescription = stringResource(R.string.delete_question)")
        )
        assertFalse(
            "the delete action must not carry a visible text label",
            scene.contains("Text(stringResource(R.string.delete_question))")
        )
    }

    @Test
    fun theTableBlockHasTheRealToolbarAndChipGrid() {
        val scene = source("RichTableCellDemo.kt")
        val tableBlock = scene.substringAfter("private fun TableBlock(").substringBefore("private fun TableCellChip")
        // The real block shows the dimensions plus four toolbar actions.
        assertTrue("the table must show its dimensions", tableBlock.contains("R.string.table_dimensions"))
        assertTrue("the table must have an add-row action", tableBlock.contains("R.string.table_add_row_named"))
        assertTrue("the table must have a remove-row action", tableBlock.contains("R.string.table_remove_row_named"))
        assertTrue("the table must have an add-column action", tableBlock.contains("R.string.table_add_column_named"))
        assertTrue("the table must have a remove-column action", tableBlock.contains("R.string.table_remove_column_named"))
        // The grid draws one chip per cell, with no header row and no dividers.
        assertTrue("the table must draw cell chips", tableBlock.contains("TableCellChip("))
        assertFalse("the table must not draw a header row", tableBlock.contains("HeaderCell"))
        assertFalse("the table must not draw column dividers", tableBlock.contains("width(1.dp)"))
        assertFalse("the table must not tint a header row", tableBlock.contains("surfaceContainerLow"))
    }

    @Test
    fun theSelectedCellIsMarkedByItsBorderOnly() {
        val scene = source("RichTableCellDemo.kt")
        // The real chip keeps surfaceVariant and thickens its border to 2 dp
        // primary for the active cell; it never tints the background.
        val chip = scene.substringAfter("private fun TableCellChip(")
        assertTrue("the chip must keep the real chip colour", chip.contains("surfaceVariant"))
        assertTrue("the active chip must use the primary border", chip.contains("MaterialTheme.colorScheme.primary"))
        assertFalse(
            "the active chip must not use a tint",
            chip.contains("secondaryContainer")
        )
    }

    @Test
    fun theStructureDialogStepComesBeforeTheToken() {
        val scene = source("RichTableCellDemo.kt")
        val script = scene.substringAfter("script = {", "")
        // The menu opens the dialog; the token only lands after Insert.
        assertTrue("the menu must open the structure dialog", script.contains("structureDialogOpen = true"))
        assertTrue("the script must tap Insert", script.contains("TARGET_INSERT"))
        val insertStep = script.substringAfter("structureDialogOpen = true").substringBefore("structureInserted = true")
        assertTrue("Insert is tapped before the token lands", insertStep.contains("finger.tap()"))
        // The dialog is drawn as its own step, not skipped.
        assertTrue("the scene must draw the structure dialog", scene.contains("CellStructureDialogCard(targets = targets)"))
        assertTrue("the dialog must offer Cancel", scene.contains("R.string.cancel"))
    }

    @Test
    fun theActiveCellMenuAndDialogFieldsMatchTheRealEditor() {
        val scene = source("RichTableCellDemo.kt")
        // The active cell defaults to the last cell, so (2,2) is selected from
        // the start and stays selected after Done — never tied to the dialogs.
        assertTrue("cell (2,2) must start selected", scene.contains("cellSelected = true"))
        assertFalse(
            "selection must not depend on the editor dialogs",
            scene.contains("editorOpen || structureDialogOpen")
        )
        // Only the Template field is a dropdown; the other chem fields are plain.
        val chemField = scene.substringAfter("private fun ChemFieldRow(")
            .substringBefore("private fun TableToolbarIcon")
        assertEquals(
            "only one chem field may carry the dropdown arrow",
            1,
            Regex("ArrowDropDown").findAll(chemField).count()
        )
        assertTrue(scene.contains("showDropdown = true"))
        // The cell menu is a popup anchored under its button, never inline
        // content inside the cell editor card, and Structure is a plain row.
        val cellEditor = scene.substringAfter("private fun CellEditorCard(")
            .substringBefore("private fun CellMenuCard")
        assertFalse("the menu must not be inline in the cell editor", cellEditor.contains("CellMenuCard("))
        assertTrue("the menu must anchor to the measured button", scene.contains("menuButtonBounds.bottom - rootBounds.top"))
        assertFalse("Structure must not be emphasised", scene.contains("emphasized = true"))
        // The form scrolls in its viewport, the passage picker follows the
        // category, and the structure fields sub-scroll inside their dialog.
        assertTrue(scene.contains(".viewport(scroll)"))
        assertTrue(scene.contains("R.string.assign_to_passage"))
        assertTrue(scene.contains("R.string.no_passage"))
        assertTrue(scene.contains(".viewport(dialogScroll)"))
    }

    @Test
    fun theCellMenuIsBoundedToTheRemainingStageSpace() {
        val scene = source("RichTableCellDemo.kt")
        // The menu rows scroll in their own bounded DemoScroll viewport and
        // the card height is capped to the stage space remaining on the
        // side it hangs (mirroring CategoryScopeDemo), so nor the 260 dp
        // floor nor HI/large-font labels push the 4th row off-stage.
        assertTrue(
            "the cell menu must own a DemoScroll",
            scene.contains("val menuScroll = remember { DemoScroll() }")
        )
        val cellMenuCard = scene.substringAfter("private fun CellMenuCard(")
        assertTrue(
            "the cell menu rows must scroll inside the bound",
            cellMenuCard.contains(".viewport(scroll)") && scene.contains("scroll = menuScroll")
        )
        assertTrue(
            "the menu must be bounded to the space below the button",
            scene.contains("(rootBounds.bottom - menuButtonBounds.bottom).coerceAtLeast(0f)")
        )
        assertTrue(
            "the menu must measure the space above the button for the flip",
            scene.contains("(menuButtonBounds.top - rootBounds.top).coerceAtLeast(0f)")
        )
        assertTrue(
            "the menu must flip above when that space fits better",
            scene.contains("val flipAbove = remainingAbovePx > remainingBelowPx")
        )
        assertTrue(
            "the menu height must stay bounded to the remaining space",
            scene.contains("heightIn(") && scene.contains("maxMenuHeightPx")
        )
        assertTrue(
            "the menu card must take the menu scroll",
            scene.contains("CellMenuCard(") && scene.contains("scroll = menuScroll")
        )
        // The script scrolls the 4th row into view inside the bounded menu
        // before the finger moves onto and taps it.
        val script = scene.substringAfter("script = {")
        val menuScrollStep = script.indexOf("menuScroll.scrollToTarget(targets, TARGET_STRUCTURE_OPTION)")
        assertTrue(
            "the script must scroll to Structure inside the menu before tapping it",
            menuScrollStep >= 0 &&
                script.indexOf("targets.center(TARGET_STRUCTURE_OPTION)", menuScrollStep) > menuScrollStep
        )
    }

    @Test
    fun theSampleCellTextIsTheFormulaForWater() {
        // RT-6: the sample cell carries the formula, not the word "Water"
        // again — reverting the value to "Water" must fail here.
        val cellText = Regex(""""demo_rich_table_cell_cell_text"[^>]*>([^<]*)<""")
        val en = File("src/main/res/values/strings_demo_rich_table_cell.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_rich_table_cell_hi.xml").readText()
        assertEquals("H₂O", cellText.find(en)!!.groupValues[1])
        assertEquals("H₂O", cellText.find(hi)!!.groupValues[1])
        assertFalse(
            "the sample cell must not repeat the Water row label",
            cellText.find(en)!!.groupValues[1] == "Water"
        )
    }

    @Test
    fun theCellEditorIsANearFullScreenCardWithALabelledField() {
        val scene = source("RichTableCellDemo.kt")
        // The real dialog is near-full-screen (0.96 × 0.92 of the window, as
        // staged here of the stage); the field carries the cell label.
        assertTrue(
            "the cell editor must be a near-full-screen card",
            scene.contains("fillMaxHeight(0.92f)")
        )
        assertTrue(
            "the cell editor must take the real 0.96 width",
            scene.contains("fillMaxWidth(0.96f)")
        )
        assertTrue(
            "the cell editor title must be titleMedium",
            scene.contains("MaterialTheme.typography.titleMedium")
        )
        assertTrue(
            "the cell field must be a text field",
            scene.contains("OutlinedTextField(")
        )
        assertTrue(
            "the cell label must be on the field too",
            scene.contains("label = { Text(cellLabel) }")
        )
        assertFalse(
            "the cell field must not be a bordered Surface stand-in",
            scene.contains("border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)")
        )
    }

    @Test
    fun theDemoStringsAreConsistent() {
        val en = stringKeys("src/main/res/values/strings_demo_rich_table_cell.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_rich_table_cell_hi.xml")
        val expected = setOf(
            "demo_rich_table_cell_title",
            "demo_rich_table_cell_body",
            "demo_rich_table_cell_demo_description",
            "demo_rich_table_cell_col_name",
            "demo_rich_table_cell_col_structure",
            "demo_rich_table_cell_water",
            "demo_rich_table_cell_cell_text",
            "demo_rich_table_cell_question_text",
            // The category field's value is this demo's own string: the
            // rich_blocks card keeps its own copy of the same word.
            "demo_rich_table_cell_category"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
        // The same compound carries one spelling in the English file.
        val enText = File("src/main/res/values/strings_demo_rich_table_cell.xml").readText()
        assertFalse(
            "the English copy must not mix two spellings of the compound",
            enText.contains(">water<")
        )
        // The English file carries the same header its siblings carry.
        assertTrue(
            "the English file must carry the XML declaration",
            File("src/main/res/values/strings_demo_rich_table_cell.xml").readText().startsWith("<?xml")
        )
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("RichTableCellDemo.kt")
        assertTrue(scene.contains("internal fun RichTableCellDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    /**
     * Round 9 repair: Insert writes the structure INTO the cell, so the cell
     * keeps its own text and gains the token.
     *
     * The real chip's preview after Insert is the cell's text parts followed by
     * one token label per rich part (BlockListEditor.kt, TableCellChip), and the
     * field carries the same two pieces. The scene replaced the cell's text with
     * the token alone, which is an effect the editor never produces.
     */
    @Test
    fun theInsertedStructureLandsInTheCellWithItsText() {
        val scene = source("RichTableCellDemo.kt")
        val tableBlock = scene.substringAfter("private fun TableBlock(").substringBefore("private fun TableCellChip")
        assertTrue(
            "the cell chip must keep the cell's text next to the token",
            tableBlock.contains("if (structureInserted) \"\$cellTextLabel \$structureTokenLabel\"")
        )
        assertFalse(
            "the cell chip must not drop the cell's text for the token alone",
            tableBlock.contains("if (structureInserted) structureTokenLabel else cellTextLabel")
        )
        val cellEditor = scene.substringAfter("private fun CellEditorCard(")
        assertTrue(
            "the cell field must carry the text and the token",
            cellEditor.contains("if (structureInserted) \"\$cellText \$tokenLabel\"")
        )
        // The chip speaks its row, column and preview, as the real chip does.
        assertTrue(
            "the cell chip must name itself with the real chip description",
            tableBlock.contains("R.string.table_cell_chip_cd")
        )
        assertTrue(
            "the chip must take that description",
            scene.contains("chipDescription = cellChipDescription")
        )
        // The token lands on the Insert tap, and nowhere else.
        val script = scene.substringAfter("script = {")
        val insertStep = script.substringAfter("TARGET_INSERT").substringBefore("structureInserted = true")
        assertTrue("Insert is tapped before the token lands", insertStep.contains("finger.tap()"))
        assertTrue("Insert closes the structure dialog", insertStep.contains("structureDialogOpen = false"))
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
        val scene = source("RichTableCellDemo.kt")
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
