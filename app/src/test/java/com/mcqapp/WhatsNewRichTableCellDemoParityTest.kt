package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new rich-table-cell demo.
 *
 * The scene redraws the editor's table-cell editing flow with its own
 * composables, so nothing structural pins that redraw to the real editor.
 * These read the source and string resources instead and anchor on stable
 * markers: the real cell-editor labels/tokens the editor uses and the string
 * keys the demo defines.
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
        // The finger must target the cell, the menu, and the Structure option.
        assertTrue(scene.contains("demoTarget(targets, TARGET_CELL)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_MENU)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_STRUCTURE_OPTION)"))
        // The editor/menu/inserted states must be present.
        assertTrue(scene.contains("editorOpen"))
        assertTrue(scene.contains("menuOpen"))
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
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("RichTableCellDemo.kt")
        assertTrue(scene.contains("internal fun RichTableCellDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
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
            "demo_rich_table_cell_question_text"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
