package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new move-to-position / passage-header-reorder demo.
 *
 * The scene redraws Browse's move-to-position dialog and a passage header with
 * its own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source and string resources instead and anchor on
 * stable markers: the real move-to-position / passage-reorder strings Browse
 * uses and the string keys the demo defines.
 */
class WhatsNewMovePositionDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealMoveToPositionAndPassageReorderStrings() {
        val scene = source("MovePositionDemo.kt")
        // The row action and dialog come from the real Browse strings, not
        // demo-local literals, so the scene stays faithful.
        assertTrue(scene.contains("R.string.browse_move_to_position_title"))
        assertTrue(scene.contains("R.string.browse_position_reachable_range"))
        assertTrue(scene.contains("R.string.browse_move_to_position"))
        assertTrue(scene.contains("R.string.apply"))
        assertTrue(scene.contains("R.string.cancel"))
        // The passage header shows the real reorder affordances for context.
        assertTrue(scene.contains("R.string.move_passage_up"))
        assertTrue(scene.contains("R.string.move_passage_down"))
        assertTrue(scene.contains("Icons.Default.KeyboardArrowDown"))
        assertTrue(scene.contains("Icons.Default.KeyboardArrowUp"))
        // The finger must target the move action and the confirm button.
        assertTrue(scene.contains("demoTarget(targets, TARGET_MOVE_TO_POSITION)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_CONFIRM_MOVE)"))
        // The dialog step must be present.
        assertTrue(scene.contains("showDialog"))
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("MovePositionDemo.kt")
        assertTrue(scene.contains("internal fun MovePositionDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_move_position.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_move_position_hi.xml")
        val expected = setOf(
            "demo_move_position_title",
            "demo_move_position_body",
            "demo_move_position_demo_description",
            "demo_move_position_passage_title",
            "demo_move_position_q1",
            "demo_move_position_q2",
            "demo_move_position_q3"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
