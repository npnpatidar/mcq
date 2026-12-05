package com.mcqapp.ui.browse

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.mcqapp.McqApplication
import com.mcqapp.R
import com.mcqapp.data.local.QuestionRef
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.local.getForQuestionsChunked
import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.data.repository.DeletedQuestionSnapshot
import com.mcqapp.data.repository.DuplicateGroup
import com.mcqapp.data.repository.BulkBookmarkSummary
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.repository.ResetCard
import com.mcqapp.data.repository.cardsWithSchedule
import com.mcqapp.data.repository.findDuplicateGroups
import com.mcqapp.data.repository.mergeDuplicates
import com.mcqapp.data.repository.resolveMoveToPosition
import com.mcqapp.data.repository.orderedSelectionIds
import com.mcqapp.data.repository.restoreQuestions
import com.mcqapp.data.repository.setBookmarked
import com.mcqapp.data.repository.bookmarkedCountOf
import com.mcqapp.data.repository.removeBookmarksBulk
import com.mcqapp.data.repository.restoreBookmarksBulk
import com.mcqapp.data.repository.RemovedBookmarks
import com.mcqapp.data.repository.snapshotQuestions
import com.mcqapp.domain.CategoryNode
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Difficulty
import com.mcqapp.domain.Paper
import com.mcqapp.domain.Question
import com.mcqapp.ui.editor.EditorSession
import com.mcqapp.ui.common.toggledAllSix
import com.mcqapp.ui.results.OneShotEvents
import com.mcqapp.util.Logger
import com.mcqapp.util.parseNonNegativeDecimal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One category's reorder context: its questions in order (id + passageId are
 * all [com.mcqapp.domain.PassageReorder] reads) plus the first and last id,
 * which mark the section-edge rows that carry the category-move buttons.
 */
data class CategoryContext(
    val refs: List<QuestionRef> = emptyList(),
    val firstId: String? = null,
    val lastId: String? = null
)

/**
 * What a row's own move arrows and (for a passage header) its block arrows
 * need, resolved once per window. Asking `PassageReorder` from the row
 * composable ran `indexOfFirst` over the whole category — and, for a passage
 * header, allocated the whole reordered id list just to test `!= null` — on
 * every recomposition. This is the same answer, computed once per window off
 * the main thread.
 */
data class RowMoveState(
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
    val passageCanMoveUp: Boolean,
    val passageCanMoveDown: Boolean
)

data class BrowseUiState(
    val paper: Paper? = null,
    /**
     * Reorder refs for the categories currently around the viewport; drives
     * reorder math only. Scoped to the window rather than kept per category
     * forever: Browse used to hold every category it had ever scrolled past, so
     * a 1000-category paper ended up resident after one pass down the list.
     */
    val categoryContexts: Map<String, CategoryContext> = emptyMap(),
    /**
     * Per-row reorder enable state for the same window, precomputed off the
     * main thread; see [RowMoveState]. Scoped to the window like the contexts:
     * the screen reads one hash entry per row instead of running the reorder
     * math during composition.
     */
    val rowMoves: Map<String, RowMoveState> = emptyMap(),
    /** passageId -> its first member's id in paper order (null: not loaded). */
    val passageFirstIds: Map<String, String?> = emptyMap(),
    /** Full passages for the visible group headers, loaded on demand. */
    val passages: Map<String, com.mcqapp.domain.Passage> = emptyMap(),
    /**
     * Full cards for the rows around the viewport. Read ahead of the row being
     * visible so a card does not grow after it has been laid out; scoped to the
     * same window as the maps above.
     */
    val contentById: Map<String, Question> = emptyMap(),
    /**
     * Bumped whenever the on-demand loads above are dropped, so the window
     * loader re-reads them; without it a cleared map stayed empty for rows the
     * list already held and the section-move buttons disappeared after their
     * own move.
     */
    val contextsVersion: Long = 0L
)

/** How multiple selected tags combine. */
enum class TagMatchMode { OR, AND }

/** The list's live filter, read by the screen for its move-enable contract. */
data class BrowseFilterState(
    val query: String = "",
    /**
     * Card filter chips. Empty = no restriction ("All"). Non-empty values are
     * specific restrictive filters combined as OR. [BrowseListFilter.ALL] is
     * never stored here.
     */
    val cardFilters: Set<BrowseListFilter> = emptySet(),
    /**
     * The category filter as chosen: the root ids, not their expanded subtrees
     * (one id from the dropdown, several from a ticked card). Empty = all.
     */
    val categoryFilterIds: Set<String> = emptySet(),
    /**
     * Where the term is allowed to come from: the six "match in" ticks, the same
     * six and the same copy the global Search screen shows. Fresh default is
     * [MatchField.Default] (question text + correct option); "All six" selects
     * every field. An empty set matches nothing and is never a synonym for "all".
     */
    val matchFields: Set<MatchField> = MatchField.Default,
    /**
     * Exact folded tags. Empty = no tag axis. Multiple tags combine by
     * [tagMatchMode].
     */
    val tagFoldeds: Set<String> = emptySet(),
    /** How multiple selected tags combine; default OR. */
    val tagMatchMode: TagMatchMode = TagMatchMode.OR
) {
    /** True when no restrictive card filter is applied. */
    val hasNoCardFilter: Boolean get() = cardFilters.isEmpty()
}

private data class BrowseFilterRequest(
    val state: BrowseFilterState = BrowseFilterState(),
    val categoriesVersion: Long = 0L
)

/**
 * One error at a time. Browse used to have three independent error StateFlows
 * (bulk / action / export); two failures landing together stacked two
 * AlertDialogs. A single channel keeps the newest error visible and dismissing
 * it clears the only one there is.
 */
data class BrowseError(val titleRes: Int, val message: String)

/**
 * Publish a whole-state snapshot only when it differs from the live one.
 *
 * A `MutableStateFlow` already drops an equal value before notifying collectors,
 * but every window load still allocated a full `BrowseUiState` copy and ran the
 * compare-and-set; with several overlapping loads per scroll that meant a copy
 * per loader even when the maps were identical. Callers compare the map/set they
 * own *before* building the copy, and this keeps the final write atomic on Main.
 */
internal fun MutableStateFlow<BrowseUiState>.publishIfChanged(next: BrowseUiState): Boolean {
    if (value == next) return false
    value = next
    return true
}

/** How bulk edit applies the tags field. */
enum class BulkTagMode { REPLACE, ADD, CLEAR }

/**
 * Browse's list pages through Room: opening a 250k-question paper streams a
 * window instead of materialising every ref. Filters are SQL predicates in the
 * paging query (the same observable order as before). The only whole-category
 * reads left are the on-demand reorder contexts and passage-header lookups,
 * both bounded by one category/passage.
 */
@kotlin.OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class BrowseViewModel(
    application: Application,
    private val paperId: String,
    /**
     * The ticked branches a card's Browse was opened with. They seed the filter
     * (E10 / §15.2) and are shown in the field, so the user can clear them.
     */
    initialCategoryFilterIds: List<String> = emptyList(),
    /** Folded tag seeded by a deep link (a later Tags screen's "Browse these"). */
    initialTagFolded: String = "",
    /** Multiple folded tags seeded by deep link/navigation. */
    initialTagFoldeds: List<String> = emptyList(),
    /** Match mode for [initialTagFoldeds]. */
    initialTagMatchMode: TagMatchMode = TagMatchMode.OR,
    /**
     * Where the per-window reads *and their domain mapping* run. Room already
     * leaves Main for its own query, but its continuation came back on Main,
     * where
     * [com.mcqapp.data.repository.QuestionContentMapper.toDomainBulk] decoded
     * the stem, every option and the explanation of every row in the window.
     * The seam lets a test record that thread; production uses IO.
     */
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /**
     * Test seam for the content read. The production reader is the repository
     * call, whose mapping runs inside [ioDispatcher]; a test can wrap the same
     * call (or fake its result) and observe which thread it was invoked on.
     */
    private val questionReader: (suspend (List<String>) -> List<Question>)? = null,
    /** Same idea for the two other live-window reads the screen asks for. */
    private val contextReader: (suspend (List<String>) -> Map<String, CategoryContext>)? = null,
    private val bookmarkReader: (suspend (List<String>) -> Set<String>)? = null
) : AndroidViewModel(application) {

    private val repository: McqRepository = (application as McqApplication).repository
    private val readQuestions: suspend (List<String>) -> List<Question> =
        questionReader ?: { ids: List<String> -> repository.getQuestionsByIds(ids) }
    private val readContexts: suspend (List<String>) -> Map<String, CategoryContext> =
        contextReader ?: { ids: List<String> ->
            val values = LinkedHashMap<String, CategoryContext>()
            for (categoryId in ids) {
                val refs = repository.browseCategoryRefs(categoryId)
                values[categoryId] =
                    CategoryContext(refs, refs.firstOrNull()?.id, refs.lastOrNull()?.id)
            }
            values
        }
    private val readBookmarks: suspend (List<String>) -> Set<String> =
        bookmarkReader ?: { ids: List<String> ->
            repository.db().bookmarkDao().getForQuestionsChunked(ids)
                .map { it.questionId }.toHashSet()
        }

    private val _state = MutableStateFlow(BrowseUiState())
    /**
     * The single error dialog. Bulk edits, question actions (including Select
     * all) and exports all report here so failures cannot stack dialogs.
     */
    private val _error = MutableStateFlow<BrowseError?>(null)
    val error: StateFlow<BrowseError?> = _error.asStateFlow()
    /** How many questions a move of the current selection would touch. */
    private val _moveAffectedCount = MutableStateFlow<Int?>(null)
    val moveAffectedCount: StateFlow<Int?> = _moveAffectedCount.asStateFlow()
    /** Guards an older async scope read from overwriting a newer dialog's count. */
    private var moveScopeGeneration = 0
    val state: StateFlow<BrowseUiState> = _state.asStateFlow()

    /** Bookmark flags for the rows around the viewport. */
    private val _bookmarkedIds = MutableStateFlow<Set<String>>(emptySet())
    val bookmarkedIds: StateFlow<Set<String>> = _bookmarkedIds.asStateFlow()

    /**
     * One restorable snapshot per destructive write, each under its own token.
     * The Undo snackbar captures that token when it is shown; restoring consumes
     * only that token. An older message can therefore no longer undo a newer
     * deletion, and tapping the same Undo twice is refused.
     */
    private val pendingUndos = mutableMapOf<Long, DeletedQuestionSnapshot>()
    private var nextUndoToken = 1L

    private fun registerUndo(snapshot: DeletedQuestionSnapshot): Long {
        val token = nextUndoToken++
        pendingUndos[token] = snapshot
        // Snackbars are transient: only a bounded tail needs to stay live, so
        // a long session does not hold every deletion's rows in memory.
        while (pendingUndos.size > 16) pendingUndos.remove(pendingUndos.keys.first())
        return token
    }

    /** Export/share progress and cancellation, shared by the save and share paths. */
    private val _exportProgress = MutableStateFlow<String?>(null)
    val exportProgress: StateFlow<String?> = _exportProgress.asStateFlow()
    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()
    private var exportJob: kotlinx.coroutines.Job? = null

    /** Exact-duplicate groups for the duplicate finder dialog. */
    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()
    private val _duplicatesLoading = MutableStateFlow(false)
    val duplicatesLoading: StateFlow<Boolean> = _duplicatesLoading.asStateFlow()
    private val _duplicatePreviews = MutableStateFlow<Map<String, String>>(emptyMap())
    val duplicatePreviews: StateFlow<Map<String, String>> = _duplicatePreviews.asStateFlow()

    // One shared seed, not two adjoined copies: the MutableStateFlow's
    // request state and the eagerly started StateFlow's initial value must
    // agree at construction. A future change to the seed shape now edits this
    // one place, not two lines that had to stay in sync by vigilance alone.
    private val initialFilterState = BrowseFilterState(
        categoryFilterIds = initialCategoryFilterIds.toSet(),
        tagFoldeds = (initialTagFoldeds + listOf(initialTagFolded))
            .map { com.mcqapp.domain.TagNormalizer.fold(it) }
            .filter { it.isNotEmpty() }
            .toSet(),
        tagMatchMode = initialTagMatchMode
    )

    private val filters = MutableStateFlow(BrowseFilterRequest(state = initialFilterState))
    val filterState: StateFlow<BrowseFilterState> =
        filters.map { it.state }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            initialFilterState
        )

    /** In-flight loads, guarding against a window update re-reading the same row. */
    private val contextsLoading = mutableSetOf<String>()
    private val firstIdsLoading = mutableSetOf<String>()
    private val passagesByIdLoading = mutableSetOf<String>()
    private val contentLoading = mutableSetOf<String>()

    /**
     * Content hashes of the loaded cards, so a card whose question was edited
     * elsewhere is re-read when the list's ref reports a new hash. Held outside
     * [BrowseUiState] because it is bookkeeping, not something a row renders.
     */
    private val contentHashes = mutableMapOf<String, String>()

    /** The rows the last window covered; loaded cards outside it are dropped. */
    private var windowIds: Set<String> = emptySet()

    /** The same for passages and categories, so a late load cannot resurrect
     *  rows (or evict rows) from a window that has already scrolled past. */
    private var windowPassageIds: Set<String> = emptySet()
    private var windowCategoryIds: Set<String> = emptySet()

    /** The rows of the live window, kept so the reorder states can be rebuilt
     *  when the contexts they read land; see [refreshRowMoves]. */
    private var windowRefs: List<QuestionRef> = emptyList()

    /** Guards against a slow reorder-state build landing after a newer one. */
    private var rowMovesGeneration = 0L

    /**
     * Rebuild starts, counted only in [refreshRowMoves]. Unlike
     * [rowMovesGeneration] this is never bumped by invalidation, so a test can
     * tell the one eager refresh per window from an extra post-context one by
     * comparing deltas. Read-only seam; no production behaviour depends on it.
     */
    private var _rowMovesRefreshCalls = 0L
    internal val rowMovesRefreshCalls: Long get() = _rowMovesRefreshCalls

    init {
        Logger.i("BROWSEVM", "BrowseViewModel created: paperId=$paperId")
        viewModelScope.launch {
            repository.observePapers().collect { papers ->
                papers.firstOrNull { it.id == paperId }?.let { paper ->
                    _state.update { it.copy(paper = paper) }
                    bumpCategories()
                }
            }
        }
        // Drop stale reorder contexts / passage headers on any question write.
        viewModelScope.launch {
            repository.observeBrowseInvalidation().collect { invalidateContexts() }
        }
    }

    private fun bumpCategories() {
        filters.update { it.copy(categoriesVersion = it.categoriesVersion + 1) }
    }

    val pagingData: Flow<PagingData<QuestionRef>> = filters
        .flatMapLatest { request ->
            // No whole-paper flash (§15.2): a ticked card's ids cannot be
            // expanded before the paper's category tree arrives, so a scoped
            // first request waits for it instead of paging unfiltered and then
            // narrowing. The arrival also bumps the filter version, whose
            // request replaces this one.
            if (request.state.categoryFilterIds.isNotEmpty() && _state.value.paper == null) {
                // A paper that no longer exists (a dead route) never lands in
                // `state`, so do not wait on it forever: read the ids as
                // unfiltered, exactly as a stale id does below.
                if (repository.observePapers().first().any { it.id == paperId }) {
                    _state.first { it.paper != null }
                }
            }
            // The selected categories resolve to ROWIDS once per filter
            // change, here in a suspend window: Pager's factory is not one,
            // and the filter's csv is one unambiguous bound value the shared
            // SQL matches on (see browseCategoryRowIdCsv — ids contain commas).
            val scope = scopeFor(request.state)
            val rowIdCsv = repository.browseCategoryRowIdCsv(scope)
            Pager(pagingConfig()) {
                repository.browseRefsSource(scope, rowIdCsv)
            }.flow
        }
        .cachedIn(viewModelScope)

    private fun scopeFor(state: BrowseFilterState): McqRepository.BrowseScope =
        McqRepository.BrowseScope.of(
            paperId = paperId,
            query = state.query,
            cardFilters = state.cardFilters,
            categoryFilterIds = subtreeIds(state.categoryFilterIds),
            matchFields = state.matchFields,
            tagFoldeds = state.tagFoldeds,
            tagMatchAnd = state.tagMatchMode == TagMatchMode.AND
        )

    private fun currentScope(): McqRepository.BrowseScope = scopeFor(filters.value.state)

    /**
     * Select all in the current queue. The scope resolves against the live
     * filter and the read runs on [kotlinx.coroutines.Dispatchers.IO]: a large
     * paper can return six figures of ids, and the same query on the main
     * thread would jank the list it is selecting.
     */
    fun selectAllInScope(onResult: (Set<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val scope = currentScope()
                val ids = withContext(Dispatchers.IO) {
                    repository.browseFilteredIds(scope)
                }
                onResult(ids.toSet())
            } catch (e: Exception) {
                Logger.e("BROWSE", "selectAll failed", e)
                // The old code only logged this: selection mode stayed on with
                // zero ticks and no explanation. Surface it on the one error
                // channel (reuses the existing "Action failed" dialog title).
                reportError(
                    R.string.action_failed,
                    friendly(R.string.browse_select_all_failed)
                )
                onResult(emptySet())
            }
        }
    }

    /** A plain, localized message; the exception itself stays in the log. */
    private fun friendly(messageRes: Int): String =
        getApplication<Application>().getString(messageRes)

    /** Publish the one visible error; a new one replaces the previous. */
    private fun reportError(titleRes: Int, message: String) {
        _error.value = BrowseError(titleRes, message)
    }

    /** Clear a success path's own error without hiding an unrelated one. */
    private fun clearError(titleRes: Int) {
        if (_error.value?.titleRes == titleRes) _error.value = null
    }

    fun dismissError() {
        _error.value = null
    }

    fun updateQuery(query: String) {
        filters.update { it.copy(state = it.state.copy(query = query)) }
    }

    /**
     * Toggle one restrictive card filter. "All" (no restriction) is represented
     * by an empty set and is handled by [clearCardFilters]. Toggling a specific
     * chip adds/removes it; multiple selected chips combine as OR.
     */
    fun toggleCardFilter(filter: BrowseListFilter) {
        if (filter == BrowseListFilter.ALL) {
            clearCardFilters()
            return
        }
        filters.update { request ->
            val next = request.state.cardFilters.toMutableSet().apply {
                if (!add(filter)) remove(filter)
            }
            request.copy(state = request.state.copy(cardFilters = next))
        }
    }

    /** Master reset: no restrictive card filter. */
    fun clearCardFilters() {
        filters.update { it.copy(state = it.state.copy(cardFilters = emptySet())) }
    }

    /** Restores a whole card-filter set (process death / restore). */
    fun setCardFilters(selected: Set<BrowseListFilter>) {
        val cleaned = selected.filterNot { it == BrowseListFilter.ALL }.toSet()
        filters.update { it.copy(state = it.state.copy(cardFilters = cleaned)) }
    }

    /**
     * Toggle one "match in" field. The filter request (not the query alone) is
     * what rebinds the paging source, so a tick re-runs the search exactly as a
     * keystroke does.
     */
    fun toggleMatchField(field: MatchField) {
        filters.update { request ->
            val next = if (field in request.state.matchFields) {
                request.state.matchFields - field
            } else {
                request.state.matchFields + field
            }
            request.copy(state = request.state.copy(matchFields = next))
        }
    }

    /**
     * The "All six" chip, which TOGGLES: with all six ticked it clears every
     * tick, and with anything else it selects all six again. One pure
     * transition shared with Search so the chip cannot mean different things on
     * the two surfaces.
     */
    fun selectAllMatchFields() {
        filters.update { request ->
            request.copy(
                state = request.state.copy(matchFields = toggledAllSix(request.state.matchFields))
            )
        }
    }

    /** A whole set at once: the process-death restore's only way to apply them. */
    fun selectMatchFields(fields: Set<MatchField>) {
        filters.update { it.copy(state = it.state.copy(matchFields = fields)) }
    }

    /**
     * Bumped after every successful bookmark write — bulk, per-row and set —
     * so the summary re-resolves for the filter that produced the visible rows.
     */
    private val bookmarkEpoch = MutableStateFlow(0L)

    /** True while a bulk bookmark write runs, so the action cannot be re-tapped. */
    private val _bulkBookmarkRunning = MutableStateFlow(false)
    val bulkBookmarkRunning: StateFlow<Boolean> = _bulkBookmarkRunning.asStateFlow()

    /** The last bulk-removal snapshot, for its Undo. */
    private var lastRemovedBookmarks: RemovedBookmarks? = null

    /**
     * How many questions the current result set holds, and how many of them are
     * already bookmarked — both over the WHOLE set, resolved from the scope's own
     * SQL rather than the loaded page.
     *
     * DERIVED, not written: this is a `combine` of the filter flow (the state the
     * list pages from) and [bookmarkEpoch]. `mapLatest` re-walks the ids for the
     * filter current when a previous walk finishes, cancelling a superseded one,
     * and `stateIn(..., WhileSubscribed(5000), empty)` shares one resolution
     * while a screen observes it. There is no guarded write here: the numbers
     * always describe the state the collector is reading, so a write that lands
     * during a walk cannot clobber a newer filter's count. An upstream failure
     * emits an empty summary instead of terminating the sharing coroutine and
     * freezing the last numbers in place
     * (https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.flow/state-in.html).
     */
    val bulkSummary: StateFlow<BulkBookmarkSummary> = combine(
        filters,
        bookmarkEpoch
    ) { request, _ -> request.state }
        .mapLatest { state -> summaryOf(state) }
        .catch { emit(BulkBookmarkSummary()) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            BulkBookmarkSummary()
        )

    private suspend fun summaryOf(state: BrowseFilterState): BulkBookmarkSummary {
        if (state.query.isBlank()) return BulkBookmarkSummary()
        val ids = repository.browseFilteredIds(scopeFor(state))
        return BulkBookmarkSummary(ids.size, repository.bookmarkedCountOf(ids))
    }

    /** Every bookmark writer bumps the epoch; the summary re-resolves itself. */
    private fun bookmarkEpochChanged() {
        bookmarkEpoch.update { it + 1 }
    }

    /**
     * Bookmark the WHOLE current result set, not only the loaded page: the ids
     * come from the scope's own SQL, so the action can never bookmark fewer —
     * or more — than the list holds.
     */
    fun bookmarkAll(onDone: (Int) -> Unit = {}) {
        launchBulkBookmark(onDone, bookmarked = true) { repository.setBookmarked(it, true) }
    }

    /**
     * The mirror action. It removes, so it keeps a snapshot and offers Undo —
     * the same affordance the Bookmarks screen's bulk removal uses, because an
     * un-bookmark is the destructive half of the pair.
     */
    fun clearAllBookmarks(onDone: (Int) -> Unit = {}) {
        launchBulkBookmark(onDone, bookmarked = false) {
            val removed = repository.removeBookmarksBulk(it)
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
                    // was left and re-entered. The same shape Search uses.
                    observeBookmarks(snapshot.rows.map { it.questionId })
                    bookmarkEpochChanged()
                }
                onDone(restored)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "bulk bookmark undo failed", e)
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
        val state = filters.value.state
        if (state.query.isBlank()) return
        viewModelScope.launch {
            _bulkBookmarkRunning.value = true
            try {
                val ids = repository.browseFilteredIds(scopeFor(state))
                val changed = body(ids)
                // The rows render `_bookmarkedIds`, so the write moves the icons
                // at once rather than waiting for the re-read below: the old
                // code only bumped the summary epoch, and a bulk "Clear all
                // bookmarks" left every icon filled for as long as the next
                // bookmark read took to land. The same shape Search uses.
                _bookmarkedIds.update { current ->
                    if (bookmarked) current + ids else current - ids.toSet()
                }
                // Then re-read the truth for exactly these ids, which is what
                // repairs any flag the immediate update above could not know
                // about (a row re-bookmarked or removed mid-run).
                if (ids.isNotEmpty()) observeBookmarks(ids)
                // Bump the epoch, not the summary: the derived flow re-walks the
                // ids for whatever filter is live now, so a filter change that
                // landed during this run cannot be overwritten by its numbers.
                if (changed > 0) bookmarkEpochChanged()
                onDone(changed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "bulk bookmark failed", e)
                reportError(R.string.action_failed, friendly(R.string.search_bookmark_all_failed))
                onDone(0)
            } finally {
                _bulkBookmarkRunning.value = false
            }
        }
    }

    /** The dropdown's one-at-a-time choice; null clears the filter. */
    fun updateCategoryFilter(categoryId: String?) {
        updateCategoryFilters(categoryId?.let { setOf(it) }.orEmpty())
    }

    /** Several branches at once, as a ticked card's Browse opens. */
    fun updateCategoryFilters(categoryIds: Set<String>) {
        filters.update { it.copy(state = it.state.copy(categoryFilterIds = categoryIds)) }
    }

    /**
     * Toggle one exact tag (folded identity). Fold happens here so any caller
     * (chip, route, restore) lands on the same index identity.
     */
    fun toggleTagFilter(tag: String) {
        val folded = com.mcqapp.domain.TagNormalizer.fold(tag)
        if (folded.isEmpty()) return
        filters.update { request ->
            val next = request.state.tagFoldeds.toMutableSet().apply {
                if (!add(folded)) remove(folded)
            }
            request.copy(state = request.state.copy(tagFoldeds = next))
        }
    }

    /** Select all available tags, or clear them if all are already selected. */
    fun toggleAllTags(availableFolded: List<String>) {
        val all = availableFolded.map { com.mcqapp.domain.TagNormalizer.fold(it) }
            .filter { it.isNotEmpty() }.toSet()
        filters.update { request ->
            val next = if (all.isNotEmpty() && request.state.tagFoldeds.containsAll(all) &&
                request.state.tagFoldeds.size == all.size
            ) {
                emptySet()
            } else {
                all
            }
            request.copy(state = request.state.copy(tagFoldeds = next))
        }
    }

    /** Clears tag selection (keeps match mode). */
    fun clearTagFilters() {
        filters.update { it.copy(state = it.state.copy(tagFoldeds = emptySet())) }
    }

    fun setTagMatchMode(mode: TagMatchMode) {
        filters.update { it.copy(state = it.state.copy(tagMatchMode = mode)) }
    }

    /** Restore whole tag filter state (process death / deep link). */
    fun setTagFilters(tags: Set<String>, mode: TagMatchMode = TagMatchMode.OR) {
        val folded = tags.map { com.mcqapp.domain.TagNormalizer.fold(it) }
            .filter { it.isNotEmpty() }.toSet()
        filters.update { it.copy(state = it.state.copy(tagFoldeds = folded, tagMatchMode = mode)) }
    }

    /**
     * Add one tag to the selected rows through the repository's normalised,
     * folded-idempotent write. The count is of rows that actually changed, so
     * re-tagging an already-tagged selection honestly says zero. The write is
     * non-destructive: the caller keeps the selection and reports the count.
     *
     * [onDone] receives null **only** when the write failed: the error dialog is
     * already shown here, and a null result keeps the caller from presenting a
     * success snackbar beside it. Zero is a real count ("already tagged"), not
     * a failure signal.
     */
    fun addTagToSelection(questionIds: Set<String>, tag: String, onDone: (Int?) -> Unit) {
        val label = tag.trim()
        if (questionIds.isEmpty() || label.isEmpty()) {
            onDone(0)
            return
        }
        viewModelScope.launch {
            try {
                val changed = repository.addTagToQuestions(questionIds, label)
                if (changed > 0) invalidateContexts()
                onDone(changed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "add tag to selection failed", e)
                reportError(R.string.action_failed, friendly(R.string.browse_add_tag_failed))
                onDone(null)
            }
        }
    }

    /**
     * The filter as subtrees: null when nothing is filtered, and null as well
     * when the ids resolve to no category (a stale route), so a dead link reads
     * as "all" instead of an empty list.
     */
    private fun subtreeIds(rootIds: Set<String>): Set<String>? {
        if (rootIds.isEmpty()) return null
        val flat = flattenCategories(_state.value.paper?.categories.orEmpty())
        val expanded = rootIds.flatMapTo(mutableSetOf()) { rootId ->
            com.mcqapp.ui.browse.subtreeIdsOf(flat, rootId).orEmpty()
        }
        return expanded.ifEmpty { null }
    }

    /**
     * The rows around the viewport, handed in as the list scrolls. Everything a
     * row needs is read here, in one pass, *ahead* of the row becoming visible:
     * the card's content, its passage (header or membership label), the
     * passage's first member, and the visible categories' reorder refs. Reading
     * these from the row composable instead let each one land after its row had
     * already been laid out — the card grew under the finger and a passage
     * header appeared late and pushed the rows below it down — and left every
     * category ever scrolled past resident in the state.
     */
    fun onVisibleRows(window: List<QuestionRef>) {
        if (window.isEmpty()) return
        windowRefs = window
        windowIds = window.mapTo(mutableSetOf()) { it.id }
        windowPassageIds = window.mapNotNullTo(mutableSetOf()) { it.passageId }
        windowCategoryIds = window.mapTo(mutableSetOf()) { it.categoryId }
        loadContent(window)
        loadPassages(windowPassageIds.toList())
        loadPassageFirstIds(windowPassageIds.toList())
        loadCategoryContexts(windowCategoryIds.toList())
        refreshRowMoves()
        observeBookmarks(window.map { it.id })
    }

    /** Bookmark flags for the visible rows, in one (chunked) query. */
    fun observeBookmarks(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                // The flags are one chunked read plus a small loop; both stay
                // off Main, and the flags are published only when they change.
                val found = withContext(ioDispatcher) { readBookmarks(ids) }
                val current = _bookmarkedIds.value
                // For the ids this read covered, the DATABASE is the truth: an
                // id it did not return is un-bookmarked and must lose its flag,
                // even though a previous read still holds it. The previous
                // merge kept exactly those cleared ids, so a bulk "Clear all
                // bookmarks" left every icon filled until the screen was left
                // and re-entered. Ids this read does NOT cover keep what the
                // last read said.
                val next = (current - ids.toSet()) + found
                if (next != current) _bookmarkedIds.value = next
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "bookmark flags failed", e)
            }
        }
    }

    /** The same toggle Bookmarks uses; the row shows the flipped state at once. */
    fun toggleBookmark(questionId: String) {
        viewModelScope.launch {
            try {
                repository.toggleBookmark(questionId)
                _bookmarkedIds.update { current ->
                    if (questionId in current) current - questionId else current + questionId
                }
                // A row flip changes whether the whole result set is bookmarked;
                // the derived summary must re-resolve or the mirror stays stale.
                bookmarkEpochChanged()
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_bookmark_failed, e)
            }
        }
    }

    /**
     * Rebuilds [BrowseUiState.rowMoves] for the live window from the loaded
     * contexts, off the main thread. Runs again when the contexts land, since
     * the first pass for a freshly scrolled window has none of them yet.
     */
    private fun refreshRowMoves() {
        val window = windowRefs
        val generation = ++rowMovesGeneration
        if (window.isEmpty()) {
            publishRowMoves(emptyMap())
            return
        }
        _rowMovesRefreshCalls++
        viewModelScope.launch {
            val moves = withContext(kotlinx.coroutines.Dispatchers.Default) {
                rowMoveStates(window, _state.value.categoryContexts)
            }
            // The generation check is deliberately not a lock: a write that
            // lands between this read and the update bumps the counter and
            // this stale result is discarded. A pre-invalidation state can
            // still flash for a frame or two (computed before the bump,
            // published after); that is cosmetic and cheaper than
            // synchronising every refresh (consolidated_bugs.md K3).
            if (generation != rowMovesGeneration) return@launch
            publishRowMoves(moves)
        }
    }

    /**
     * The one place row moves reach the state. Two refreshes of the same
     * window with the same contexts compute the same map, so the second one
     * must not copy the state (which used to recompose every visible rich row).
     */
    internal fun publishRowMoves(moves: Map<String, RowMoveState>) {
        val current = _state.value
        if (moves == current.rowMoves) return
        _state.publishIfChanged(current.copy(rowMoves = moves))
    }

    /**
     * The reorder enable state for each window row; see [rowMoveStatesOf].
     */
    private fun rowMoveStates(
        window: List<QuestionRef>,
        contexts: Map<String, CategoryContext>
    ): Map<String, RowMoveState> = rowMoveStatesOf(window, contexts)

    /**
     * One row asking for what it renders, because it is on screen without it.
     *
     * The window above is the path; this is the exception it cannot cover. A
     * jump can land between two windows whose row *sets* are equal — the paged
     * refs come back in a different order, or a placeholder is still null, so
     * the window reads the same and emits nothing — and a row whose card was
     * pruned before that landing is then left asking nobody. Reading the single
     * row is enough and is safe to do here: it deliberately does not rewrite the
     * window, so a late answer for one row cannot re-prune the rows around it.
     * The caches are presence-checked, so a row that is already complete costs
     * one lookup and no query.
     */
    fun requestRow(ref: QuestionRef) {
        // The row is on screen, so the window should cover it already; the case
        // this exists for is a landing that emitted nothing new, which leaves it
        // out. Hold it for the duration of its own read, or the prune above
        // drops the card the moment it lands. Bounded by the rows actually on
        // screen, and released by the next window.
        windowIds = windowIds + ref.id
        if (windowRefs.none { it.id == ref.id }) windowRefs = windowRefs + ref
        loadContent(listOf(ref))
        listOfNotNull(ref.passageId).let { passageIds ->
            loadPassages(passageIds)
            loadPassageFirstIds(passageIds)
        }
        loadCategoryContexts(listOf(ref.categoryId))
        refreshRowMoves()
        observeBookmarks(listOf(ref.id))
    }

    private fun loadContent(window: List<QuestionRef>) {
        // A row needs its card read for either of two reasons: it is not held at
        // all (the window read it once, moved on, and the prune below dropped
        // it), or the ref's hash moved on, meaning the question was edited
        // elsewhere and the cached card is stale.
        //
        // Presence has to be checked separately from the hash. The hash table is
        // bookkeeping for the cards held, but the prune used to drop only the
        // cards — the hashes stayed. A row returning into the window then
        // answered "hash matches, nothing to read" while its card was gone, so
        // the read never happened: the row fell back to its stem-only preview
        // and stayed there, which is what "scrolled away and back, no options"
        // was.
        val held = _state.value.contentById
        val stale = window.filter { it.id !in held || contentHashes[it.id] != it.contentHash }
        val toRead = stale.filter { contentLoading.add(it.id) }
        if (toRead.isEmpty()) return
        viewModelScope.launch {
            try {
                // The repository read includes QuestionContentMapper's JSON
                // decode of the stem, every option and the explanation of every
                // row in the window. Room's own query is already off Main, but
                // its continuation used to resume on Main where that decode
                // ran; keep read *and* mapping here, then publish on Main.
                val loaded = withContext(ioDispatcher) { readQuestions(toRead.map { it.id }) }
                    .associateBy { it.id }
                toRead.forEach { contentHashes[it.id] = it.contentHash }
                val current = _state.value
                // Only what the current window covers is kept: a card
                // scrolled far away is read again if it comes back, where
                // holding every card ever read would grow with the paper.
                //
                // "Current", not the window this read started from. Scrolling
                // moves the window more than once, so reads land out of
                // order, and pruning by its own older window made a read that
                // finished last drop the cards a newer read had just landed —
                // the rows on screen fell back to their stand-in and nothing
                // asked for them again, since the window that covered them had
                // already been collected. The other loaders prune by the live
                // window for the same reason; this one held a copy.
                val next = current.contentById.filterKeys { it in windowIds } +
                    loaded.filterKeys { it in windowIds }
                if (next != current.contentById) {
                    _state.publishIfChanged(current.copy(contentById = next))
                }
                // Pruned with the cards they describe, so the table stays the
                // size of the window instead of one entry per row ever read.
                contentHashes.keys.retainAll(windowIds)
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "card content for ${toRead.size} rows failed", e)
            } finally {
                contentLoading.removeAll(toRead.map { it.id })
            }
        }
    }

    private fun loadPassages(passageIds: List<String>) {
        if (passageIds.isEmpty()) return
        val missing = passageIds.filter { it !in _state.value.passages && passagesByIdLoading.add(it) }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            try {
                // PassageStore maps stored JSON into Passage.elements here, so
                // the mapping belongs with the read off Main too.
                val loaded = withContext(ioDispatcher) {
                    repository.getPassagesByIds(missing).associateBy { it.id }
                }
                val current = _state.value
                val next = current.passages.filterKeys { id -> id in windowPassageIds } + loaded
                if (next != current.passages) {
                    _state.publishIfChanged(current.copy(passages = next))
                }
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "passages for ${missing.size} rows failed", e)
            } finally {
                passagesByIdLoading.removeAll(missing)
            }
        }
    }

    private fun loadPassageFirstIds(passageIds: List<String>) {
        if (passageIds.isEmpty()) return
        val missing = passageIds.filter {
            !_state.value.passageFirstIds.containsKey(it) && firstIdsLoading.add(it)
        }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            try {
                val firsts = withContext(ioDispatcher) {
                    val values = LinkedHashMap<String, String?>()
                    for (passageId in missing) {
                        values[passageId] = repository.browsePassageFirstRefId(passageId)
                    }
                    values
                }
                val current = _state.value
                val next = current.passageFirstIds.filterKeys { id -> id in windowPassageIds } + firsts
                if (next != current.passageFirstIds) {
                    _state.publishIfChanged(current.copy(passageFirstIds = next))
                }
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "passage first ids for ${missing.size} rows failed", e)
            } finally {
                firstIdsLoading.removeAll(missing)
            }
        }
    }

    private fun loadCategoryContexts(categoryIds: List<String>) {
        if (categoryIds.isEmpty()) return
        val missing = categoryIds.filter {
            it !in _state.value.categoryContexts && contextsLoading.add(it)
        }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            try {
                val loaded = withContext(ioDispatcher) { readContexts(missing) }
                val current = _state.value
                val next = current.categoryContexts.filterKeys { id -> id in windowCategoryIds } + loaded
                if (next != current.categoryContexts) {
                    _state.publishIfChanged(current.copy(categoryContexts = next))
                    // One effective refresh after contexts land: the eager
                    // pass at the window boundary covered the rows whose
                    // contexts were already cached, this one sees the new
                    // refs. When the contexts are unchanged (a repeated
                    // requestRow for a row already loaded) neither the
                    // rebuild nor a publication is needed at all.
                    refreshRowMoves()
                }
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "reorder context for ${missing.size} categories failed", e)
            } finally {
                contextsLoading.removeAll(missing)
            }
        }
    }

    private fun invalidateContexts() {
        rowMovesGeneration++
        _state.update {
            it.copy(
                categoryContexts = emptyMap(),
                rowMoves = emptyMap(),
                passageFirstIds = emptyMap(),
                passages = emptyMap(),
                contentById = emptyMap(),
                contextsVersion = it.contextsVersion + 1
            )
        }
        contextsLoading.clear()
        firstIdsLoading.clear()
        passagesByIdLoading.clear()
        contentLoading.clear()
        contentHashes.clear()
    }

    /**
     * Resolves the filtered list as bare ids, so callers can seed the editor's
     * Prev/Next queue or locate a deep-link target with exactly the order the
     * user is looking at. Ids only: a 250k-question list costs a few MB, not
     * the full ref set.
     */
    /**
     * The anchor's index in the current filter, for the deep-link scroll.
     * Returns -1 when the question is not in scope, matching the old
     * `indexOf` result. The cursor's count-based index cannot tell "first"
     * from "absent", so the id at that index is checked.
     */
    fun browseIndexOf(anchorId: String, onResult: suspend (Int) -> Unit) {
        viewModelScope.launch {
            val scope = currentScope()
            val index = repository.browseFilteredIndexOf(anchorId, scope)
            val at = repository.browseFilteredIdAt(index, scope)
            onResult(if (at == anchorId) index else -1)
        }
    }

    /**
     * Seeds the editor's Prev/Next with a cursor over the current filter,
     * without materialising the filtered list: a 250k-question paper never
     * holds every id just to support two buttons.
     */
    fun openEditor(anchorId: String, onReady: suspend (EditorSession.Cursor) -> Unit) {
        viewModelScope.launch {
            val scope = currentScope()
            val size = repository.browseFilteredCount(scope)
            if (size == 0) return@launch
            // browseFilteredIndexOf is a keyset count: for an anchor outside
            // the current scope it returns the number of in-scope rows before
            // the anchor's position, never -1, so a bare coerceIn silently
            // started Prev/Next from the wrong row. Verify like
            // [browseIndexOf] does (consolidated_bugs.md F9).
            val counted = repository.browseFilteredIndexOf(anchorId, scope)
            val index = if (repository.browseFilteredIdAt(counted, scope) == anchorId) {
                counted
            } else {
                return@launch
            }
            onReady(
                EditorSession.Cursor(
                    size,
                    index,
                    idAt = { offset -> repository.browseFilteredIdAt(offset, scope) },
                    // Live reads: an edit can change whether this question
                    // still matches the filter, so the counter and the
                    // neighbours are re-anchored against these rather than
                    // the size/index captured here (M-04).
                    count = { repository.browseFilteredCount(scope) },
                    indexOf = { id -> repository.browseFilteredIndexOf(id, scope) }
                )
            )
        }
    }

    /**
     * A failed question action is reported, never thrown out of the scope.
     * These used to launch the repository call bare, so an unexpected Room
     * failure crashed the process instead of using the screen's error dialog
     * (question_actions_audit.md QA-07).
     */
    private fun reportActionFailure(messageRes: Int, e: Exception) {
        Logger.e("BROWSEVM", "question action failed (messageRes=$messageRes)", e)
        reportError(R.string.action_failed, friendly(messageRes))
    }

    fun deleteQuestion(questionId: String, onDeleted: (Int) -> Unit = {}) {
        viewModelScope.launch {
            try {
                // Snapshot before the write so the snackbar can restore every
                // dependent row (schedule, history, stats, bookmark, passage
                // membership) if the learner taps Undo.
                val snapshot = withContext(Dispatchers.IO) {
                    repository.db().snapshotQuestions(listOf(questionId))
                }
                repository.deleteQuestion(questionId)
                registerUndo(snapshot)
                invalidateContexts()
                Logger.i("BROWSEVM", "Deleted question $questionId")
                onDeleted(snapshot.size)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_delete_question_failed, e)
                onDeleted(0)
            }
        }
    }

    fun duplicateQuestion(questionId: String, onDone: (duplicated: Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val cloneId = repository.duplicateQuestion(questionId)
                invalidateContexts()
                onDone(cloneId != null)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_duplicate_question_failed, e)
                onDone(false)
            }
        }
    }

    /** Count-only callback for callers that do not offer Undo. */
    fun deleteQuestions(questionIds: Set<String>, onDeleted: (Int) -> Unit = {}) {
        deleteQuestionsWithUndo(questionIds) { count, _ -> onDeleted(count) }
    }

    /**
     * Deletes [questionIds] and hands the caller the row count together with
     * the token its Undo snackbar must capture. The token is registered before
     * the callback runs, so the message built from this callback binds to this
     * deletion and not to a later one.
     */
    fun deleteQuestionsWithUndo(questionIds: Set<String>, onDeleted: (Int, Long) -> Unit) {
        viewModelScope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) {
                    repository.db().snapshotQuestions(questionIds)
                }
                repository.deleteQuestions(questionIds)
                val token = registerUndo(snapshot)
                invalidateContexts()
                Logger.i("BROWSEVM", "Deleted ${questionIds.size} questions")
                onDeleted(snapshot.size, token)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_delete_questions_failed, e)
                onDeleted(0, -1L)
            }
        }
    }

    /**
     * Restores the deletion identified by [token] — the one captured by the
     * snackbar that showed Undo. The token is consumed on the first tap; a
     * token that is no longer live was already restored (or never registered)
     * and is refused with zero. A later write that re-created any of these ids
     * still wins: [restoreQuestions] guards every row with a presence check.
     */
    fun undoDelete(token: Long, onResult: (Int) -> Unit = {}) {
        val snapshot = pendingUndos.remove(token) ?: run {
            Logger.d("BROWSEVM", "Refused stale undo token $token")
            onResult(0)
            return
        }
        viewModelScope.launch {
            try {
                val restored = withContext(Dispatchers.IO) {
                    repository.db().restoreQuestions(snapshot)
                }
                invalidateContexts()
                if (restored == 0 && snapshot.size > 0) {
                    reportError(R.string.action_failed, friendly(R.string.browse_undo_failed))
                }
                onResult(restored)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_undo_failed, e)
                onResult(0)
            }
        }
    }

    /**
     * Every question a move of the current selection would touch, passage
     * siblings included, so the dialog can count and warn accurately
     * (question_actions_audit.md QA-02).
     */
    fun prepareMove(questionIds: Set<String>) {
        val generation = ++moveScopeGeneration
        viewModelScope.launch {
            val count = try {
                repository.moveGroupIds(questionIds).size
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "Could not resolve the move scope", e)
                null
            }
            // Only the newest dialog's read may publish: an older selection's
            // slower result used to overwrite the count being shown.
            if (generation == moveScopeGeneration) _moveAffectedCount.value = count
        }
    }

    /** Forget a previous dialog's scope so a stale count cannot leak into the
     *  next one (the dialog reopens with selection changed or empty). */
    fun clearMoveScope() {
        moveScopeGeneration++
        _moveAffectedCount.value = null
    }

    /**
     * Moves the selection and reports the real scope actually touched
     * (passage siblings included), so the confirmation toast never falls back
     * to counting only the ticked rows.
     */
    fun moveQuestions(
        questionIds: Set<String>,
        targetCategoryId: String,
        onDone: (movedCount: Int?) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val affected = repository.moveGroupIds(questionIds).size
                repository.moveQuestionsToCategory(questionIds, targetCategoryId)
                invalidateContexts()
                Logger.i("BROWSEVM", "Moved $affected questions to $targetCategoryId")
                onDone(affected)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_move_questions_failed, e)
                onDone(null)
            }
        }
    }

    /**
     * Applies a computed category order (a block-aware move from
     * PassageReorder: a row jump over a passage group, or a whole group
     * swapping with its neighbour). The id list is the category's complete
     * new order; the store refuses a mismatched set.
     */
    fun renumberCategory(categoryId: String, orderedIds: List<String>) {
        viewModelScope.launch {
            if (!repository.renumberQuestions(categoryId, orderedIds)) {
                Logger.w("BROWSEVM", "renumberCategory($categoryId) refused: stale order?")
            }
            invalidateContexts()
        }
    }

    /**
     * Moves a whole category among its siblings — the double-arrow buttons
     * on a section's first and last row. Same semantics as the drawer's
     * category reorder.
     */
    fun moveCategory(categoryId: String, delta: Int) {
        viewModelScope.launch {
            if (!repository.moveCategory(categoryId, delta)) {
                Logger.i("BROWSEVM", "moveCategory($categoryId, $delta) refused: no sibling that way")
            }
        }
    }

    val papers: StateFlow<List<Paper>> = repository.observePapers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun copyQuestions(
        questionIds: Set<String>,
        targetCategoryId: String,
        onDone: (copied: Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                repository.copyQuestionsToCategory(questionIds, targetCategoryId)
                invalidateContexts()
                Logger.i("BROWSEVM", "Copied ${questionIds.size} questions to $targetCategoryId")
                onDone(true)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_copy_questions_failed, e)
                onDone(false)
            }
        }
    }

    /** Shift/range selection over the rows currently in the viewport window. */
    fun selectRange(anchorId: String?, targetId: String, current: Set<String>): Set<String> =
        com.mcqapp.data.repository.selectRange(windowRefs.map { it.id }, anchorId, targetId, current)

    /** Inverts the selection over the rows currently in the viewport window. */
    fun invertSelection(current: Set<String>): Set<String> =
        com.mcqapp.data.repository.invertSelection(windowRefs.map { it.id }, current)

    /** All passages in this paper, for the bulk assign picker. */
    val allPassages: StateFlow<List<com.mcqapp.domain.Passage>> = repository.observePassages()
        .map { list -> list.filter { passage ->
            _state.value.paper?.categories?.any { it.id == passage.categoryId } == true
        } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Bulk bookmark set (idempotent — no per-row toggle race). */
    fun setBookmarks(ids: Set<String>, bookmarked: Boolean, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            try {
                val changed = repository.setBookmarked(ids, bookmarked)
                observeBookmarks(ids.toList())
                if (changed > 0) bookmarkEpochChanged()
                onDone(changed)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_bookmark_failed, e)
                onDone(0)
            }
        }
    }

    /** Deep-copies every selected question; keeps the existing per-copy id minter. */
    fun bulkDuplicate(ids: Set<String>, onDone: (Int) -> Unit = {}) {
        viewModelScope.launch {
            var done = 0
            try {
                ids.forEach { if (repository.duplicateQuestion(it) != null) done++ }
                invalidateContexts()
                onDone(done)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_duplicate_question_failed, e)
                onDone(done)
            }
        }
    }

    /** Cards whose schedules an assign/unassign would reset, for the one disclosure. */
    fun passageResetCards(ids: Set<String>, onResult: (List<ResetCard>) -> Unit) {
        viewModelScope.launch {
            try {
                onResult(withContext(Dispatchers.IO) { repository.cardsWithSchedule(ids) })
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "reset disclosure failed", e)
                onResult(emptyList())
            }
        }
    }

    fun assignToPassage(ids: Set<String>, passageId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.assignQuestionsToPassage(ids, passageId)
                invalidateContexts()
                onDone(true)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_assign_passage_failed, e)
                onDone(false)
            }
        }
    }

    /**
     * Creates a new passage in the single category shared by [ids] and assigns
     * them to it. Fails (no-op) when the selection spans categories or the
     * category cannot be determined.
     */
    fun createPassageAndAssign(
        title: String,
        questionIds: Set<String>,
        onDone: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val questions = withContext(Dispatchers.IO) { repository.getQuestionsByIds(questionIds.toList()) }
                val categoryId = questions.map { it.categoryId }.distinct().singleOrNull()
                if (categoryId == null || questions.size != questionIds.size) {
                    onDone(false)
                    return@launch
                }
                val passageId = repository.savePassage(
                    com.mcqapp.domain.Passage(
                        id = java.util.UUID.randomUUID().toString(),
                        categoryId = categoryId,
                        title = title.trim(),
                        elements = emptyList()
                    )
                )
                repository.assignQuestionsToPassage(questionIds, passageId)
                invalidateContexts()
                onDone(true)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_assign_passage_failed, e)
                onDone(false)
            }
        }
    }

    fun unassignFromPassage(ids: Set<String>, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.unassignQuestionsFromPassage(ids)
                invalidateContexts()
                onDone(true)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_assign_passage_failed, e)
                onDone(false)
            }
        }
    }

    /**
     * Computes the full new category order once and writes it once, so a "Move
     * to position…" tap is a single atomic renumber and never splits a passage
     * group. Both the O(N) computation and the write run on IO; the callback
     * receives the position the question ACTUALLY landed at (0-based), or null
     * on failure — a target inside a group can only be reached at its edge, so
     * reporting the requested number would be a lie.
     */
    fun moveToPosition(
        questionId: String,
        categoryId: String,
        targetIndex: Int,
        onDone: (Int?) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val refs = _state.value.categoryContexts[categoryId]?.refs.orEmpty()
                    resolveMoveToPosition(refs, questionId, targetIndex)
                }
                if (result == null) {
                    onDone(null)
                    return@launch
                }
                val ok = withContext(Dispatchers.IO) {
                    repository.renumberQuestions(categoryId, result.order)
                }
                invalidateContexts()
                onDone(if (ok) result.actualIndex else null)
            } catch (e: Exception) {
                reportActionFailure(R.string.browse_move_questions_failed, e)
                onDone(null)
            }
        }
    }

    /** Loads exact-duplicate groups on demand for the duplicate finder dialog. */
    fun loadDuplicates() {
        if (_duplicatesLoading.value) return
        _duplicatesLoading.value = true
        viewModelScope.launch {
            try {
                val groups = withContext(Dispatchers.IO) { repository.findDuplicateGroups() }
                _duplicateGroups.value = groups
                val ids = groups.flatMap { it.questionIds }.distinct()
                _duplicatePreviews.value = withContext(Dispatchers.IO) {
                    repository.db().questionDao().getByIdsChunked(ids)
                        .associate { it.id to it.searchText.take(80) }
                }
            } catch (e: Exception) {
                reportActionFailure(R.string.duplicates_title, e)
                _duplicateGroups.value = emptyList()
            } finally {
                _duplicatesLoading.value = false
            }
        }
    }

    /** Merges (or just deletes) the copies, keeping the chosen card's schedule. */
    fun resolveDuplicates(
        group: DuplicateGroup,
        keepId: String,
        merge: Boolean,
        onDone: (Int) -> Unit
    ) {
        val others = group.questionIds.filter { it != keepId }
        viewModelScope.launch {
            try {
                val changed = if (merge) {
                    withContext(Dispatchers.IO) { repository.mergeDuplicates(keepId, others) }
                } else {
                    withContext(Dispatchers.IO) { repository.deleteQuestions(others); others.size }
                }
                invalidateContexts()
                loadDuplicates()
                onDone(changed)
            } catch (e: Exception) {
                reportActionFailure(R.string.duplicates_title, e)
                onDone(0)
            }
        }
    }

    /**
     * Writes just the selected questions out as a paper of their own, so a
     * subset can leave the app without a temporary paper being created.
     */
    fun exportSelection(
        uri: android.net.Uri,
        questionIds: Set<String>,
        title: String,
        format: com.mcqapp.data.export.ExportFormat
    ) {
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            exportSelectionOn(uri, questionIds, title, format)
        }
    }

    /** Aborts the in-flight export/share; a later tap starts a fresh job. */
    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _isExporting.value = false
        _exportProgress.value = null
    }

    /**
     * The selection DTO build — including [buildSelectionDto]'s per-id position
     * lookups — runs in [dispatcher], exactly like [shareSelectionIntent]. This
     * used to run [buildSelectionDto] on Main, where an O(n) query-per-id loop
     * janked the list being exported.
     *
     * The finished export is rendered to a scratch file first and only then
     * copied into the SAF document, so a render that fails part-way can never
     * leave a truncated document at the user's picker URI. Format/MIME/selection
     * logic is unchanged.
     *
     * [dispatcher], [buildDto], [open] and [renderExport] are seams: the public
     * [exportSelection] passes [Dispatchers.IO] and the real repository/file,
     * while a test records which thread the body ran on (the
     * `SettingsExportDispatcherTest` precedent) or injects a failing render.
     */
    internal suspend fun exportSelectionOn(
        uri: android.net.Uri,
        questionIds: Set<String>,
        title: String,
        format: com.mcqapp.data.export.ExportFormat,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        buildDto: suspend (Set<String>, String) -> com.mcqapp.data.io.PaperDto =
            { ids, t -> buildSelectionDto(ids, t) },
        open: (mode: String) -> java.io.OutputStream? = { mode ->
            getApplication<Application>().contentResolver.openOutputStream(uri, mode)
        },
        renderExport: suspend (
            dto: com.mcqapp.data.io.PaperDto, sink: java.io.OutputStream
        ) -> com.mcqapp.data.export.ExportFile =
            { dto, sink ->
                com.mcqapp.data.export.PaperExporter(repository.db())
                    .exportDto(dto, title, format, sink, twoColumnPdf = repository.pdfTwoColumn().first())
            }
    ) {
        _isExporting.value = true
        withContext(dispatcher) {
            try {
                _exportProgress.value = getApplication<Application>().getString(
                    R.string.browse_export_progress_preparing, questionIds.size
                )
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val dto = buildDto(questionIds, title)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                _exportProgress.value = friendly(R.string.browse_export_progress_rendering)
                val file = com.mcqapp.util.renderToTempThenCopy(
                    cacheDir = getApplication<Application>().cacheDir,
                    openUriOutput = { mode ->
                        open(mode) ?: throw IllegalStateException("Could not open output stream")
                    },
                    render = { sink -> renderExport(dto, sink) }
                )
                Logger.i("BROWSEVM", "Exported ${questionIds.size} questions as ${file.fileName}")
                clearError(R.string.export)
            } catch (e: kotlinx.coroutines.CancellationException) {
                Logger.i("BROWSEVM", "Export cancelled")
                throw e
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "Export of selection failed", e)
                reportError(R.string.export, friendly(R.string.browse_export_failed))
            } finally {
                _isExporting.value = false
                _exportProgress.value = null
            }
        }
    }

    /**
     * The exportable DTO for [questionIds], ordered by the browse scope's own
     * ordering (see the tick-order note below) with its passages resolved.
     * Shared by the save and share paths so they cannot diverge.
     *
     * Sessions and the list hold refs; content comes back by id. Contained in
     * questionIds, so a stale ref still exports the question the user
     * selected. The set is a LinkedHashSet, so a partial selection used to
     * export in tap order while a whole-paper one sorted properly
     * (consolidated_bugs.md F11). A row outside the current scope (the filter
     * changed since it was ticked) keeps its relative tail position rather
     * than disappearing from its own export.
     */
    private suspend fun buildSelectionDto(
        questionIds: Set<String>,
        title: String
    ): com.mcqapp.data.io.PaperDto {
        // One ordered query replaces the old O(n) position-per-id lookups.
        // Unknown ids keep their relative tail position so a stale tick still
        // exports the card it names.
        val ordered = repository.orderedSelectionIds(questionIds)
        val byId = repository.getQuestionsByIds(ordered).associateBy { it.id }
        val selected = ordered.mapNotNull { byId[it] }
        if (selected.isEmpty()) throw IllegalStateException("Nothing selected")
        // The passages the selection's member questions reference, resolved
        // the same way a paper export's are.
        val exporter = com.mcqapp.data.export.PaperExporter(repository.db())
        return com.mcqapp.data.io.SelectionExport.paperDto(
            title = title,
            questions = selected,
            categoryTitleById = categoryTitles(),
            passages = exporter.passagesOfIds(
                selected.mapNotNull { it.passageId }.distinct()
            )
        )
    }

    private val _isSharing = MutableStateFlow(false)
    val isSharing: StateFlow<Boolean> = _isSharing.asStateFlow()

    /**
     * B3 — one-shot handoff of the rendered share intent to the screen. The
     * render runs in the VM's scope so a rotation cannot cancel it (the old
     * composition-scoped launch dropped the chooser and stranded the rendered
     * file). A replayed [OneShotEvents] (rather than a non-replaying
     * SharedFlow) also covers the recreation gap: an event emitted before the
     * new screen attaches is still delivered, and consume(id) stops it firing
     * twice. `null` means the render failed and [error] already carries the
     * user-facing message; the screen just closes the dialog in that case.
     */
    val shareEvents = OneShotEvents<android.content.Intent?>()

    /**
     * Render on the VM scope and publish the result. Callers must not launch
     * this from a composition scope — that is the cancellation this replaces.
     */
    fun shareSelection(
        questionIds: Set<String>,
        title: String,
        format: com.mcqapp.data.export.ExportFormat
    ) {
        viewModelScope.launch {
            shareEvents.send(shareSelectionIntent(questionIds, title, format))
        }
    }

    /**
     * Renders the ticked questions into `cacheDir/shared` and returns the raw
     * share intent (the screen wraps it in a chooser). Null on failure, with
     * [error] set; [isSharing] drives the dialog's progress while the
     * render runs on IO.
     */
    suspend fun shareSelectionIntent(
        questionIds: Set<String>,
        title: String,
        format: com.mcqapp.data.export.ExportFormat
    ): android.content.Intent? {
        _isSharing.value = true
        _isExporting.value = true
        try {
            return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                _exportProgress.value = getApplication<Application>().getString(
                    R.string.browse_export_progress_preparing, questionIds.size
                )
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val dto = buildSelectionDto(questionIds, title)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                _exportProgress.value = friendly(R.string.browse_export_progress_rendering)
                val app = getApplication<Application>()
                val file = com.mcqapp.util.nextSharedFile(
                    app.cacheDir,
                    com.mcqapp.data.export.PaperExporter.fileNameFor(title, format)
                )
                val exported = java.io.FileOutputStream(file).use { sink ->
                    com.mcqapp.data.export.PaperExporter(repository.db())
                        .exportDto(dto, title, format, sink, twoColumnPdf = repository.pdfTwoColumn().first())
                }
                Logger.i("BROWSEVM", "Shared ${questionIds.size} questions as ${exported.fileName} (${file.length()} bytes)")
                com.mcqapp.util.shareIntent(app, file, format.mimeType)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            Logger.i("BROWSEVM", "Share cancelled")
            throw e
        } catch (e: Exception) {
            Logger.e("BROWSEVM", "Share of selection failed", e)
            reportError(R.string.export, friendly(R.string.browse_export_failed))
            return null
        } finally {
            _isSharing.value = false
            _isExporting.value = false
            _exportProgress.value = null
        }
    }

    /** Every category in this paper, flattened to id -> title for the export. */
    private fun categoryTitles(): Map<String, String> = buildMap {
        fun walk(nodes: List<CategoryNode>) {
            for (node in nodes) {
                put(node.id, node.title)
                walk(node.children)
            }
        }
        walk(_state.value.paper?.categories.orEmpty())
    }

    fun bulkEdit(
        questionIds: Set<String>,
        marksText: String,
        difficulty: Difficulty?,
        tagsText: String,
        tagMode: BulkTagMode = BulkTagMode.REPLACE
    ) {
        viewModelScope.launch {
            val trimmedMarks = marksText.trim()
            val marks = trimmedMarks.takeIf { it.isNotEmpty() }?.let(::parseNonNegativeDecimal)
            // A non-blank but unparsable marks value used to fall out as null
            // while difficulty and tags still applied — the one field the user
            // saw as invalid was silently the only one ignored. Refuse the
            // whole edit so nothing is half-applied.
            if (trimmedMarks.isNotEmpty() && marks == null) {
                reportError(R.string.edit, friendly(R.string.marks_must_be_non_negative))
                return@launch
            }
            clearError(R.string.edit)
            // The gate is on the FILTERED list: `" ,"` passed the raw-text
            // check, the filtered list came out empty, and the write deleted
            // every tag although the dialog says blank fields keep existing
            // values (consolidated_bugs.md K2).
            val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotBlank() }
            try {
                when (tagMode) {
                    BulkTagMode.REPLACE -> {
                        // Blank => keep existing (null). Non-empty => replace.
                        repository.bulkUpdateQuestions(questionIds, marks, difficulty, tags.takeIf { it.isNotEmpty() })
                    }
                    BulkTagMode.ADD -> {
                        // Add + blank => no-op for tags; still apply marks/difficulty if given.
                        if (tags.isEmpty()) {
                            if (marks != null || difficulty != null) {
                                repository.bulkUpdateQuestions(questionIds, marks, difficulty, null)
                            }
                        } else {
                            repository.bulkEditAddTags(questionIds, marks, difficulty, tags)
                        }
                    }
                    BulkTagMode.CLEAR -> {
                        // Clear all tags regardless of text field.
                        repository.bulkUpdateQuestions(questionIds, marks, difficulty, emptyList())
                    }
                }
                invalidateContexts()
                Logger.i("BROWSEVM", "Bulk-edited ${questionIds.size} questions mode=$tagMode")
            } catch (e: Exception) {
                Logger.e("BROWSEVM", "Bulk edit failed", e)
                reportError(R.string.edit, friendly(R.string.browse_edit_failed))
            }
        }
    }

    companion object {
        /** Window size: ~a screenful and a half, so flings stay ahead of IO. */
        const val BROWSE_PAGE = 60

        /** A jump further than this many pages invalidates and reloads instead of walking. */
        private const val JUMP_PAGES = 3

        /**
         * The browse list's paging window.
         *
         * [PagingConfig.jumpThreshold] defaults to `COUNT_UNDEFINED`
         * (`Int.MIN_VALUE`), and Paging only starts its jump coroutine when the
         * value is something else — so by default jumps are **disabled**.
         * Placeholders are on, so a deep link scrolls to a far index at once,
         * and with jumps off the source was then walked page by page from row
         * 0: every page is a `LIMIT/OFFSET` query over the browse JOIN and
         * ORDER BY, which makes reaching row N quadratic in the paper's length
         * (a 250k-question paper issued thousands of queries).
         *
         * A positive threshold lets Paging invalidate and reload the page
         * around the target instead. Room's positional source supports jumps
         * (its `jumpingSupported` is true) and refreshes at `anchorPosition`,
         * so a deep link costs one page, not a walk. Three pages is well above
         * the distance an ordinary scroll has to travel before a hint is sent,
         * so normal scrolling still appends pages rather than invalidating.
         */
        internal fun pagingConfig(): PagingConfig = PagingConfig(
            pageSize = BROWSE_PAGE,
            initialLoadSize = BROWSE_PAGE * 2,
            prefetchDistance = BROWSE_PAGE / 2,
            // On, so the list knows the paper's whole length: a deep link has
            // to be able to jump to a question that no scroll has reached yet,
            // and without placeholders the list holds only the pages it has
            // loaded, so that index does not exist to jump to. It also lets a
            // fling reach the end of a long paper instead of stopping at
            // whatever page the scroll has pulled so far.
            enablePlaceholders = true,
            // Jumps on: see the KDoc. Anything further than three pages is
            // cheaper to reload around than to walk to.
            // The three-page jump is named so tuning BROWSE_PAGE alone does
            // not silently retune the jump distance with it.
            jumpThreshold = JUMP_PAGES * BROWSE_PAGE
        )

        private fun flattenCategories(
            nodes: List<CategoryNode>,
            depth: Int = 0
        ): List<Pair<CategoryNode, Int>> = buildList {
            for (node in nodes) {
                add(node to depth)
                addAll(flattenCategories(node.children, depth + 1))
            }
        }
    }
}

/**
 * The reorder enable state for each row of [window], computed once per window
 * instead of once per row per recomposition.
 *
 * One pass per category records the contiguous passage runs (exactly
 * `PassageReorder.runOf`'s notion), a second answers each window row from them.
 * O(category) time but O(window) memory, and it runs off the main thread;
 * `BrowseRowMoveStateTest` holds every row's answer to the
 * `PassageReorder.canMove` / `movePassageBlock` predicates it replaces.
 */
internal fun rowMoveStatesOf(
    window: List<QuestionRef>,
    contexts: Map<String, CategoryContext>
): Map<String, RowMoveState> {
    val wanted = window.mapTo(HashSet()) { it.id }
    val out = HashMap<String, RowMoveState>(window.size * 2)
    for (categoryId in window.mapTo(LinkedHashSet()) { it.categoryId }) {
        val refs = contexts[categoryId]?.refs ?: continue
        if (refs.isEmpty()) continue
        // The contiguous run each row belongs to, exactly as
        // PassageReorder.runOf computes it: a passage's members are contiguous
        // by invariant, and a (corrupt) split passage must be treated run by
        // run, not as one far-apart span.
        val runStart = IntArray(refs.size)
        val runEnd = IntArray(refs.size)
        var at = 0
        while (at < refs.size) {
            val passageId = refs[at].passageId
            if (passageId == null) {
                runStart[at] = at
                runEnd[at] = at
                at++
            } else {
                var end = at
                while (end + 1 < refs.size && refs[end + 1].passageId == passageId) end++
                for (k in at..end) {
                    runStart[k] = at
                    runEnd[k] = end
                }
                at = end + 1
            }
        }
        refs.forEachIndexed { index, ref ->
            if (ref.id !in wanted) return@forEachIndexed
            val passageId = ref.passageId
            val first = runStart[index]
            val last = runEnd[index]
            out[ref.id] = RowMoveState(
                // Same predicates as PassageReorder.canMove / movePassageBlock:
                // a member may swap within its run, a standalone row with a
                // neighbour, and only a non-blank passage id moves as a block.
                canMoveUp = if (passageId == null) index > 0 else index > first,
                canMoveDown = if (passageId == null) {
                    index < refs.size - 1
                } else {
                    index < last
                },
                passageCanMoveUp = passageId != null && passageId.isNotBlank() && first > 0,
                passageCanMoveDown = passageId != null && passageId.isNotBlank() &&
                    last < refs.size - 1
            )
        }
    }
    return out
}
