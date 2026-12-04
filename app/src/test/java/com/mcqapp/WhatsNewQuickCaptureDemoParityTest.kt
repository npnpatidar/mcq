package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the quick-capture (share-to-app) what's-new demo scene
 * (id: quick_capture).
 *
 * The scene redraws the "Save to bank" dialog out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on the real quick-capture strings the dialog and
 * the save flow use. The string files are also checked for one-for-one en/hi
 * key parity so the demo never ships a missing translation.
 */
class WhatsNewQuickCaptureDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/QuickCaptureDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealQuickCaptureDialogCopy() {
        val scene = source()
        // The dialog is the same "Save to bank" capture dialog: title, front
        // field label, save action, and the saved confirmation.
        assertTrue("the scene must use the Save to bank title", scene.contains("R.string.of_quick_capture_title"))
        assertTrue("the scene must label the front field", scene.contains("R.string.of_quick_capture_front"))
        assertTrue("the scene must use the Save card action", scene.contains("R.string.of_quick_capture_save"))
        assertTrue("the scene must show the saved confirmation", scene.contains("R.string.of_quick_capture_saved"))
    }

    @Test
    fun theSceneShowsTheInAppDialogOnly() {
        val scene = source()
        // The real flow starts from the system share sheet, but the demo shows
        // only the in-app dialog; it must never launch a share sheet or picker.
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not use a real share intent", scene.contains("ACTION_SEND"))
    }

    @Test
    fun theSceneEndsOnTheSavedConfirmation() {
        val scene = source()
        // The final frame is the explanatory frame: dialog closed, saved
        // confirmation visible, finger hidden.
        assertTrue("final frame must close the dialog", scene.contains("dialogOpen = false"))
        assertTrue("final frame must show the saved confirmation", scene.contains("saved = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the scene must render the saved confirmation string", scene.contains("R.string.of_quick_capture_saved"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_quick_capture.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_quick_capture_hi.xml")
        val expected = setOf(
            "demo_quick_capture_title",
            "demo_quick_capture_body",
            "demo_quick_capture_demo_description",
            "demo_quick_capture_shared_text"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
