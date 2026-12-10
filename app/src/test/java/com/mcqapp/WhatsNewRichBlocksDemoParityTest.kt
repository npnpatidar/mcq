package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new rich-blocks demo.
 *
 * The scene redraws the main question editor and its Add block menu with its
 * own composables, so nothing structural pins that redraw to what actually
 * ships. These read the source and string resources instead and anchor on
 * stable markers: the real editor labels/icons the scene mimics, and the
 * fidelity points the review found (inserting Table yields the real 1×1
 * empty table, the top bar carries no Save/Delete icons, the form scrolls in
 * its viewport, and the block menu is a staged popup instead of flow).
 */
class WhatsNewRichBlocksDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealEditorChromeAndBlockLabels() {
        val scene = source("RichBlocksDemo.kt")
        // The demo starts on the main editor screen, so it must use the real
        // editor chrome and field labels rather than a made-up popup.
        assertTrue(scene.contains("R.string.edit_question_title"))
        assertTrue(scene.contains("R.string.category"))
        assertTrue(scene.contains("R.string.question"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        assertTrue(scene.contains("R.string.prev"))
        assertTrue(scene.contains("R.string.next"))
        // The block list and menu come from the real editor strings.
        assertTrue(scene.contains("R.string.add_block"))
        assertTrue(scene.contains("R.string.text"))
        assertTrue(scene.contains("R.string.image"))
        assertTrue(scene.contains("R.string.table"))
        assertTrue(scene.contains("R.string.formula"))
        assertTrue(scene.contains("R.string.chem_editor_block_label"))
        assertTrue(scene.contains("R.string.block_label"))
        // The finger targets the Add block button and the Table option.
        assertTrue(scene.contains("demoTarget(targets, TARGET_ADD_BLOCK)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_TABLE_OPTION)"))
        // The menu-open and inserted-table states must be present.
        assertTrue(scene.contains("menuOpen"))
        assertTrue(scene.contains("tableAdded"))
    }

    @Test
    fun theTopBarCarriesNoSaveOrDeleteIcon() {
        val scene = source("RichBlocksDemo.kt")
        val topBar = scene.substringAfter("private fun EditorTopBar()").substringBefore("private fun BlockRow")
        // The real editor top bar is Back, the queue position and Prev/Next
        // only: Save and Delete are bottom-row actions.
        assertTrue("the top bar must keep Back", topBar.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertFalse("the top bar must not draw a delete icon", topBar.contains("Icons.Default.Delete"))
        assertFalse("the top bar must not draw a save check icon", topBar.contains("Icons.Default.Check"))
    }

    @Test
    fun theBlockActionsCarryTheirNamedDescriptions() {
        val scene = source("RichBlocksDemo.kt")
        // RB-5: the block move/delete icons are named for a screen reader
        // with the real named strings, each assigned as the icon's
        // contentDescription — an unnamed (null) description must fail.
        val blockRow = scene.substringAfter("private fun BlockRow(")
            .substringBefore("private fun AddBlockMenuCard")
        assertTrue(
            "move up must carry its named description",
            blockRow.contains(
                "contentDescription = stringResource(R.string.move_block_up_named, blockNumber)"
            )
        )
        assertTrue(
            "move down must carry its named description",
            blockRow.contains(
                "contentDescription = stringResource(R.string.move_block_down_named, blockNumber)"
            )
        )
        assertTrue(
            "remove must carry its named description",
            blockRow.contains(
                "contentDescription = stringResource(R.string.remove_block_named, blockNumber)"
            )
        )
        assertFalse(
            "no block action icon may be unnamed",
            blockRow.contains("contentDescription = null")
        )
        // Each named description is assigned to its own icon.
        assertTrue(
            "move up must name the ArrowUpward icon",
            blockRow.contains("Icons.Default.ArrowUpward") &&
                blockRow.indexOf("Icons.Default.ArrowUpward") <
                blockRow.indexOf("R.string.move_block_up_named")
        )
        assertTrue(
            "move down must name the ArrowDownward icon",
            blockRow.contains("Icons.Default.ArrowDownward") &&
                blockRow.indexOf("Icons.Default.ArrowDownward") <
                blockRow.indexOf("R.string.move_block_down_named")
        )
        assertTrue(
            "remove must name the Delete icon",
            blockRow.contains("Icons.Default.Delete") &&
                blockRow.indexOf("Icons.Default.Delete") <
                blockRow.indexOf("R.string.remove_block_named")
        )
    }

    @Test
    fun theCategoryFieldHasTheRealTrailingIcon() {
        val scene = source("RichBlocksDemo.kt")
        // The real category field is an exposed dropdown with a trailing arrow.
        assertTrue(
            "the category field must draw a trailing arrow",
            scene.contains("imageVector = Icons.Default.ArrowDropDown")
        )
    }

    @Test
    fun theInsertedTableIsTheRealOneByOneEmptyTable() {
        val scene = source("RichBlocksDemo.kt")
        // The table block and its chip are the last helpers in the file.
        val tableBlock = scene.substringAfter("private fun InsertedTableBlock()")
        // Choosing Table inserts exactly what the real editor inserts: a 1×1
        // table with one empty cell — never a filled multi-row grid.
        assertTrue("the table must show 1 by 1 dimensions", tableBlock.contains("R.string.table_dimensions, 1, 1"))
        assertTrue("the single cell must be the real empty-cell chip", tableBlock.contains("R.string.table_cell_empty"))
        assertFalse("no invented filled cell may remain", tableBlock.contains("demo_rich_blocks_table_cell_"))
        assertFalse("the invented three-row grid must be gone", scene.contains("table_dimensions, 3, 2"))
        // The real toolbar: dimensions plus four actions, remove actions
        // inert at 1×1, each naming its real target.
        assertTrue("the table must have an add-row action", tableBlock.contains("R.string.table_add_row_named"))
        assertTrue("the table must have a remove-row action", tableBlock.contains("R.string.table_remove_row_named, 1, 2"))
        assertTrue("the table must have an add-column action", tableBlock.contains("R.string.table_add_column_named"))
        assertTrue("the table must have a remove-column action", tableBlock.contains("R.string.table_remove_column_named, 1, 2"))
        assertTrue("the toolbar icons must be drawn at 48 dp", tableBlock.contains("TableToolbarIcon("))
        assertTrue("the chip must use the real chip colour", tableBlock.contains("surfaceVariant"))
    }

    @Test
    fun theBlockMenuIsAPopupUnderTheButton() {
        val scene = source("RichBlocksDemo.kt")
        // The real menu is a dropdown popup anchored to the Add block button.
        // The scene anchors it to the button the same way Modifier.demoRoot
        // anchors the finger, and pushes no reserve into the form: a popup
        // covers the content above its anchor, so the scene keeps one natural
        // height with the menu open.
        assertFalse(
            "the scene must not reserve room with a fixed spacer",
            scene.contains("BLOCK_MENU_RESERVE")
        )
        assertTrue(
            "the menu must be drawn as a popup card",
            scene.contains("AddBlockMenuCard(targets = targets)")
        )
        // The menu is a sibling of the form, not a child of the form column,
        // and it is anchored to the button the scene measured. The stage is
        // fixed-size now, so no local scale math remains.
        val anchor = scene.indexOf("onGloballyPositioned { addButtonBounds = it.boundsInRoot() }")
        val overlay = scene.indexOf("AddBlockMenuCard(targets = targets)")
        assertTrue("the scene must measure the Add block button", anchor > 0)
        assertTrue(
            "the menu must be drawn after the button it anchors to",
            anchor < overlay
        )
        assertTrue(
            "the menu must sit above the button by measured bounds",
            scene.contains("rootBounds.bottom - addButtonBounds.top")
        )
        assertFalse("the dead local scale math must be gone", scene.contains("rootWidth"))
    }

    @Test
    fun theSceneFitsTheStage() {
        val scene = source("RichBlocksDemo.kt")
        // The form body scrolls in its own DemoScroll viewport inside the
        // fixed stage; the passage picker follows the selected category.
        assertTrue("the form body must scroll", scene.contains(".viewport(scroll)"))
        assertTrue("the script must scroll to targets", scene.contains("scrollToTarget(targets, TARGET_ADD_BLOCK)"))
        assertTrue(scene.contains("R.string.assign_to_passage"))
        assertTrue(scene.contains("R.string.no_passage"))
        // Save and Delete are not redrawn at the bottom for this scene; the
        // scene teaches the block menu and the inserted block.
        assertFalse("the scene must not draw a preview section", scene.contains("R.string.preview"))
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("RichBlocksDemo.kt")
        assertTrue(scene.contains("internal fun RichBlocksDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_rich_blocks.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_rich_blocks_hi.xml")
        val expected = setOf(
            "demo_rich_blocks_title",
            "demo_rich_blocks_body",
            "demo_rich_blocks_demo_description",
            "demo_rich_blocks_category",
            "demo_rich_blocks_question_text"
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
        val scene = source("RichBlocksDemo.kt")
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
