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
    fun theCellEditorIsANearFullScreenCardWithALabelledField() {
        val scene = source("RichTableCellDemo.kt")
        // The real dialog is near-full-screen; the field carries the cell label.
        assertTrue(
            "the cell editor must be a near-full-screen card",
            scene.contains("fillMaxHeight(0.92f)")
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
}