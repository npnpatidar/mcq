package com.mcqapp

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new demo scene.
 *
 * The scene redraws Study's hidden-cards dialog out of its own composables,
 * and nothing structural pins that redraw to what actually ships. The
 * instrumented test cannot run on this ARM64 host and CI is x86_64-only for
 * it, so these read the source instead and anchor only on stable strings:
 * the resource names the real dialog uses and the icon names it draws with.
 */
class WhatsNewDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    @Test
    fun theSceneCarriesTheDialogsRowActions() {
        val scene = source("HiddenCardsDemo.kt")
        // Restore and delete: the two actions a hidden row has, named by the
        // same strings the real dialog names them with.
        assertTrue(
            "the restore action must use the dialog's own copy",
            scene.contains("R.string.suspend_dialog_unsuspend")
        )
        assertTrue(
            "the delete action must use the dialog's own copy",
            scene.contains("R.string.suspend_row_delete")
        )
    }

    @Test
    fun theSceneMarksTheTwoHiddenStatesTheDialogMarks() {
        val scene = source("HiddenCardsDemo.kt")
        // Suspended keeps the slashed eye, buried keeps the clock — the same
        // glyphs SuspendedCardsDialog draws for each state.
        assertTrue(
            "the suspended mark must be the dialog's VisibilityOff",
            scene.contains("Icons.Filled.VisibilityOff")
        )
        assertTrue(
            "the buried mark must be the dialog's Schedule",
            scene.contains("Icons.Filled.Schedule")
        )
    }

    @Test
    fun theStageSpeaksTheDemosWrittenDescription() {
        val screen = source("WhatsNewScreen.kt")
        // An animation cannot be read, so the stage clears the scene's
        // semantics and carries the written description instead.
        assertTrue(
            "the page must resolve the demo's description",
            screen.contains("R.string.whats_new_hidden_cards_demo")
        )
        assertTrue(
            "the stage must clear the scene's semantics for the description",
            screen.contains("clearAndSetSemantics { contentDescription = demoDescription")
        )
    }
}