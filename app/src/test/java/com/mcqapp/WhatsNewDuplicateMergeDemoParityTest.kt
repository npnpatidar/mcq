package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the duplicate finder / merge what's-new demo.
 *
 * The scene redraws Browse's top bar and duplicate-finder dialog out of its own
 * composables, and nothing structural pins that redraw to what actually ships.
 * These read the source and the string resources instead and anchor on stable
 * names: Browse's icon-only top-bar actions (Add, CopyAll for Duplicates, and
 * Checklist for Select, each named only by its content description), the real
 * string ids the duplicate dialog uses, the demo-target ids the script taps,
 * and the guardrail that the final frame must leave visible.
 */
class WhatsNewDuplicateMergeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun browseSource(): String =
        File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()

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
    fun theTopBarEntriesMirrorBrowsesIconOnlyActions() {
        val scene = source("DuplicateMergeDemo.kt")
        val browse = browseSource()
        // The shipped Browse top bar is icon-only: Add, CopyAll for Duplicates
        // (duplicates_title spoken, never shown as a top-bar label) and
        // Checklist for Select (select spoken, never shown).
        assertTrue(browse.contains("Icons.Default.Add"))
        assertTrue(browse.contains("Icons.Default.CopyAll"))
        assertTrue(browse.contains("Icons.Default.Checklist"))
        assertTrue(
            browse.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            browse.contains("contentDescription = stringResource(R.string.select)")
        )
        assertTrue(
            browse.contains("contentDescription = stringResource(R.string.add_question)")
        )
        // The demo mirrors the same three icons and spoken labels.
        assertTrue(scene.contains("Icons.Default.Add"))
        assertTrue(scene.contains("Icons.Default.CopyAll"))
        assertTrue(scene.contains("Icons.Default.Checklist"))
        assertTrue(
            scene.contains("contentDescription = stringResource(R.string.add_question)")
        )
        assertTrue(
            scene.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            scene.contains("contentDescription = stringResource(R.string.select)")
        )
        // The demo draws the top-bar actions as non-focusable 48.dp Box
        // stand-ins, not no-op IconButtons: a focusable control that does
        // nothing would be flagged by the accessibility guard.
        assertTrue(
            "demo top bar must not use no-op IconButtons",
            !scene.contains("IconButton(onClick = {})")
        )
        assertTrue(
            "demo top bar must not use IconButtons at all",
            !scene.contains("IconButton(")
        )
        // The actions appear in Browse's order: Add, then CopyAll, then Checklist.
        val addIndex = scene.indexOf("Icons.Default.Add")
        val copyAllIndex = scene.indexOf("Icons.Default.CopyAll")
        val checklistIndex = scene.indexOf("Icons.Default.Checklist")
        assertTrue(
            "top-bar actions must mirror Browse order Add -> CopyAll -> Checklist",
            addIndex >= 0 && copyAllIndex > addIndex && checklistIndex > copyAllIndex
        )
        // Each action is a 48.dp Box stand-in holding its icon; the finger
        // target for opening the finder sits on the Duplicates icon Box
        // itself, not on a labelled button.
        assertTrue(
            "find-duplicates Box must hold the CopyAll icon with duplicates_title",
            Regex(
                """Box\(\s+modifier = Modifier\s+\.size\(48\.dp\)\s+""" +
                    """\.demoTarget\(targets, TARGET_FIND_DUPLICATES\),\s+""" +
                    """contentAlignment = Alignment\.Center\s+\) \{\s+""" +
                    """Icon\(\s+imageVector = Icons\.Default\.CopyAll.*?""" +
                    """contentDescription = stringResource\(R\.string\.duplicates_title\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        assertTrue(
            "find-duplicates target must land on the CopyAll icon",
            Regex(
                """demoTarget\(targets, TARGET_FIND_DUPLICATES\).*?Icons\.Default\.CopyAll""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        assertTrue(
            "Duplicates icon must carry duplicates_title as its content description",
            Regex(
                """Icons\.Default\.CopyAll.*?contentDescription = stringResource\(R\.string\.duplicates_title\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        assertTrue(
            "Select icon must carry select as its content description",
            Regex(
                """Icons\.Default\.Checklist.*?contentDescription = stringResource\(R\.string\.select\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        // Add and Select are 48.dp Box stand-ins holding their icons too.
        assertTrue(
            "Add icon must sit in a 48.dp Box stand-in with add_question",
            Regex(
                """Box\(modifier = Modifier\.size\(48\.dp\), contentAlignment = Alignment\.Center\) \{\s+""" +
                    """Icon\(\s+imageVector = Icons\.Default\.Add.*?""" +
                    """contentDescription = stringResource\(R\.string\.add_question\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        assertTrue(
            "Select icon must sit in a 48.dp Box stand-in with select",
            Regex(
                """Box\(modifier = Modifier\.size\(48\.dp\), contentAlignment = Alignment\.Center\) \{\s+""" +
                    """Icon\(\s+imageVector = Icons\.Default\.Checklist.*?""" +
                    """contentDescription = stringResource\(R\.string\.select\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        // No visible top-bar labels come back. The finder dialog further down
        // still titles itself with duplicates_title via Text(text = ...), which
        // is Browse's real dialog title and not the top-bar entry.
        assertTrue(
            "Duplicates must not be a visible top-bar text",
            !scene.contains("Text(stringResource(R.string.duplicates_title))")
        )
        assertTrue(
            "Select must not be a visible top-bar text",
            !scene.contains("Text(stringResource(R.string.select))")
        )
        assertTrue(
            "Add must not be a visible top-bar text",
            !scene.contains("Text(stringResource(R.string.add_question))")
        )
    }

    @Test
    fun theFinderDialogDrawsOnlyWhatTheRealFinderDraws() {
        val scene = source("DuplicateMergeDemo.kt")
        val dialog = scene.substringAfter("private fun DuplicateDialogFrame(")
        // The dialog body scrolls inside its bounded height, as the real
        // duplicates dialog does: the keeper chips and merge action stay
        // reachable at every stage height.
        assertTrue(
            "the dialog body must scroll in a bounded DemoScroll viewport",
            dialog.contains(".viewport(dialogScroll)")
        )
        // Each compare column is labelled Original exactly when it holds
        // the keeper, so picking copy 2 swaps the headers.
        assertTrue(
            "the left column label must follow the keeper",
            dialog.contains("if (keeper == 1) R.string.duplicates_column_original")
        )
        assertTrue(
            "the right column label must follow the keeper",
            dialog.contains("if (keeper == 2) R.string.duplicates_column_original")
        )
        assertFalse(
            "the column labels must not be hard-coded original-left/copy-right",
            dialog.contains("text = stringResource(R.string.duplicates_column_original)")
        )
        // The real finder's dialog has no close control of its own.
        assertFalse(
            "the dialog must not draw a Close icon",
            dialog.contains("Icons.Default.Close")
        )
        // The loading state is the spinner alone: no "Loading" word beside it.
        assertFalse(
            "the loading state must not draw a Loading word",
            dialog.contains("R.string.loading")
        )
        assertTrue(
            "the loading state must show only the spinner",
            dialog.contains("CircularProgressIndicator(")
        )
        // The merge label is the keeper's own 24-character preview, with no
        // "#n" of the scene's own.
        assertTrue(
            "the merge label must use the keeper preview string",
            dialog.contains("R.string.demo_duplicate_merge_keeper_preview")
        )
        assertFalse(
            "the merge label must not prepend a number of its own",
            dialog.contains("\"#\"")
        )
        assertTrue(
            "the merge label must use the real merge-into string",
            dialog.contains("R.string.duplicates_merge_history_into")
        )
    }

    @Test
    fun theBrowseFrameFollowsTheRealSearchAndFilterPanel() {
        val scene = source("DuplicateMergeDemo.kt")
        val frame = scene.substringAfter("private fun BrowseFrame(")
        // The real search field carries no leading icon.
        assertFalse(
            "the search field must not draw a leading Search icon",
            frame.contains("Icons.Default.Search")
        )
        assertFalse(
            "the scene must not declare a leadingIcon slot",
            frame.contains("leadingIcon")
        )
        // No filter-panel step exists in this flow any more: Duplicates is
        // always in the top bar, so the script never opens the panel, the
        // chips are not drawn, and the toggle simply sits collapsed beside
        // the field as real Browse draws it.
        assertFalse(
            "the scene must not carry the removed filter-panel state",
            scene.contains("filtersExpanded")
        )
        assertFalse(
            "the script must not tap a filter toggle",
            scene.contains("TARGET_FILTER_TOGGLE")
        )
        assertFalse(
            "the collapsed panel's chips must not be drawn in this scene",
            frame.contains("MatchInFilterChips(")
        )
        assertTrue(
            "the toggle icon must sit collapsed beside the field",
            frame.contains("R.string.r2_browse_show_filters")
        )
        // The bulk action sits above the sticky search row, as real Browse
        // keeps it.
        assertTrue(
            "the bulk action must sit above the search row",
            frame.indexOf("MatchInBulkBookmarkActions(") <
                frame.indexOf("R.string.search_text_tags_options")
        )
        // The question rows use the real card surface, not a tinted one.
        assertFalse(
            "the question rows must not pin their own container colour",
            frame.contains("surfaceContainerLow")
        )
    }

    @Test
    fun theSceneTargetsFindAndKeeperChoice() {
        val scene = source("DuplicateMergeDemo.kt")
        // The script taps the Duplicates icon to open the finder, then picks a
        // keeper — the non-destructive choice the feature teaches before any
        // merge or delete.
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
    fun theBodyCopyNamesTheWholeLibraryScope() {
        val en = res("values/strings_demo_duplicate_merge.xml")
        val hi = res("values-hi/strings_demo_duplicate_merge_hi.xml")
        // The finder reads every question hash in the library (no paper
        // argument), so groups can span papers; only same-paper review
        // history folds into the keeper — other-paper copies are removed
        // without their history. The copy must say exactly that.
        assertTrue(
            "the English copy must scope the finder to the whole library",
            en.contains("check your whole library")
        )
        assertTrue(
            "the English copy must say groups can span papers",
            en.contains("can span papers")
        )
        assertTrue(
            "the English copy must limit the merge to same-paper history",
            en.contains("copies in the same paper is merged into it") &&
                en.contains("removed without their history being folded in")
        )
        assertFalse(
            "the copy must not scope the finder to a single paper",
            en.contains("check a paper for exact")
        )
        assertTrue(
            "the Hindi copy must scope the finder to the whole library",
            hi.contains("पूरी लाइब्रेरी")
        )
    }

    @Test
    fun theListsScrollBeforeTheirTaps() {
        val scene = source("DuplicateMergeDemo.kt")
        // The Browse rows and the dialog body are DemoScroll viewports, and
        // the script scrolls to the keeper chip and the merge action before
        // pointing at them.
        assertTrue(
            "the scene must own DemoScrolls for the list and the dialog",
            scene.contains("val scroll = remember { DemoScroll() }") &&
                scene.contains("val dialogScroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(scroll)") &&
                scene.contains(".viewport(dialogScroll)")
        )
        val script = scene.substringAfter("script = {")
        val keeperAt = script.indexOf("dialogScroll.scrollToTarget(targets, TARGET_KEEPER_TWO)")
        val mergeAt = script.indexOf("dialogScroll.scrollToTarget(targets, TARGET_MERGE)")
        assertTrue(
            "the script must scroll to the keeper chip before picking it",
            keeperAt >= 0 &&
                script.indexOf("targets.center(TARGET_KEEPER_TWO)", keeperAt) > keeperAt
        )
        assertTrue(
            "the script must scroll to the merge action before pointing at it",
            mergeAt > keeperAt &&
                script.indexOf("targets.center(TARGET_MERGE)", mergeAt) > mergeAt
        )
        assertFalse(
            "the script must not open the filter panel as a first step",
            script.contains("TARGET_FILTER_TOGGLE")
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
