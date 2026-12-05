package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the library-home what's-new demo.
 *
 * The scene redraws a library paper card out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real library card uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewLibraryHomeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealLibraryCardLabels() {
        val scene = source("LibraryHomeDemo.kt")
        // The real library card labels the Study action with the due/new count.
        assertTrue(
            "the scene must use the real Study due/new label",
            scene.contains("R.string.paper_study_due_new")
        )
        // The real library card exposes Test and Browse actions.
        assertTrue(
            "the scene must use the real Test label",
            scene.contains("R.string.of_test")
        )
        assertTrue(
            "the scene must use the real Browse label",
            scene.contains("R.string.of_browse")
        )
    }

    @Test
    fun theSceneTargetsTheStudyAction() {
        val scene = source("LibraryHomeDemo.kt")
        assertTrue(
            "Study action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_STUDY)")
        )
        assertTrue(
            "Add FAB must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ADD)")
        )
        assertTrue(
            "Import action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_IMPORT)")
        )
        assertTrue(
            "Import must use the real label",
            scene.contains("R.string.import_questions")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_library_home.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_library_home_hi.xml")
        assertEquals("en/hi demo_library_home key sets must match", en, hi)
        assertTrue("expected demo_library_home title", en.contains("demo_library_home_title"))
        assertTrue("expected demo_library_home body", en.contains("demo_library_home_body"))
        assertTrue(
            "expected demo_library_home description",
            en.contains("demo_library_home_demo_description")
        )
    }
}
