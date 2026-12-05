package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the passages-manager what's-new demo.
 *
 * The scene redraws real screens out of its own composables, and nothing
 * structural pins that redraw to what actually ships. These read the source
 * and anchor on the stable string names the real Library, Passages and editor
 * screens use, plus the en/hi key parity for the demo's own strings.
 */
class WhatsNewPassagesManagerDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneStartsAtLibraryAndUsesRealLabels() {
        val scene = source("PassagesManagerDemo.kt")
        // Starts on the Library screen and reaches Passages through the menu.
        assertTrue("the scene must use the real Library title", scene.contains("R.string.mcq_app"))
        assertTrue("the scene must use the real menu label", scene.contains("R.string.menu"))
        assertTrue("the scene must use the real open-menu description", scene.contains("R.string.open_menu"))
        assertTrue("the scene must use the real Passages label", scene.contains("R.string.passages"))
    }

    @Test
    fun theSceneUsesTheRealPassagesManagerLabels() {
        val scene = source("PassagesManagerDemo.kt")
        // The real Passages screen scope trigger and row labels.
        assertTrue(
            "the scene must use the real All papers scope label",
            scene.contains("R.string.search_filter_all_papers")
        )
        assertTrue(
            "the scene must use the real passage member count label",
            scene.contains("R.string.passage_member_count")
        )
        assertTrue(
            "the scene must use the real show-questions label",
            scene.contains("R.string.show_passage_questions")
        )
        assertTrue(
            "the scene must use the real hide-questions label",
            scene.contains("R.string.hide_passage_questions")
        )
        assertTrue("the scene must use the real editor index label", scene.contains("R.string.editor_index"))
        // The real add/open-passage controls.
        assertTrue("the scene must use the real new-passage label", scene.contains("R.string.new_passage"))
        assertTrue("the scene must use the real passage-title label", scene.contains("R.string.passage_title"))
        assertTrue("the scene must use the real save label", scene.contains("R.string.save"))
    }

    @Test
    fun theSceneTargetsTheMenuPassagesExpandAndAddActions() {
        val scene = source("PassagesManagerDemo.kt")
        assertTrue("menu must be a demo target", scene.contains("demoTarget(targets, TARGET_MENU)"))
        assertTrue(
            "Passages drawer row must be a demo target",
            scene.contains("demoTarget(targets, TARGET_PASSAGES_DRAWER)")
        )
        assertTrue(
            "show-questions control must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SHOW_QUESTIONS)")
        )
        assertTrue(
            "add-passage FAB must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ADD_PASSAGE)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_passages_manager.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_passages_manager_hi.xml")
        assertEquals("en/hi demo_passages_manager key sets must match", en, hi)
        assertTrue("expected demo_passages_manager title", en.contains("demo_passages_manager_title"))
        assertTrue("expected demo_passages_manager body", en.contains("demo_passages_manager_body"))
        assertTrue(
            "expected demo_passages_manager description",
            en.contains("demo_passages_manager_demo_description")
        )
        assertTrue(
            "expected demo_passages_manager sample passage title",
            en.contains("demo_passages_manager_passage_title")
        )
        assertTrue(
            "expected demo_passages_manager member question",
            en.contains("demo_passages_manager_member_one")
        )
    }
}
