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
import com.mcqapp.data.repository.searchCount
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import com.mcqapp.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    /**
     * Where the term is allowed to come from: the six "match in" ticks. All six
     * by default, which is the behaviour before the choice existed. An empty
     * set is a real choice — it matches nothing — never "all".
     */
    val matchFields: Set<MatchField> = MatchField.All,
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
     * The header count for the committed request: a bounded "N+" first so a
     * broad query shows something immediately, then the exact total. Null only
     * before the first committed request resolves.
     */
    val resultCount: StateFlow<SearchCount?> = committed
        .transform { request ->
            if (request.query.isBlank()) {
                emit(SearchCount(0, true))
            } else {
                val bounded = repository.searchCountBounded(
                    request.query, request.scope, request.filter, request.matchFields
                )
                emit(bounded)
                if (!bounded.exact) {
                    emit(
                        SearchCount(
                            repository.searchCount(
                                request.query, request.scope, request.filter,
                                request.matchFields
                            ),
                            true
                        )
                    )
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
     * are already bookmarked — both over the WHOLE set, resolved from the same
     * committed request the list is showing. The bulk action's count is
     * therefore the header's number, and the "Clear all bookmarks" mirror is
     * offered only when the whole set really is bookmarked (never because the
     * loaded page happened to be).
     *
     * One source of truth, refreshed on every committed request and again after
     * every bulk write, so a just-bookmarked set shows its mirror at once.
     */
    /**
     * The committed request the bulk summary currently describes.
     *
     * This is what makes the two writers safe, and the distinction between them
     * matters: the collector below is the source of truth, so its write must
     * ALWAYS land — it records the request it took before walking the ids and
     * publishes only if no newer request was taken meanwhile. The bulk path, by
     * contrast, must never clobber a newer request: it captured its request when
     * the run began, and a commit that lands while it walks makes that request
     * stale.
     *
     * The earlier version of this guard compared against the live UI state
     * instead, which dropped the COLLECTOR'S writes too — a keystroke arriving
     * during the id walk left the summary showing whatever it held before, and
     * the action's count went stale (or stayed at zero) with nothing to refresh
     * it. Comparing against the last committed request is what each writer needs.
     */
    private val _bulkSummary = MutableStateFlow(BulkBookmarkSummary())
    val bulkSummary: StateFlow<BulkBookmarkSummary> = _bulkSummary.asStateFlow()

    /**
     * The committed request the bulk summary currently describes.
     *
     * This is what makes the two writers safe, and the distinction between them
     * matters: the collector below is the source of truth, so its write must
     * ALWAYS land — it records the request it took before walking the ids and
     * publishes only if no newer request was taken meanwhile. The bulk path, by
     * contrast, must never clobber a newer request: it captured its request when
     * the run began, and a commit that lands while it walks makes that request
     * stale.
     *
     * The earlier version of this guard compared against the live UI state
     * instead, which dropped the COLLECTOR'S writes too — a keystroke arriving
     * during the id walk left the summary showing whatever it held before, and
     * the action's count went stale (or stayed at zero) with nothing to refresh
     * it. Comparing against the last committed request is what each writer needs.
     */
    private var committedRequest: SearchRequest? = null

    private suspend fun summaryOf(request: SearchRequest): BulkBookmarkSummary {
        if (request.query.isBlank()) return BulkBookmarkSummary()
        val ids = repository.searchIds(
            request.query, request.scope, request.filter, request.matchFields
        )
        return BulkBookmarkSummary(ids.size, repository.bookmarkedCountOf(ids))
    }

    /**
     * Publishes [next] for [request] if that request is still the committed one.
     *
     * Used by the bulk path, which starts from a request captured when the run
     * began: if a newer request committed while the run walked its ids, these
     * numbers describe a set the learner is no longer looking at and are dropped.
     * The collector does NOT go through here — it publishes directly so its write
     * can never be dropped this way (see [committedRequest]).
     *
     * `internal` so the guard can be driven directly: the race it closes is a
     * commit landing *while a bulk run walks the ids*, which is not a timing a
     * test can rely on, but the guard's rule — publish only for the committed
     * request — is.
     */
    internal fun publishBulkSummary(request: SearchRequest, next: BulkBookmarkSummary) {
        if (committedRequest != request) return
        _bulkSummary.value = next
    }

    /**
     * Bookmark the WHOLE current result set, not only the loaded page: the ids
     * are resolved from the same committed request the list is showing, so the
     * action can never bookmark fewer — or more — than the header counts.
     */
    fun bookmarkAll(onDone: (Int) -> Unit = {}) {
        launchBulkBookmark(onDone) { ids -> repository.setBookmarked(ids, true) }
    }

    /**
     * The mirror action. It removes, so it keeps a snapshot and offers Undo —
     * the same affordance the Bookmarks screen's bulk removal uses, because an
     * un-bookmark is the destructive half of the pair.
     */
    fun clearAllBookmarks(onDone: (Int) -> Unit = {}) {
        launchBulkBookmark(onDone) { ids ->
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
                onDone(repository.restoreBookmarksBulk(snapshot))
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
        body: suspend (List<String>) -> Int
    ) {
        if (_bulkBookmarkRunning.value) return
        // The COMMITTED request, not the live field: the ids must be the ones
        // the visible results were produced for.
        val request = committed.replayCache.lastOrNull() ?: return
        viewModelScope.launch {
            _bulkBookmarkRunning.value = true
            try {
                val ids = repository.searchIds(
                    request.query, request.scope, request.filter, request.matchFields
                )
                val changed = body(ids)
                if (ids.isNotEmpty()) observeBookmarks(ids)
                // Re-labelled for the set this run actually wrote, and only if
                // that request is still the committed one — a commit that landed
                // while the run was walking the ids must not have its numbers
                // overwritten by the run it superseded.
                if (changed > 0) publishBulkSummary(
                    request,
                    BulkBookmarkSummary(ids.size, repository.bookmarkedCountOf(ids))
                )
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
        viewModelScope.launch {
            committed.collect { request ->
                // Recorded BEFORE the walk so it is known which request this
                // collector pass owns. With `shareIn`'s replay and
                // `distinctUntilChanged`, no newer request can be taken until
                // this body returns, so this write is the live one and must land
                // — it is the only writer that refreshes the summary when the
                // learner changes the query or a match-in tick.
                committedRequest = request
                val summary = summaryOf(request)
                if (committedRequest == request) _bulkSummary.value = summary
            }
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

    /** Every field on — the default, and the way back to it. */
    fun selectAllMatchFields() {
        _state.update { it.copy(matchFields = MatchField.All) }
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
            val found = repository.db().bookmarkDao()
                .getForQuestionsChunked(ids)
                .map { it.questionId }.toHashSet()
            _bookmarkedIds.update { current ->
                // Keep flags for rows still on screen; drop the rest.
                (current intersect ids.toSet()) + found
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
