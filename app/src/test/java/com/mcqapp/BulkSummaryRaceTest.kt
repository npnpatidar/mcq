package com.mcqapp

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.repository.BulkBookmarkSummary
import com.mcqapp.data.repository.setBookmarked
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseViewModel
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The derived bulk summary on both search surfaces.
 *
 * On Browse, [BrowseViewModel.bulkSummary] is a `combine` of the filter and a
 * bookmark epoch, resolved with `mapLatest` and shared through
 * `stateIn(..., WhileSubscribed(5000), empty)`. On Search both published
 * numbers come from the ONE shared `resolved` resolution — a `combine` of the
 * committed request and the epoch, resolved with `mapLatest` and shared the
 * same way — which carries the request it resolved, so
 * [SearchViewModel.resultCount] waits for its own request's resolution before
 * publishing an exact total and [SearchViewModel.bulkSummary] publishes only
 * while the resolution still belongs to the current committed request. There
 * is no guarded write: every successful bookmark write bumps the epoch, and
 * the numbers re-walk for the request live when the walk runs, so a
 * superseded request cannot linger in the numbers.
 *
 * These tests pin that contract in both directions (a live total, a stale
 * request left behind, a blank query emptying the summary) and the writes that
 * must bump the epoch (per-row toggle and a selection bookmark set). Robolectric
 * with the real repository: the counts only the database can answer. CI (x86_64)
 * is authoritative here.
 *
 * [aBulkClearDropsTheRowFlagsAndUndoPutsThemBack] pins the other half of a bulk
 * write: the row BOOKMARK FLAGS the rows render, which a clear must empty and an
 * Undo must refill.
 *
 * [aBroadSettledCountAndANarrowedTokenNeverDisagree] pins the settled >200
 * half of the Search contract behaviourally: both the broad seed (240) and
 * the narrowed set (210) exceed one bounded 200-hit window, so a bounded
 * `(200, false)` pass cannot settle either request as exact — the exact
 * total can only arrive via the shared resolution. It checks the settled
 * broad state (`exact == seed size == bulk total`) and, while narrowing
 * settles, the invariant at quiescent reads for that >200 narrow set, where
 * both numbers being the shared resolution's total makes consistency hold
 * by construction. It does not deterministically catch the pre-fix mid-walk
 * race: the structural pin in `SearchResolutionFlowStructureTest` (one
 * `resolved`, no second walk feeding either number) is the deterministic
 * pre-fix-fail pin for that wiring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BulkSummaryRaceTest {

    /** Names a wedge instead of letting the worker sit until the task timeout. */
    @get:Rule
    val watchdog = HangWatchdogRule(seconds = 120)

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

    /**
     * True once the per-test `resultCount` collector has actually subscribed.
     * `resultCount` is also `stateIn(..., WhileSubscribed, ...)`, so its value
     * is a cached null until this collector starts its upstream — the same
     * vacuous-read trap as [summarySubscribed], one flow over.
     */
    @Volatile
    private var resultCountSubscribed = false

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
        // Re-saving a question keeps its bookmark row, and this class shares
        // its paper across methods: aBulkClearDropsTheRowFlagsAndUndoPutsThemBack
        // ends with every row bookmarked again. Tests that start from an
        // unbookmarked set must therefore clear it themselves, not rely on the
        // seed or on method order.
        repository.setBookmarked(rowIds(), false)
        // setBookmarked returns the number of changed rows: an expression-bodied
        // @Before would otherwise make seed() non-void and fail JUnit's class
        // validation before any test runs.
        Unit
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
     * The summary always describes the CURRENT committed state, in both shapes
     * a learner can leave behind: a query they typed over, and a tick selection
     * they narrowed. With the summary derived (see SearchViewModel.bulkSummary)
     * there is no write to race, so this is a property of the flow rather than
     * of a guard: mapLatest cancels the superseded id walk.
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

    /**
     * The settled >200 half of the one-shared-resolution contract, at sizes
     * the bounded first pass cannot settle. The bounded pass is ONE 200-hit
     * window (SearchStore's `SEARCH_COUNT_WINDOW` / `SEARCH_BOUNDED_WINDOWS`),
     * so BOTH the broad seed ([BROAD_ROWS]) and the narrowed set
     * ([NARROW_ROWS], deliberately also > 200) can only reach an exact header
     * total through the shared resolution — a bounded `(200, false)` pass
     * settles neither. The narrow set must exceed the window for the same
     * reason: at <= 200 rows the header's exact number would come from its
     * own bounded walk while the bulk number comes from `resolved`'s
     * independent walk, and the two could still momentarily disagree.
     *
     * Settle the broad request first: exact == seed size == bulk total, all
     * read off the one resolution. Then narrow the token (240 ->
     * [NARROW_ROWS]) and poll the invariant at every quiescent read:
     * `bulkSummary.total == 0 || (resultCount.exact &&
     * resultCount.lowerBound == bulkSummary.total)`. The zero arm is the
     * still-resolving window, where the label (and with it the action) is
     * gone rather than counting the previous set; the other arm is the
     * settled state, where the two numbers must be the same number — for a
     * >200 narrow set, consistency at those quiescent reads holds by
     * construction, because both numbers are the one shared resolution's
     * total. This test does NOT deterministically pin the pre-fix mid-walk
     * race (the settled-first choreography would likely pass on the old
     * shape too); `SearchResolutionFlowStructureTest` is the deterministic
     * pre-fix-fail pin for that wiring.
     */
    @Test
    fun aBroadSettledCountAndANarrowedTokenNeverDisagree() = runBlocking {
        repeat(BROAD_ROWS) { i ->
            val narrow = i < NARROW_ROWS
            repository.saveQuestion(
                Question(
                    id = "$PAPER-broad$i",
                    categoryId = CAT,
                    text = if (narrow) {
                        "BROADTOKEN NARROWTOKEN row $i"
                    } else {
                        "BROADTOKEN row $i"
                    },
                    options = listOf(
                        QuestionOption("$PAPER-broad$i-a", "Alpha"),
                        QuestionOption("$PAPER-broad$i-b", "Beta")
                    ),
                    correctOptionIds = setOf("$PAPER-broad$i-a")
                )
            )
        }
        // As in seed(): re-saving keeps bookmark rows, and this class shares
        // its paper across methods, so start the broad set unbookmarked
        // rather than relying on method order.
        repository.setBookmarked(broadIds(), false)

        val viewModel = remember(SearchViewModel(app))
        viewModel.updateQuery("BROADTOKEN")

        assertTrue(
            "the broad request must settle with exact == bulk == $BROAD_ROWS",
            awaitSummary {
                val count = searchViewModel().resultCount.value
                count != null && count.exact && count.lowerBound == BROAD_ROWS &&
                    summaryOf(lastViewModel).total == BROAD_ROWS
            }
        )
        assertEquals(BROAD_ROWS, viewModel.resultCount.value?.lowerBound)
        assertEquals(BROAD_ROWS, viewModel.bulkSummary.value.total)

        // Narrow after the broad request has settled: poll the invariant at
        // quiescent reads while the narrowed (>200) request resolves.
        viewModel.updateQuery("NARROWTOKEN")
        assertTrue(
            "the narrowed request must settle at $NARROW_ROWS with no invariant " +
                "violation (violation: $narrowInvariantViolation)",
            awaitNarrowedInvariantHolds()
        )
        assertTrue(
            "invariant violated while narrowing: $narrowInvariantViolation",
            narrowInvariantViolation == null
        )
        assertEquals(NARROW_ROWS, viewModel.resultCount.value?.lowerBound)
        assertEquals(NARROW_ROWS, viewModel.bulkSummary.value.total)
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

    // --- bookmark writes that must refresh the derived summary ---------------

    /**
     * A per-row unbookmark used to change the database but not the epoch, so the
     * summary still offered "Clear all bookmarks" for a set that was no longer
     * all bookmarked. The epoch bump in toggleBookmark is what makes this flip.
     */
    @Test
    fun aPerRowUnbookmarkRefreshesTheAllBookmarkedMirror() = runBlocking {
        repository.setBookmarked(rowIds(), true)
        val viewModel = remember(BrowseViewModel(app, PAPER))
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))
        assertTrue(awaitSummary { summaryOf(lastViewModel).allBookmarked })

        viewModel.toggleBookmark("$PAPER-q0")

        assertTrue(
            "one row off must drop the count and clear the all-bookmarked mirror",
            awaitSummary {
                val summary = summaryOf(lastViewModel)
                !summary.allBookmarked && summary.bookmarked == ROWS - 1
            }
        )
        assertEquals(ROWS - 1, viewModel.bulkSummary.value.bookmarked)
    }

    /**
     * The selection-mode bulk set path (setBookmarks) used to write the rows
     * without bumping the epoch, leaving "Bookmark all" on screen for a set that
     * had just become fully bookmarked.
     */
    @Test
    fun aSelectionBookmarkSetRefreshesTheAllBookmarkedMirror() = runBlocking {
        val viewModel = remember(BrowseViewModel(app, PAPER))
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))
        assertTrue(awaitSummary { !summaryOf(lastViewModel).allBookmarked })

        viewModel.setBookmarks(rowIds().toSet(), true)

        assertTrue(
            "a successful setBookmarks must publish the all-bookmarked mirror",
            awaitSummary { summaryOf(lastViewModel).allBookmarked }
        )
        assertEquals(ROWS, viewModel.bulkSummary.value.bookmarked)
    }

    /**
     * The owner's screenshot: rows still showed the FILLED bookmark icon after
     * "25 bookmarks removed". Two things went wrong, and both are pinned here
     * against the ViewModel's own flags rather than the icons:
     *
     * 1. The bulk paths only bumped the summary's epoch, so the flags the rows
     *    render never moved.
     * 2. The flags' merge was `(current intersect ids) + found`, which re-kept
     *    exactly the ids a read did NOT return — so no read could ever CLEAR an
     *    icon. A read is now the database's word for the ids it covered, and
     *    Undo re-reads the restored rows so it fills them again.
     */
    @Test
    fun aBulkClearDropsTheRowFlagsAndUndoPutsThemBack() = runBlocking {
        val viewModel = remember(SearchViewModel(app))
        viewModel.updateQuery("ALPHATOKEN")
        assertTrue(awaitTotal(ROWS))

        viewModel.bookmarkAll()
        assertTrue(
            "bookmarking the set must flag every row of it",
            awaitFlags(rowIds().toSet())
        )

        viewModel.clearAllBookmarks()
        assertTrue(
            "clearing the set must drop every row's flag",
            awaitFlags(emptySet())
        )

        viewModel.undoClearAllBookmarks()
        assertTrue(
            "Undo must put every row's flag back",
            awaitFlags(rowIds().toSet())
        )
    }

    /** The seeded result set's ids, in seed order. */
    private fun rowIds(): List<String> = (0 until ROWS).map { i -> "$PAPER-q$i" }

    /** The broad seed's ids, in seed order (the first [NARROW_ROWS] also match the narrow token). */
    private fun broadIds(): List<String> = (0 until BROAD_ROWS).map { i -> "$PAPER-broad$i" }

    /** First violation of the narrowing invariant, with the values that broke it. */
    private var narrowInvariantViolation: String? = null

    /**
     * Polls the narrowing invariant until the narrowed request settles, using
     * [awaitSummary]'s shape for the same reasons: the looper is idled (and
     * its clock advanced past the debounce) BEFORE either flow is read, so a
     * read never catches a half-drained main queue mid-delivery — the two
     * StateFlow values are read at a quiescent point and either both describe
     * the old request, both are in the still-resolving window (bulk total 0),
     * or both describe the narrowed one. Because the narrow set also exceeds
     * one 200-hit window, its exact total likewise cannot come from the
     * bounded pass alone, so at those quiescent reads the invariant holds by
     * construction on the shared-resolution shape.
     *
     * Returns true only once the narrowed set has settled AND no quiescent
     * read broke the invariant; a single broken read fails the test even if
     * the flows later agree. This is a settled/quiescent-read pin, not a
     * deterministic catch of the pre-fix mid-walk race — that pin is
     * structural (`SearchResolutionFlowStructureTest`).
     */
    private fun awaitNarrowedInvariantHolds(): Boolean {
        repeat(POLL_ITERATIONS) {
            val looper = shadowOf(Looper.getMainLooper())
            looper.idle()
            looper.idleFor(java.time.Duration.ofMillis(POLL_ADVANCE_MS))
            if (summarySubscribed && resultCountSubscribed) {
                val viewModel = searchViewModel()
                val total = viewModel.bulkSummary.value.total
                val count = viewModel.resultCount.value
                val holds = total == 0 ||
                    (count != null && count.exact && count.lowerBound == total)
                if (!holds && narrowInvariantViolation == null) {
                    narrowInvariantViolation = "bulkSummary.total=$total, resultCount=$count"
                }
                if (total == NARROW_ROWS && count != null && count.exact &&
                    count.lowerBound == NARROW_ROWS
                ) {
                    return narrowInvariantViolation == null
                }
            }
            Thread.sleep(POLL_SLEEP_MS)
        }
        return false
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
     *    0 and read the failure as a derived-summary defect.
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

    /** Waits for the ViewModel's own bookmark flags to equal [expected]. */
    private fun awaitFlags(expected: Set<String>): Boolean =
        awaitSummary { searchViewModel().bookmarkedIds.value == expected }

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
     * the subscriptions its derived summary (and, on Search, its header count)
     * need to run at all.
     */
    private fun <T : Any> remember(vm: T): T {
        lastViewModel = vm
        when (vm) {
            is SearchViewModel -> {
                subscriptions.launch {
                    vm.bulkSummary.collect { summarySubscribed = true }
                }
                // resultCount is WhileSubscribed too: without this collector
                // its value stays the initial null for the whole test.
                subscriptions.launch {
                    vm.resultCount.collect { resultCountSubscribed = true }
                }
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
         * The broad seed: comfortably past the one-window (200) bounded pass,
         * so the bounded count is necessarily non-exact and the exact total
         * can only arrive via the shared resolution.
         */
        const val BROAD_ROWS = 240

        /**
         * How many of the broad rows the narrow token also matches.
         * Deliberately > 200, like [BROAD_ROWS]: at <= 200 the header's exact
         * number would come from its own bounded walk rather than the shared
         * resolution, so the settled narrow expectation (210) would not pin
         * the shared-resolution contract.
         */
        const val NARROW_ROWS = 210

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