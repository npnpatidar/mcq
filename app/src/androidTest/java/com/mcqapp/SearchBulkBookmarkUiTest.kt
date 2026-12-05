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
import com.mcqapp.ui.browse.BrowseViewModel
import com.mcqapp.ui.search.SearchScreen
import com.mcqapp.ui.search.SearchViewModel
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
 * - [clearingAllBookmarksRemovesTheWholeSet] — the destructive half removes
 *   every bookmark of the set and puts the add action back.
 * - [aPartiallyBookmarkedSetKeepsTheAddAction] — one row is bookmarked through
 *   the per-row action production uses; once the summary re-resolves for that
 *   partial set, the mirror must not appear (clearing there would lose the
 *   bookmark already made).
 * - [theBulkWriteSettlesIntoItsMirrorAndWritesEveryRow] — after one tap the
 *   action settles into its mirror and the write reaches every row. This does
 *   not prove a busy window: the real 45-row write is shorter than a UI poll.
 * - [nRecomputesWhenTheQueryOrTheMatchInSelectionChanges] — the label follows
 *   the committed request, not the live field.
 * - [browseBulkBookmarkAllCoversTheWholeResultSet] — the same contract on
 *   Browse, whose own paging SQL resolves the set.
 * - [browseClearAllBookmarksRestoresTheAddAction] — the destructive half on
 *   Browse puts the add action back.
 * - [clearingAllBookmarksFlipsTheRowIconsToOutlineAndUndoFillsThemAgain] —
 *   the owner's screenshot: a bulk clear must flip every row's icon to the
 *   outline state and Undo must fill it again.
 * - [browseClearingAllBookmarksFlipsTheRowIconsToOutlineAndUndoFillsThemAgain]
 *   — the same two-way regression on Browse, which shared the bug.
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

    /** An explicit ViewModel lets a test watch the derived summary re-resolve. */
    private fun openSearch(viewModel: SearchViewModel) {
        compose.setContent {
            SearchScreen(navController = rememberNavController(), viewModel = viewModel)
        }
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

    /** An explicit ViewModel lets a test drive Browse's Undo on its own. */
    private fun openBrowse(viewModel: BrowseViewModel) {
        compose.setContent {
            BrowseScreen(
                repository = repository,
                paperId = PAPER,
                navController = rememberNavController(),
                viewModel = viewModel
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

    private fun expandBrowseFilters() {
        compose.onNodeWithTag("browse-filter-toggle").performClick()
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
    fun clearingAllBookmarksRemovesTheWholeSet() {
        openSearch()
        typeWord()
        waitForText(bookmarkAllLabel())
        compose.onNodeWithTag("match-in-bookmark-all").performClick()
        waitForText(clearAllLabel())

        compose.onNodeWithTag("match-in-clear-bookmarks").performClick()

        // The destructive half removes every bookmark of the set and the add
        // action comes back. No Undo node is asserted: this harness supplies no
        // message sender, so the snackbar action is not composed here.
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
        // An explicit ViewModel exposes the derived summary, so the test can
        // prove the label was RE-resolved after the write rather than checking
        // the add action that was already on screen before it.
        val viewModel = SearchViewModel(app)
        openSearch(viewModel)
        typeWord("SMALLTOKEN")
        waitForText(app.getString(R.string.search_bookmark_all, FEW))
        compose.waitUntil(20_000) {
            viewModel.bulkSummary.value.total == FEW
        }
        assertEquals(0, viewModel.bulkSummary.value.bookmarked)

        // Make the set partial through the per-row action the learner uses.
        // It goes through the ViewModel, so the bookmark epoch bumps and the
        // summary re-resolves for the committed request, exactly as in use.
        compose.onAllNodesWithContentDescription(
            app.getString(R.string.browse_add_bookmark)
        )[0].performClick()
        compose.waitUntil(20_000) {
            viewModel.bulkSummary.value.let { it.total == FEW && it.bookmarked == 1 }
        }

        // Now that the label has been recomputed for a PARTIAL set, it must
        // still be the add action, and the clear-mirror must not appear.
        assertTrue(
            "a partial set keeps the add action",
            compose.onAllNodesWithText(
                app.getString(R.string.search_bookmark_all, FEW), substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            "a partial set must not offer to clear all bookmarks",
            compose.onAllNodesWithText(
                app.getString(R.string.search_clear_bookmarks_all, FEW), substring = true
            ).fetchSemanticsNodes().isEmpty()
        )
    }

    /**
     * One tap runs the bulk write to completion: the action settles into its
     * mirror and every row of the set is bookmarked. This deliberately does not
     * claim a busy-window check — with the real repository the write is over
     * before a UI poll can see it, and a deterministic disabled assertion would
     * need an injected slow repository, which this harness does not have.
     * [BulkSummaryRaceTest] covers derived-summary publication, not a guard.
     */
    @Test
    fun theBulkWriteSettlesIntoItsMirrorAndWritesEveryRow() {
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

    // --- the row icons follow the bulk write -------------------------------

    /**
     * The owner's report: rows still showed the FILLED bookmark icon after
     * "25 bookmarks removed". The bulk write used to bump only the summary's
     * epoch, and the flags' own re-read merged as
     * `(current intersect ids) + found`, which re-kept exactly the ids the read
     * did NOT return — so nothing ever cleared an icon.
     *
     * Both halves are asserted here because both were broken: the clear flips
     * every icon to the outline (add) state, and Undo puts the filled (remove)
     * icon back, since the restored rows are re-read from the database.
     */
    @Test
    fun clearingAllBookmarksFlipsTheRowIconsToOutlineAndUndoFillsThemAgain() {
        // An explicit ViewModel so the test can drive Undo itself: this harness
        // supplies no message sender, so the snackbar's action is not composed.
        val viewModel = SearchViewModel(app)
        openSearch(viewModel)
        typeWord()
        waitForText(bookmarkAllLabel())

        compose.onNodeWithTag("match-in-bookmark-all").performClick()
        waitForText(clearAllLabel())

        compose.onNodeWithTag("match-in-clear-bookmarks").performClick()
        waitForText(bookmarkAllLabel())

        // The clear half: every row reads as the ADD (outline) icon, and no row
        // may keep the filled one — that was the screenshot.
        compose.waitUntil(30_000) {
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.browse_add_bookmark)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "a cleared result row must show the outline icon, not a filled one",
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.browse_remove_bookmark)
            ).fetchSemanticsNodes().isEmpty()
        )

        // The undo half: the rows are back in the database, so the icons are
        // filled again and the mirror action returns.
        viewModel.undoClearAllBookmarks()
        compose.waitUntil(30_000) {
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.browse_remove_bookmark)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        waitForText(clearAllLabel())
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .count { it.startsWith("$PAPER-many-") } == MANY
            }
        }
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

        // Match-in chips are inside the collapsible filter area.
        expandBrowseFilters()
        // Scroll the chip strip to the chip before tapping: later chips start
        // off-screen on a narrow phone and would swallow the click.
        tapBrowseChip(R.string.search_match_question_text)
        waitForText(app.getString(R.string.no_questions_match_this_filter))
    }

    /**
     * Browse had the same cleared-icon bug through the same merge, so it gets
     * the same two assertions: the clear flips every row to the outline icon,
     * and Undo fills them again. Driven through an explicit ViewModel because
     * this harness supplies no message sender for the snackbar's action.
     */
    @Test
    fun browseClearingAllBookmarksFlipsTheRowIconsToOutlineAndUndoFillsThemAgain() {
        val viewModel = BrowseViewModel(app, PAPER)
        openBrowse(viewModel)
        typeWord()
        waitForText(bookmarkAllLabel())

        compose.onNodeWithTag("match-in-bookmark-all").performClick()
        waitForText(clearAllLabel())

        compose.onNodeWithTag("match-in-clear-bookmarks").performClick()
        waitForText(bookmarkAllLabel())

        compose.waitUntil(30_000) {
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.browse_add_bookmark)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "a cleared Browse row must show the outline icon, not a filled one",
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.browse_remove_bookmark)
            ).fetchSemanticsNodes().isEmpty()
        )

        viewModel.undoClearAllBookmarks()
        compose.waitUntil(30_000) {
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.browse_remove_bookmark)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        waitForText(clearAllLabel())
        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .count { it.startsWith("$PAPER-many-") } == MANY
            }
        }
    }

    private companion object {
        const val PAPER = "bulkmark-paper"
        const val CAT = "bulkmark-cat"
        /** More than one 30-row page. */
        const val MANY = 45
        const val FEW = 2
    }
}
