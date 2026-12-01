package com.mcqapp
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.repository.BulkBookmarkSummary
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseFilterState
import com.mcqapp.ui.browse.BrowseViewModel
import com.mcqapp.ui.search.SearchRequest
import com.mcqapp.ui.search.SearchViewModel
import kotlinx.coroutines.runBlocking
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun aLiveRequestPublishesItsRealTotal() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()

        assertEquals(
            "the committed request must publish the real total",
            ROWS,
            viewModel.bulkSummary.value.total
        )
    }

    @Test
    fun aSupersededRequestCannotRelabelTheSummary() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()
        val settled = viewModel.bulkSummary.value
        assertEquals(ROWS, settled.total)

        // Two superseded shapes, both different from the live request: a query
        // the learner left, and a tick selection they left.
        viewModel.publishBulkSummary(
            SearchRequest("SOMETHINGELSE", MatchField.All),
            BulkBookmarkSummary(total = 999, bookmarked = 999)
        )
        assertEquals(
            "a superseded query cannot relabel the action",
            settled,
            viewModel.bulkSummary.value
        )
        viewModel.publishBulkSummary(
            SearchRequest("ALPHATOKEN", setOf(MatchField.OPTIONS)),
            BulkBookmarkSummary(total = 999, bookmarked = 999)
        )
        assertEquals(
            "a superseded match-in selection cannot relabel either",
            settled,
            viewModel.bulkSummary.value
        )
    }

    @Test
    fun theLiveRequestStillPublishes() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()

        // Move the live selection to options only, then write for the request
        // the ViewModel would compute right now — not for an invented one.
        viewModel.selectMatchFields(setOf(MatchField.OPTIONS))
        waitForMatchFields(viewModel, setOf(MatchField.OPTIONS))

        viewModel.publishBulkSummary(
            SearchRequest("ALPHATOKEN", setOf(MatchField.OPTIONS)),
            BulkBookmarkSummary(total = 7, bookmarked = 7)
        )
        assertEquals("the live request still publishes", 7, viewModel.bulkSummary.value.total)
    }

    private fun waitForMatchFields(viewModel: SearchViewModel, expected: Set<MatchField>) {
        val deadline = System.nanoTime() + PUMP_BUDGET_MS * 1_000_000L
        while (System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(PUMP_STEP_MS))
            if (viewModel.state.value.matchFields == expected) return
        }
    }

    // --- Browse ------------------------------------------------------------

    @Test
    fun aLiveFilterPublishesItsRealTotal() = runBlocking {
        val viewModel = remember(BrowseViewModel(app, PAPER))
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()

        assertEquals(ROWS, viewModel.bulkSummary.value.total)
    }

    @Test
    fun aSupersededFilterCannotRelabelTheBrowseSummary() = runBlocking {
        val viewModel = remember(BrowseViewModel(app, PAPER))
        viewModel.updateQuery("ALPHATOKEN")
        waitForSummary()
        val settled = viewModel.bulkSummary.value
        assertEquals(ROWS, settled.total)

        viewModel.publishBulkSummary(
            BrowseFilterState(query = "SOMETHINGELSE"),
            BulkBookmarkSummary(total = 999, bookmarked = 999)
        )
        assertEquals(
            "a superseded query cannot relabel the action",
            settled,
            viewModel.bulkSummary.value
        )
        viewModel.publishBulkSummary(
            BrowseFilterState(query = "ALPHATOKEN", matchFields = setOf(MatchField.OPTIONS)),
            BulkBookmarkSummary(total = 999, bookmarked = 999)
        )
        assertEquals(
            "a superseded match-in selection cannot relabel either",
            settled,
            viewModel.bulkSummary.value
        )
    }

    @Test
    fun theBlankRequestEmptiesTheSummaryRatherThanKeepingTheLastSet() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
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
     * Lets the ViewModel's 300 ms debounce and its collectors actually run, and
     * waits until they have.
     *
     * `viewModelScope` is Dispatchers.Main.immediate and Robolectric's looper is
     * paused, so a `runBlocking { delay(...) }` on the test thread blocks the one
     * thread the looper would need and nothing commits — the summary stays at its
     * initial 0, which reads as a guard failure when it is a pump failure.
     * `idleFor` advances the looper including its delayed tasks; it is looped
     * because a sharing coroutine that resumes inside the window may need a
     * further idle to publish what it resumed with.
     */
    private fun waitForSummary() {
        val deadline = System.nanoTime() + PUMP_BUDGET_MS * 1_000_000L
        while (bulkTotal() == 0 && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(PUMP_STEP_MS))
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The total the ViewModel under test has published, or 0 before it has. */
    private fun bulkTotal(): Int = when (val vm = lastViewModel) {
        is SearchViewModel -> vm.bulkSummary.value.total
        is BrowseViewModel -> vm.bulkSummary.value.total
        else -> 0
    }

    private var lastViewModel: Any? = null

    /** Remembers the VM under test so [waitForSummary] can poll it. */
    private fun <T : Any> remember(vm: T): T {
        lastViewModel = vm
        return vm
    }

    private companion object {
        const val PAPER = "race-paper"
        const val CAT = "race-cat"
        const val ROWS = 3

        /** How long [waitForSummary] will keep pumping the paused looper. */
        const val PUMP_BUDGET_MS = 10_000L

        /** One pump step; small enough that the 300 ms debounce is reached. */
        const val PUMP_STEP_MS = 100L
    }
}
