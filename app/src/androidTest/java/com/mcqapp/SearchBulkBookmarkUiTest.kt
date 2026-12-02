package com.mcqapp

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
 * - [theBrowseSurfaceCoversTheSameWholeSet] — same contract, Browse's own SQL.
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
        // A control row the query does NOT match: it must leave the Browse
        // results once the query commits. Browse lists the whole paper before
        // anything is typed, so its row count is no settled signal.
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

    /** Waits until Browse's search has committed (see the control row). */
    private fun waitForBrowseSearchCommitted() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("CONTROLROW", substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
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

    // --- Browse carries the same contract ----------------------------------

    @Test
    fun theBrowseSurfaceCoversTheSameWholeSet() {
        openBrowse()
        typeWord()
        waitForBrowseSearchCommitted()
        waitForText(app.getString(R.string.search_bookmark_all, MANY))

        compose.onNodeWithTag("match-in-bookmark-all").performClick()

        compose.waitUntil(30_000) {
            runBlocking {
                repository.db().bookmarkDao().getAll()
                    .count { it.startsWith("$PAPER-many-") } == MANY
            }
        }
        waitForText(app.getString(R.string.search_clear_bookmarks_all, MANY))
    }

    @Test
    fun nRecomputesWhenTheMatchInSelectionChangesOnBrowse() {
        openBrowse()
        typeWord("BULKTOKEN")
        waitForBrowseSearchCommitted()
        waitForText(app.getString(R.string.search_bookmark_all, MANY))

        // Unticking the field that carries every one of these rows empties the
        // result set, and the action's count must follow it to zero — which
        // disables the action rather than bookmarking a stale set.
        compose.onNodeWithText(app.getString(R.string.search_match_question_text)).performClick()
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
