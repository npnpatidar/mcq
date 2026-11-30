package com.mcqapp.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqapp.McqApplication
import com.mcqapp.R
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.Attempt
import com.mcqapp.domain.Mastery
import com.mcqapp.domain.QuestionStats
import com.mcqapp.util.AppStrings
import com.mcqapp.util.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryStatsUiState(
    /** R6: the top-lists are read on demand, so their load needs a visible state. */
    val loading: Boolean = true,
    val error: String? = null
)

/**
 * The navigation target behind an actionable History top-list row.
 *
 * G02 uses only existing route shapes — no new route and no schema change:
 *  - a weakest category opens a scoped Study sitting in that row's paper;
 *  - a hardest question opens a Mistakes retest scoped to the question's own
 *    category in its current paper.
 *
 * [categoryIds] holds the *ticked* ids `studyRoute`/`testRoute` expect; the
 * destinations expand them from the paper they load.
 */
internal data class HistoryActionScope(
    val paperId: String,
    val categoryIds: List<String> = emptyList(),
    val mistakes: Boolean = false
)

/** Stable lookup key for a weakest row across refreshes (title alone can repeat across papers). */
internal fun weakestRowKey(row: Mastery.CategoryMastery): String =
    row.paperId + "\u0000" + row.categoryTitle

/**
 * Weakest category -> scoped Study of that category in the row's paper.
 * Returns null when the category no longer exists under that title (the
 * lifetime aggregate keeps the row after a rename/delete), so the card stays
 * a plain, non-clickable row rather than opening an empty scope.
 */
internal fun weakestCategoryActionScope(
    row: Mastery.CategoryMastery,
    categoryIdForTitle: (String) -> String?
): HistoryActionScope? =
    categoryIdForTitle(row.categoryTitle)
        ?.takeIf { it.isNotBlank() }
        ?.let { HistoryActionScope(paperId = row.paperId, categoryIds = listOf(it)) }

/**
 * Hardest question -> Mistakes retest in the question's current paper.
 *
 * No existing Test route carries a single question id, so the retest reuses
 * the paper's Mistakes pool through the existing `mistakes=true` test-route
 * flag, narrowed to the question's own category when that category still
 * exists. A missing paper makes the row inactive.
 */
internal fun hardestQuestionActionScope(
    row: QuestionStats.Stat,
    paperIdForQuestion: (String) -> String?,
    categoryIdForQuestion: (String) -> String? = { null }
): HistoryActionScope? {
    val paperId = paperIdForQuestion(row.questionId)?.takeIf { it.isNotBlank() } ?: return null
    val categoryId = categoryIdForQuestion(row.questionId)?.takeIf { it.isNotBlank() }
    return HistoryActionScope(
        paperId = paperId,
        categoryIds = if (categoryId == null) emptyList() else listOf(categoryId),
        mistakes = true
    )
}

/**
 * Derives both scope maps from the existing History models. The lookups are
 * injected so this stays a pure function (unit-testable without a database);
 * [HistoryViewModel] supplies them from Room via [resolveActionScopes].
 */
internal fun deriveHistoryActionScopes(
    hardest: List<QuestionStats.Stat>,
    weakest: List<Mastery.CategoryMastery>,
    paperIdForQuestion: (String) -> String?,
    categoryIdForQuestion: (String) -> String?,
    categoryIdForTitle: (paperId: String, title: String) -> String?
): Pair<Map<String, HistoryActionScope>, Map<String, HistoryActionScope>> {
    val hard = hardest.mapNotNull { row ->
        hardestQuestionActionScope(row, paperIdForQuestion, categoryIdForQuestion)
            ?.let { row.questionId to it }
    }.toMap()
    val weak = weakest.mapNotNull { row ->
        weakestCategoryActionScope(row) { title -> categoryIdForTitle(row.paperId, title) }
            ?.let { weakestRowKey(row) to it }
    }.toMap()
    return hard to weak
}

class HistoryViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: McqRepository = (application as McqApplication).repository

    /** Friendly, localized copy for the learner; exception text goes to the log only. */
    private fun msg(resId: Int): String = AppStrings.getString(getApplication<Application>(), resId)

    val attempts: StateFlow<List<Attempt>> = repository.observeAttempts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * A saved, unfinished test also belongs on History: a learner looking at
     * past attempts is exactly the one who may want to finish the current one
     * before starting another. Re-read on every resume for the same reason as
     * the top lists.
     */
    private val _unfinishedTest = MutableStateFlow<com.mcqapp.domain.UnfinishedTest?>(null)
    val unfinishedTest: StateFlow<com.mcqapp.domain.UnfinishedTest?> = _unfinishedTest.asStateFlow()

    private val _hardest = MutableStateFlow<List<QuestionStats.Stat>>(emptyList())
    val hardest: StateFlow<List<QuestionStats.Stat>> = _hardest.asStateFlow()

    private val _weakest = MutableStateFlow<List<Mastery.CategoryMastery>>(emptyList())
    val weakest: StateFlow<List<Mastery.CategoryMastery>> = _weakest.asStateFlow()

    /** G02: navigation targets for the two top-lists, keyed as the screen keys its rows. */
    private val _hardestScopes = MutableStateFlow<Map<String, HistoryActionScope>>(emptyMap())
    internal val hardestScopes: StateFlow<Map<String, HistoryActionScope>> = _hardestScopes.asStateFlow()

    private val _weakestScopes = MutableStateFlow<Map<String, HistoryActionScope>>(emptyMap())
    internal val weakestScopes: StateFlow<Map<String, HistoryActionScope>> = _weakestScopes.asStateFlow()

    private val _statsState = MutableStateFlow(HistoryStatsUiState())
    val statsState: StateFlow<HistoryStatsUiState> = _statsState.asStateFlow()

    init {
        refresh()
        refreshUnfinishedTest()
    }

    /** Re-reads the one saved session; the single slot can change off-screen. */
    fun refreshUnfinishedTest() {
        viewModelScope.launch {
            _unfinishedTest.value = runCatching { repository.unfinishedTest() }.getOrNull()
        }
    }

    /**
     * Re-reads the two top-lists. The screen calls this when it comes back:
     * the backstack entry keeps its ViewModel, so a list read once when the
     * screen was created stays stale for as long as the entry lives — a
     * study session finished elsewhere never shows up in it. Stats re-reads
     * on every resume for the same reason.
     *
     * R6: a failure used to be logged and forgotten, leaving the last list
     * (possibly empty) on screen with no error and no way to try again. Now
     * loading/error are exposed and [refresh] is the Retry action.
     */
    fun refresh() {
        viewModelScope.launch {
            _statsState.update { it.copy(loading = true, error = null) }
            refreshUnfinishedTest()
            try {
                // Read the maintained lifetime aggregate instead of mapping
                // every result row (option and element JSON included) into
                // memory to re-derive two five-row lists.
                val hard = repository.getHardestQuestions()
                val weak = repository.getWeakestCategories()
                val (hardScopes, weakScopes) = resolveActionScopes(hard, weak)
                _hardest.value = hard
                _weakest.value = weak
                _hardestScopes.value = hardScopes
                _weakestScopes.value = weakScopes
                _statsState.update { it.copy(loading = false, error = null) }
            } catch (e: Exception) {
                Logger.e("HISTVM", "Failed to load question stats", e)
                _statsState.update {
                    it.copy(loading = false, error = msg(R.string.r2_res_history_stats_failed))
                }
            }
        }
    }

    /**
     * Supplies the pure derivation with the few lookups the top-lists cannot
     * carry: a `question_stats` row has no paper/category id, and a mastery
     * row has a category title but no id. Both are resolved from the live
     * question/category tables — bounded by the five-row lists, never the
     * whole bank.
     */
    private suspend fun resolveActionScopes(
        hardest: List<QuestionStats.Stat>,
        weakest: List<Mastery.CategoryMastery>
    ): Pair<Map<String, HistoryActionScope>, Map<String, HistoryActionScope>> {
        val db = repository.db()
        val questionCategory: Map<String, String> = if (hardest.isEmpty()) {
            emptyMap()
        } else {
            db.questionDao().getByIdsChunked(hardest.map { it.questionId })
                .associate { it.id to it.categoryId }
        }
        val categoryIds = questionCategory.values.distinct()
        val categories: Map<String, CategoryEntity> = if (categoryIds.isEmpty()) {
            emptyMap()
        } else {
            db.categoryDao().getByIdsChunked(categoryIds).associateBy { it.id }
        }
        val categoriesByPaper: Map<String, List<CategoryEntity>> = weakest
            .map { it.paperId }.distinct()
            .associateWith { db.categoryDao().getByPaper(it) }
        return deriveHistoryActionScopes(
            hardest = hardest,
            weakest = weakest,
            paperIdForQuestion = { id -> questionCategory[id]?.let { categories[it]?.paperId } },
            categoryIdForQuestion = { id -> questionCategory[id] },
            categoryIdForTitle = { paperId, title ->
                categoriesByPaper[paperId]?.firstOrNull { it.title == title }?.id
            }
        )
    }
}
