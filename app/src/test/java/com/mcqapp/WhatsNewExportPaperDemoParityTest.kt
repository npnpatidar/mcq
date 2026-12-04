package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the export-paper what's-new demo scene (id: export_paper).
 *
 * The scene redraws the library's export chooser out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read
 * the source instead and anchor on stable strings: the real export resources
 * and the ExportFormat metadata the real dialog renders. The string files are
 * also checked for one-for-one en/hi key parity so the demo never ships a
 * missing translation.
 */
class WhatsNewExportPaperDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ExportPaperDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealExportChooserCopyAndFormatMetadata() {
        val scene = source()
        // The chooser is the same one the library shows for a whole paper:
        // export action, the whole-paper format title, and the Save/Share actions.
        assertTrue("the scene must use the Export action label", scene.contains("R.string.export"))
        assertTrue(
            "the scene must use the whole-paper export format title",
            scene.contains("R.string.r2_lib_export_format_title")
        )
        assertTrue("the scene must offer Save to file", scene.contains("R.string.share_save"))
        assertTrue("the scene must offer Share", scene.contains("R.string.share_share"))
        // Formats come from the real enum and render their caveat the same way
        // the real dialog does, so format notes stay honest.
        assertTrue("the scene must render real ExportFormat entries", scene.contains("ExportFormat."))
        assertTrue(
            "the scene must render format caveats via descriptionWithCaveat",
            scene.contains("descriptionWithCaveat")
        )
    }

    @Test
    fun theSceneShowsTheChooserWithoutTheRealSystemPicker() {
        val scene = source()
        // The demo ends on the in-app chooser; it must never launch the Android
        // share sheet or a real document picker.
        assertFalse("the scene must not launch a system chooser", scene.contains("createChooser"))
        assertFalse(
            "the scene must not use a real document picker",
            scene.contains("ActivityResultContracts")
        )
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
    }

    @Test
    fun theSceneEndsOnTheChooserWithSaveShareVisible() {
        val scene = source()
        // The final frame is the explanatory frame: chooser open, a format
        // chosen, finger hidden. Save/Share are part of the chooser layout.
        assertTrue("final frame must show the chooser", scene.contains("dialogOpen = true"))
        assertTrue("final frame must pick a format", scene.contains("selectedFormat = ExportFormat.PDF"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("chooser must show the Save action", scene.contains("R.string.share_save"))
        assertTrue("chooser must show the Share action", scene.contains("R.string.share_share"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_export_paper.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_export_paper_hi.xml")
        val expected = setOf(
            "demo_export_paper_title",
            "demo_export_paper_body",
            "demo_export_paper_demo_description",
            "demo_export_paper_paper_name",
            "demo_export_paper_paper_meta",
            "demo_export_paper_hint"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
