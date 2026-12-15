package com.mcqapp.ui.editor

import android.app.Application
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqapp.McqApplication
import com.mcqapp.data.io.FALLBACK_PASSAGE_TITLE
import com.mcqapp.data.local.QuestionRef
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.repository.ResetCard
import com.mcqapp.data.repository.cardsWithSchedule
import com.mcqapp.domain.CategorySelection
import com.mcqapp.ui.importscreen.displayTitle
import com.mcqapp.util.Logger
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.util.CellEditPart
import com.mcqapp.util.ContentElements
import com.mcqapp.util.ImageUtils
import com.mcqapp.util.QuestionImage
import com.mcqapp.util.cellImageTag
import com.mcqapp.util.cellTokenKey
import com.mcqapp.R
import com.mcqapp.ui.common.LocalAnnouncer
import com.mcqapp.ui.common.ScopeModalSheet
import com.mcqapp.ui.common.ScopeSheetContent
import com.mcqapp.ui.common.ScopeStep
import com.mcqapp.ui.common.ScopeTrigger
import androidx.paging.LoadState
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

data class PassagesUiState(
    val loading: Boolean = true,
    /** memberCount per passage id, refreshed with the list. */
    val memberCounts: Map<String, Int> = emptyMap(),
    /** The one passage whose member list is open; null when none is. */
    val expandedId: String? = null,
    val papers: List<com.mcqapp.domain.Paper> = emptyList(),
    /** Empty = all papers; otherwise exactly one paper id (mirrors SearchUiState). */
    val paperFilterIds: Set<String> = emptySet(),
    /**
     * Selected category ids, expanded to every ticked descendant. Empty = all
     * categories in the chosen paper. Storing them flat keeps filtering a plain
     * membership test against each passage's own `categoryId`.
     */
    val categoryFilterIds: Set<String> = emptySet()
)

/**
 * The scope sheet applies changes immediately, so these are the whole state
 * transition. Mirrors the SearchViewModel contract: a paper and its categories
 * travel together (a new paper drops the old categories, re-choosing the same
 * paper keeps them), and a category toggle stores its full subtree. Pure so the
 * JVM tests can drive them without an Application or a repository.
 */
internal fun choosePassagesPaper(state: PassagesUiState, paperId: String): PassagesUiState =
    state.copy(
        paperFilterIds = setOf(paperId),
        categoryFilterIds = if (state.paperFilterIds == setOf(paperId)) {
            state.categoryFilterIds
        } else {
            emptySet()
        }
    )

internal fun toggleCategoryInPassagesPaper(
    state: PassagesUiState,
    categoryId: String,
    categories: List<com.mcqapp.domain.CategoryNode>
): PassagesUiState {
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

/** No cross-paper interpretation of a category: with no single paper, nothing changes. */
internal fun toggleCategoryInChosenPassagesPaper(
    state: PassagesUiState,
    categoryId: String,
    papers: List<com.mcqapp.domain.Paper>
): PassagesUiState {
    val chosenPaperId = state.paperFilterIds.singleOrNull() ?: return state
    val categories = papers.firstOrNull { it.id == chosenPaperId }?.categories ?: return state
    return toggleCategoryInPassagesPaper(state, categoryId, categories)
}

/** Categories-only clear: the chosen paper stays put. */
internal fun clearCategoriesInPassagesPaper(state: PassagesUiState): PassagesUiState =
    if (state.categoryFilterIds.isEmpty()) {
        state
    } else {
        state.copy(categoryFilterIds = emptySet())
    }

/** "All papers": drop the paper and its categories together. */
internal fun clearPassagesScope(state: PassagesUiState): PassagesUiState =
    if (state.paperFilterIds.isEmpty() && state.categoryFilterIds.isEmpty()) {
        state
    } else {
        state.copy(paperFilterIds = emptySet(), categoryFilterIds = emptySet())
    }

/**
 * Drop ids that no longer exist in the loaded papers. A stale paper would keep
 * restricting the list to zero hits while the trigger read "All papers"; an
 * empty [papers] is the initial-load state, not a deletion, so it clears nothing.
 */
internal fun prunePassagesScope(
    state: PassagesUiState,
    papers: List<com.mcqapp.domain.Paper>
): PassagesUiState {
    if (papers.isEmpty()) return state
    val chosenPaperId = state.paperFilterIds.singleOrNull()
    if (chosenPaperId == null) {
        return if (state.categoryFilterIds.isEmpty()) {
            state
        } else {
            state.copy(categoryFilterIds = emptySet())
        }
    }
    val paper = papers.firstOrNull { it.id == chosenPaperId } ?: return clearPassagesScope(state)
    val liveIds = CategorySelection.flatten(paper.categories).mapTo(mutableSetOf()) { it.first.id }
    val kept = state.categoryFilterIds intersect liveIds
    return if (kept == state.categoryFilterIds) state else state.copy(categoryFilterIds = kept)
}

/** Every category id's owning paper, precomputed once per papers emission. */
internal fun buildPassagesPaperIndex(
    papers: List<com.mcqapp.domain.Paper>
): Map<String, com.mcqapp.domain.Paper> = buildMap {
    papers.forEach { paper ->
        CategorySelection.flatten(paper.categories).forEach { (node, _) ->
            put(node.id, paper)
        }
    }
}

/**
 * The passage list the screen shows. Filtering is on each passage's OWN
 * `categoryId` — never on its member questions — and a ticked category includes
 * its whole subtree. With no paper chosen every passage is visible, whatever
 * stale category ids the state may hold.
 */
internal fun visiblePassages(
    passages: List<Passage>,
    state: PassagesUiState,
    paperIndex: Map<String, com.mcqapp.domain.Paper> = buildPassagesPaperIndex(state.papers)
): List<Passage> {
    val chosenPaperId = state.paperFilterIds.singleOrNull() ?: return passages
    val paper = paperIndex.values.firstOrNull { it.id == chosenPaperId } ?: return emptyList()
    val inPaper = passages.filter { paperIndex[it.categoryId]?.id == chosenPaperId }
    if (state.categoryFilterIds.isEmpty()) return inPaper
    val ticked = CategorySelection.tickedIds(paper.categories, state.categoryFilterIds)
    val inScope = CategorySelection.orderedIds(paper.categories, ticked).toSet()
    return inPaper.filter { it.categoryId in inScope }
}

/**
 * The edit/create form, owned by the ViewModel rather than the dialog. When a
 * cross-paper warning unmounts the dialog, plain `remember` fields were
 * destroyed, so Cancel reopened a form seeded from the *unchanged* passage and
 * every typed edit was gone (round-2 E1). Keeping the one open form here also
 * makes it survive rotation (E2).
 *
 * [original] is the passage as loaded: it decides new-vs-edit and lets a no-op
 * save preserve rich elements. [elements] are the editable blocks and
 * [blockIds] their stable identities, parallel to the list like the question
 * editor. Ids are minted once per open and then travel with their block, so a
 * form publish (every keystroke) never remounts a block's WebView.
 */
data class PassageForm(
    val original: Passage? = null,
    val title: String = "",
    val elements: List<ContentElement> = emptyList(),
    val blockIds: List<String> = emptyList(),
    val image: String? = null,
    val categoryId: String = "",
    /**
     * The category auto-seeded into a new form when the papers loaded. It is
     * not user content: closing a new form with only this value chosen loses
     * nothing, so [isPassageFormDirty] must not prompt for it. A user-picked
     * category differs from it (or, when nothing was seeded, from blank).
     */
    val seededCategoryId: String = ""
) {
    val isNew: Boolean get() = original == null

    /** Save-time fallback for a dialog opened before papers had loaded (E7). */
    fun categoryOr(fallback: String?): String = categoryId.ifBlank { fallback.orEmpty() }

    /**
     * The passage a save would persist. A new form has a blank id, so the
     * store mints one; an existing form keeps its original id. The body is the
     * element list exactly as edited — never a flattened text run, which would
     * destroy tables, formulas, chemistry and images.
     */
    fun toPassage(categoryId: String): Passage = Passage(
        id = original?.id.orEmpty(),
        categoryId = categoryId,
        title = title.trim(),
        elements = elements,
        image = image
    )
}

/**
 * Whether closing this form would lose something the user wrote. An existing
 * passage compares every persisted field against its original. A new passage
 * has no original, so anything typed, added, pictured or deliberately chosen
 * makes it dirty; the category auto-seeded when the papers loaded is not user
 * content, because the save-time fallback would choose that same category.
 *
 * A whitespace-only title edit is not a change: the save trims the title, so
 * the comparison trims both sides (the discard prompt must not fire for a
 * change that Save would discard anyway).
 */
internal fun isPassageFormDirty(form: PassageForm): Boolean {
    val original = form.original
    if (original == null) {
        return form.title.trim().isNotEmpty() ||
            form.elements.isNotEmpty() ||
            form.image != null ||
            form.categoryId != form.seededCategoryId
    }
    return form.title.trim() != original.title.trim() ||
        form.elements != original.elements ||
        form.image != original.image ||
        form.categoryId != original.categoryId
}

/**
 * Whether a save would change the content the passage's members studied: the
 * title as it will be stored (trimmed), the element list, or the scalar
 * picture. Category is deliberately absent — moving a passage to another
 * category keeps every member's schedule — so the reset notice must not show
 * for a category-only save. A stored, untrimmed title does count, because Save
 * would rewrite it to the trimmed form with no other warning.
 */
internal fun passageContentChanged(form: PassageForm): Boolean {
    val original = form.original
    if (original == null) {
        return form.title.trim().isNotEmpty() ||
            form.elements.isNotEmpty() ||
            form.image != null
    }
    return form.title.trim() != original.title ||
        form.elements != original.elements ||
        form.image != original.image
}

/**
 * The first category a brand-new passage should be seeded with. The applied
 * paper scope wins when it names a real paper with a category; otherwise the
 * first category in paper order — the same category the old all-papers seed
 * chose. Pure so the selection is pinned without an Application.
 */
internal fun seedCategoryForNewPassage(
    papers: List<com.mcqapp.domain.Paper>,
    scopedPaperId: String?
): String? {
    val scoped = scopedPaperId?.let { id -> papers.firstOrNull { it.id == id } }
    return scoped?.categories?.firstOrNull()?.id
        ?: papers.firstNotNullOfOrNull { it.categories.firstOrNull()?.id }
}

/**
 * Pure holder behind the ViewModel's form StateFlow. Hoisting the draft here
 * (rather than leaving it in the dialog's composition) is what makes Cancel
 * restore the exact edits; this small class is the seam the JVM tests drive.
 *
 * It owns the id-list invariants for the passage body: ids are minted only in
 * [open] and then move/remove with their element, exactly like the question
 * editor's `freshBlockIds`/`idsMoved`/`idsWithout`.
 */
class PassageFormStore {
    var form: PassageForm? = null
        private set

    private var nextBlockId: Long = 0

    private fun freshBlockIds(count: Int): List<String> = List(count) { "pb" + nextBlockId++ }

    fun open(original: Passage?) {
        val elements = original?.elements.orEmpty()
        form = PassageForm(
            original = original,
            title = original?.title.orEmpty(),
            elements = elements,
            blockIds = freshBlockIds(elements.size),
            image = original?.image,
            categoryId = original?.categoryId.orEmpty()
        )
    }

    fun setTitle(value: String) { form = form?.copy(title = value) }
    fun setCategory(value: String) { form = form?.copy(categoryId = value) }
    fun setImage(value: String?) { form = form?.copy(image = value) }

    fun seedCategory(fallback: String) {
        val current = form ?: return
        if (fallback.isNotBlank() && current.categoryId.isBlank()) {
            form = current.copy(categoryId = fallback, seededCategoryId = fallback)
        }
    }

    fun addBlock(type: EditorBlockType) {
        val current = form ?: return
        form = current.copy(
            elements = current.elements + type.defaultElement(),
            blockIds = current.blockIds + freshBlockIds(1)
        )
    }

    fun updateBlock(index: Int, element: ContentElement) {
        val current = form ?: return
        if (index !in current.elements.indices) return
        form = current.copy(
            elements = current.elements.toMutableList().also { it[index] = element }
        )
    }

    fun removeBlock(index: Int) {
        val current = form ?: return
        if (index !in current.elements.indices) return
        form = current.copy(
            elements = current.elements.toMutableList().also { it.removeAt(index) },
            blockIds = idsWithout(current.blockIds, index)
        )
    }

    fun moveBlockUp(index: Int) {
        val current = form ?: return
        if (index <= 0 || index >= current.elements.size) return
        form = current.copy(
            elements = current.elements.toMutableList().also {
                val item = it.removeAt(index)
                it.add(index - 1, item)
            },
            blockIds = idsMoved(current.blockIds, index, index - 1)
        )
    }

    fun moveBlockDown(index: Int) {
        val current = form ?: return
        if (index < 0 || index >= current.elements.size - 1) return
        form = current.copy(
            elements = current.elements.toMutableList().also {
                val item = it.removeAt(index)
                it.add(index + 1, item)
            },
            blockIds = idsMoved(current.blockIds, index, index + 1)
        )
    }

    // ---- table editing, by list position (the grid's own toolbar) ----

    private fun updateTable(
        index: Int,
        transform: (ContentElement.TableElement) -> ContentElement.TableElement
    ) {
        val current = form ?: return
        val updated = updateTableAt(current.elements, index, transform)
        if (updated !== current.elements) form = current.copy(elements = updated)
    }

    fun updateTableCell(index: Int, row: Int, col: Int, value: String) =
        updateTable(index) { it.withCell(row, col, value) }

    fun addTableRow(index: Int) = updateTable(index) { it.withRowAdded() }
    fun removeTableRow(index: Int, row: Int) = updateTable(index) { it.withRowRemoved(row) }
    fun addTableColumn(index: Int) = updateTable(index) { it.withColumnAdded() }
    fun removeTableColumn(index: Int, col: Int) = updateTable(index) { it.withColumnRemoved(col) }

    // ---- rich cell parts and formulas, by stable block id ----

    private fun updateTableByBlockId(
        blockId: String,
        transform: (ContentElement.TableElement) -> ContentElement.TableElement
    ) {
        val current = form ?: return
        val updated = updateTableBlock(current.elements, current.blockIds, blockId, transform)
        if (updated !== current.elements) form = current.copy(elements = updated)
    }

    fun updateTableCellText(blockId: String, row: Int, col: Int, editorText: String) =
        updateTableByBlockId(blockId) { table ->
            table.withCellEditorText(row, col, editorText, cellTokenKey(blockId, row, col))
        }

    fun setTableCellPart(
        blockId: String,
        row: Int,
        col: Int,
        partIndex: Int?,
        part: CellEditPart
    ) = updateTableByBlockId(blockId) { it.withCellPart(row, col, partIndex, part) }

    fun removeTableCellPart(blockId: String, row: Int, col: Int, partIndex: Int) =
        updateTableByBlockId(blockId) { it.withCellPartRemoved(row, col, partIndex) }

    fun updateMath(blockId: String, mml: String) {
        val current = form ?: return
        val index = current.blockIds.indexOf(blockId)
        if (index !in current.elements.indices) return
        form = current.copy(
            elements = current.elements.toMutableList().also {
                it[index] = ContentElement.MathElement(normalizeFormulaMathml(mml))
            }
        )
    }

    /** Writes a picked gallery picture into one image block. */
    fun setBlockImage(blockId: String, src: String) {
        val current = form ?: return
        val index = current.blockIds.indexOf(blockId)
        if (index !in current.elements.indices) return
        form = current.copy(
            elements = current.elements.toMutableList().also {
                it[index] = ContentElement.ImageElement(src)
            }
        )
    }

    /** Applies a renderer capture to a top-level structure or one inside a cell. */
    fun applyChemCapture(chemKey: String, pngDataUri: String) {
        val current = form ?: return
        // A capture is the preview rasterising what it was handed, not a user
        // edit. On an untouched form it must not write a diagram into the
        // draft: that would mark the passage dirty and, on Save, change
        // CardContent and reset every member's schedule for an edit nobody
        // made. Apply captures only once the block list itself has changed
        // (a new form becomes editable as soon as it has a block).
        val original = current.original
        val editable = if (original == null) {
            current.elements.isNotEmpty()
        } else {
            current.elements != original.elements
        }
        if (!editable) return
        val updated = applyChemDiagramToBlocks(
            current.elements,
            current.blockIds,
            chemKey,
            pngDataUri
        )
        if (updated !== current.elements) form = current.copy(elements = updated)
    }

    fun close() { form = null }
}

/**
 * Where a gallery pick for the passage editor belongs. The target lives in the
 * ViewModel, so a rotation (or the cross-paper warning unmounting the editor)
 * keeps it; the result is resolved against the current form by stable identity,
 * never by a captured list index.
 */
sealed interface PassageImageTarget {
    /** The passage's own scalar picture (`Passage.image`). */
    data object Picture : PassageImageTarget

    /** One image block, named by its stable block id. */
    data class Block(val blockId: String) : PassageImageTarget

    /**
     * One cell of the table block named by [blockId]. [replacePart] names the
     * cell part to replace; null appends a new picture.
     */
    data class Cell(
        val blockId: String,
        val row: Int,
        val col: Int,
        val replacePart: Int? = null
    ) : PassageImageTarget
}

/** A failed gallery pick, kept with the control it belongs to. */
data class PassageImageError(
    val target: PassageImageTarget,
    val messageRes: Int
)

/**
 * The pre-save check for a passage edit. [ConfirmCrossPaper] means the whole
 * member group would follow the passage into another paper and the save must
 * be held until the user confirms.
 */
enum class PassageSaveDecision { Save, ConfirmCrossPaper }

@OptIn(ExperimentalCoroutinesApi::class)
class PassagesViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: McqRepository = (application as McqApplication).repository

    private val _state = MutableStateFlow(PassagesUiState())
    val state: StateFlow<PassagesUiState> = _state.asStateFlow()

    private val expandedId = MutableStateFlow<String?>(null)

    // Save staging lives on the ViewModel, not a composable scope: a rotation
    // or back navigation must not cancel the fresh count query mid-flight and
    // lose the user's edit. These survive configuration changes.
    private val _pendingCrossPaperSave = MutableStateFlow<Passage?>(null)
    /** The passage waiting for the cross-paper confirmation; null when none. */
    val pendingCrossPaperSave: StateFlow<Passage?> = _pendingCrossPaperSave.asStateFlow()

    private val _isDeciding = MutableStateFlow(false)
    /** True while the pre-save count query runs, so the UI can ignore taps. */
    val isDeciding: StateFlow<Boolean> = _isDeciding.asStateFlow()

    private val _isConfirming = MutableStateFlow(false)
    /** True while a confirmed cross-paper write runs; Cancel is unsafe then. */
    val isConfirming: StateFlow<Boolean> = _isConfirming.asStateFlow()

    // The open edit/create form lives here, not in the dialog's composition.
    // The dialog unmounts while the cross-paper warning is up; VM ownership is
    // what lets Cancel restore the exact title/body/category the user typed.
    private val formStore = PassageFormStore()
    private val _form = MutableStateFlow<PassageForm?>(null)
    val form: StateFlow<PassageForm?> = _form.asStateFlow()

    private fun publishForm() { _form.value = formStore.form }

    /** A picked passage image is being read/encoded; null when none is pending. */
    private val _pendingImageTarget = MutableStateFlow<PassageImageTarget?>(null)
    val pendingImageTarget: StateFlow<PassageImageTarget?> = _pendingImageTarget.asStateFlow()

    /** A picked image could not be read/encoded; nothing was written. */
    private val _imageError = MutableStateFlow<PassageImageError?>(null)
    val imageError: StateFlow<PassageImageError?> = _imageError.asStateFlow()

    /**
     * The open passage's current member count, read fresh when the form opens.
     * [PassagesUiState.memberCounts] only refreshes when the passages table
     * emits, so it can be stale or zero while members were added elsewhere.
     */
    private val _formMemberCount = MutableStateFlow(0)
    val formMemberCount: StateFlow<Int> = _formMemberCount.asStateFlow()

    /**
     * Guards a gallery pick against landing in another passage's form: a pick
     * started on form A must be dropped once A closed and B opened, even if its
     * encoding finishes later.
     */
    private var formGeneration = 0
    private var pendingImageGeneration = -1

    /** Opens a fresh form for [original] (null for a new passage). */
    fun openForm(original: Passage?) {
        formGeneration++
        formStore.open(original)
        _pendingImageTarget.value = null
        _imageError.value = null
        publishForm()
        refreshFormMemberCount(original)
    }

    private fun refreshFormMemberCount(original: Passage?) {
        if (original == null) {
            _formMemberCount.value = 0
            return
        }
        _formMemberCount.value = 0
        viewModelScope.launch {
            val count = try {
                repository.passageMemberCount(original.id)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                0
            }
            // A slower query for a form that already closed/reopened must not
            // overwrite the new form's count.
            if (formStore.form?.original?.id == original.id) {
                _formMemberCount.value = count
            }
        }
    }

    fun setFormTitle(value: String) { formStore.setTitle(value); publishForm() }
    fun setFormCategory(value: String) { formStore.setCategory(value); publishForm() }
    fun setFormImage(value: String?) {
        formStore.setImage(value)
        if (value == null) _imageError.value = null
        publishForm()
    }

    fun addFormBlock(type: EditorBlockType) { formStore.addBlock(type); publishForm() }
    fun updateFormBlock(index: Int, element: ContentElement) {
        formStore.updateBlock(index, element)
        publishForm()
    }
    fun removeFormBlock(index: Int) { formStore.removeBlock(index); publishForm() }
    fun moveFormBlockUp(index: Int) { formStore.moveBlockUp(index); publishForm() }
    fun moveFormBlockDown(index: Int) { formStore.moveBlockDown(index); publishForm() }

    fun updateFormTableCell(index: Int, row: Int, col: Int, value: String) {
        formStore.updateTableCell(index, row, col, value)
        publishForm()
    }
    fun addFormTableRow(index: Int) { formStore.addTableRow(index); publishForm() }
    fun removeFormTableRow(index: Int, row: Int) {
        formStore.removeTableRow(index, row)
        publishForm()
    }
    fun addFormTableColumn(index: Int) { formStore.addTableColumn(index); publishForm() }
    fun removeFormTableColumn(index: Int, col: Int) {
        formStore.removeTableColumn(index, col)
        publishForm()
    }

    fun updateFormTableCellText(blockId: String, row: Int, col: Int, text: String) {
        formStore.updateTableCellText(blockId, row, col, text)
        publishForm()
    }
    fun setFormCellPart(
        blockId: String,
        row: Int,
        col: Int,
        partIndex: Int?,
        part: CellEditPart
    ) {
        formStore.setTableCellPart(blockId, row, col, partIndex, part)
        publishForm()
    }
    fun removeFormCellPart(blockId: String, row: Int, col: Int, partIndex: Int) {
        formStore.removeTableCellPart(blockId, row, col, partIndex)
        publishForm()
    }

    fun updateFormMath(blockId: String, mml: String) {
        formStore.updateMath(blockId, mml)
        publishForm()
    }

    /** Applies a preview-captured PNG to a chem block or a cell structure. */
    fun applyFormChemCapture(chemKey: String, pngDataUri: String) {
        formStore.applyChemCapture(chemKey, pngDataUri)
        publishForm()
    }

    /** Seeds the first available category only while none is chosen (E7). */
    fun seedFormCategory(fallback: String) {
        formStore.seedCategory(fallback)
        publishForm()
    }

    /**
     * Records which picture a gallery pick is for. Kept in the ViewModel, so a
     * rotation or the cross-paper warning unmounting the editor keeps the
     * target; the Activity Result is delivered into that block, not a closure.
     */
    fun beginImagePick(target: PassageImageTarget) {
        pendingImageGeneration = formGeneration
        _pendingImageTarget.value = target
        _imageError.value = null
    }

    fun onImagePickCancelled() { _pendingImageTarget.value = null }

    /**
     * Reads and encodes a picked URI off the main thread, then writes it into
     * the target recorded by [beginImagePick]. A cell picture goes through the
     * same downscale/canonical/cap contract as the question editor; a failure
     * writes nothing and shows the matching message next to the control that
     * started the pick.
     */
    fun onImagePicked(uri: android.net.Uri) {
        val target = _pendingImageTarget.value ?: return
        val generation = pendingImageGeneration
        _pendingImageTarget.value = null
        _imageError.value = null
        viewModelScope.launch {
            val encoded = withContext(Dispatchers.IO) {
                ImageUtils.encodeImageUri(getApplication(), uri)
            }
            if (generation != formGeneration || formStore.form == null) return@launch
            if (encoded == null) {
                _imageError.value = PassageImageError(target, R.string.editor_image_unreadable)
                return@launch
            }
            val src = if (target is PassageImageTarget.Cell) {
                val canonical = encodeCellImageSrc(encoded)
                if (canonical == null) {
                    _imageError.value = PassageImageError(
                        target,
                        R.string.editor_cell_image_too_large
                    )
                    return@launch
                }
                canonical
            } else {
                encoded
            }
            if (generation != formGeneration || formStore.form == null) return@launch
            applyPickedImage(target, src)
        }
    }

    private fun applyPickedImage(target: PassageImageTarget, src: String) {
        when (target) {
            PassageImageTarget.Picture -> formStore.setImage(src)
            is PassageImageTarget.Block -> formStore.setBlockImage(target.blockId, src)
            is PassageImageTarget.Cell -> formStore.setTableCellPart(
                target.blockId,
                target.row,
                target.col,
                target.replacePart,
                CellEditPart.Image(cellImageTag(src))
            )
        }
        _imageError.value = null
        publishForm()
    }

    /** Closes the form after a completed save or an explicit dismiss. */
    fun closeForm() {
        formGeneration++
        formStore.close()
        _formMemberCount.value = 0
        _pendingImageTarget.value = null
        _imageError.value = null
        publishForm()
    }

    private val _saveCompleted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /**
     * Test-observable completion of a successful write. No screen collects it
     * any more: the ViewModel closes the form itself, so a rotation between the
     * write and recomposition cannot leave a saved edit open. Kept only for
     * `PassageCrossPaperSaveTest`; internal so it does not read as a UI API.
     */
    @VisibleForTesting
    internal val saveCompleted: Flow<Unit> = _saveCompleted.asSharedFlow()

    // Stage and confirm own separate jobs and generations. They overlap for a
    // moment: the stage publishes the pending warning, then an immediate
    // confirm starts while the stage is still unwinding. Sharing one job would
    // let that confirm be ignored (or leave isDeciding stuck true), so each
    // phase clears only its own state. A dismiss/back cancels both jobs and
    // bumps both generations, so a stale continuation can neither write nor
    // leave a pending warning.
    private var stageJob: Job? = null
    private var confirmJob: Job? = null
    private var stageGeneration = 0
    private var confirmGeneration = 0

    /** The open passage's members, paged; empty while nothing is open. */
    val memberPaging: Flow<PagingData<QuestionRef>> = expandedId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(PagingData.empty())
            } else {
                Pager(
                    config = PagingConfig(
                        pageSize = MEMBER_PAGE,
                        initialLoadSize = MEMBER_PAGE,
                        enablePlaceholders = false
                    ),
                    pagingSourceFactory = { repository.passageMembersSource(id) }
                ).flow
            }
        }
        .cachedIn(viewModelScope)

    val passages: StateFlow<List<Passage>> = repository.observePassages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The list the screen renders: the live passages narrowed by the applied scope. */
    val visiblePassages: StateFlow<List<Passage>> = combine(passages, _state) { list, state ->
        visiblePassages(list, state, buildPassagesPaperIndex(state.papers))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.observePapers().collect { papers ->
                _state.update { it.copy(loading = false, papers = papers) }
                updateScope { prunePassagesScope(it, papers) }
            }
        }
        viewModelScope.launch {
            passages.collect {
                // One grouped COUNT for every passage, not one query per row.
                val counts = repository.passageMemberCounts()
                _state.update { it.copy(memberCounts = counts, loading = false) }
            }
        }
    }

    /**
     * Decides at the moment of save whether [passage]'s members will follow it
     * across a paper boundary. The count is read fresh from the repository:
     * [PassagesUiState.memberCounts] only refresh when the passages table emits,
     * so adding members from another screen (a question edit) writes only the
     * question table and leaves those cached counts stale — often at zero,
     * which would otherwise suppress this mandatory confirmation.
     */
    suspend fun decideSave(
        passage: Passage,
        originalPaperId: String?,
        newPaperId: String?
    ): PassageSaveDecision {
        val members = repository.passageMemberCount(passage.id)
        val crossesPaper = members > 0 &&
            originalPaperId != null && newPaperId != null &&
            originalPaperId != newPaperId
        return if (crossesPaper) PassageSaveDecision.ConfirmCrossPaper else PassageSaveDecision.Save
    }

    /**
     * Stages an edit's save on [viewModelScope]. Runs the fresh count, then
     * either publishes [pendingCrossPaperSave] (and writes nothing) or saves
     * straight away. Only one job is active at a time: a fast double tap is
     * ignored, and [cancelPending] can cancel this job before it writes or
     * raises a warning when the user abandons the edit.
     */
    fun stageSave(passage: Passage, originalPaperId: String?, newPaperId: String?) {
        if (stageJob?.isActive == true || confirmJob?.isActive == true) return
        val gen = ++stageGeneration
        _isDeciding.value = true
        stageJob = viewModelScope.launch {
            try {
                // A dismiss/back right after stageSave must be able to cancel
                // this job before any count query or write. yield() gives that
                // synchronous cancel a dispatch point even when Main.immediate
                // would otherwise run the whole stage inline.
                yield()
                val decision = decideSave(passage, originalPaperId, newPaperId)
                coroutineContext.ensureActive()
                if (gen != stageGeneration) return@launch
                when (decision) {
                    PassageSaveDecision.ConfirmCrossPaper -> _pendingCrossPaperSave.value = passage
                    PassageSaveDecision.Save -> {
                        repository.savePassage(passage)
                        coroutineContext.ensureActive()
                        if (gen == stageGeneration) {
                            // Close here, not in a screen collector: a rotation
                            // while the write lands must not leave a saved row
                            // behind an open editor.
                            closeForm()
                            _saveCompleted.emit(Unit)
                        }
                    }
                }
            } finally {
                // A cancelled stage was already cleared by cancelPending();
                // never clobber a newer stage that replaced it. A confirm
                // bumps only confirmGeneration, so this still clears normally.
                if (gen == stageGeneration) {
                    _isDeciding.value = false
                    stageJob = null
                }
            }
        }
    }

    /**
     * Abandons the edit: cancels any in-flight stage or confirm and clears the
     * warning. Safe from any dismiss/back path — a cancelled job writes nothing
     * and leaves no pending warning behind.
     */
    fun cancelPending() {
        stageGeneration++
        confirmGeneration++
        stageJob?.cancel()
        confirmJob?.cancel()
        stageJob = null
        confirmJob = null
        _isDeciding.value = false
        _isConfirming.value = false
        _pendingCrossPaperSave.value = null
    }

    /** Writes the pending passage exactly once, then clears the warning. */
    fun confirmPending() {
        // Gate on the dedicated flag, not on a stage job: the stage publishes
        // the pending warning just before its finally clears that job, so an
        // immediate confirm must not be swallowed by that window.
        if (_isConfirming.value) return
        val passage = _pendingCrossPaperSave.value ?: return
        val gen = ++confirmGeneration
        _isConfirming.value = true
        confirmJob = viewModelScope.launch {
            try {
                // Mirror the stage path: give a synchronous back/dismiss a
                // dispatch point to cancel before any DB work starts, even
                // when Main.immediate would otherwise run the write inline.
                yield()
                coroutineContext.ensureActive()
                // A back/dismiss may have cancelled and bumped the generation
                // while this continuation was posted; never start the write.
                if (gen != confirmGeneration || confirmJob?.isActive == false) return@launch
                repository.savePassage(passage)
                coroutineContext.ensureActive()
                if (gen != confirmGeneration) return@launch
                _pendingCrossPaperSave.value = null
                // The successful write closes the form on the ViewModel, so a
                // rotation between the write and the screen's recomposition
                // cannot strand a saved passage behind an open editor.
                closeForm()
                _saveCompleted.emit(Unit)
            } finally {
                if (gen == confirmGeneration) {
                    _isConfirming.value = false
                    confirmJob = null
                }
            }
        }
    }

    /**
     * Applies one scope transition and closes any open member list in the same
     * update. Without the collapse, an expanded passage hidden by the new scope
     * left its member rows in the list, backed by a pager for a passage the
     * learner could no longer see.
     */
    private fun updateScope(transform: (PassagesUiState) -> PassagesUiState) {
        _state.update { current ->
            val next = transform(current)
            if (next === current) {
                current
            } else {
                expandedId.value = null
                next.copy(expandedId = null)
            }
        }
    }

    /** Choose one paper; re-choosing it keeps its category selection. */
    fun choosePaper(paperId: String) = updateScope { choosePassagesPaper(it, paperId) }

    /** Toggle a whole category subtree inside the chosen paper, if one is chosen. */
    fun toggleCategory(categoryId: String) {
        val papers = _state.value.papers
        updateScope { toggleCategoryInChosenPassagesPaper(it, categoryId, papers) }
    }

    /** Clear only the categories, leaving the chosen paper selected. */
    fun clearCategoriesInPaper() = updateScope { clearCategoriesInPassagesPaper(it) }

    /** "All papers": clear the paper and its categories together. */
    fun clearScopeFilters() = updateScope { clearPassagesScope(it) }

    /**
     * Opens (or closes) one passage's member list. Only one is open at a time
     * so a single pager can back the rows.
     */
    fun setExpanded(passageId: String?) {
        _state.update { it.copy(expandedId = passageId) }
        expandedId.value = passageId
    }

    /**
     * Routes a row's delete tap. A passage that still has members is refused
     * (the caller shows the count so the user can unassign first); an empty one
     * needs a confirmation first, because deleting it is permanent — no Undo.
     */
    fun delete(passageId: String, onRefused: (Int) -> Unit, onConfirm: (String) -> Unit) {
        viewModelScope.launch {
            val members = repository.passageMemberCount(passageId)
            if (members > 0) {
                onRefused(members)
            } else {
                onConfirm(passageId)
            }
        }
    }

    /**
     * Performs a confirmed, permanent delete of a memberless passage.
     *
     * [PassageStore][com.mcqapp.data.repository.PassageStore.deletePassage]
     * still guards on the member count, so a passage that gained a member
     * between the check and the tap is refused rather than lost; [onRefused]
     * reports that refusal so the user is not left with a silently surviving row.
     */
    fun confirmDelete(passageId: String, onRefused: (Int) -> Unit) {
        viewModelScope.launch {
            if (!repository.deletePassage(passageId)) {
                val members = repository.passageMemberCount(passageId)
                Logger.w("EDIT", "confirmDelete($passageId) refused: $members members remain")
                onRefused(members)
            }
        }
    }

    fun move(passageId: String, delta: Int) {
        viewModelScope.launch { repository.movePassage(passageId, delta) }
    }

    /** Cards whose schedules an unassign would reset, for the single disclosure. */
    fun memberResetCards(ids: Set<String>, onResult: (List<ResetCard>) -> Unit) {
        viewModelScope.launch {
            try {
                onResult(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    repository.cardsWithSchedule(ids)
                })
            } catch (e: Exception) {
                onResult(emptyList())
            }
        }
    }

    /** Exposes PassageStore.unassignQuestions from the management screen. */
    fun unassignMembers(ids: Set<String>, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            try {
                repository.unassignQuestionsFromPassage(ids)
                onDone(true)
            } catch (e: Exception) {
                onDone(false)
            }
        }
    }

    companion object {
        private const val MEMBER_PAGE = 50
    }
}

/**
 * Passage management: list with member counts, a full-screen rich editor
 * (title, blocks, picture and category), guarded delete (D5) and reorder.
 * Reached from the library; editing a question's membership lives in the
 * question editor's passage picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PassagesScreen(
    repository: McqRepository,
    navController: androidx.navigation.NavController,
    editPassageId: String = ""
) {
    val viewModel: PassagesViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val passages by viewModel.passages.collectAsStateWithLifecycle()
    val visiblePassages by viewModel.visiblePassages.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()

    // A Browse header can open one passage's editor directly. The marker is
    // saveable: a rotation after the user cancels or saves must not reopen it,
    // and a missing id is consumed rather than retried on every recomposition.
    // Read before consuming: a rotation inside the read must run it again, and
    // the form-null guard keeps a second run from discarding an editor the
    // first one already opened (there is no suspension between openForm and the
    // marker write).
    var editRequestConsumed by rememberSaveable(editPassageId) { mutableStateOf(false) }
    LaunchedEffect(editPassageId) {
        if (editRequestConsumed || editPassageId.isBlank()) return@LaunchedEffect
        val passage = try {
            repository.getPassage(editPassageId)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (passage != null && viewModel.form.value == null) viewModel.openForm(passage)
        editRequestConsumed = true
    }

    // Sheet choreography is view state: which step and which paper step 2 is
    // about. Both survive rotation. Only the opening event seeds them — an
    // effect keyed on the open flag would send a sheet the user backed to step 1
    // straight back to step 2 after a rotation (the SearchScreen rule).
    var showScopeSheet by rememberSaveable { mutableStateOf(false) }
    var scopeStep by rememberSaveable { mutableStateOf(ScopeStep.PAPERS) }
    var chosenPaperId by rememberSaveable { mutableStateOf<String?>(null) }

    // The edit form lives in the ViewModel (E1/E2); these two are just local
    // dialog flags. saveable so rotation does not drop the delete refusal (E2).
    var deleteRefusal by rememberSaveable { mutableStateOf<Pair<String, Int>?>(null) }
    // A memberless passage waits here for confirmation; the delete is permanent
    // and there is no Undo, so the dialog names the passage before writing.
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingUnassign by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    var unassignReset by remember { mutableStateOf<List<ResetCard>>(emptyList()) }
    val form by viewModel.form.collectAsStateWithLifecycle()
    val imageError by viewModel.imageError.collectAsStateWithLifecycle()
    val formMemberCount by viewModel.formMemberCount.collectAsStateWithLifecycle()
    // The pending confirmation lives in the ViewModel so it survives rotation.
    val pendingCrossPaperSave by viewModel.pendingCrossPaperSave.collectAsStateWithLifecycle()
    val isDeciding by viewModel.isDeciding.collectAsStateWithLifecycle()
    val isConfirming by viewModel.isConfirming.collectAsStateWithLifecycle()
    // The one open passage's member rows, paged in as they scroll into view.
    val memberItems: LazyPagingItems<QuestionRef> = viewModel.memberPaging.collectAsLazyPagingItems()

    // One gallery picker for all three passage picture targets: the scalar
    // picture, an image block and a table-cell picture. The target lives in the
    // ViewModel (a rotation keeps it) and encoding runs off the main thread.
    val pickImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.onImagePicked(uri) else viewModel.onImagePickCancelled()
    }
    val pickPassageImage: (PassageImageTarget) -> Unit = { target ->
        viewModel.beginImagePick(target)
        pickImageLauncher.launch("image/*")
    }

    // A new passage is seeded from the paper the list is scoped to, not from
    // whichever paper happens to be first.
    val newPassageSeedCategory = remember(state.papers, state.paperFilterIds) {
        seedCategoryForNewPassage(state.papers, state.paperFilterIds.singleOrNull())
    }

    // categoryId -> owning paper, hoisted: the per-row firstOrNull below ran
    // once per scroll frame for every visible row. The same index backs the
    // ViewModel's filter, so the rows and the list agree on a passage's paper.
    val paperByCategoryId = remember(state.papers) { buildPassagesPaperIndex(state.papers) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.passages)) },
                navigationIcon = {
                    IconButton(onClick = dropUnlessResumed {
                        // Back abandons the edit: cancel any in-flight write
                        // first so it cannot land after we navigate away.
                        viewModel.cancelPending()
                        navController.popBackStack()
                    }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.openForm(null) }) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_passage))
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
            PassagesScopeTrigger(
                state = state,
                papers = state.papers,
                onClick = {
                    // Only the opening event seeds the step. Reopening a scoped
                    // list starts at the applied paper's categories, like Search.
                    val applied = state.paperFilterIds.singleOrNull()
                    chosenPaperId = applied
                    scopeStep = if (applied != null) ScopeStep.CATEGORIES else ScopeStep.PAPERS
                    showScopeSheet = true
                }
            )
            Spacer(Modifier.height(8.dp))
            if (passages.isEmpty() && !state.loading) {
                Text(stringResource(R.string.passages_empty))
            } else if (visiblePassages.isEmpty() && !state.loading) {
                // Passages exist, but none live in the scoped paper/category.
                // Offer the one-tap way back to the whole list instead of a
                // dead-end message, like Bookmarks' scoped-empty state.
                Column {
                    Text(
                        stringResource(R.string.passages_scope_empty),
                        modifier = Modifier.testTag("passages-scope-empty")
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        modifier = Modifier.testTag("passages-scope-clear"),
                        onClick = viewModel::clearScopeFilters
                    ) {
                        Text(stringResource(R.string.search_filter_all_papers))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                visiblePassages.forEach { passage ->
                    val paperTitle = paperByCategoryId[passage.categoryId]
                    val paperId = paperTitle?.id.orEmpty()
                    val expanded = passage.id == state.expandedId
                    val memberCount = state.memberCounts[passage.id] ?: 0
                    item(key = "p:" + passage.id) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    // On a 320 dp screen an unbroken title or
                                    // paper name wrapped into a column of words
                                    // and pushed the four actions off-screen.
                                    // One ellipsised line keeps the row intact;
                                    // TalkBack still gets the full name.
                                    val fallbackTitle = stringResource(R.string.passage)
                                    val title = passage.title.ifBlank { fallbackTitle }
                                    Text(
                                        title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.semantics {
                                            contentDescription = title
                                        }
                                    )
                                    if (paperTitle != null && paperTitle.title.isNotBlank()) {
                                        val paperName = paperTitle.title
                                        Text(
                                            paperName,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.semantics {
                                                contentDescription = paperName
                                            }
                                        )
                                    }
                                    Text(
                                        stringResource(R.string.passage_member_count, memberCount),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                IconButton(onClick = {
                                    viewModel.move(passage.id, -1)
                                }) {
                                    Icon(
                                        Icons.Default.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.move_up)
                                    )
                                }
                                IconButton(onClick = {
                                    viewModel.move(passage.id, +1)
                                }) {
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.move_down)
                                    )
                                }
                                IconButton(onClick = { viewModel.openForm(passage) },
                                    modifier = Modifier.testTag("passage-edit-" + passage.id)) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = stringResource(R.string.edit_passage)
                                    )
                                }
                                IconButton(onClick = {
                                    viewModel.delete(
                                        passage.id,
                                        onRefused = { members ->
                                            deleteRefusal = passage.id to members
                                        },
                                        onConfirm = { pendingDelete = it }
                                    )
                                }, modifier = Modifier.testTag("passage-delete-" + passage.id)) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.delete_passage)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            ContentElements(
                                passage.elements,
                                textStyle = MaterialTheme.typography.bodySmall,
                                maxLines = 4
                            )
                            TextButton(onClick = {
                                viewModel.setExpanded(if (expanded) null else passage.id)
                            }) {
                                Text(
                                    stringResource(
                                        if (expanded) R.string.hide_passage_questions
                                        else R.string.show_passage_questions,
                                        memberCount
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    }
                    // The member questions, on demand: rows below the passage
                    // are the natural place to see what it holds and jump into
                    // one to edit. Paged, so a big passage stays smooth.
                    if (expanded) {
                        items(
                            count = memberItems.itemCount,
                            key = { index -> memberItems.itemKey { it.id }(index) },
                            contentType = { "member" }
                        ) { index ->
                            val member = memberItems[index]
                            if (member != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp, horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // The member's own tap target is its text
                                    // block, with its own tag. The unassign
                                    // button used to sit inside this clickable
                                    // row, so the row was one merged node whose
                                    // bounds included a destructive control:
                                    // a tap aimed at the row could land on the
                                    // button, and a screen reader read "1 stem,
                                    // Unassign" as a single button. The two are
                                    // siblings now — the row opens the question,
                                    // the button unassigns it.
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                // The question in its paper, focused:
                                                // the same arrival a search hit gets.
                                                // The member's own paper, not the
                                                // passage's, in case a question ever
                                                // sits in another category's paper.
                                                val memberPaperId =
                                                    paperByCategoryId[member.categoryId]?.id ?: paperId
                                                navController.navigate(
                                                    com.mcqapp.ui.navigation.browseRoute(
                                                        memberPaperId, member.id
                                                    )
                                                )
                                            }
                                            .padding(vertical = 6.dp)
                                            .testTag("passage-member-${member.id}"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            stringResource(R.string.editor_index, index + 1),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                        Text(
                                            member.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        // A zero-option question is a flashcard; the
                                        // ref's answer-key count cannot say so (a
                                        // keyless MCQ has none either), hence the
                                        // option count. Rendered text, not a
                                        // description only.
                                        if (member.optionCount == 0) {
                                            Text(
                                                stringResource(R.string.r2_flashcard_label),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.padding(start = 8.dp)
                                            )
                                        }
                                    }
                                    // A full-width "Remove from passage" text
                                    // button left only two truncated words of
                                    // the stem on a phone. The label moves to
                                    // TalkBack; the compact icon keeps the
                                    // same click and the same confirmation.
                                    IconButton(
                                        onClick = {
                                            viewModel.memberResetCards(setOf(member.id)) { cards ->
                                                unassignReset = cards
                                            }
                                            pendingUnassign = member.id to member.text
                                        },
                                        modifier = Modifier.testTag("passage-unassign-${member.id}")
                                    ) {
                                        Icon(
                                            Icons.Default.LinkOff,
                                            contentDescription = stringResource(
                                                R.string.passage_unassign_member
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        if (memberItems.itemCount == 0) {
                            item(key = "p-empty:" + passage.id) {
                                // An error used to fall through to "no passages
                                // yet", hiding a failed load with no way out
                                // (round-2 E6).
                                when (val refresh = memberItems.loadState.refresh) {
                                    is LoadState.Loading -> CircularProgressIndicator(
                                        modifier = Modifier.padding(12.dp).width(20.dp)
                                    )
                                    is LoadState.Error -> Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.r2_editor_members_load_error),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = { memberItems.retry() }) {
                                            Text(stringResource(R.string.r2_editor_retry))
                                        }
                                    }
                                    else -> Text(
                                        stringResource(R.string.passages_empty),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                }
                            }
                        }
                        if (memberItems.loadState.append is LoadState.Loading) {
                            item(key = "p-append:" + passage.id) {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(12.dp).width(20.dp)
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        if (form != null && pendingCrossPaperSave == null) {
            PassageEditor(
                form = form!!,
                papers = state.papers,
                memberCount = formMemberCount,
                saveEnabled = !isDeciding,
                imageError = imageError,
                seedCategoryId = newPassageSeedCategory,
                onTitle = viewModel::setFormTitle,
                onCategory = viewModel::setFormCategory,
                onSeedCategory = viewModel::seedFormCategory,
                onPickPicture = { pickPassageImage(PassageImageTarget.Picture) },
                onRemovePicture = { viewModel.setFormImage(null) },
                onPickBlockImage = { blockId ->
                    pickPassageImage(PassageImageTarget.Block(blockId))
                },
                onPickCellImage = { blockId, row, col, replacePart ->
                    pickPassageImage(PassageImageTarget.Cell(blockId, row, col, replacePart))
                },
                onAddBlock = viewModel::addFormBlock,
                onUpdateBlock = viewModel::updateFormBlock,
                onUpdateMath = viewModel::updateFormMath,
                onRemoveBlock = viewModel::removeFormBlock,
                onMoveUp = viewModel::moveFormBlockUp,
                onMoveDown = viewModel::moveFormBlockDown,
                onUpdateCell = viewModel::updateFormTableCell,
                onAddRow = viewModel::addFormTableRow,
                onRemoveRow = viewModel::removeFormTableRow,
                onAddColumn = viewModel::addFormTableColumn,
                onRemoveColumn = viewModel::removeFormTableColumn,
                onUpdateCellText = viewModel::updateFormTableCellText,
                onSetCellPart = viewModel::setFormCellPart,
                onRemoveCellPart = viewModel::removeFormCellPart,
                onChemDiagram = viewModel::applyFormChemCapture,
                onSave = { passage ->
                    val original = form?.original
                    val originalPaper = original?.let { paperByCategoryId[it.categoryId] }
                    val newPaper = paperByCategoryId[passage.categoryId]
                    // The ViewModel re-reads the member count fresh, on its own
                    // scope, so rotation cannot lose the edit mid-decision.
                    viewModel.stageSave(passage, originalPaper?.id, newPaper?.id)
                },
                onDismiss = {
                    // Abandoning the edit must cancel an in-flight decision,
                    // otherwise its late result writes or pops a stray warning.
                    // The form is left intact only for the cross-paper Cancel
                    // path, which clears the warning without calling this.
                    viewModel.cancelPending()
                    viewModel.closeForm()
                }
            )
        }

        // Never stack either delete dialog over the cross-paper confirmation:
        // a second dialog would hide the choice and steal the back/dismiss.
        if (pendingCrossPaperSave == null) {
            deleteRefusal?.let { refusal ->
                val members = refusal.second
                AlertDialog(
                    onDismissRequest = { deleteRefusal = null },
                    title = { Text(stringResource(R.string.delete_passage)) },
                    text = { Text(stringResource(R.string.passage_has_members_warning, members)) },
                    confirmButton = {
                        TextButton(onClick = { deleteRefusal = null }) {
                            Text(stringResource(R.string.ok))
                        }
                    }
                )
            }
            pendingDelete?.let { id ->
                val title = visiblePassages.firstOrNull { it.id == id }?.title.orEmpty()
                // The persisted fallback token, not a literal: displayTitle
                // resolves it to the localized "Passage" for the message.
                val name = displayTitle(title.ifBlank { FALLBACK_PASSAGE_TITLE })
                AlertDialog(
                    onDismissRequest = { pendingDelete = null },
                    title = { Text(stringResource(R.string.passage_delete_confirm_title)) },
                    text = { Text(stringResource(R.string.passage_delete_confirm_message, name)) },
                    confirmButton = {
                        TextButton(
                            modifier = Modifier.testTag("passage-delete-confirm"),
                            onClick = {
                                viewModel.confirmDelete(id) { members ->
                                    // The store refused (a member arrived between
                                    // the check and the tap): name the count and
                                    // keep the passage, exactly as the row does.
                                    deleteRefusal = id to members
                                }
                                pendingDelete = null
                            }
                        ) { Text(stringResource(R.string.delete)) }
                    },
                    dismissButton = {
                        TextButton(
                            modifier = Modifier.testTag("passage-delete-cancel"),
                            onClick = { pendingDelete = null }
                        ) { Text(stringResource(R.string.cancel)) }
                    }
                )
            }
        }

        pendingUnassign?.let { target ->
            AlertDialog(
                onDismissRequest = { pendingUnassign = null },
                title = { Text(stringResource(R.string.passage_unassign_member)) },
                text = {
                    Text(
                        if (unassignReset.isEmpty()) stringResource(R.string.browse_passage_no_reset)
                        else stringResource(
                            R.string.browse_passage_reset_disclosure,
                            unassignReset.joinToString(", ") { it.preview }
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.unassignMembers(setOf(target.first)) {
                            pendingUnassign = null
                            unassignReset = emptyList()
                        }
                    }) { Text(stringResource(R.string.apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingUnassign = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        pendingCrossPaperSave?.let { _ ->
            AlertDialog(
                onDismissRequest = { if (!isConfirming) viewModel.cancelPending() },
                title = { Text(stringResource(R.string.move)) },
                text = { Text(stringResource(R.string.move_cross_paper_warning)) },
                confirmButton = {
                    TextButton(
                        modifier = Modifier.testTag("cross-paper-move-confirm"),
                        enabled = !isConfirming,
                        onClick = { viewModel.confirmPending() }
                    ) {
                        Text(stringResource(R.string.move))
                    }
                },
                dismissButton = {
                    TextButton(
                        modifier = Modifier.testTag("cross-paper-move-cancel"),
                        enabled = !isConfirming,
                        onClick = { viewModel.cancelPending() }
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }

    if (showScopeSheet) {
        PassagesScopeSheet(
            papers = state.papers,
            selectedCategoryIds = state.categoryFilterIds,
            step = scopeStep,
            chosenPaperId = chosenPaperId,
            onChoosePaper = { id ->
                viewModel.choosePaper(id)
                chosenPaperId = id
                scopeStep = ScopeStep.CATEGORIES
            },
            onToggleCategory = viewModel::toggleCategory,
            onClearCategoriesInPaper = viewModel::clearCategoriesInPaper,
            onClearScope = viewModel::clearScopeFilters,
            onBackToPapers = { scopeStep = ScopeStep.PAPERS },
            onDismiss = { showScopeSheet = false }
        )
    }
}

/** Create/edit screen: title, rich body, picture and the paper category it lives in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PassageEditor(
    form: PassageForm,
    papers: List<com.mcqapp.domain.Paper>,
    memberCount: Int,
    saveEnabled: Boolean,
    imageError: PassageImageError?,
    seedCategoryId: String?,
    onTitle: (String) -> Unit,
    onCategory: (String) -> Unit,
    onSeedCategory: (String) -> Unit,
    onPickPicture: () -> Unit,
    onRemovePicture: () -> Unit,
    onPickBlockImage: (String) -> Unit,
    onPickCellImage: (String, Int, Int, Int?) -> Unit,
    onAddBlock: (EditorBlockType) -> Unit,
    onUpdateBlock: (Int, ContentElement) -> Unit,
    onUpdateMath: (String, String) -> Unit,
    onRemoveBlock: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onUpdateCell: (Int, Int, Int, String) -> Unit,
    onAddRow: (Int) -> Unit,
    onRemoveRow: (Int, Int) -> Unit,
    onAddColumn: (Int) -> Unit,
    onRemoveColumn: (Int, Int) -> Unit,
    onUpdateCellText: (String, Int, Int, String) -> Unit,
    onSetCellPart: (String, Int, Int, Int?, CellEditPart) -> Unit,
    onRemoveCellPart: (String, Int, Int, Int) -> Unit,
    onChemDiagram: (String, String) -> Unit,
    onSave: (Passage) -> Unit,
    onDismiss: () -> Unit
) {
    // Every field comes from the ViewModel-owned form: unmounting the editor
    // for the cross-paper warning no longer discards what the user typed (E1),
    // and rotation keeps it (E2).
    val categories = papers.flatMap { paper ->
        fun flatten(nodes: List<com.mcqapp.domain.CategoryNode>): List<com.mcqapp.domain.CategoryNode> =
            nodes.flatMap { listOf(it) + flatten(it.children) }
        flatten(paper.categories)
    }
    // Seed when the papers first arrive. The old `LaunchedEffect(Unit)` ran
    // before papers loaded, left categoryId blank forever and disabled Save
    // (E7); keying on availability re-runs once they do. A save-time fallback
    // below covers the gap even before this effect runs. The seed follows the
    // applied paper scope.
    LaunchedEffect(seedCategoryId) {
        seedCategoryId?.let(onSeedCategory)
    }
    val effectiveCategory = form.categoryOr(categories.firstOrNull()?.id)
    val canSave = saveEnabled && form.title.isNotBlank() && effectiveCategory.isNotBlank()

    val announcer = LocalAnnouncer.current
    val errorText = imageError?.let { stringResource(it.messageRes) }
    LaunchedEffect(imageError) {
        errorText?.let(announcer::announce)
    }
    val pictureError = errorText?.takeIf { imageError?.target == PassageImageTarget.Picture }
    val blockError = errorText?.takeIf { imageError?.target != PassageImageTarget.Picture }

    var showDiscardDialog by rememberSaveable(form.original?.id) { mutableStateOf(false) }
    val requestClose: () -> Unit = {
        when {
            !saveEnabled -> Unit
            isPassageFormDirty(form) -> showDiscardDialog = true
            else -> onDismiss()
        }
    }

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                Scaffold(
                    // The dialog's Surface already consumes the system bars; asking
                    // Scaffold for them again would double the padding. The inset
                    // also moves the scroll viewport above the IME (the platform
                    // otherwise sets SOFT_INPUT_ADJUST_NOTHING on Android 12+).
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    topBar = {
                        TopAppBar(
                            windowInsets = WindowInsets(0, 0, 0, 0),
                            title = {
                                Text(
                                    if (form.isNew) stringResource(R.string.new_passage)
                                    else stringResource(R.string.edit_passage),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            navigationIcon = {
                                TextButton(
                                    onClick = requestClose,
                                    enabled = saveEnabled,
                                    modifier = Modifier.testTag("passage-editor-cancel")
                                ) {
                                    Text(stringResource(R.string.cancel))
                                }
                            },
                            actions = {
                                TextButton(
                                    onClick = { onSave(form.toPassage(effectiveCategory)) },
                                    enabled = canSave,
                                    modifier = Modifier.testTag("passage-editor-save")
                                ) {
                                    Text(stringResource(R.string.save))
                                }
                            }
                        )
                    }
                ) { padding ->
                    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                        // Sticky: saving an edited body resets every member's
                        // schedule. Say how many cards that is at any scroll
                        // position, gated on a real content change (a category-only
                        // or untouched save resets nothing).
                        if (!form.isNew && memberCount > 0 && passageContentChanged(form)) {
                            Text(
                                pluralStringResource(
                                    R.plurals.data_honesty_passage_reset_notice,
                                    memberCount, memberCount
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp)
                        ) {
                            OutlinedTextField(
                                value = form.title,
                                onValueChange = onTitle,
                                label = { Text(stringResource(R.string.passage_title)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("passage-title-field")
                            )
                            Spacer(Modifier.height(8.dp))
                            CategoryPicker(
                                categories = categories,
                                selectedId = effectiveCategory,
                                onSelect = onCategory
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                stringResource(R.string.passage_image),
                                style = MaterialTheme.typography.labelMedium
                            )
                            if (form.image.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = onPickPicture,
                                    modifier = Modifier.testTag("passage-picture-pick")
                                ) {
                                    Text(stringResource(R.string.pick))
                                }
                            } else {
                                QuestionImage(
                                    src = form.image,
                                    contentDescription = stringResource(R.string.passage_image)
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onPickPicture,
                                        modifier = Modifier.testTag("passage-picture-pick")
                                    ) {
                                        Text(stringResource(R.string.pick))
                                    }
                                    TextButton(
                                        onClick = onRemovePicture,
                                        modifier = Modifier.testTag("passage-picture-remove")
                                    ) {
                                        Text(stringResource(R.string.remove))
                                    }
                                }
                            }
                            pictureError?.let { error ->
                                Text(
                                    error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .testTag("passage-picture-error")
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            BlockListEditor(
                                elements = form.elements,
                                blockIds = form.blockIds,
                                owner = "passage|" + (form.original?.id ?: "new"),
                                onAddBlock = onAddBlock,
                                onUpdateBlock = onUpdateBlock,
                                onUpdateMath = onUpdateMath,
                                onRemoveBlock = onRemoveBlock,
                                onMoveUp = onMoveUp,
                                onMoveDown = onMoveDown,
                                onUpdateCell = onUpdateCell,
                                onAddRow = onAddRow,
                                onRemoveRow = onRemoveRow,
                                onAddColumn = onAddColumn,
                                onRemoveColumn = onRemoveColumn,
                                onUpdateCellText = onUpdateCellText,
                                onSetCellPart = onSetCellPart,
                                onRemoveCellPart = onRemoveCellPart,
                                onPickCellImage = onPickCellImage,
                                onPickImage = onPickBlockImage,
                                onChemDiagram = onChemDiagram
                            )
                            blockError?.let { error ->
                                Text(
                                    error,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .testTag("passage-block-image-error")
                                )
                            }
                            Spacer(Modifier.height(16.dp))
                            Text(
                                stringResource(R.string.preview),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            // The live preview is the passage as Study and Browse
                            // draw it. It is also the page that can capture a
                            // structure inside a table cell: the cell block ids let
                            // the renderer key each structure by its table and
                            // row/column.
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("passage-preview")
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    ContentElements(
                                        form.elements,
                                        cellBlockIds = form.blockIds,
                                        onChemDiagram = onChemDiagram
                                    )
                                    // Study/Browse draw the scalar passage picture
                                    // under the elements; the preview must show the
                                    // same page.
                                    if (!form.image.isNullOrBlank()) {
                                        QuestionImage(
                                            src = form.image,
                                            contentDescription = stringResource(R.string.passage_image),
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.unsaved_changes_message))
                    // Save cannot be tapped while the title/category is blank;
                    // say why instead of leaving a dead button.
                    if (!canSave) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.unsaved_changes_invalid))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        showDiscardDialog = false
                        onSave(form.toPassage(effectiveCategory))
                    },
                    modifier = Modifier.testTag("passage-discard-save")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.testTag("passage-discard-cancel")
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onDismiss()
                        },
                        modifier = Modifier.testTag("passage-discard-discard")
                    ) {
                        Text(stringResource(R.string.discard))
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPicker(
    categories: List<com.mcqapp.domain.CategoryNode>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = categories.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = selected?.title ?: stringResource(R.string.select_category),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.category)) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            categories.forEach { node ->
                DropdownMenuItem(
                    text = { Text(node.title) },
                    onClick = {
                        onSelect(node.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** Above the passage list: one button for *which passages* are shown. */
@Composable
internal fun PassagesScopeTrigger(
    state: PassagesUiState,
    papers: List<com.mcqapp.domain.Paper>,
    onClick: () -> Unit
) {
    val paper = papers.firstOrNull { it.id == state.paperFilterIds.singleOrNull() }
    ScopeTrigger(
        paper = paper,
        selectedCategoryIds = state.categoryFilterIds,
        tag = "passages-scope-button",
        onClick = onClick
    )
}

/**
 * Modal host for the two-step sheet. Delegates to the shared primitive so
 * Passages gets the identical choreography and tag contract as Search, with a
 * distinct tag prefix for the tests.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PassagesScopeSheet(
    papers: List<com.mcqapp.domain.Paper>,
    selectedCategoryIds: Set<String>,
    step: ScopeStep,
    chosenPaperId: String?,
    onChoosePaper: (String) -> Unit,
    onToggleCategory: (String) -> Unit,
    onClearCategoriesInPaper: () -> Unit,
    onClearScope: () -> Unit,
    onBackToPapers: () -> Unit,
    onDismiss: () -> Unit
) {
    ScopeModalSheet(
        papers = papers,
        selectedCategoryIds = selectedCategoryIds,
        step = step,
        chosenPaperId = chosenPaperId,
        tagPrefix = "passages-scope",
        onChoosePaper = onChoosePaper,
        onToggleCategory = onToggleCategory,
        onClearCategoriesInPaper = onClearCategoriesInPaper,
        onClearScope = onClearScope,
        onBackToPapers = onBackToPapers,
        onDismiss = onDismiss
    )
}

/** Stateless two-step body for UI tests: no ViewModel or repository needed. */
@Composable
internal fun PassagesScopeSheetContent(
    papers: List<com.mcqapp.domain.Paper>,
    selectedCategoryIds: Set<String>,
    step: ScopeStep,
    chosenPaperId: String?,
    onChoosePaper: (String) -> Unit,
    onToggleCategory: (String) -> Unit,
    onClearCategoriesInPaper: () -> Unit,
    onClearScope: () -> Unit,
    onBackToPapers: () -> Unit,
    onDismiss: () -> Unit
) {
    ScopeSheetContent(
        papers = papers,
        selectedCategoryIds = selectedCategoryIds,
        step = step,
        chosenPaperId = chosenPaperId,
        tagPrefix = "passages-scope",
        onChoosePaper = onChoosePaper,
        onToggleCategory = onToggleCategory,
        onClearCategoriesInPaper = onClearCategoriesInPaper,
        onClearScope = onClearScope,
        onBackToPapers = onBackToPapers,
        onDismiss = onDismiss
    )
}
