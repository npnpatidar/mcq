package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new rich-blocks demo.
 *
 * The scene redraws the editor's Add block menu and a formula preview with its
 * own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source and string resources instead and anchor on
 * stable markers: the real Add block / block-type labels the editor uses and
 * the string keys the demo defines.
 */
class WhatsNewRichBlocksDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealEditorBlockLabels() {
        val scene = source("RichBlocksDemo.kt")
        // The menu comes from the real editor strings, not demo-local literals,
        // so the scene stays faithful to the block toolbar.
        assertTrue(scene.contains("R.string.add_block"))
        assertTrue(scene.contains("R.string.text"))
        assertTrue(scene.contains("R.string.image"))
        assertTrue(scene.contains("R.string.table"))
        assertTrue(scene.contains("R.string.formula"))
        assertTrue(scene.contains("R.string.chem_editor_block_label"))
        assertTrue(scene.contains("R.string.question"))
        // The finger must target the Add block button and the Formula option.
        assertTrue(scene.contains("demoTarget(targets, TARGET_ADD_BLOCK)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_FORMULA_OPTION)"))
        // The menu-open and added-preview states must be present.
        assertTrue(scene.contains("menuOpen"))
        assertTrue(scene.contains("formulaAdded"))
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
            "demo_rich_blocks_formula_preview"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
