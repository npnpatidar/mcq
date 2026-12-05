package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the image-pick what's-new demo scene (id: image_pick).
 *
 * The scene redraws the editor's image-insert flow out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on the real editor strings the editor chrome and
 * image block use. The string files are also checked for one-for-one en/hi key
 * parity so the demo never ships a missing translation.
 */
class WhatsNewImagePickDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ImagePickDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealEditorPickCopy() {
        val scene = source()
        // The scene is the main editor screen: it shows the editor chrome and
        // the real block/image controls (Add block -> Image block -> Pick).
        assertTrue("the scene must use the Add block control", scene.contains("R.string.add_block"))
        assertTrue("the scene must label the question section", scene.contains("R.string.question"))
        assertTrue("the scene must use the image block label", scene.contains("R.string.image"))
        assertTrue("the scene must label the image URL field", scene.contains("R.string.image_url"))
        assertTrue("the scene must use the Pick action", scene.contains("R.string.pick"))
    }

    @Test
    fun theSceneShowsTheInAppPickOnly() {
        val scene = source()
        // Picking uses the system gallery, but the demo must never launch a
        // real picker or activity; it shows only the in-app controls and preview.
        assertFalse("the scene must not launch a gallery picker", scene.contains("GetContent"))
        assertFalse("the scene must not use an activity result launcher", scene.contains("rememberLauncherForActivityResult"))
        assertFalse("the scene must not use an activity contract", scene.contains("ActivityResultContracts"))
        assertFalse("the scene must not open a document picker", scene.contains("OpenDocument"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
    }

    @Test
    fun theSceneEndsOnTheImagePreview() {
        val scene = source()
        // The final frame is the explanatory frame: image block attached, image
        // picked, preview visible, finger hidden.
        assertTrue("final frame must attach the image block", scene.contains("imageBlockAdded = true"))
        assertTrue("final frame must show the picked image", scene.contains("picked = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the scene must render the preview placeholder label", scene.contains("R.string.demo_image_pick_preview_label"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_image_pick.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_image_pick_hi.xml")
        val expected = setOf(
            "demo_image_pick_title",
            "demo_image_pick_body",
            "demo_image_pick_demo_description",
            "demo_image_pick_question_text",
            "demo_image_pick_category",
            "demo_image_pick_sample_name",
            "demo_image_pick_preview_label"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
