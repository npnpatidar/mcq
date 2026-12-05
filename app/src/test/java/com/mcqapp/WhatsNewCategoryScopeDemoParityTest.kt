package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the category-scope what's-new demo.
 *
 * The scene redraws the Browse category filter out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real Browse screen uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewCategoryScopeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealBrowseCategoryLabels() {
        val scene = source("CategoryScopeDemo.kt")
        // The real Browse category filter uses these labels.
        assertTrue(
            "the scene must use the real Category label",
            scene.contains("R.string.category")
        )
        assertTrue(
            "the scene must use the real All categories label",
            scene.contains("R.string.all_categories")
        )
        // The search field label matches the real Browse search field.
        assertTrue(
            "the scene must use the real Browse search label",
            scene.contains("R.string.search_text_tags_options")
        )
        // The top bar actions match the real Browse screen.
        assertTrue(
            "the scene must use the real Duplicates action label",
            scene.contains("R.string.duplicates_title")
        )
        assertTrue(
            "the scene must use the real Select action label",
            scene.contains("R.string.select")
        )
    }

    @Test
    fun theSceneTargetsTheScopeControlAndChemistryChoice() {
        val scene = source("CategoryScopeDemo.kt")
        assertTrue(
            "scope control must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SCOPE_CONTROL)")
        )
        assertTrue(
            "Chemistry choice must be a demo target",
            scene.contains("demoTarget(targets, TARGET_CHEMISTRY)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun scriptStartsOnMainBrowseScreenThenFilters() {
        val scene = source("CategoryScopeDemo.kt")
        // The loop resets to the unfiltered main Browse screen (no popup open).
        val script = scene.substringAfter("script = {", "").substringBefore("finalFrame")
        assertTrue("script must reset to closed menu", script.contains("menuOpen = false"))
        assertTrue(
            "script must start unfiltered (All categories)",
            script.contains("selectedCategoryRes = null")
        )
        // Then it opens the menu and picks Chemistry.
        val openIndex = script.indexOf("menuOpen = true")
        val pickIndex = script.indexOf("selectedCategoryRes = R.string.demo_category_scope_category_chemistry")
        assertTrue("script must open the category menu", openIndex >= 0)
        assertTrue("script must pick Chemistry", pickIndex >= 0)
        assertTrue("Chemistry must be picked after the menu opens", pickIndex > openIndex)
    }

    @Test
    fun filteredEndStateShowsOnlyChemistryQuestions() {
        val scene = source("CategoryScopeDemo.kt")
        // Final frame parks on Chemistry so the filtered result is visible.
        assertTrue(
            "final frame must select Chemistry",
            scene.contains("selectedCategoryRes = R.string.demo_category_scope_category_chemistry")
        )
        // The filtered (else) branch lists only the Chemistry questions; the
        // non-Chemistry q1 appears only in the unfiltered branch.
        val filteredBranch = scene.substringAfter("} else {", "").substringBefore("}")
        assertTrue("filtered branch must include q2", filteredBranch.contains("demo_category_scope_q2"))
        assertTrue("filtered branch must include q3", filteredBranch.contains("demo_category_scope_q3"))
        assertTrue("filtered branch must not include the non-Chemistry q1", !filteredBranch.contains("demo_category_scope_q1"))
        assertTrue(
            "filtered branch must label results as Chemistry",
            filteredBranch.contains("demo_category_scope_category_chemistry")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_category_scope.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_category_scope_hi.xml")
        assertEquals("en/hi demo_category_scope key sets must match", en, hi)
        assertTrue("expected demo_category_scope title", en.contains("demo_category_scope_title"))
        assertTrue("expected demo_category_scope body", en.contains("demo_category_scope_body"))
        assertTrue(
            "expected demo_category_scope description",
            en.contains("demo_category_scope_demo_description")
        )
        assertTrue(
            "expected demo_category_scope Chemistry sample",
            en.contains("demo_category_scope_category_chemistry")
        )
    }
}
