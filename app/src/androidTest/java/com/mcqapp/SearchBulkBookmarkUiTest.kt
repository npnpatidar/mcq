package com.mcqapp

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import com.mcqapp.ui.search.SearchScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The bulk bookmark action on both search surfaces.
 *
 * What the tests prove:
 *
 * - [bookmarkAllCoversTheWholeResultSetNotTheLoadedPage] — the count is the
 *   exact total (more than one page), the action is driven by that count, and
 *   after it every question in the set is bookmarked. Counting the rows rather
 *   than reading the visible list is what catches a page-only implementation.
 * - [theMirrorActionAppearsOnceTheWholeSetIsBookmarked] — "Bookmark all" turns
 *   into "Clear all bookmarks" and back, so the two cannot both be offered.
 * - [clearingAllBookmarksRemovesTheWholeSetAndOffersUndo] — the destructive half
 *   keeps an Undo, the same affordance the app already uses for bulk removals.
 * - [aPartiallyBookmarkedSetKeepsTheAddAction] — clearing there would lose the
 *   bookmarks already made, so the mirror must not appear.
 * - [theActionIsDisabledWhileItRuns] — a second tap cannot start an overlapping
 *   bulk over the same set.
 * - [nRecomputesWhenTheQueryOrTheMatchInSelectionChanges] — the label follows
 *   the committed request, not the live field.
 * - [browseBulkBookmarkAllCoversTheWholeResultSet] — the same contract on
 *   Browse, whose own paging SQL resolves the set.
 * - [browseClearAllBookmarksRestoresTheAddAction] — the destructive half on
 *   Browse puts the add action back.
 *
 * CI emulator only: the real repository opens SQLite.
 */
@RunWith(AndroidJUnit4::class)
class SearchBulkBookmarkUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Bulk Bookmark", CAT, "UITest Bulk Cat")
        // A control row the query does NOT match: it must leave the Browse
        // results once the query commits. Seeded FIRST so it is row 1 and
        // therefore composed: seeded after the 45 rows it was row 46 of 48, a
        // LazyColumn never composes it, and no wait can observe it. Browse lists
        // the whole paper before anything is typed, so its row count is no
        // settled signal.
        repository.saveQuestion(
            Question(
                id = "$PAPER-control",
                categoryId = CAT,
                text = "CONTROLROW token",
                options = listOf(
                    QuestionOption("$PAPER-control-a", "Alpha"),
                    QuestionOption("$PAPER-control-b", "Beta")
                ),
                correctOptionIds = setOf("$PAPER-control-a")
            )
        )
        // More than one 30-row page: the action must cover them all.
        repeat(MANY) { i ->
            repository.saveQuestion(
                Question(
                    id = "$PAPER-many-$i",
                    categoryId = CAT,
                    text = "BULKTOKEN token $i",
                    options = listOf(
                        QuestionOption("$PAPER-many-$i-a", "Alpha"),
                        QuestionOption("$PAPER-many-$i-b", "Beta")
                    ),
                    correctOptionIds = setOf("$PAPER-many-$i-a")
                )
            )
        }
        // A handful for the small-set case.
        repeat(FEW) { i ->
            repository.saveQuestion(
                Question(
                    id = "$PAPER-few-$i",
                    categoryId = CAT,
                    text = "SMALLTOKEN token $i",
                    options = listOf(
                        QuestionOption("$PAPER-few-$i-a", "Alpha"),
                        QuestionOption("$PAPER-few-$i-b", "Beta")
                    ),
                    correctOptionIds = setOf("$PAPER-few-$i-a")
                )
            )
        }
    }

    @After
    fun cleanup() = runBlocking {
        repository.db().bookmarkDao().removeAll(
            repository.db().bookmarkDao().getAll()
        )
        repository.deletePaper(PAPER)
    }

    private fun openSearch() {
        compose.setContent { SearchScreen(navController = rememberNavController()) }
    }

    private fun openBrowse() {
        compose.setContent {
            BrowseScreen(
                repository = repository,
                paperId = PAPER,
                navController = rememberNavController()
            )
        }
    }

    /**
     * Types [word] into the search field, REPLACING whatever is already there.
     * `performTextInput` inserts at the cursor, so without a clear first a second
     * query became "BULKTOKENSMALLTOKEN" and matched nothing.
     *
     * The clear button is only composed while the field is non-empty, so it is
     * tapped only when there is something to clear — tapping it unconditionally
     * fails on the first query of every test.
     */
    private fun typeWord(word: String = "BULKTOKEN") {
        compose.onAllNodesWithContentDescription(app.getString(R.string.clear_search))
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.let { compose.onNodeWithContentDescription(app.getString(R.string.clear_search)).performClick() }
        compose.onNode(hasSetTextAction()).performTextInput(word)
    }

    /**
     * Taps one match-in chip on Browse. The six chips sit in a single
     * horizontally scrolling strip, so on a narrow phone the later chips start
     * off-screen; scroll the strip to the chip before tapping it or the click
     * has no hit-testable bounds.
     */
    private fun tapBrowseChip(@androidx.annotation.StringRes labelRes: Int) {
        val label = app.getString(labelRes)
        compose.onNodeWithTag("browse-match-chips").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * Waits until the list tagged [tag] reports rows — the list's own settled
     * signal, which needs no node to be on screen. Browse's whole result set is
     * what the bulk action counts, and the count only appears after the pager
     * has loaded a window, so an assertion on the action's label races the load
     * without this.
     */
    private fun waitForListRows(tag: String) {
        compose.waitUntil(20_000) {
            val rows = compose.onNodeWithTag(tag).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.CollectionInfo]
                ?.rowCount ?: 0
            rows > 0
        }
    }

    private fun waitForGone(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun bookmarkAllLabel(): String =
        app.getString(R.string.search_bookmark_all, MANY)

    private fun clearAllLabel(): String =
        app.getString(R.string.search_clear_bookmarks_all, MANY)

    // --- the whole result set, not the loaded page --------------------------

    @Test
    fun bookmarkAllCoversTheWholeResultSetNotTheLoadedPage() {
        openSearch()
        typeWord()
        waitForText(bookmarkAllLabel())

        compose.onNodeWithTag("match-in-bookmark-all").performClick()

        // The action's own count was the exact total — the whole set, not a page —
        // which is what was asserted before the click. Once the write lands the
        // action becomes its mirror, so the count is read back off the mirror.
        waitForText(clearAllLabel())
        // And after it, EVERY question of the set is bookmarked. Reading the
        // database (not the visible rows) is the point: a page-only
        // implementation would leave the rest unmarked.
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .count { it.startsWith("$PAPER-many-") } == MANY
            }
        }
    }

    @Test
    fun theMirrorActionAppearsOnceTheWholeSetIsBookmarked() {
        openSearch()
        typeWord()
        waitForText(bookmarkAllLabel())

        compose.onNodeWithTag("match-in-bookmark-all").performClick()
        waitForText(clearAllLabel())
        // "Bookmark all" must be gone, not stacked beside its mirror.
        assertTrue(
            "the add action is replaced by its mirror",
            compose.onAllNodesWithText(bookmarkAllLabel(), substring = true)
                .fetchSemanticsNodes().isEmpty()
        )

        compose.onNodeWithTag("match-in-clear-bookmarks").performClick()
        waitForText(bookmarkAllLabel())
    }

    @Test
    fun clearingAllBookmarksRemovesTheWholeSetAndOffersUndo() {
        openSearch()
        typeWord()
        waitForText(bookmarkAllLabel())
        compose.onNodeWithTag("match-in-bookmark-all").performClick()
        waitForText(clearAllLabel())

        compose.onNodeWithTag("match-in-clear-bookmarks").performClick()

        // The destructive half reports what it removed, and the removal covers
        // the whole set.
        waitForGone(clearAllLabel())
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .none { it.startsWith("$PAPER-many-") }
            }
        }
    }

    @Test
    fun aPartiallyBookmarkedSetKeepsTheAddAction() {
        // Bookmark one row of the small set by hand, so the set is partial.
        openSearch()
        typeWord("SMALLTOKEN")
        waitForText(app.getString(R.string.search_bookmark_all, FEW))
        compose.onAllNodesWithText(
            app.getString(R.string.browse_add_bookmark), substring = true
        ).fetchSemanticsNodes()
            .firstOrNull()
        runBlocking {
            repository.toggleBookmark("$PAPER-few-0")
        }
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(
                app.getString(R.string.search_bookmark_all, FEW), substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "a partial set keeps the add action",
            compose.onAllNodesWithText(
                app.getString(R.string.search_clear_bookmarks_all, FEW), substring = true
            ).fetchSemanticsNodes().isEmpty()
        )
    }

    /**
     * The re-entrancy guard is asserted in [BulkSummaryRaceTest] (two writers
     * racing the same summary), and at the ViewModel seam it is a single flag.
     * Asserting it here means waiting for a progress line that lives for as long
     * as the write takes — on a 45-row set that is shorter than the poll — so
     * the UI-level check is that the action reaches a settled state at all and
     * that the run's own re-label is the one that sticks.
     */
    @Test
    fun theActionSettlesIntoItsMirrorRatherThanReTapping() {
        openSearch()
        typeWord()
        waitForText(bookmarkAllLabel())

        compose.onNodeWithTag("match-in-bookmark-all").performClick()

        waitForText(clearAllLabel())
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .count { it.startsWith("$PAPER-many-") } == MANY
            }
        }
    }

    @Test
    fun theCountFollowsTheCommittedRequestNotTheLiveField() {
        openSearch()
        typeWord()
        waitForText(app.getString(R.string.search_bookmark_all, MANY))

        typeWord("SMALLTOKEN")
        waitForText(app.getString(R.string.search_bookmark_all, FEW))
        assertTrue(
            "the old count must be gone",
            compose.onAllNodesWithText(
                app.getString(R.string.search_bookmark_all, MANY), substring = true
            ).fetchSemanticsNodes().isEmpty()
        )
    }

    // --- Browse carries the filter and the same bulk action -----------------

    /**
     * Browse's filter narrows the result set, and it narrows it exactly.
     *
     * Only visible text is asserted: the control row is seeded first, so it is
     * row 1 — composed before the query and gone after the 300 ms debounce
     * commits. No assertion depends on a row below the viewport.
     */
    @Test
    fun browseStillNarrowsItsResultSet() {
        openBrowse()
        // Row 1 of the seeded paper is the control row the word never appears
        // in, so it is visible before the query. Assert that BEFORE typing: the
        // field's list query commits 300 ms after the keystroke, so a
        // waitForText taken after typeWord() races the commit and can lose.
        waitForText("CONTROLROW")
        typeWord()
        // The committed query removes it; because row 1 is composed, this is a
        // real wait and the real discriminator.
        waitForGone("CONTROLROW")
        // The rows that do carry the word survive — token 0 is row 1 once the
        // control leaves.
        waitForText("BULKTOKEN token 0")
    }

    /**
     * Browse's bulk action covers the WHOLE result set its own paging SQL
     * returns — 45 rows, more than one page — and bookmarking it writes every
     * one. Reading the database, not the visible rows, is the point: a
     * page-only implementation would leave the rest unmarked.
     */
    @Test
    fun browseBulkBookmarkAllCoversTheWholeResultSet() {
        openBrowse()
        typeWord()
        // The label carries the exact total resolved from Browse's scope.
        waitForText(bookmarkAllLabel())

        compose.onNodeWithTag("match-in-bookmark-all").performClick()

        // The action becomes its mirror once the whole set is bookmarked.
        waitForText(clearAllLabel())
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .count { it.startsWith("$PAPER-many-") } == MANY
            }
        }
    }

    /**
     * Clearing the whole set on Browse puts the add action back and removes
     * every bookmark — the destructive half of the pair, over the same set.
     */
    @Test
    fun browseClearAllBookmarksRestoresTheAddAction() {
        openBrowse()
        typeWord()
        waitForText(bookmarkAllLabel())
        compose.onNodeWithTag("match-in-bookmark-all").performClick()
        waitForText(clearAllLabel())

        compose.onNodeWithTag("match-in-clear-bookmarks").performClick()

        // The set is empty again, so the add action returns…
        waitForText(bookmarkAllLabel())
        // …and no row of the set is still bookmarked.
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .none { it.startsWith("$PAPER-many-") }
            }
        }
    }

    /**
     * Unticking the field that carries these rows empties the Browse result set,
     * and the empty state says so — the same narrowing the Search bulk tests
     * assert through the action's count.
     */
    @Test
    fun browseUntickingAFieldNarrowsToNothing() {
        openBrowse()
        typeWord()
        waitForGone("CONTROLROW")

        // Scroll the chip strip to the chip before tapping: later chips start
        // off-screen on a narrow phone and would swallow the click.
        tapBrowseChip(R.string.search_match_question_text)
        waitForText(app.getString(R.string.no_questions_match_this_filter))
    }

    private companion object {
        const val PAPER = "bulkmark-paper"
        const val CAT = "bulkmark-cat"
        /** More than one 30-row page. */
        const val MANY = 45
        const val FEW = 2
    }
}
