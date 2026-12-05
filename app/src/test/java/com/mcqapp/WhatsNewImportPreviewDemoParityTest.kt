package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the import-preview what's-new demo scene (id:
 * import_preview).
 *
 * The scene redraws the import preview/report flow out of its own composables,
 * and nothing structural pins that redraw to what actually ships. These read
 * the source instead and anchor on stable strings: the real library and import
 * screen labels, notice, badges, and report lines the real flow renders. The
 * string files are also checked for one-for-one en/hi key parity so the demo
 * never ships a missing translation.
 */
class WhatsNewImportPreviewDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ImportPreviewDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneStartsFromTheLibraryAndUsesTheRealImportEntryPoint() {
        val scene = source()
        // The flow starts on the main Library screen and enters import from the
        // menu/drawer, like the real app.
        assertTrue("the scene must show the Library top bar title", scene.contains("R.string.mcq_app"))
        assertTrue("the scene must show the menu action", scene.contains("R.string.open_menu"))
        assertTrue("the scene must show the drawer menu label", scene.contains("R.string.menu"))
        assertTrue("the scene must show the Import action", scene.contains("R.string.import_questions"))
        assertTrue("the scene must model the drawer opening", scene.contains("drawerOpen = true"))
        assertTrue("the scene must move from library to the preview screen", scene.contains("showPreview = true"))
    }

    @Test
    fun theSceneUsesTheRealImportPreviewCopyAndBadges() {
        val scene = source()
        // The preview is the same screen the real import flow shows.
        assertTrue("the scene must use the Import questions title", scene.contains("R.string.import_questions"))
        assertTrue("the scene must show the paper details section", scene.contains("R.string.paper_details"))
        assertTrue(
            "the scene must show the large-bank notice",
            scene.contains("R.string.import_large_bank_notice")
        )
        assertTrue(
            "the scene must show the new-question count",
            scene.contains("R.plurals.import_preview_new_count")
        )
        assertTrue(
            "the scene must show the duplicate count",
            scene.contains("R.string.import_preview_duplicate_count")
        )
        assertTrue(
            "the scene must show the duplicate match explanation",
            scene.contains("R.string.matched_by_question_text_options")
        )
        // Badges come from the real import preview.
        assertTrue("the scene must show the FLASHCARD badge", scene.contains("R.string.r2_import_badge_flashcard"))
        assertTrue("the scene must show the DUPLICATE badge", scene.contains("R.string.r2_import_badge_duplicate"))
    }

    @Test
    fun theSceneShowsACompletionReportWithoutARealFilePicker() {
        val scene = source()
        // The report uses the real import completion strings.
        assertTrue("the scene must show the import-complete title", scene.contains("R.string.import_complete"))
        assertTrue(
            "the scene must report added questions",
            scene.contains("R.plurals.followup_import_new_questions")
        )
        assertTrue(
            "the scene must report duplicates skipped",
            scene.contains("R.plurals.followup_import_duplicate_questions")
        )
        // No real picker or document flow runs in the demo.
        assertFalse("the scene must not launch a system picker", scene.contains("createChooser"))
        assertFalse("the scene must not use a real document picker", scene.contains("ActivityResultContracts"))
        assertFalse("the scene must not remember a file launcher", scene.contains("rememberLauncherForActivityResult"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not open a document", scene.contains("OpenDocument"))
    }

    @Test
    fun theSceneEndsOnTheCompletionReport() {
        val scene = source()
        // The final frame is the explanatory frame: the report is open and the
        // finger is hidden.
        assertTrue("final frame must show the report", scene.contains("reportOpen = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("the report must include the OK action", scene.contains("R.string.ok"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_import_preview.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_import_preview_hi.xml")
        val expected = setOf(
            "demo_import_preview_title",
            "demo_import_preview_body",
            "demo_import_preview_demo_description",
            "demo_import_preview_library_paper_name",
            "demo_import_preview_library_paper_meta",
            "demo_import_preview_library_paper_name_two",
            "demo_import_preview_library_paper_meta_two",
            "demo_import_preview_paper_name",
            "demo_import_preview_description",
            "demo_import_preview_category_name",
            "demo_import_preview_question_new",
            "demo_import_preview_option_new",
            "demo_import_preview_question_duplicate",
            "demo_import_preview_button_label",
            "demo_import_preview_button_importing"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
