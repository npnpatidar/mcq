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
 * stable markers: the real editor labels/icons the scene mimics, and the three
 * fidelity points the review found (the table is a chip grid with a toolbar,
 * the top bar carries no Save/Delete icons, and the block menu is a popup under
 * the button instead of a card in the flow).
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
    fun theCategoryFieldHasTheRealTrailingIcon() {
        val scene = source("RichBlocksDemo.kt")
        // The real category field is an exposed dropdown with a trailing arrow.
        assertTrue(
            "the category field must draw a trailing arrow",
            scene.contains("imageVector = Icons.Default.ArrowDropDown")
        )
    }

    @Test
    fun theInsertedTableIsAChipGridWithAToolbar() {
        val scene = source("RichBlocksDemo.kt")
        // The table block and its chips are the last two helpers in the file.
        val tableBlock = scene.substringAfter("private fun InsertedTableBlock()")
        // The real table block shows the dimensions plus four toolbar actions.
        assertTrue("the table must show its dimensions", tableBlock.contains("R.string.table_dimensions"))
        assertTrue("the table must have an add-row action", tableBlock.contains("R.string.table_add_row_named"))
        assertTrue("the table must have a remove-row action", tableBlock.contains("R.string.table_remove_row_named"))
        assertTrue("the table must have an add-column action", tableBlock.contains("R.string.table_add_column_named"))
        assertTrue("the table must have a remove-column action", tableBlock.contains("R.string.table_remove_column_named"))
        assertTrue("the toolbar icons must be drawn at 48 dp", tableBlock.contains("TableToolbarIcon("))
        // And one chip per cell, with no header row and no dividers.
        assertTrue("the table must draw cell chips", tableBlock.contains("TableCellChip("))
        assertFalse("the table must not draw a header row", tableBlock.contains("HeaderCell"))
        assertFalse("the table must not draw column dividers", tableBlock.contains("width(1.dp)"))
        assertFalse(
            "the table must not tint one cell as a header",
            tableBlock.contains("surfaceContainerLow")
        )
        // Each cell is the same surfaceVariant chip, the real chip's colour.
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
        // and it is anchored to the button the scene measured.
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
    }

    @Test
    fun theSceneFitsTheStage() {
        val scene = source("RichBlocksDemo.kt")
        // A scrolling scene hands FittedDemo its full content height, so the
        // scene must not scroll.
        assertFalse("the scene must not scroll", scene.contains("verticalScroll"))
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
            "demo_rich_blocks_question_text",
            "demo_rich_blocks_table_cell_11",
            "demo_rich_blocks_table_cell_12",
            "demo_rich_blocks_table_cell_21",
            "demo_rich_blocks_table_cell_22",
            "demo_rich_blocks_table_cell_31",
            "demo_rich_blocks_table_cell_32"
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
