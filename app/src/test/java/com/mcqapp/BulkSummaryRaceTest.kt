package com.mcqapp
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import com.mcqapp.data.repository.BulkBookmarkSummary
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseFilterState
import com.mcqapp.ui.browse.BrowseViewModel
import com.mcqapp.ui.search.SearchRequest
import com.mcqapp.ui.search.SearchViewModel
import android.os.Looper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The bulk summary's two writers.
 *
 * The collector that refreshes [SearchViewModel.bulkSummary] on every committed
 * request and the bulk path that re-labels it after a write both publish the same
 * numbers, so a bulk run that walks its id set while a new request commits can
 * land its write *after* the newer one and relabel the action with the old set's
 * count. The ViewModels guard this by tagging the summary with the request it was
 * computed from and dropping a write whose request is no longer the live one.
 *
 * Robolectric with the real repository (the guard needs a live ViewModel and a
 * request that only the database can answer). CI (x86_64) is authoritative here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BulkSummaryRaceTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val repository get() = (app as McqApplication).repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Summary Race", CAT, "Race Cat")
        repeat(ROWS) { i ->
            repository.saveQuestion(
                Question(
                    id = "$PAPER-q$i",
                    categoryId = CAT,
                    text = "ALPHATOKEN row $i",
                    options = listOf(
                        QuestionOption("$PAPER-q$i-a", "Alpha"),
                        QuestionOption("$PAPER-q$i-b", "Beta")
                    ),
                    correctOptionIds = setOf("$PAPER-q$i-a")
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

    // --- Search ------------------------------------------------------------

    @Test
    fun aStaleRequestCannotRelabelTheSearchSummary() = runBlocking {
        val viewModel = SearchViewModel(app)
        viewModel.updateQuery("ALPHATOKEN")
        viewModel.updateQuery("ALPHATOKEN")
        // Wait for the committed request to resolve the summary at all.
        runBlocking {
            waitForSummary()
        }
        val settled = viewModel.bulkSummary.value
        assertEquals("the committed request resolved the real total", ROWS, settled.total)

        val stale = SearchRequest("ALPHATOKEN", MatchField.All)
        val live = SearchRequest("NOSUCHQUERY", MatchField.All)

        // A write for the request the run started with, landing after the learner
        // has moved on to a different query: the numbers must be dropped.
        viewModel.publishBulkSummary(
            stale.copy(query = "GONE"),
            BulkBookmarkSummary(total = 999, bookmarked = 999)
        )
        assertEquals(
            "a superseded request cannot relabel the action",
            settled,
            viewModel.bulkSummary.value
        )

        // And the live request still updates normally.
        viewModel.publishBulkSummary(
            live,
            BulkBookmarkSummary(total = 3, bookmarked = 0)
        )
        assertEquals(3, viewModel.bulkSummary.value.total)
    }

    // --- Browse ------------------------------------------------------------

    @Test
    fun aStaleFilterCannotRelabelTheBrowseSummary() = runBlocking {
        val viewModel = BrowseViewModel(app, PAPER)
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()
        val settled = viewModel.bulkSummary.value
        assertEquals(ROWS, settled.total)

        val staleFilter = BrowseFilterState(query = "ALPHATOKEN")
        viewModel.publishBulkSummary(
            staleFilter,
            BulkBookmarkSummary(total = 999, bookmarked = 999)
        )
        assertEquals(
            "a superseded filter cannot relabel the action",
            settled,
            viewModel.bulkSummary.value
        )
    }

    @Test
    fun theLiveFilterStillUpdatesTheBrowseSummary() = runBlocking {
        val viewModel = BrowseViewModel(app, PAPER)
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()
        val settled = viewModel.bulkSummary.value

        viewModel.publishBulkSummary(
            BrowseFilterState(query = "ALPHATOKEN"),
            BulkBookmarkSummary(total = 1, bookmarked = 1)
        )
        assertEquals(1, viewModel.bulkSummary.value.total)
        assertNotEquals(settled, viewModel.bulkSummary.value)
    }

    @Test
    fun theBlankRequestEmptiesTheSummaryRatherThanKeepingTheLastSet() = runBlocking {
        val viewModel = SearchViewModel(app)
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()
        assertEquals(ROWS, viewModel.bulkSummary.value.total)

        viewModel.updateQuery("")
        waitForSummary()
        assertTrue(
            "a blank query has no result set to act on",
            viewModel.bulkSummary.value == BulkBookmarkSummary()
        )
    }

    /**
     * Lets the ViewModel's 300 ms debounce and its collectors actually run.
     *
     * `viewModelScope` is Dispatchers.Main.immediate and Robolectric's looper is
     * paused, so a `runBlocking { delay(...) }` on the test thread blocks the one
     * thread the looper would need and nothing commits — the summary stays at its
     * initial 0. `idleFor` advances the looper including its delayed tasks, which
     * is the project's existing pattern for exactly this
     * (see TestSessionCountdownIsolationTest).
     */
    private fun waitForSummary() {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private companion object {
        const val PAPER = "race-paper"
        const val CAT = "race-cat"
        const val ROWS = 3
    }
}
