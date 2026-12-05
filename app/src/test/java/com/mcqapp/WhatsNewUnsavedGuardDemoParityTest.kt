package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new unsaved-changes guard demo.
 *
 * The scene redraws the editor's leave-with-unsaved-changes flow with its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and string resources instead and anchor on stable
 * markers: the real unsaved-changes dialog strings the editor uses and the
 * string keys the demo defines.
 */
class WhatsNewUnsavedGuardDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealUnsavedChangesDialogStrings() {
        val scene = source("UnsavedGuardDemo.kt")
        // The dialog copy and actions come from the real editor strings, not
        // demo-local literals, so the scene stays faithful to what ships.
        assertTrue(scene.contains("R.string.unsaved_changes_title"))
        assertTrue(scene.contains("R.string.unsaved_changes_message"))
        assertTrue(scene.contains("R.string.save"))
        assertTrue(scene.contains("R.string.cancel"))
        assertTrue(scene.contains("R.string.discard"))
        // The scene is anchored in the editor (back affordance + editor title).
        assertTrue(scene.contains("R.string.back"))
        assertTrue(scene.contains("R.string.edit_question"))
        assertTrue(scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        // The finger must target the back control, and the dialog must be shown.
        assertTrue(scene.contains("demoTarget(targets, TARGET_BACK)"))
        assertTrue(scene.contains("showLeaveDialog"))
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("UnsavedGuardDemo.kt")
        assertTrue(scene.contains("internal fun UnsavedGuardDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_unsaved_guard.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_unsaved_guard_hi.xml")
        val expected = setOf(
            "demo_unsaved_guard_title",
            "demo_unsaved_guard_body",
            "demo_unsaved_guard_demo_description",
            "demo_unsaved_guard_question_text",
            "demo_unsaved_guard_edited_hint"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
