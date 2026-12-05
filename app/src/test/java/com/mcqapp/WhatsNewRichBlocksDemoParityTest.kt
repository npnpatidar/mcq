package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new rich-blocks demo.
 *
 * The scene redraws the main question editor and its Add block menu with its
 * own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source and string resources instead and anchor on
 * stable markers: the real editor labels/icons the scene mimics and the string
 * keys the demo defines.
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
        assertTrue(scene.contains("R.string.preview"))
        assertTrue(scene.contains("R.string.editor_queue_position"))
        assertTrue(scene.contains("R.string.save"))
        assertTrue(scene.contains("R.string.delete"))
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
            "demo_rich_blocks_table_header_a",
            "demo_rich_blocks_table_header_b",
            "demo_rich_blocks_table_row1_a",
            "demo_rich_blocks_table_row1_b",
            "demo_rich_blocks_table_row2_a",
            "demo_rich_blocks_table_row2_b"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
