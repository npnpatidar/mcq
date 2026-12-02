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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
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

    /**
     * Holds the subscription that makes [summaryOf]'s source flow run.
     *
     * Both ViewModels publish `bulkSummary` via `stateIn(..., WhileSubscribed,
     * initial)`. `WhileSubscribed` starts the upstream only when a collector
     * appears, and `StateFlow.value` is a cached read rather than a
     * subscription, so without this the summary would stay at its initial empty
     * value for the whole test. Dispatchers.Default keeps the collector off the
     * paused Robolectric main looper; the poll pumps that looper.
     */
    private val subscriptions = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** True once the per-test collector has actually subscribed. */
    @Volatile
    private var summarySubscribed = false

    @After
    fun unsubscribe() {
        subscriptions.cancel()
    }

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
    /**
     * The property the old guard was trying to buy, asserted where it actually
     * lives now: the summary always describes the CURRENT committed state, so a
     * request the learner has left cannot linger in the numbers.
     *
     * With the summary derived (see SearchViewModel.bulkSummary) there is no
     * write to race, so this is a property of the flow rather than of a guard.
     */
    @Test
    fun theSummaryTracksTheCurrentCommittedStateNotAStaleOne() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))

        // A different query: the numbers must move with it, not hold the old set.
        viewModel.updateQuery("SOMETHINGELSE")
        assertTrue(awaitTotal(0))

        // Back to the first: the summary follows the state, in both directions.
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))

        // And a narrowed tick selection re-resolves for its own, smaller set.
        viewModel.selectMatchFields(setOf(MatchField.OPTIONS))
        awaitMatchFields(setOf(MatchField.OPTIONS))
        assertTrue(awaitTotal(0))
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

    /**
     * Browse's summary is derived from the filter flow, so it follows the filter
     * in both directions — the property the old guarded write was trying to buy.
     */
    @Test
    fun theBrowseSummaryTracksTheCurrentFilter() = runBlocking {
        val viewModel = remember(BrowseViewModel(app, PAPER))
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))

        viewModel.updateQuery("SOMETHINGELSE")
        assertTrue(awaitTotal(0))

        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))
    }

    /**
     * A blank request empties the summary rather than keeping the last set's
     * numbers: with nothing typed there is no result set to act on, so the count
     * must be zero (and the action is not composed at all).
     */
    @Test
    fun theBlankRequestEmptiesTheSummaryRatherThanKeepingTheLastSet() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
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

    /**
     * Idles the main looper until [predicate] holds, or gives up after a generous
     * budget. The shape is the suite's own (SessionLoadFailureTest.awaitCondition):
     * idle FIRST, then a short sleep, then check, with a `repeat`-style early exit.
     *
     * Three things this shape is careful about, all learned the hard way on this
     * class:
     *
     * 1. The looper is idled, never slept past. `viewModelScope` is
     *    Dispatchers.Main.immediate and Robolectric's main looper is paused, so
     *    nothing publishes unless the looper is pumped — and a
     *    `runBlocking { delay(...) }` blocks the very thread that would publish,
     *    which is why an earlier helper here saw the summary stuck at its initial
     *    0 and read the failure as a guard defect.
     * 2. The clock is also ADVANCED (`idleFor`), not just drained. The Search
     *    request passes through `debounce(300)`, which posts a task 300 ms into
     *    the future; draining with `idle()` alone only runs tasks already due, so
     *    that task never fires and the predicate never becomes true. Browse's
     *    filter is a plain StateFlow with no delay, which is why Browse settled
     *    and Search did not — the difference was the debounce, not the guard.
     * 3. The budget is sized for a loaded runner: 2 000 iterations, each idling
     *    and advancing the clock, is tens of seconds of both wall and looper time
     *    — far beyond "300 ms of debounce plus a full result-set id walk".
     *
     * The predicate is supplied per call, so ONE helper serves both directions and
     * each test waits for exactly the summary it needs: a live request publishing
     * its total, or a blank request emptying it. No poll's predicate can be
     * "a value the flow never reaches" — every wait here is for a state the
     * ViewModel is guaranteed to publish for that request.
     *
     * The poll also waits for [summarySubscribed] before trusting a value. The
     * collector starts asynchronously on another dispatcher, so without that gate
     * a `0` predicate could pass on the flow's initial value before anything had
     * subscribed — the very vacuous pass this class exists to avoid.
     */
    private fun awaitSummary(predicate: () -> Boolean): Boolean {
        repeat(POLL_ITERATIONS) {
            val looper = shadowOf(Looper.getMainLooper())
            looper.idle()
            looper.idleFor(java.time.Duration.ofMillis(POLL_ADVANCE_MS))
            if (summarySubscribed && predicate()) return true
            Thread.sleep(POLL_SLEEP_MS)
        }
        return summarySubscribed && predicate()
    }

    /** Waits for the summary to carry [expected] as its total. */
    private fun awaitTotal(expected: Int): Boolean =
        awaitSummary { summaryOf(lastViewModel).total == expected }

    /** Waits for the summary to be emptied by a blank request. */
    private fun awaitEmptySummary(): Boolean =
        awaitSummary { summaryOf(lastViewModel) == BulkBookmarkSummary() }

    /**
     * Waits for the ViewModel to actually hold [expected] as its live selection,
     * so a later write can be aimed at the request it would compute NOW. Same
     * poll as [awaitSummary].
     */
    private fun awaitMatchFields(expected: Set<MatchField>) {
        repeat(POLL_ITERATIONS) {
            val looper = shadowOf(Looper.getMainLooper())
            looper.idle()
            looper.idleFor(java.time.Duration.ofMillis(POLL_ADVANCE_MS))
            if (searchViewModel().state.value.matchFields == expected) return
            Thread.sleep(POLL_SLEEP_MS)
        }
    }

    private fun summaryOf(vm: Any?): BulkBookmarkSummary = when (vm) {
        is SearchViewModel -> vm.bulkSummary.value
        is BrowseViewModel -> vm.bulkSummary.value
        else -> BulkBookmarkSummary()
    }

    private fun searchViewModel(): SearchViewModel = lastViewModel as SearchViewModel

    private var lastViewModel: Any? = null

    /**
     * Remembers the VM under test so the wait helpers can poll it, and starts
     * the subscription its derived summary needs to run at all.
     */
    private fun <T : Any> remember(vm: T): T {
        lastViewModel = vm
        when (vm) {
            is SearchViewModel -> subscriptions.launch {
                vm.bulkSummary.collect { summarySubscribed = true }
            }
            is BrowseViewModel -> subscriptions.launch {
                vm.bulkSummary.collect { summarySubscribed = true }
            }
        }
        return vm
    }

    private companion object {
        const val PAPER = "race-paper"
        const val CAT = "race-cat"
        const val ROWS = 3

        /**
         * The bounded poll's budget. Sized for a loaded CI runner rather than for
         * a warm one: 2 000 iterations, each of which idles the looper, advances
         * its clock and sleeps briefly, is tens of seconds of both wall and
         * looper time. See [awaitSummary] for why each of the three matters.
         */
        const val POLL_ITERATIONS = 2_000

        /** Looper-clock advance per iteration; a multiple of the 300 ms debounce. */
        const val POLL_ADVANCE_MS = 25L

        /** Wall-time sleep per iteration, so real work on other threads proceeds. */
        const val POLL_SLEEP_MS = 5L
    }
}