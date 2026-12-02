package com.mcqapp.ui.tags

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqapp.McqApplication
import com.mcqapp.R
import com.mcqapp.data.local.TagCount
import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.util.AppStrings
import com.mcqapp.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TagsUiState(
    /** True until the first census read lands, so a real list cannot flash "empty". */
    val loading: Boolean = true,
    /** Distinguishes "no papers yet" from "papers, but nobody tagged anything". */
    val hasPapers: Boolean = false,
    val tags: List<TagCount> = emptyList(),
    val query: String = "",
    /** Folded identity of the tag whose paper sheet is open; null = no sheet. */
    val selectedFolded: String? = null,
    val selectedLabel: String = "",
    val breakdown: List<TagPaperCount> = emptyList(),
    val breakdownLoading: Boolean = false,
    /** Friendly, localized copy; the exception itself goes to the log only. */
    val error: String? = null,
    /**
     * A failed paper breakdown is a *sheet* failure, not a census failure. It
     * keeps the selected tag so Retry can re-read that exact tag; the sheet
     * must not claim the tag has no papers while its read simply failed.
     */
    val sheetError: String? = null
)

/** The one census read: whether the library has papers, and its folded tags. */
internal data class TagsCensus(val hasPapers: Boolean, val tags: List<TagCount>)

/**
 * Search folds the query exactly like a tag: case and surrounding spaces are
 * not a filter axis of their own. The census order is preserved.
 */
internal fun filterTagCensus(tags: List<TagCount>, query: String): List<TagCount> {
    val folded = TagNormalizer.fold(query)
    if (folded.isEmpty()) return tags
    return tags.filter { it.tagFolded.contains(folded) }
}

/**
 * The repository reads are injected so a sheet failure can be reproduced
 * without SQLite. Compose's [viewModel] factory still finds the public
 * `(Application)` constructor below.
 */
class TagsViewModel internal constructor(
    application: Application,
    private val loadCensus: suspend () -> TagsCensus,
    private val loadBreakdown: suspend (String) -> List<TagPaperCount>,
    private val censusError: String,
    private val sheetLoadError: String
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application,
        loadCensus = {
            val repository = (application as McqApplication).repository
            TagsCensus(
                hasPapers = repository.observePapers().first().isNotEmpty(),
                tags = repository.allPapersTagCensus()
            )
        },
        loadBreakdown = { folded ->
            (application as McqApplication).repository.tagBreakdownByPaper(folded)
        },
        censusError = AppStrings.getString(application, R.string.tags_screen_load_error),
        sheetLoadError = AppStrings.getString(application, R.string.tags_screen_sheet_load_error)
    )

    private val _state = MutableStateFlow(TagsUiState())
    val state: StateFlow<TagsUiState> = _state.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                // One read of papers is enough: the census itself is all-papers
                // and the breakdown names its papers from the `papers` table.
                val census = loadCensus()
                // Keep a query typed while the read was in flight.
                _state.update {
                    it.copy(loading = false, hasPapers = census.hasPapers, tags = census.tags)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("TAGS", "all-papers tag census failed", e)
                _state.update { it.copy(loading = false, error = censusError) }
            }
        }
    }

    fun onQuery(query: String) = _state.update { it.copy(query = query) }

    fun openTag(tag: TagCount) {
        _state.update {
            it.copy(
                selectedFolded = tag.tagFolded,
                selectedLabel = tag.tag,
                breakdown = emptyList(),
                breakdownLoading = true,
                sheetError = null
            )
        }
        readBreakdown(tag.tagFolded)
    }

    /** Retry re-reads the tag the sheet still holds, not the whole census. */
    fun retryBreakdown() {
        val folded = _state.value.selectedFolded ?: return
        readBreakdown(folded)
    }

    private fun readBreakdown(folded: String) {
        viewModelScope.launch {
            _state.update {
                if (it.selectedFolded == folded) {
                    it.copy(breakdownLoading = true, sheetError = null)
                } else it
            }
            try {
                val rows = loadBreakdown(folded)
                // A tag deleted between the census and this read has no rows;
                // the sheet says so instead of showing three dead actions.
                _state.update {
                    if (it.selectedFolded == folded) {
                        it.copy(breakdown = rows, breakdownLoading = false, sheetError = null)
                    } else it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("TAGS", "tag breakdown failed for $folded", e)
                _state.update {
                    if (it.selectedFolded == folded) {
                        it.copy(
                            breakdown = emptyList(),
                            breakdownLoading = false,
                            sheetError = sheetLoadError
                        )
                    } else it
                }
            }
        }
    }

    fun closeTag() = _state.update {
        it.copy(
            selectedFolded = null,
            selectedLabel = "",
            breakdown = emptyList(),
            breakdownLoading = false,
            sheetError = null
        )
    }
}
