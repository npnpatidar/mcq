package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the study-scope what's-new demo.
 *
 * The scene redraws the Study scope picker out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real picker uses, plus the
 * en/hi key parity for the demo's own strings.
 */
class WhatsNewStudyScopeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealScopePickerLabels() {
        val scene = source("StudyScopeDemo.kt")
        // The menu entry and dialog title come from the real Study scope picker.
        assertTrue(
            "the scene must use the real Study scope label",
            scene.contains("R.string.of_study_scope")
        )
        // The three scope choices the feature promises.
        assertTrue(
            "the scene must show the Wrong answers scope",
            scene.contains("R.string.of_scope_mistakes")
        )
        assertTrue(
            "the scene must show the By tag scope",
            scene.contains("R.string.of_scope_tag_choice")
        )
        assertTrue(
            "the scene must show the Bookmarked scope",
            scene.contains("R.string.of_scope_bookmarks")
        )
        // The real start action.
        assertTrue(
            "the scene must use the real Start studying action",
            scene.contains("R.string.of_scope_start")
        )
        // Tag picking uses the real picker copy.
        assertTrue(
            "the scene must use the real tag-pick label",
            scene.contains("R.string.of_scope_pick_tag")
        )
    }

    @Test
    fun theSceneTargetsTheMenuOptionAndStart() {
        val scene = source("StudyScopeDemo.kt")
        assertTrue("menu must be a demo target", scene.contains("demoTarget(targets, TARGET_MENU)"))
        assertTrue("by-tag option must be a demo target", scene.contains("demoTarget(targets, TARGET_BY_TAG)"))
        assertTrue("start must be a demo target", scene.contains("demoTarget(targets, TARGET_START)"))
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_study_scope.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_study_scope_hi.xml")
        assertEquals("en/hi demo_study_scope key sets must match", en, hi)
        assertTrue("expected demo_study_scope keys", en.contains("demo_study_scope_title"))
        assertTrue("expected demo_study_scope body", en.contains("demo_study_scope_body"))
        assertTrue(
            "expected demo_study_scope description",
            en.contains("demo_study_scope_demo_description")
        )
    }
}
