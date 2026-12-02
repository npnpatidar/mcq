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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The bulk summary's two writers.
 *
 * The collector that refreshes `bulkSummary` on every committed request and the
 * bulk path that re-labels it after a write both publish the same numbers, so a
 * bulk run that walks its id set while a new request commits can land its write
 * *after* the newer one and relabel the action with the old set's count. Both
 * ViewModels guard this by tagging the summary with the request it was computed
 * from and dropping a write whose request is no longer the live one.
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

    // --- Search ------------------------------------------------------------

    /** A live request publishes its real total. */
    @Test
    fun aLiveRequestPublishesItsRealTotal() = runBlocking {
        val viewModel = SearchViewModel(app).let(::remember)
        viewModel.updateQuery("ALPHATOKEN")

        assertTrue(
            "the committed request must publish the real total",
            awaitTotal(ROWS)
        )
        assertEquals(ROWS, viewModel.bulkSummary.value.total)
    }

    /**
     * A superseded request cannot relabel — in both shapes: a query the learner
     * left, and a tick selection they left.
     */
    @Test
    fun aSupersededRequestCannotRelabelTheSummary() = runBlocking {
        val viewModel = SearchViewModel(app).let(::remember)
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue("the live request published first", awaitTotal(ROWS))
        val settled = viewModel.bulkSummary.value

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

    /** The live request — the one the ViewModel would compute now — still publishes. */
    @Test
    fun theLiveRequestStillPublishes() = runBlocking {
        val viewModel = SearchViewModel(app).let(::remember)
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))

        // Move the live selection to options only, then write for the request
        // the ViewModel would compute right now — not for an invented one.
        viewModel.selectMatchFields(setOf(MatchField.OPTIONS))
        awaitMatchFields(setOf(MatchField.OPTIONS))

        viewModel.publishBulkSummary(
            SearchRequest("ALPHATOKEN", setOf(MatchField.OPTIONS)),
            BulkBookmarkSummary(total = 7, bookmarked = 7)
        )
        assertEquals("the live request still publishes", 7, viewModel.bulkSummary.value.total)
    }

    // --- Browse ------------------------------------------------------------

    /** A live filter publishes its real total. */
    @Test
    fun aLiveFilterPublishesItsRealTotal() = runBlocking {
        val viewModel = BrowseViewModel(app, PAPER).let(::remember)
        viewModel.updateQuery("ALPHATOKEN")

        assertTrue("the committed filter must publish the real total", awaitTotal(ROWS))
        assertEquals(ROWS, viewModel.bulkSummary.value.total)
    }

    /** A superseded filter cannot relabel — both shapes. */
    @Test
    fun aSupersededFilterCannotRelabelTheBrowseSummary() = runBlocking {
        val viewModel = BrowseViewModel(app, PAPER).let(::remember)
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))
        val settled = viewModel.bulkSummary.value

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

    /**
     * A blank request EMPTIES the summary rather than keeping the last set's
     * numbers: with nothing typed there is no result set to act on, so the
     * action must read zero (and, at N1, not be composed at all).
     */
    @Test
    fun theBlankRequestEmptiesTheSummaryRatherThanKeepingTheLastSet() = runBlocking {
        val viewModel = SearchViewModel(app).let(::remember)
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))
        assertEquals(ROWS, viewModel.bulkSummary.value.total)

        viewModel.updateQuery("")
        assertTrue(
            "a blank query must empty the summary rather than keep the last set",
            awaitEmptySummary()
        )
        assertEquals(
            "a blank query has no result set to act on",
            BulkBookmarkSummary(),
            viewModel.bulkSummary.value
        )
    }

    // --- the bounded poll --------------------------------------------------

    /**
     * Idles the main looper until [predicate] holds, or gives up after ~2s — the
     * idiom this suite already uses (see SessionLoadFailureTest.awaitCondition).
     *
     * The looper is idled FIRST and the sleep comes second, and the loop is
     * bounded by iterations rather than a duration handed to `idleFor`. Both
     * details matter: `viewModelScope` is Dispatchers.Main.immediate and
     * Robolectric's main looper is paused, so nothing publishes unless the looper
     * is pumped; and a `runBlocking { delay(...) }` blocks the very thread that
     * would publish — which is why an earlier helper here saw the summary stuck
     * at its initial 0 and read the failure as a guard defect. The predicate is
     * supplied per call so ONE helper serves both directions: a live request
     * publishing its total, and a blank request emptying it back to zero.
     */
    private fun awaitSummary(predicate: () -> Boolean): Boolean {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return true
            Thread.sleep(5)
        }
        return predicate()
    }

    /** Waits for the summary to carry [expected] as its total. */
    private fun awaitTotal(expected: Int): Boolean =
        awaitSummary { summaryOf(lastViewModel).total == expected }

    /** Waits for the summary to be emptied by a blank request. */
    private fun awaitEmptySummary(): Boolean =
        awaitSummary { summaryOf(lastViewModel) == BulkBookmarkSummary() }

    /**
     * Waits for the ViewModel to actually hold [expected] as its live selection,
     * with the same bounded-poll idiom. Needed before a write can be aimed at the
     * live request: the point of "the live request still publishes" is that the
     * write matches the request the ViewModel would compute NOW.
     */
    private fun awaitMatchFields(expected: Set<MatchField>) {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (searchViewModel().state.value.matchFields == expected) return
            Thread.sleep(5)
        }
    }

    private fun summaryOf(vm: Any?): BulkBookmarkSummary = when (vm) {
        is SearchViewModel -> vm.bulkSummary.value
        is BrowseViewModel -> vm.bulkSummary.value
        else -> BulkBookmarkSummary()
    }

    private fun searchViewModel(): SearchViewModel = lastViewModel as SearchViewModel

    private var lastViewModel: Any? = null

    /** Remembers the VM under test so the wait helpers can poll it. */
    private fun <T : Any> remember(vm: T): T {
        lastViewModel = vm
        return vm
    }

    private companion object {
        const val PAPER = "race-paper"
        const val CAT = "race-cat"
        const val ROWS = 3
    }
}