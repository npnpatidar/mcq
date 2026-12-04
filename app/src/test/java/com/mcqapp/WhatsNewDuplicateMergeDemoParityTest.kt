package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the duplicate finder / merge what's-new demo.
 *
 * The scene redraws Browse's duplicate-finder dialog out of its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and the string resources instead and anchor on stable
 * names: the real string ids the duplicate dialog uses, the demo-target ids the
 * script taps, and the guardrail that the final frame must leave visible.
 */
class WhatsNewDuplicateMergeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealDuplicateFinderStrings() {
        val scene = source("DuplicateMergeDemo.kt")
        // The flow the scene shows is Browse's own duplicate finder: title,
        // group size, keeper choice, the schedule/history guardrail, the
        // merge-into-keeper and delete-others actions, and Done.
        assertTrue(scene.contains("R.string.duplicates_title"))
        assertTrue(scene.contains("R.plurals.duplicates_group_size"))
        assertTrue(scene.contains("R.string.duplicates_keep_numbered"))
        assertTrue(scene.contains("R.string.duplicates_kept_schedule"))
        assertTrue(scene.contains("R.string.duplicates_merge_history_into"))
        assertTrue(scene.contains("R.string.duplicates_delete_others"))
        assertTrue(scene.contains("R.string.duplicates_done"))
        assertTrue(scene.contains("R.string.duplicates_column_original"))
        assertTrue(scene.contains("R.string.duplicates_column_copy"))
    }

    @Test
    fun theSceneTargetsFindAndKeeperChoice() {
        val scene = source("DuplicateMergeDemo.kt")
        // The script opens the finder, then picks a keeper — the non-destructive
        // choice the feature teaches before any merge or delete.
        assertTrue(
            "find-duplicates action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_FIND_DUPLICATES)")
        )
        assertTrue(
            "keeper chip must be a demo target",
            scene.contains("demoTarget(targets, TARGET_KEEPER_TWO)")
        )
    }

    @Test
    fun theFinalFrameLeavesTheGuardrailVisibleWithNoDestructiveOutcome() {
        val scene = source("DuplicateMergeDemo.kt")
        // The parked/explanatory frame must leave the dialog open with a keeper
        // chosen and the guardrail visible. No merge/delete is ever performed.
        assertTrue(
            "final frame must show the finder dialog",
            scene.contains("showDialog = true")
        )
        assertTrue(
            "final frame must show a chosen keeper",
            scene.contains("keeper = 2")
        )
        assertTrue(
            "demo must not perform the real duplicate resolution",
            !scene.contains("resolveDuplicates")
        )
        assertTrue(
            "demo must not depend on a ViewModel",
            !scene.contains("ViewModel")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_duplicate_merge.xml"))
        val hi = stringNames(res("values-hi/strings_demo_duplicate_merge_hi.xml"))
        assertEquals("en/hi demo string names must match 1:1", en, hi)
        assertTrue(
            "demo string prefix must be demo_duplicate_merge_",
            en.isNotEmpty() && en.all { it.startsWith("demo_duplicate_merge_") }
        )
    }
}
