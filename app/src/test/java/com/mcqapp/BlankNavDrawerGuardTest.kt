package com.mcqapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * INCIDENT: 2026-12-15 owner repro — double-tap on Browse's back arrow alone
 * blanked the app to a white window (also after returning from Study in
 * PR #139's report). Source pins for the fix: tapping
 * Browse's back arrow twice in a row — the second tap landing on the still
 * exiting, still composed Browse destination — popped the `library` start
 * destination as well, leaving the NavHost with no destination (blank white
 * window, live process). Every top-app-bar back arrow whose click pops
 * directly is therefore wrapped in `dropUnlessResumed`, which drops the tap
 * once the destination's lifecycle falls below RESUMED (exiting). The
 * sibling path is pinned too: Back while the Library drawer is open or
 * still animating open must close the drawer (BackHandler keyed on both
 * the settled currentValue and the targetValue) instead of popping the
 * start destination. The instrumented double-tap timing is covered by
 * StudyAndSelectionUiTest on the CI emulator; these pins fail on the
 * pre-fix source, where none of the guards exist.
 */
class BlankNavDrawerGuardTest {

    private fun source(path: String): String = File("src/main/java/com/mcqapp/$path").readText()

    @Test
    fun browseAndBookmarksBackHandlersAreResumedGuarded() {
        listOf("ui/browse/BrowseScreen.kt", "ui/history/BookmarksScreen.kt").forEach { path ->
            val text = source(path)
            assertTrue(
                "$path must import dropUnlessResumed",
                text.contains("import androidx.lifecycle.compose.dropUnlessResumed")
            )
            assertTrue(
                "$path back handler must be wrapped in dropUnlessResumed",
                text.contains("onClick = dropUnlessResumed {")
            )
            assertTrue(
                "$path must still pop back inside the guard",
                text.contains("dropUnlessResumed {") &&
                    text.substringAfter("dropUnlessResumed {").contains("navController.popBackStack()")
            )
        }
    }

    private fun countOf(text: String, needle: String): Int = text.split(needle).size - 1

    /**
     * Every `popBackStack(` occurrence in the audited files is classified:
     * either it sits inside a `dropUnlessResumed` guard (snippets below), or
     * it is one of the callback-safe pops listed in [callbackSafePopsStayClassified]
     * (async editor save/delete completions, TestSession's targeted
     * pop-to-library). The per-file occurrence counts pin the classification:
     * adding a bare pop anywhere changes a count and fails here until it is
     * classified as guarded or callback-safe.
     */
    @Test
    fun everyPopBackStackOccurrenceIsGuardedOrCallbackSafe() {
        val popCounts = mapOf(
            "ui/browse/BrowseScreen.kt" to 1,
            "ui/history/BookmarksScreen.kt" to 1,
            "ui/history/HistoryScreen.kt" to 1,
            "ui/search/SearchScreen.kt" to 1,
            "ui/settings/SettingsScreen.kt" to 1,
            "ui/stats/StatsScreen.kt" to 1,
            "ui/sessions/SessionsScreen.kt" to 1,
            "ui/tags/TagsScreen.kt" to 1,
            "ui/settings/AiSchemaScreen.kt" to 1,
            "ui/settings/whatsnew/WhatsNewScreen.kt" to 1,
            "ui/results/ResultsScreen.kt" to 1,
            "ui/editor/PassagesScreen.kt" to 1,
            "ui/importscreen/ImportScreen.kt" to 2,
            "ui/study/StudyScreen.kt" to 3,
            "ui/editor/QuestionEditorScreen.kt" to 5,
            "ui/test/TestSessionScreen.kt" to 2
        )
        val guardedSnippets = mapOf(
            "ui/browse/BrowseScreen.kt" to listOf("onClick = dropUnlessResumed {"),
            "ui/history/BookmarksScreen.kt" to listOf("onClick = dropUnlessResumed {"),
            "ui/editor/PassagesScreen.kt" to listOf("onClick = dropUnlessResumed {"),
            "ui/history/HistoryScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/search/SearchScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/settings/SettingsScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/stats/StatsScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/sessions/SessionsScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/tags/TagsScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/settings/AiSchemaScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/settings/whatsnew/WhatsNewScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            "ui/results/ResultsScreen.kt" to listOf("dropUnlessResumed { navController.popBackStack() }"),
            // Arrow guarded inline; the error dialog's Go back is guarded with
            // the nav owner captured in the main composition (see dialog test).
            "ui/importscreen/ImportScreen.kt" to listOf(
                "dropUnlessResumed { navController.popBackStack() }",
                "dropUnlessResumed(navOwner) {"
            ),
            "ui/study/StudyScreen.kt" to listOf(
                "BackOnlyBar(onBack = dropUnlessResumed { navController.popBackStack() })",
                "onDone = dropUnlessResumed { navController.popBackStack() }"
            ),
            "ui/editor/QuestionEditorScreen.kt" to listOf(
                "val requestLeave = dropUnlessResumed {",
                "dropUnlessResumed(navOwner) {"
            ),
            "ui/test/TestSessionScreen.kt" to listOf("val popBack = dropUnlessResumed {")
        )
        popCounts.forEach { (path, expectedCount) ->
            val text = source(path)
            org.junit.Assert.assertEquals(
                "$path popBackStack( occurrences changed — classify the new call as guarded or callback-safe",
                expectedCount,
                countOf(text, "popBackStack(")
            )
            guardedSnippets.getValue(path).forEach { expected ->
                assertTrue("$path must guard a pop with: $expected", text.contains(expected))
            }
            assertFalse(
                "$path must not keep a bare top-bar back pop",
                text.contains("IconButton(onClick = { navController.popBackStack() })")
            )
        }
        // Both Study Done buttons (load-error and summary) are guarded.
        org.junit.Assert.assertEquals(
            "StudyScreen must guard both onDone pops",
            2,
            countOf(source("ui/study/StudyScreen.kt"), "onDone = dropUnlessResumed { navController.popBackStack() }")
        )
    }

    /**
     * Dialog buttons cannot read the navigation entry's lifecycle owner from
     * inside the dialog: an AlertDialog's composition root provides the
     * Activity as LocalLifecycleOwner, which stays RESUMED during a Nav exit,
     * so a bare `dropUnlessResumed { … }` there would never drop the second
     * tap. Both dialog guards therefore take the owner captured in the main
     * composition (`navOwner`).
     */
    @Test
    fun dialogBackButtonsGuardWithTheCapturedNavOwner() {
        listOf(
            "ui/importscreen/ImportScreen.kt",
            "ui/editor/QuestionEditorScreen.kt"
        ).forEach { path ->
            val text = source(path)
            assertTrue(
                "$path must capture the nav owner in the main composition",
                text.contains("val navOwner = LocalLifecycleOwner.current")
            )
            assertTrue(
                "$path dialog guard must take the captured owner argument",
                text.contains("dropUnlessResumed(navOwner) {")
            )
        }
    }

    /**
     * The only callback-safe pops: the editor's async save/delete completions
     * (a lifecycle guard could drop a legitimate pop landing after the write)
     * and TestSession's explicitly targeted pop to `library` after
     * save-and-exit. Their counts are pinned by the classification test above
     * via the per-file occurrence totals (Editor 5 = requestLeave + Discard
     * guarded, 2 saves + 1 delete callback-safe; TestSession 2 = popBack
     * guarded definition + this targeted pop).
     */
    @Test
    fun callbackSafePopsStayClassified() {
        val editor = source("ui/editor/QuestionEditorScreen.kt")
        org.junit.Assert.assertEquals(
            "editor save-completion pops stay the two classified callbacks",
            2,
            countOf(editor, "viewModel.save { navController.popBackStack() }")
        )
        org.junit.Assert.assertEquals(
            "editor delete-completion pop stays the one classified callback",
            1,
            countOf(editor, "viewModel.delete { navController.popBackStack() }")
        )
        val testSession = source("ui/test/TestSessionScreen.kt")
        assertTrue(
            "TestSession exitTest targeted pop stays classified callback-safe",
            testSession.contains("navController.popBackStack(\"library\", inclusive = false)")
        )
        // popBack's definition keeps its saving/exiting guard inside the wrap.
        val popBackDef = testSession.substringAfter("val popBack = dropUnlessResumed {")
            .substringBefore("val exitTest")
        assertTrue(
            "popBack must keep the saving/exiting state guard inside dropUnlessResumed",
            popBackDef.contains("if (!state.saving && !state.exiting) navController.popBackStack()")
        )
    }

    @Test
    fun libraryBackClosesTheDrawerWhileItIsOpenOrOpening() {
        val text = source("ui/library/LibraryScreen.kt")
        assertTrue(
            "LibraryScreen must import BackHandler",
            text.contains("import androidx.activity.compose.BackHandler")
        )
        assertTrue(
            "the drawer BackHandler must key on the settled value",
            text.contains("drawerState.currentValue == DrawerValue.Open")
        )
        assertTrue(
            "the drawer BackHandler must also cover the opening animation via targetValue",
            text.contains("drawerState.targetValue == DrawerValue.Open")
        )
        val handler = text.substringAfter("BackHandler(", missingDelimiterValue = "")
        assertTrue(
            "the drawer BackHandler must close the drawer",
            handler.substringBefore("ModalNavigationDrawer(")
                .contains("scope.launch { drawerState.close() }")
        )
    }
}
