package com.mcqapp.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.mcqapp.McqApplication
import com.mcqapp.R
import com.mcqapp.data.local.getForQuestionsChunked
import com.mcqapp.data.repository.FilteredSearchPagingSource
import com.mcqapp.data.repository.BulkBookmarkSummary
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.repository.RemovedBookmarks
import com.mcqapp.data.repository.SearchCount
import com.mcqapp.data.repository.SearchScopeFilter
import com.mcqapp.data.repository.searchCountBounded
import com.mcqapp.data.repository.bookmarkedCountOf
import com.mcqapp.data.repository.searchIds
import com.mcqapp.data.repository.removeBookmarksBulk
import com.mcqapp.data.repository.restoreBookmarksBulk
import com.mcqapp.data.repository.setBookmarked
import com.mcqapp.domain.CategoryNode
import com.mcqapp.domain.CategorySelection
import com.mcqapp.domain.scopeFor
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Paper
import com.mcqapp.domain.QuestionSearch
import com.mcqapp.ui.common.toggledAllSix
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import com.mcqapp.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    /**
     * Where the term is allowed to come from: the six "match in" ticks. Fresh
     * default is [MatchField.Default] (question text + correct option); "All six"
     * still selects every field. An empty set is a real choice — it matches
     * nothing — never "all".
     */
    val matchFields: Set<MatchField> = MatchField.Default,
    /** Empty = All papers; otherwise exactly one paper id. */
    val paperFilterIds: Set<String> = emptySet(),
    /**
     * Selected subtree ids, expanded and interpreted inside [paperFilterIds].
     * Empty = all categories in that paper. Storing them expanded is what lets
     * the search layer stay a flat, paper-AND-category membership test.
     */
    val categoryFilterIds: Set<String> = emptySet()
)

internal data class SearchRequest(
    val query: String,
    val matchFields: Set<MatchField>,
    val paperFilterIds: Set<String> = emptySet(),
    val categoryFilterIds: Set<String> = emptySet()
) {
    val filter: SearchScopeFilter get() = SearchScopeFilter(paperFilterIds, categoryFilterIds)
    val hasScopeFilter: Boolean get() = paperFilterIds.isNotEmpty() || categoryFilterIds.isNotEmpty()

    /**
     * The [QuestionSearch.Scope] the ticked fields sit inside — the scope the
     * old All / Questions / Options chips spelled out, now derived from the one
     * control that replaces them. Derived rather than stored so the two can
     * never disagree.
     */
    val scope: QuestionSearch.Scope get() = scopeFor(matchFields)
}

/**
 * The scope sheet applies changes immediately, so these functions are the whole
 * state transition. A paper and its categories travel together: changing paper
 * drops the old paper's categories, while re-choosing the same paper keeps them.
 * Selecting a category stores every id in its subtree, so
 * [SearchScopeFilter.matches] needs no knowledge of the category tree.
 * Kept as pure functions so the contract is JVM-testable without an Application.
 */
internal fun chooseSearchPaper(state: SearchUiState, paperId: String): SearchUiState =
    state.copy(
        paperFilterIds = setOf(paperId),
        categoryFilterIds = if (state.paperFilterIds == setOf(paperId)) {
            state.categoryFilterIds
        } else {
            emptySet()
        }
    )

internal fun toggleCategoryInPaper(
    state: SearchUiState,
    categoryId: String,
    categories: List<CategoryNode>
): SearchUiState {
    val subtree = CategorySelection.subtreeIds(CategorySelection.flatten(categories), categoryId)
        .orEmpty()
    if (subtree.isEmpty()) return state // unknown id: leave the selection alone
    val next = if (subtree.all { it in state.categoryFilterIds }) {
        state.categoryFilterIds - subtree
    } else {
        state.categoryFilterIds + subtree
    }
    return state.copy(categoryFilterIds = next)
}

/**
 * The paper the sheet is currently scoped to, with its category tree. There is
 * no sensible cross-paper interpretation of a category toggle: with no single
 * chosen paper (All papers), or a paper not yet loaded, nothing changes.
 */
internal fun toggleCategoryInChosenPaper(
    state: SearchUiState,
    categoryId: String,
    papers: List<Paper>
): SearchUiState {
    val chosenPaperId = state.paperFilterIds.singleOrNull() ?: return state
    val categories = papers.firstOrNull { it.id == chosenPaperId }?.categories ?: return state
    return toggleCategoryInPaper(state, categoryId, categories)
}

/** Categories-only clear for the sheet: the chosen paper stays put. */
internal fun clearCategoriesInPaper(state: SearchUiState): SearchUiState =
    state.copy(categoryFilterIds = emptySet())

/** "All papers": drop the paper and every category with it. */
internal fun clearSearchScope(state: SearchUiState): SearchUiState =
    state.copy(paperFilterIds = emptySet(), categoryFilterIds = emptySet())

/**
 * Drop ids that no longer exist in the loaded papers. A stale paper would keep
 * restricting the filter to zero hits while the trigger read "All papers"; a
 * stale category would do the same inside a live paper. An empty [papers] is
 * the initial-load state, not a deletion, so it must not clear anything.
 */
internal fun pruneSearchScope(state: SearchUiState, papers: List<Paper>): SearchUiState {
    if (papers.isEmpty()) return state
    val chosenPaperId = state.paperFilterIds.singleOrNull()
    if (chosenPaperId == null) {
        return if (state.categoryFilterIds.isEmpty()) {
            state
        } else {
            state.copy(categoryFilterIds = emptySet())
        }
    }
    val paper = papers.firstOrNull { it.id == chosenPaperId } ?: return clearSearchScope(state)
    val liveIds = CategorySelection.flatten(paper.categories).mapTo(mutableSetOf()) { it.first.id }
    val kept = state.categoryFilterIds intersect liveIds
    return if (kept == state.categoryFilterIds) state else state.copy(categoryFilterIds = kept)
}

/**
 * True while the live request differs from the last committed one — i.e. the
 * debounce window is still open. Comparing the WHOLE request is the point: a
 * scope-only change used to read as "not debouncing" and show the previous
 * scope's hits with no "Searching…" cue for the whole 300 ms.
 */
internal fun isSearchPending(current: SearchRequest, committed: SearchRequest): Boolean =
    current.query.isNotBlank() && current != committed

/** A blank query is a prompt to type, never a "Searching…" state. */
internal fun searchShowsTypeHint(query: String, debouncing: Boolean): Boolean =
    query.isBlank() && !debouncing

/**
 * Cross-paper search, paged, with an immediate-apply paper/category scope sheet
 * and an exact total.
 * The old path asked the repository for every hit at once, which for a
 * one-letter query over a 250k-question bank materialised the entire match set
 * before showing a single row. Here the first page paints after the 300 ms
 * debounce and the rest streams in as the list is scrolled; the total is
 * computed from the same two-phase pipeline on IO, so it is exact rather than
 * Paging's loaded-page "120+".
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: McqRepository = (application as McqApplication).repository

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    // The WHOLE request is debounced, not the query alone: a scope tap used
    // to re-emit immediately with the last DEBOUNCED query, painting stale
    // results for 300 ms. With the request as the unit, every chip and every
    // keystroke restart the same window and commit together.
    private val committed: SharedFlow<SearchRequest> = _state
        .map { it.request() }
        .distinctUntilChanged()
        .debounce(SEARCH_DEBOUNCE_MS)
        .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 1)

    private val currentRequest: Flow<SearchRequest> = _state.map { it.request() }

    val debouncing: StateFlow<Boolean> = combine(currentRequest, committed) { current, request ->
        isSearchPending(current, request)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /**
     * The query the visible hits were produced for: the committed (debounced)
     * one, never the live text field.
     */
    val committedQuery: StateFlow<String> = committed
        .map { it.query }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /**
     * The newest request [committed] has produced, kept as a value the bulk
     * action can read. `committed` itself is a shared flow: reaching into a
     * replay cache is a cache read rather than a contract, and the action has
     * to be able to name the set it is about to write even before the shared
     * resolution below has answered for it (see [launchBulkBookmark]).
     */
    private val lastCommitted: StateFlow<SearchRequest?> = committed
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Bumped after every successful bookmark write — bulk or per-row — so the
     * shared resolution re-resolves for the request that produced the visible
     * rows: a write changes which of them are bookmarked, and therefore whether
     * the mirror action is offered. Deriving the resolution from the epoch
     * instead of writing the numbers is what keeps one walk authoritative.
     */
    private val bookmarkEpoch = MutableStateFlow(0L)

    /**
     * ONE resolution of a committed request: the request it was resolved for,
     * how many questions the result set holds, and how many of them are already
     * bookmarked. Carrying the request is what makes the numbers checkable — a
     * resolution that did not name its request could not be told apart from a
     * newer one, and every number on the screen has to be tested against it
     * before it is published.
     */
    private data class ResolvedSearch(
        val request: SearchRequest,
        val total: Int,
        val bookmarked: Int
    )

    /**
     * The ONE resolution of the committed request — the single declaration
     * every number the Search screen shows is read from.
     *
     * The header count and the bulk action's count used to be TWO independent
     * walks of the same committed flow: the header resolved each committed
     * request sequentially (a `transform`, so it lagged behind a narrowed
     * request) while the summary resolved only the newest one (`mapLatest`).
     * The screen could therefore paint a header count for one request beside a
     * bulk count for another, and the bulk action — which read the newest
     * request out of a replay cache — could promise fewer rows than it
     * bookmarked. Both displayed numbers now come from here: [resultCount]
     * waits for this resolution to reach the request it is showing before
     * publishing an exact total, and [bulkSummary] publishes only while these
     * numbers are still the current request's. The bulk action itself does
     * not read this resolution: at tap time [launchBulkBookmark] takes the
     * NEWEST committed request via [lastCommitted] and re-walks `searchIds`
     * for the write. Any outward mismatch with the label is therefore
     * bounded — to the window between a request committing and the label
     * recomposing, plus database changes between the resolution walk and
     * the launch walk — rather than eliminated. That is acceptable because
     * BookmarkAll is idempotent and ClearAll keeps its Undo snapshot.
     *
     * `mapLatest` cancels a superseded walk, every bookmark write bumps
     * [bookmarkEpoch] rather than poking the numbers (so a write that lands
     * during a walk cannot leave a stale count behind), and
     * `stateIn(..., WhileSubscribed(5000), null)` shares one resolution while a
     * screen observes it. A failure is caught per-request INSIDE the
     * `mapLatest` transform instead: `CancellationException` is rethrown (so
     * a superseded walk still cancels), any other exception is logged and
     * yields null for that request only. The flow therefore stays alive —
     * the next committed request or epoch bump re-resolves, and a waiter
     * accepts that next generation — instead of a trailing `catch`
     * completing the upstream and parking `resolved` on null for the
     * screen's lifetime
     * (https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/state-in.html).
     */
    private val resolved: StateFlow<ResolvedSearch?> = combine(committed, bookmarkEpoch) { request, _ -> request }
        .mapLatest<SearchRequest, ResolvedSearch?> { request ->
            try {
                summaryOf(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SEARCHVM", "search resolution failed", e)
                null
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            null
        )

    /**
     * The header count for the committed request: a bounded "N+" first so a
     * broad query shows something immediately, then the exact total. Null only
     * before the first committed request resolves.
     *
     * The bounded pass runs under `flatMapLatest` (returning a `flow { }`
     * builder, which — unlike `mapLatest` — has a `FlowCollector` receiver
     * for `emit`) for the same reason the shared resolution does: a request
     * that arrives mid-walk cancels the walk that was running, so a lower
     * bound can never belong to an older request. The
     * EXACT number is not walked a second time — it is read from [resolved]
     * once that resolution is for this same request, which is what makes the
     * header's count and the bulk label's count one number by construction.
     */
    val resultCount: StateFlow<SearchCount?> = committed
        .flatMapLatest { request ->
            if (request.query.isBlank()) {
                flowOf(SearchCount(0, true))
            } else {
                flow {
                    // One window, exactly the bound the header has always had: it
                    // keeps a broad query non-blocking, and `flatMapLatest` above
                    // keeps the number from describing an older request.
                    val bounded = repository.searchCountBounded(
                        request.query, request.scope, request.filter, request.matchFields
                    )
                    emit(bounded)
                    if (!bounded.exact) {
                        // The exact total comes from the shared resolution, never
                        // from a second walk of the same request; waiting for that
                        // resolution to be THIS request's is what pins the number
                        // to the request the label describes. The predicate
                        // excludes null, so `first {}` cannot return null: it
                        // suspends until a successful resolution for this
                        // request arrives (a per-request failure in [resolved]
                        // emits null for that generation and the flow stays
                        // alive for the next) or `flatMapLatest` cancels this
                        // collection when a newer request supersedes it. Until
                        // then the bounded "N+" stays on screen — honest,
                        // because it never claims to be exact.
                        val settled = resolved.first { it != null && it.request == request }
                        if (settled != null) emit(SearchCount(settled.total, true))
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * B4 — hold the one live paging source and invalidate it in place on any
     * question/passage write. In-place (not rebuilding the Pager) keeps the
     * reader's position.
     */
    private val invalidationRelay = SearchInvalidationRelay()

    val pagingData: Flow<PagingData<QuestionSearch.Hit>> = committed
        .flatMapLatest { request ->
            if (request.query.isBlank()) {
                invalidationRelay.liveSource = null
                flowOf(PagingData.empty<QuestionSearch.Hit>())
            } else {
                Pager(
                    PagingConfig(
                        pageSize = SEARCH_PAGE,
                        initialLoadSize = SEARCH_PAGE,
                        enablePlaceholders = false
                    )
                ) {
                    FilteredSearchPagingSource(
                        fetch = { offset, limit -> repository.searchPage(
                            request.query, request.scope, offset, limit,
                            request.matchFields
                        ) },
                        filter = request.filter
                    ).also { invalidationRelay.liveSource = it }
                }.flow
            }
        }
        .cachedIn(viewModelScope)

    /** Papers, each carrying its category tree for the scope sheet. */
    val papers: StateFlow<List<Paper>> = repository.observePapers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _bookmarkedIds = MutableStateFlow<Set<String>>(emptySet())
    /** Bookmark state for the rows currently on screen. */
    val bookmarkedIds: StateFlow<Set<String>> = _bookmarkedIds.asStateFlow()

    /** One error at a time, the same contract Browse's rows keep. */
    private val _error = MutableStateFlow<SearchError?>(null)
    val error: StateFlow<SearchError?> = _error.asStateFlow()

    /** True while a bulk bookmark write runs, so the action cannot be re-tapped. */
    private val _bulkBookmarkRunning = MutableStateFlow(false)
    val bulkBookmarkRunning: StateFlow<Boolean> = _bulkBookmarkRunning.asStateFlow()

    /** The last bulk-removal snapshot, for its Undo. */
    private var lastRemovedBookmarks: RemovedBookmarks? = null

    /**
     * How many questions the committed result set holds, and how many of them
     * are already bookmarked — read from the ONE shared resolution
     * ([resolved]), never walked again here.
     *
     * The numbers are published only while the resolution still belongs to the
     * CURRENT committed request. While a newer request resolves, the summary is
     * the empty one rather than the previous set's numbers: the label goes away
     * — and with it the action, which is not composed for an empty total —
     * instead of counting a result set the screen has stopped showing. That is
     * the half of the old two-flows shape that could not be guaranteed: a
     * resolution for an older request can no longer be published under a newer
     * list, and the total the label shows is the same [ResolvedSearch.total]
     * the header's exact count reads. [launchBulkBookmark] does not read it:
     * at tap time it takes the newest committed request via [lastCommitted]
     * and re-walks `searchIds` for the write, so its set can differ from the
     * label's only within the bounded window described on [resolved] —
     * commit-to-recomposition, plus database changes between the two walks.
     * BookmarkAll is idempotent and ClearAll keeps its Undo snapshot, so
     * that bounded difference is recoverable rather than destructive.
     *
     * DERIVED, not written: `stateIn(..., WhileSubscribed(5000), empty)` shares
     * the derivation while a screen observes it, and the catch keeps the sharing
     * coroutine alive exactly as Browse's twin does — a `stateIn` whose upstream
     * threw freezes its last value on screen forever
     * (https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/state-in.html).
     */
    val bulkSummary: StateFlow<BulkBookmarkSummary> = combine(
        committed,
        resolved
    ) { request, resolution ->
        val settled = resolution?.takeIf { it.request == request }
        if (settled == null) {
            // Still resolving (or an upstream failure): no set to count.
            BulkBookmarkSummary()
        } else {
            BulkBookmarkSummary(settled.total, settled.bookmarked)
        }
    }
        .catch { emit(BulkBookmarkSummary()) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            BulkBookmarkSummary()
        )

    /**
     * The one walk behind [resolved]: every id of this request's result set, in
     * the order the list shows them, its size, and how many of it are already
     * bookmarked. A blank query is a prompt to type, not a result set, so it
     * resolves to the empty summary instead of walking the bank.
     */
    private suspend fun summaryOf(request: SearchRequest): ResolvedSearch {
        if (request.query.isBlank()) return ResolvedSearch(request, 0, 0)
        val ids = repository.searchIds(
            request.query, request.scope, request.filter, request.matchFields
        )
        return ResolvedSearch(request, ids.size, repository.bookmarkedCountOf(ids))
    }

    /** Every bookmark writer bumps the epoch; the summary re-resolves itself. */
    private fun bookmarkEpochChanged() {
        bookmarkEpoch.update { it + 1 }
    }

    /**
     * Bookmark the WHOLE result set at tap time, not only the loaded page:
     * [launchBulkBookmark] takes the newest committed request via
     * [lastCommitted] and re-walks `searchIds` for the write. That set can
     * differ from what the header and label currently show only within a
     * bounded window — a request that committed after the label last
     * recomposed, or database changes between the resolution walk and the
     * launch walk. BookmarkAll is idempotent (and ClearAll, its mirror,
     * keeps its Undo snapshot), so re-running or undoing covers that window.
     */
    fun bookmarkAll(onDone: (Int) -> Unit = {}) {
        launchBulkBookmark(onDone, bookmarked = true) { ids ->
            repository.setBookmarked(ids, true)
        }
    }

    /**
     * The mirror action. It removes, so it keeps a snapshot and offers Undo —
     * the same affordance the Bookmarks screen's bulk removal uses, because an
     * un-bookmark is the destructive half of the pair.
     */
    fun clearAllBookmarks(onDone: (Int) -> Unit = {}) {
        launchBulkBookmark(onDone, bookmarked = false) { ids ->
            val removed = repository.removeBookmarksBulk(ids)
            lastRemovedBookmarks = removed
            removed.size
        }
    }

    /** Undo of the last [clearAllBookmarks]; a later re-bookmark wins. */
    fun undoClearAllBookmarks(onDone: (Int) -> Unit = {}) {
        val snapshot = lastRemovedBookmarks ?: run { onDone(0); return }
        lastRemovedBookmarks = null
        viewModelScope.launch {
            try {
                val restored = repository.restoreBookmarksBulk(snapshot)
                if (restored > 0) {
                    // The rows are back in the database, so the icons must be
                    // filled again. Without this the Undo only fixed the count:
                    // every row kept the outline icon it had gained from the
                    // removal, and the bookmark was invisible until the screen
                    // was left and re-entered.
                    observeBookmarks(snapshot.rows.map { it.questionId })
                    bookmarkEpochChanged()
                }
                onDone(restored)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SEARCHVM", "bulk bookmark undo failed", e)
                onDone(0)
            }
        }
    }

    private fun launchBulkBookmark(
        onDone: (Int) -> Unit,
        bookmarked: Boolean,
        body: suspend (List<String>) -> Int
    ) {
        if (_bulkBookmarkRunning.value) return
        // The newest COMMITTED request at tap time, not the live field and
        // not [resolved] (gating on the resolution would hang or abort the
        // action before it answers). Read from [lastCommitted]'s value,
        // never a SharedFlow replay cache; the write then re-walks searchIds
        // for that request inside the launch below.
        val request = lastCommitted.value ?: return
        viewModelScope.launch {
            _bulkBookmarkRunning.value = true
            try {
                val ids = repository.searchIds(
                    request.query, request.scope, request.filter, request.matchFields
                )
                val changed = body(ids)
                // The rows render `_bookmarkedIds`, so the write moves the icons
                // at once rather than waiting for the re-read below: the old
                // code only bumped the summary epoch, and a bulk "Clear all
                // bookmarks" left every icon filled for as long as the next
                // bookmark read took to land.
                _bookmarkedIds.update { current ->
                    if (bookmarked) current + ids else current - ids.toSet()
                }
                // Then re-read the truth for exactly these ids, which is what
                // repairs any flag the immediate update above could not know
                // about (a row re-bookmarked or removed mid-run).
                if (ids.isNotEmpty()) observeBookmarks(ids)
                // Re-resolve the summary for the set this run wrote. The epoch
                // bump is all that is needed — the summary is derived, so it
                // re-walks the ids on its own and cannot be left stale.
                if (changed > 0) bookmarkEpochChanged()
                onDone(changed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SEARCHVM", "bulk bookmark failed", e)
                _error.value =
                    SearchError(R.string.action_failed, R.string.search_bookmark_all_failed)
                onDone(0)
            } finally {
                _bulkBookmarkRunning.value = false
            }
        }
    }

    init {
        viewModelScope.launch {
            repository.observeBrowseInvalidation().collect { invalidationRelay.invalidate() }
        }
        viewModelScope.launch {
            papers.collect { list -> _state.update { pruneSearchScope(it, list) } }
        }
    }

    fun updateQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    /**
     * Toggle one "match in" field. The whole request is debounced (see
     * [committed]), so a tick restarts the same window a keystroke does and
     * the results change once, not twice.
     */
    fun toggleMatchField(field: MatchField) {
        _state.update { state ->
            val next = if (field in state.matchFields) {
                state.matchFields - field
            } else {
                state.matchFields + field
            }
            state.copy(matchFields = next)
        }
    }

    /**
     * The "All six" chip, which TOGGLES: with all six ticked it clears every
     * tick, and with anything else it selects all six again. One pure
     * transition shared with Browse so the chip cannot mean different things on
     * the two surfaces.
     */
    fun selectAllMatchFields() {
        _state.update { it.copy(matchFields = toggledAllSix(it.matchFields)) }
    }

    /** A whole set at once: the process-death restore's only way to apply them. */
    fun selectMatchFields(fields: Set<MatchField>) {
        _state.update { it.copy(matchFields = fields) }
    }

    /** Choose one paper; re-choosing it keeps its category selection. */
    fun choosePaper(paperId: String) {
        _state.update { chooseSearchPaper(it, paperId) }
    }

    /** Toggle a whole category subtree inside the chosen paper, if one is chosen. */
    fun toggleCategory(categoryId: String) {
        _state.update { toggleCategoryInChosenPaper(it, categoryId, papers.value) }
    }

    /** Clear only the categories, leaving the chosen paper selected. */
    fun clearCategoriesInPaper() {
        _state.update { clearCategoriesInPaper(it) }
    }

    /** "All papers": clear the paper and its categories together. */
    fun clearScopeFilters() {
        _state.update { clearSearchScope(it) }
    }

    /** Loads bookmark flags for the visible hits in one (chunked) query. */
    fun observeBookmarks(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            // A failed read is logged and leaves the flags as they were, the
            // same contract Browse's twin keeps: an uncaught exception on this
            // scope would take the ViewModel's collector down with it (and with
            // it every later read), while a wrong flag is at worst a stale icon
            // the next successful read repairs. Cancellation still propagates.
            try {
                val found = repository.db().bookmarkDao()
                    .getForQuestionsChunked(ids)
                    .map { it.questionId }.toHashSet()
                _bookmarkedIds.update { current ->
                    // For the ids this read covered, the DATABASE is the truth: an
                    // id it did not return is un-bookmarked and must lose its flag,
                    // even though a previous read still holds it. The previous
                    // merge kept exactly those cleared ids, so a bulk "Clear all
                    // bookmarks" left every icon filled until the screen was left
                    // and re-entered. Ids this read does NOT cover keep what the
                    // last read said.
                    (current - ids.toSet()) + found.toSet()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SEARCHVM", "bookmark flags failed", e)
            }
        }
    }

    /**
     * Bookmark toggle reused from the Bookmarks screen's own action.
     *
     * The write is reported on failure, exactly as Browse's identical action
     * is: without the guard a failed flip silently left the icon showing the
     * state the learner had just asked for. The existing failure copy is
     * reused rather than a new string minted.
     */
    fun toggleBookmark(questionId: String) {
        viewModelScope.launch {
            try {
                repository.toggleBookmark(questionId)
                _bookmarkedIds.update { current ->
                    if (questionId in current) current - questionId else current + questionId
                }
                bookmarkEpochChanged()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SEARCHVM", "toggleBookmark($questionId) failed", e)
                _error.value = SearchError(R.string.action_failed, R.string.browse_bookmark_failed)
            }
        }
    }

    fun dismissError() {
        _error.value = null
    }

    private fun SearchUiState.request(): SearchRequest = SearchRequest(
        query.trim(), matchFields, paperFilterIds, categoryFilterIds
    )

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 300L
        private const val SEARCH_PAGE = 30
    }
}

/** One error at a time on the search surface: a title and a message. */
data class SearchError(val titleRes: Int, val messageRes: Int)

/**
 * B4 — holds the one live paging source so writes can invalidate it in place.
 * Extracted from [SearchViewModel] purely so the invalidate-on-write behaviour
 * is a JVM-testable seam: a fake source counts `invalidate()` calls.
 */
internal class SearchInvalidationRelay {
    @Volatile
    var liveSource: androidx.paging.PagingSource<Int, QuestionSearch.Hit>? = null

    fun invalidate() {
        liveSource?.invalidate()
    }
}
