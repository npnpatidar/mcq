package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the AI schema generator what's-new demo.
 *
 * The scene redraws the schema generator screen out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read
 * the source and the string resources instead and anchor on stable names: the
 * real AI-schema strings the generator uses, and the demo-target ids the
 * script taps. The string files are also checked for one-for-one en/hi key
 * parity so the demo never ships a missing translation.
 */
class WhatsNewAiSchemaDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/AiSchemaDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealAiSchemaGeneratorStrings() {
        val scene = source()
        // The demo mirrors the real generator: question type, content block
        // toggles, the size line, the schema preview label, and Copy/Save.
        assertTrue(scene.contains("R.string.ai_schema_question_type"))
        assertTrue(scene.contains("R.string.ai_schema_kind_flashcards"))
        assertTrue(scene.contains("R.string.ai_schema_kind_mcq"))
        assertTrue(scene.contains("R.string.ai_schema_kind_mixed"))
        assertTrue(scene.contains("R.string.ai_schema_blocks"))
        assertTrue(scene.contains("R.string.ai_schema_block_text_always"))
        assertTrue(scene.contains("R.string.ai_schema_block_table"))
        assertTrue(scene.contains("R.string.ai_schema_block_math"))
        assertTrue(scene.contains("R.string.ai_schema_block_image"))
        assertTrue(scene.contains("R.string.ai_schema_block_chem"))
        assertTrue(scene.contains("R.string.ai_schema_size"))
        assertTrue(scene.contains("R.string.ai_schema_output_schema"))
        assertTrue(scene.contains("R.string.ai_schema_copy_schema"))
        assertTrue(scene.contains("R.string.ai_schema_save"))
    }

    @Test
    fun theSceneTargetsTheMathToggleAndCopyAction() {
        val scene = source()
        // The script toggles a content option and then moves to Copy/Save.
        assertTrue(
            "math toggle must be a demo target",
            scene.contains("demoTarget(targets, TARGET_MATH)")
        )
        assertTrue(
            "copy schema action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_COPY)")
        )
    }

    @Test
    fun theFinalFrameShowsToggledPreviewWithCopySaveVisible() {
        val scene = source()
        // The explanatory frame holds the end state: Math on, finger hidden,
        // and the Copy/Save actions present in the layout.
        assertTrue("final frame must turn Math on", scene.contains("mathOn = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("scene must show the Copy schema action", scene.contains("R.string.ai_schema_copy_schema"))
        assertTrue("scene must show the Save action", scene.contains("R.string.ai_schema_save"))
    }

    @Test
    fun theSceneTogglesMathToUpdateThePreview() {
        val scene = source()
        // The script turns Math on mid-demo so the preview/size visibly update.
        assertTrue("script must toggle Math on", scene.contains("mathOn = true"))
        assertTrue("script must start with Math off", scene.contains("mathOn = false"))
        assertTrue(
            "preview must switch based on Math toggle",
            scene.contains("R.string.demo_ai_schema_preview_with_math") &&
                scene.contains("R.string.demo_ai_schema_preview_without_math")
        )
    }

    @Test
    fun theSceneDoesNotUseRealClipboardOrFilePicker() {
        val scene = source()
        assertFalse("the scene must not use a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not use a document picker", scene.contains("ActivityResultContracts"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not touch the clipboard", scene.contains("ClipboardManager"))
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_ai_schema.xml"))
        val hi = stringNames(res("values-hi/strings_demo_ai_schema_hi.xml"))
        val expected = listOf(
            "demo_ai_schema_title",
            "demo_ai_schema_body",
            "demo_ai_schema_demo_description",
            "demo_ai_schema_preview_without_math",
            "demo_ai_schema_preview_with_math"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        assertTrue(
            "demo string prefix must be demo_ai_schema_",
            en.isNotEmpty() && en.all { it.startsWith("demo_ai_schema_") }
        )
    }
}
