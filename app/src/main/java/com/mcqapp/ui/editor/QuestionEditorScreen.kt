package com.mcqapp.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import android.app.Application
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.mcqapp.data.local.TagCount
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.CategoryNode
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Difficulty
import com.mcqapp.ui.EditorViewModelFactory
import com.mcqapp.ui.common.LocalAnnouncer
import com.mcqapp.ui.common.LocalUiMessageSender
import com.mcqapp.ui.common.UiMessage
import com.mcqapp.ui.common.UiMessageTone
import com.mcqapp.util.ContentElements
import com.mcqapp.util.QuestionImage
import com.mcqapp.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionEditorScreen(
    repository: McqRepository,
    questionId: String,
    paperId: String,
    categoryId: String,
    navController: NavController,
    /** The route's explicit editor source (`import`, `new`, `database`, or
     *  blank for an older link). */
    source: String = ""
) {
    val context = LocalContext.current
    val editorSource = EditorSource.fromRoute(source)
    val viewModel: EditorViewModel = viewModel(
        key = "editor-$questionId-$paperId-$categoryId-$source",
        factory = EditorViewModelFactory(
            context.applicationContext as Application,
            questionId,
            paperId,
            categoryId,
            editorSource
        )
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sendMessage = LocalUiMessageSender.current
    val announcer = LocalAnnouncer.current
    // Resolved here (a composable scope) so the move callbacks can stay plain
    // non-composable lambdas.
    val savedText = stringResource(R.string.saved)

    // The load failure already has a persistent inline Text; announce it so a
    // screen reader hears why the form is empty, without a duplicate snackbar.
    val loadError = state.loadError
    LaunchedEffect(loadError) {
        if (loadError != null) announcer.announce(loadError)
    }

    // Leaving: a dirty editor asks Save / Discard / Cancel instead of losing
    // the edit in one tap (question_editor_audit.md H-02). A write in flight
    // blocks leaving, so navigation can neither cancel it nor double-pop
    // (M-13).
    // saveable so a rotation keeps the open dialog: dismissing it used to
    // leave unsaved edits one Back tap from being discarded (round-2 E2).
    var showLeaveDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    // Switching a question with typed options to a flashcard clears them, so
    // the screen asks first. Kept saveable like the other dialogs: a rotation
    // must not turn the open question into an unanswered one.
    var showCardTypeDialog by rememberSaveable { mutableStateOf(false) }
    // Typed options are content the user would lose, so that switch is the only
    // one that asks; clearing an empty option list changes nothing they wrote.
    val requestCardType: (EditorCardType) -> Unit = { type ->
        when {
            type == state.cardType -> Unit
            type == EditorCardType.FLASHCARD && state.hasTypedOptions ->
                showCardTypeDialog = true
            else -> viewModel.setCardType(type)
        }
    }
    // Captured in the main composition for the leave dialog's Discard guard:
    // inside an AlertDialog, LocalLifecycleOwner is the Activity, which stays
    // RESUMED during a Nav exit and would never drop the second tap.
    val navOwner = LocalLifecycleOwner.current
    // dropUnlessResumed: the clean path pops directly, so a second tap/Back
    // while this destination is exiting must not pop one destination too many.
    val requestLeave = dropUnlessResumed {
        when {
            state.busy -> Unit
            state.isDirty -> showLeaveDialog = true
            else -> navController.popBackStack()
        }
    }
    BackHandler { requestLeave() }

    // Mirror the dirty flag app-wide so the navigation layer can consult it
    // before an externally-originated navigate (round-2 E4). This is an
    // exposure, not an interceptor: the NavHost must choose to check it.
    LaunchedEffect(state.isDirty) { EditorDirtyGuard.setDirty(state.isDirty) }
    DisposableEffect(Unit) { onDispose { EditorDirtyGuard.clear() } }

    // Generic gallery picker for image blocks. The target lives in the
    // ViewModel (a rotation keeps it) and the encoding runs off the main
    // thread; the result is delivered by block identity, not by a captured
    // list index (question_editor_audit.md M-05, M-06).
    val pickBlockImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) viewModel.onImagePicked(uri) else viewModel.onImagePickCancelled()
    }
    val pickBlockImage: (ImageTarget) -> Unit = { target ->
        viewModel.beginImagePick(target)
        pickBlockImageLauncher.launch("image/*")
    }
    // A cell picture shares the one gallery launcher; the target names the
    // table by stable block id plus the cell/part it is for.
    val pickCellImage: (String, Int, Int, Int?) -> Unit = { blockId, row, col, replacePart ->
        pickBlockImage(ImageTarget.TableCell(blockId, row, col, replacePart))
    }

    // Derived from the COLLECTED state: this read is what makes the outer
    // composable re-run when the form changes. Reading it via the ViewModel
    // instead computed the value once during the loading state and never
    // again, so Save/Prev/Next stayed disabled however much was typed.
    val canProceed = state.canSave
    // One immutable snapshot, observed as state: a re-anchor off Main now
    // recomposes the counter and Prev/Next (round-2 E5), and index/size/
    // neighbours are always read from the same coherent value.
    val sessionSnapshot by EditorSession.snapshotFlow.collectAsStateWithLifecycle()
    val queueIndex = sessionSnapshot.index
    val queueSize = sessionSnapshot.size
    val prevId = sessionSnapshot.prevId
    val nextId = sessionSnapshot.nextId

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.isNew) R.string.new_question_title else R.string.edit_question_title
                        )
                    )
                },
                navigationIcon = {
                    IconButton(onClick = requestLeave) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (queueIndex in 0 until queueSize) {
                        Text(
                            stringResource(R.string.editor_queue_position, queueIndex + 1, queueSize),
                            style = MaterialTheme.typography.labelMedium,
                            // The counter changes asynchronously when Prev/Next
                            // advances the queue; speak the new position.
                            // See https://developer.android.com/reference/kotlin/androidx/compose/ui/semantics/LiveRegionMode
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        // Navigation is never gated on the form's validity:
                        // moveToQuestion only blocks dirty-and-invalid edits,
                        // so a loaded edge-case question can always be left.
                        TextButton(
                            onClick = {
                                prevId?.let {
                                    viewModel.moveToQuestion(it) { saved ->
                                        if (saved) sendMessage(
                                            UiMessage(savedText, UiMessageTone.Success)
                                        )
                                    }
                                }
                            },
                            enabled = prevId != null && !state.busy
                        ) {
                            Text(stringResource(R.string.prev))
                        }
                        TextButton(
                            onClick = {
                                nextId?.let {
                                    viewModel.moveToQuestion(it) { saved ->
                                        if (saved) sendMessage(
                                            UiMessage(savedText, UiMessageTone.Success)
                                        )
                                    }
                                }
                            },
                            enabled = nextId != null && !state.busy
                        ) {
                            Text(stringResource(R.string.next))
                        }
                    }
                }
            )
        }
    ) { padding ->
        val showLoading = com.mcqapp.util.rememberDelayedVisibility(state.loading)
        if (showLoading) {
            Text(
                stringResource(R.string.loading),
                modifier = Modifier
                    .padding(padding)
                    .padding(16.dp)
            )
            return@Scaffold
        }
        if (state.loading) {
            Spacer(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            )
            return@Scaffold
        }
        // The initial load failed: say so instead of an eternal spinner or a
        // silently empty form (consolidated_bugs.md J5).
        state.loadError?.let { error ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            if (state.categories.isNotEmpty()) {
                CategoryDropdown(
                    categories = state.categories,
                    selectedId = state.categoryId,
                    onSelect = { viewModel.updateCategory(it) }
                )
                Spacer(Modifier.height(8.dp))
            }
            // A question can only join a passage of its own category: a
            // group has to occur together, and its members share the
            // passage's category. The list follows the chosen category, and
            // changing category drops an assignment that no longer fits.
            // Memoized: the editor recomposes on every keystroke and this
            // walked every passage in the paper each time.
            val categoryPassages = remember(state.passages, state.categoryId) {
                state.passages.filter { it.categoryId == state.categoryId }
            }
            // The picker shows whenever the category has passages OR the
            // question is already assigned: a member pointing at another
            // category's passage (the stray state the group rules heal) used
            // to render "No passage" with no unassign action at all
            // (consolidated_bugs.md C7). An import-source edit is the exception:
            // it carries a passage id in its DTO but has no passage list, so the
            // picker would show "No passage" for a set id whose only action
            // clears membership. Hide it; the DTO id stays untouched (M3).
            // Also shown when a category is selected so a new passage can be
            // created from the picker (G26).
            val passagePickerVisible =
                (categoryPassages.isNotEmpty() || state.passageId != null || state.categoryId.isNotBlank()) &&
                    (!viewModel.editingFromImport || state.passages.isNotEmpty())
            if (passagePickerVisible) {
                PassageDropdown(
                    passages = state.passages,
                    assignable = categoryPassages,
                    selectedId = state.passageId,
                    canCreateNew = state.categoryId.isNotBlank(),
                    onCreateNew = { viewModel.createPassageAndSelect(it) },
                    onSelect = { viewModel.updatePassage(it) }
                )
                Spacer(Modifier.height(8.dp))
            }

            Text(stringResource(R.string.question), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            BlockListEditor(
                elements = state.elements,
                blockIds = state.blockIds,
                owner = state.questionId.ifBlank { "new" },
                onAddBlock = viewModel::addBlock,
                onUpdateBlock = viewModel::updateBlock,
                // Identity-addressed: the once-installed MathLive bridge must
                // never write through a positional index (review-reports/08 H5).
                onUpdateMath = { blockId, mml -> viewModel.updateMathBody(blockId, mml) },
                onRemoveBlock = viewModel::removeBlock,
                onMoveUp = viewModel::moveBlockUp,
                onMoveDown = viewModel::moveBlockDown,
                onUpdateCell = viewModel::updateTableCell,
                onAddRow = viewModel::addTableRow,
                onRemoveRow = viewModel::removeTableRow,
                onAddColumn = viewModel::addTableColumn,
                onRemoveColumn = viewModel::removeTableColumn,
                onUpdateCellText = viewModel::updateTableCellEditor,
                onSetCellPart = viewModel::setTableCellPart,
                onRemoveCellPart = viewModel::removeTableCellPart,
                onPickCellImage = pickCellImage,
                onPickImage = { blockId -> pickBlockImage(ImageTarget.Body(blockId)) },
                onChemDiagram = { key, png -> viewModel.updateChemDiagram(key, png) }
            )
            Spacer(Modifier.height(8.dp))

            // No blank image field any more: images are added as Image blocks
            // from the block menu, like text, tables and formulas. A legacy
            // question that already has one still shows it, with a way to
            // remove it rather than silently dropping it on save.
            if (state.image.isNotBlank()) {
                LegacyImageRow(
                    image = state.image,
                    label = stringResource(R.string.question_image),
                    onRemove = { viewModel.updateImage("") }
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.preview), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            // The preview shows the card as the learner studies it. A
            // flashcard has two sides, so its back (the explanation) is
            // previewed under a divider instead of being invisible until study
            // time.
            Card(modifier = Modifier.fillMaxWidth().testTag("editor-preview")) {
                Column(modifier = Modifier.padding(12.dp)) {
                    ContentElements(
                        state.elements,
                        // The preview is the table's only live page now: it
                        // keys each cell structure by its stable block id and
                        // row/column, so a captured PNG lands in that exact
                        // marker.
                        cellBlockIds = state.blockIds,
                        onChemDiagram = { key, png -> viewModel.updateChemDiagram(key, png) }
                    )
                    if (state.cardType == EditorCardType.FLASHCARD) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Text(
                            stringResource(R.string.r2_editor_flashcard_back),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        ContentElements(
                            state.explanationElements,
                            cellBlockIds = state.explanationBlockIds,
                            onChemDiagram = { key, png -> viewModel.updateChemDiagram(key, png) }
                        )
                        if (state.explanationImage.isNotBlank()) {
                            QuestionImage(src = state.explanationImage)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            // A flashcard and a question are two shapes of the same row: the
            // type is picked here, above the options it governs.
            Text(
                stringResource(R.string.r2_editor_card_type),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            // A FlowRow, not a Row: at the largest font scale (1.3) the two
            // labels no longer fit side by side, and a Row would clip the
            // second chip. Wrapping keeps both reachable and keeps the type
            // picker's order (question, then card).
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.cardType == EditorCardType.MULTIPLE_CHOICE,
                    onClick = { requestCardType(EditorCardType.MULTIPLE_CHOICE) },
                    label = { Text(stringResource(R.string.r2_editor_card_type_multiple_choice)) },
                    modifier = Modifier.testTag("card-type-multiple-choice")
                )
                FilterChip(
                    selected = state.cardType == EditorCardType.FLASHCARD,
                    onClick = { requestCardType(EditorCardType.FLASHCARD) },
                    label = { Text(stringResource(R.string.r2_editor_card_type_flashcard)) },
                    modifier = Modifier.testTag("card-type-flashcard")
                )
            }

            // A flashcard has no options, no answer key and so neither the
            // "tick the correct answer" prompt nor the missing-key warning.
            if (state.cardType == EditorCardType.MULTIPLE_CHOICE) {
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.options), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(R.string.tick_the_correct_answer_s),
                    style = MaterialTheme.typography.labelSmall
                )
                Spacer(Modifier.height(4.dp))

                state.options.forEachIndexed { optionPosition, option ->
                    OptionEditorRow(
                        option = option,
                        position = optionPosition,
                        owner = "${state.questionId}|${option.id}",
                        onAddBlock = { viewModel.addOptionBlock(option.id, it) },
                        onUpdateBlock = { index, element ->
                            viewModel.updateOptionBlock(option.id, index, element)
                        },
                        onUpdateMath = { blockId, mml ->
                            viewModel.updateMathOption(option.id, blockId, mml)
                        },
                        onRemoveBlock = { viewModel.removeOptionBlock(option.id, it) },
                        onMoveBlockUp = { viewModel.moveOptionBlockUp(option.id, it) },
                        onMoveBlockDown = { viewModel.moveOptionBlockDown(option.id, it) },
                        onPickBlockImage = { blockId ->
                            pickBlockImage(ImageTarget.Option(option.id, blockId))
                        },
                        onChemDiagram = { key, png -> viewModel.updateChemDiagram(key, png) },
                        onImageChange = { viewModel.updateOptionImage(option.id, it) },
                        onToggleCorrect = { viewModel.toggleCorrect(option.id) },
                        onMoveUp = { viewModel.moveOptionUp(option.id) },
                        onMoveDown = { viewModel.moveOptionDown(option.id) },
                        onRemove = { viewModel.removeOption(option.id) },
                        canRemove = state.options.size > 2,
                        canMoveUp = optionPosition > 0,
                        canMoveDown = optionPosition < state.options.lastIndex,
                        onUpdateCell = { index, row, col, value ->
                            viewModel.updateOptionTableCell(option.id, index, row, col, value)
                        },
                        onAddRow = { viewModel.addOptionTableRow(option.id, it) },
                        onRemoveRow = { index, row ->
                            viewModel.removeOptionTableRow(option.id, index, row)
                        },
                        onAddColumn = { viewModel.addOptionTableColumn(option.id, it) },
                        onRemoveColumn = { index, col ->
                            viewModel.removeOptionTableColumn(option.id, index, col)
                        },
                        onUpdateCellText = viewModel::updateTableCellEditor,
                        onSetCellPart = viewModel::setTableCellPart,
                        onRemoveCellPart = viewModel::removeTableCellPart,
                        onPickCellImage = pickCellImage
                    )
                    Spacer(Modifier.height(8.dp))
                }

                OutlinedButton(onClick = viewModel::addOption) {
                    Text(stringResource(R.string.add_option))
                }
            }

            Spacer(Modifier.height(16.dp))
            DifficultyDropdown(
                difficulty = state.difficulty,
                onSelect = viewModel::updateDifficulty
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.marks,
                onValueChange = viewModel::updateMarks,
                label = { Text(stringResource(R.string.marks_default_1)) },
                singleLine = true,
                // An invalid entry is reported here and blocks Save instead of
                // being stored as 1 behind the user's back (M-08).
                isError = !state.marksValid,
                supportingText = if (!state.marksValid) {
                    { Text(stringResource(R.string.marks_invalid)) }
                } else null,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            // A flashcard's explanation *is* the card's back, so the section is
            // named for what the learner will actually see.
            Text(
                stringResource(
                    if (state.cardType == EditorCardType.FLASHCARD) {
                        R.string.r2_editor_flashcard_back
                    } else {
                        R.string.explanation
                    }
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            // Explanation tables are editable too, on the same grid the
            // question body uses (question_editor_audit.md L-01).
            BlockListEditor(
                elements = state.explanationElements,
                blockIds = state.explanationBlockIds,
                owner = "${state.questionId}|explanation",
                onAddBlock = viewModel::addExplanationBlock,
                onUpdateBlock = viewModel::updateExplanationBlock,
                onUpdateMath = { blockId, mml -> viewModel.updateMathExplanation(blockId, mml) },
                onRemoveBlock = viewModel::removeExplanationBlock,
                onMoveUp = viewModel::moveExplanationBlockUp,
                onMoveDown = viewModel::moveExplanationBlockDown,
                onUpdateCell = viewModel::updateExplanationTableCell,
                onAddRow = viewModel::addExplanationTableRow,
                onRemoveRow = viewModel::removeExplanationTableRow,
                onAddColumn = viewModel::addExplanationTableColumn,
                onRemoveColumn = viewModel::removeExplanationTableColumn,
                onUpdateCellText = viewModel::updateTableCellEditor,
                onSetCellPart = viewModel::setTableCellPart,
                onRemoveCellPart = viewModel::removeTableCellPart,
                onPickCellImage = pickCellImage,
                onPickImage = { blockId -> pickBlockImage(ImageTarget.Explanation(blockId)) },
                onChemDiagram = { key, png -> viewModel.updateChemDiagram(key, png) },
                // A flashcard's back is already drawn in the question preview
                // above; a regular explanation has no other preview, so its
                // table draws one here and can capture a cell structure.
                richCellPreview = state.cardType != EditorCardType.FLASHCARD
            )
            Spacer(Modifier.height(8.dp))
            if (state.explanationImage.isNotBlank()) {
                LegacyImageRow(
                    image = state.explanationImage,
                    // A card's picture is its answer; Study and Browse already
                    // call it that, so the editor must not say "Explanation".
                    label = stringResource(explanationImageLabelRes(state.cardType)),
                    onRemove = { viewModel.updateExplanationImage("") }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.tags_comma_separated), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            // Phase-3 tag chips: the comma string stays the state, but adding
            // and removing one label at a time keeps the editor's intent
            // explicit; the same list is what the Tag test filters on.
            // A typed tag survives rotation (question_editor_audit.md L-02),
            // but it belongs to the question on screen. Keying it by the
            // question id resets it on Prev/Next: a half-typed tag on A must
            // never appear on B, while rotating on A keeps A's draft.
            var newTag by rememberSaveable(state.questionId) { mutableStateOf("") }
            // Suggestions are never saved: they are derived from the draft and
            // the paper's catalogue, both of which are re-read after rotation.
            var suggestedTags by remember(state.questionId) {
                mutableStateOf<List<TagCount>>(emptyList())
            }
            var suggestionsExpanded by remember(state.questionId) { mutableStateOf(false) }
            // The draft whose matches were loaded. Auto-expand is keyed to this
            // query, not to every published list: a repeat publish for a query
            // already shown stays collapsed, so a completed read cannot undo
            // a dismissal.
            var suggestionQuery by remember(state.questionId) { mutableStateOf("") }
            var tagCatalogue by remember(paperId) { mutableStateOf<List<TagCount>?>(null) }
            // Keyed by the draft and paper: a newer keystroke cancels the old
            // wait/read, so only the latest query can publish suggestions. The
            // whole-paper catalogue is read once and off Main; typing never
            // triggers a database call per character.
            LaunchedEffect(newTag, paperId) {
                delay(TAG_SUGGEST_DEBOUNCE_MS)
                if (newTag.isBlank()) {
                    suggestedTags = emptyList()
                    suggestionQuery = ""
                    suggestionsExpanded = false
                    return@LaunchedEffect
                }
                val catalogue = tagCatalogue ?: withContext(Dispatchers.IO) {
                    repository.tagCountsForStudyScope(paperId, emptyList())
                }.also { tagCatalogue = it }
                val matches = tagSuggestions(catalogue, newTag)
                val queryChanged = suggestionQuery != newTag
                suggestedTags = matches
                suggestionQuery = newTag
                if (queryChanged) suggestionsExpanded = matches.isNotEmpty()
            }
            val tagLabels = remember(state.tags) {
                com.mcqapp.domain.TagNormalizer.fromCsv(state.tags)
            }
            if (tagLabels.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tagLabels.forEach { label ->
                        InputChip(
                            selected = false,
                            onClick = { viewModel.removeTag(label.tag) },
                            label = { Text(label.tag) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove_tag, label.tag)) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            val onAddTag: () -> Unit = { viewModel.addTag(newTag); newTag = "" }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                TagSuggestField(
                    value = newTag,
                    suggestions = suggestedTags,
                    expanded = suggestionsExpanded,
                    onValueChange = {
                        newTag = it
                        // Never show the previous query's matches for a new
                        // draft, and never replace what the learner typed.
                        suggestedTags = emptyList()
                        suggestionsExpanded = false
                    },
                    onExpandedChange = { suggestionsExpanded = it },
                    onPick = { picked ->
                        // Picking a suggestion goes through the same identity
                        // rule as typing: a folded duplicate is a no-op.
                        viewModel.addTag(picked.tag)
                        newTag = ""
                        // Clear the matches with the draft: leaving them
                        // behind lets a menu-anchor tap reopen the picked tag
                        // while the blank draft's debounce is still pending.
                        suggestedTags = emptyList()
                        suggestionQuery = ""
                        suggestionsExpanded = false
                    },
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onAddTag,
                    enabled = newTag.trim().isNotEmpty()
                ) {
                    Text(stringResource(R.string.add_tag_button))
                }
            }

            // A picked image that could not be read writes nothing and says
            // so (question_editor_audit.md M-06, M-12).
            state.imageError?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            // A failed move keeps the current draft on screen and says why
            // (question_editor_audit.md M-07).
            state.moveError?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            // A failed save/delete is reported here instead of crashing
            // (consolidated_bugs.md J7).
            state.saveError?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            // The import path flags exactly this state in its warnings; the
            // editor used to save it silently (consolidated_bugs.md J9). A
            // flashcard has no answer key to be missing.
            if (state.cardType == EditorCardType.MULTIPLE_CHOICE &&
                state.options.isNotEmpty() &&
                state.options.none { it.isCorrect }
            ) {
                Text(
                    stringResource(R.string.no_correct_answer_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            // A disabled Save says what is missing, instead of leaving the
            // learner to guess (question_editor_audit.md M-12). The marks and
            // empty-option cases have their own field-level errors.
            val blockedHintRes = saveBlockedHintRes(state)
            val saveBlockedHint = blockedHintRes?.let { stringResource(it) }
            // An in-flight operation used to look like an unresponsive
            // screen: Back and the action buttons simply did nothing.
            val operationLabel = when (state.operation) {
                EditorOperation.SAVING -> stringResource(R.string.saving)
                EditorOperation.DELETING -> stringResource(R.string.deleting)
                EditorOperation.MOVING -> stringResource(R.string.moving_progress)
                EditorOperation.IDLE -> null
            }
            operationLabel?.let { label ->
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            saveBlockedHint?.let { hint ->
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Disclose the schedule restart next to Save, before the tap —
            // never as a blocking dialog. The note follows the content
            // fingerprint, so an explanation/metadata-only edit stays quiet.
            if (state.willResetSchedule) {
                Text(
                    stringResource(R.string.editor_save_resets_schedule_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { viewModel.save { navController.popBackStack() } },
                    modifier = Modifier.weight(1f),
                    enabled = canProceed && !state.busy
                ) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Spacer(Modifier.padding(2.dp))
                    Text(stringResource(R.string.save))
                }
                // Delete edits a stored row: it never rendered for a new
                // question, and now it also hides on an import preview, where
                // it used to delete the stored row the preview came from
                // (consolidated_bugs.md J2).
                if (!state.isNew && !viewModel.editingFromImport) {
                    OutlinedButton(enabled = !state.busy, onClick = {
                        showDeleteDialog = true
                    }) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_question)
                        )
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            title = { Text(stringResource(R.string.unsaved_changes_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.unsaved_changes_message))
                    // Saving an invalid draft is impossible, so the dialog
                    // says so instead of closing on a no-op save that looked
                    // like a success (M-08, M-12).
                    if (!canProceed) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.unsaved_changes_invalid))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canProceed,
                    onClick = {
                        showLeaveDialog = false
                        // onDone runs only after the write succeeds, so a
                        // failed save leaves the editor (and the draft) in
                        // place.
                        viewModel.save { navController.popBackStack() }
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showLeaveDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                    TextButton(onClick = dropUnlessResumed(navOwner) {
                        showLeaveDialog = false
                        navController.popBackStack()
                    }) {
                        Text(stringResource(R.string.discard))
                    }
                }
            }
        )
    }

    if (showCardTypeDialog) {
        // Clearing typed options is destructive and irreversible (no undo in
        // the editor), so the switch is confirmed first.
        AlertDialog(
            onDismissRequest = { showCardTypeDialog = false },
            title = { Text(stringResource(R.string.r2_editor_switch_to_flashcard_title)) },
            text = { Text(stringResource(R.string.r2_editor_switch_to_flashcard_message)) },
            confirmButton = {
                TextButton(onClick = {
                    showCardTypeDialog = false
                    viewModel.setCardType(EditorCardType.FLASHCARD)
                }) {
                    Text(stringResource(R.string.r2_editor_switch_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCardTypeDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showDeleteDialog) {
        // Editor-only confirmation: the repository transaction also removes
        // this question's schedules, history, statistics and bookmark
        // (question_editor_audit.md M-14).
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_question_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.delete_question_confirm,
                        state.text.trim().take(80).ifBlank {
                            stringResource(R.string.delete_question_fallback_name)
                        }
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete { navController.popBackStack() }
                }) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun OptionEditorRow(
    option: OptionEditorState,
    /** This option's position, shown as A/B/C rather than its internal id. */
    position: Int,
    /** Identifies this option's block list across questions. */
    owner: String,
    onAddBlock: (EditorBlockType) -> Unit,
    onUpdateBlock: (index: Int, element: ContentElement) -> Unit,
    onUpdateMath: (blockId: String, mml: String) -> Unit,
    onRemoveBlock: (index: Int) -> Unit,
    onMoveBlockUp: (index: Int) -> Unit,
    onMoveBlockDown: (index: Int) -> Unit,
    onPickBlockImage: (blockId: String) -> Unit,
    /** `"<blockId>@<smiles>"` from the chem preview, not a bare block id. */
    onChemDiagram: (chemKey: String, pngDataUri: String) -> Unit,
    onImageChange: (String) -> Unit,
    onToggleCorrect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    canRemove: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUpdateCell: (index: Int, row: Int, col: Int, value: String) -> Unit,
    onAddRow: (index: Int) -> Unit,
    onRemoveRow: (index: Int, row: Int) -> Unit,
    onAddColumn: (index: Int) -> Unit,
    onRemoveColumn: (index: Int, col: Int) -> Unit,
    onUpdateCellText: (blockId: String, row: Int, col: Int, text: String) -> Unit,
    onSetCellPart: (
        blockId: String,
        row: Int,
        col: Int,
        partIndex: Int?,
        part: com.mcqapp.util.CellEditPart
    ) -> Unit,
    onRemoveCellPart: (blockId: String, row: Int, col: Int, partIndex: Int) -> Unit,
    onPickCellImage: (blockId: String, row: Int, col: Int, replacePart: Int?) -> Unit
) {
    // Imported option ids can be arbitrary strings, so the label is the
    // position (A, B, C…); the id stays internal for answer-key references
    // (question_editor_audit.md L-03).
    val label = optionOrdinalLabel(position)
    val toggleCorrectLabel = stringResource(R.string.toggle_correct_named, label)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = option.isCorrect,
                onCheckedChange = { onToggleCorrect() },
                modifier = Modifier.semantics {
                    contentDescription = toggleCorrectLabel
                }
            )
            Text(
                stringResource(R.string.option_label, label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = stringResource(R.string.move_option_up_named, label)
                )
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                Icon(
                    Icons.Default.ArrowDownward,
                    contentDescription = stringResource(R.string.move_option_down_named, label)
                )
            }
            if (canRemove) {
                IconButton(onClick = onRemove) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.remove_option_named, label)
                    )
                }
            }
        }
        BlockListEditor(
            elements = option.elements,
            blockIds = option.blockIds,
            owner = owner,
            onAddBlock = onAddBlock,
            onUpdateBlock = onUpdateBlock,
            onUpdateMath = onUpdateMath,
            onRemoveBlock = onRemoveBlock,
            onMoveUp = onMoveBlockUp,
            onMoveDown = onMoveBlockDown,
            // Option tables are editable, like the body's (L-01).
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
            onChemDiagram = onChemDiagram,
            // An option has no whole-question preview of its own, so this
            // table's structures need a local page to capture their PNG.
            richCellPreview = true
        )
        // As with the question image, no blank field: an option image is added
        // as an Image block. A pre-existing one stays visible and removable.
        if (option.image.isNotBlank()) {
            LegacyImageRow(
                image = option.image,
                label = stringResource(R.string.option_image),
                onRemove = { onImageChange("") },
                modifier = Modifier.padding(start = 48.dp),
            )
        }
    }
}

/**
 * A question/option/explanation image that already exists on the record.
 *
 * Only shown when there is something to show, so the editor no longer presents
 * three empty image fields; the way to add an image is an Image block.
 */
@Composable
private fun LegacyImageRow(
    image: String,
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(top = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onRemove) {
                Text(stringResource(R.string.remove))
            }
        }
        QuestionImage(src = image)
    }
}

/**
 * The free-text "add a tag" field with its catalogue dropdown. The field
 * keeps its `new-tag-field` test tag and its plain editable value: a
 * suggestion is only ever applied when the learner picks it. The menu item's
 * text and content description both carry the tag name and its count, so a
 * screen reader hears what picking the row will do.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagSuggestField(
    value: String,
    suggestions: List<TagCount>,
    expanded: Boolean,
    onValueChange: (String) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onPick: (TagCount) -> Unit,
    modifier: Modifier = Modifier
) {
    val showMenu = expanded && suggestions.isNotEmpty()
    ExposedDropdownMenuBox(
        expanded = showMenu,
        onExpandedChange = { onExpandedChange(it && suggestions.isNotEmpty()) },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(R.string.add_tag)) },
            singleLine = true,
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(
                    expanded = showMenu,
                    // TalkBack can open the menu from the icon without typing.
                    // https://developer.android.com/reference/kotlin/androidx/compose/material3/ExposedDropdownMenuBox.composable
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.SecondaryEditable)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable)
                .testTag("new-tag-field")
        )
        ExposedDropdownMenu(
            modifier = Modifier.testTag("tag-suggestions-menu"),
            expanded = showMenu,
            onDismissRequest = { onExpandedChange(false) }
        ) {
            suggestions.forEach { suggestion ->
                val spoken = stringResource(
                    R.string.tag_suggest_announcement,
                    suggestion.tag,
                    suggestion.count
                )
                DropdownMenuItem(
                    text = {
                        Text(stringResource(R.string.name_count_line, suggestion.tag, suggestion.count))
                    },
                    onClick = { onPick(suggestion) },
                    modifier = Modifier
                        .testTag("tag-suggestion-${suggestion.tagFolded}")
                        .semantics { contentDescription = spoken }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    categories: List<CategoryNode>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    val flat = flattenCategories(categories)
    var expanded by remember { mutableStateOf(false) }
    val selectedTitle = flat.firstOrNull { it.id == selectedId }?.title
        ?: stringResource(R.string.select_category)

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedTitle,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.category)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            flat.forEach { node ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.label).repeat(node.depth) + node.title) },
                    onClick = {
                        onSelect(node.id)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * Assign/unassign the question to a passage. "None" clears membership; the
 * resulting hash change resets that question's study card (D6), which the
 * label states plainly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PassageDropdown(
    /** All of the paper's passages, for resolving an out-of-category title. */
    passages: List<com.mcqapp.domain.Passage>,
    /** The menu's choices: this category's passages. */
    assignable: List<com.mcqapp.domain.Passage>,
    selectedId: String?,
    canCreateNew: Boolean = false,
    onCreateNew: (String) -> Unit = {},
    onSelect: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    val selectedTitle = when (selectedId) {
        null, "" -> stringResource(R.string.no_passage)
        else -> passages.firstOrNull { it.id == selectedId }?.title
            ?: stringResource(R.string.no_passage)
    }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedTitle,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.assign_to_passage)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.remove_from_passage)) },
                onClick = {
                    onSelect(null)
                    expanded = false
                }
            )
            if (canCreateNew) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.new_passage_ellipsis)) },
                    onClick = {
                        expanded = false
                        newTitle = ""
                        showCreateDialog = true
                    },
                    modifier = Modifier.testTag("editor-new-passage")
                )
            }
            assignable.forEach { passage ->
                DropdownMenuItem(
                    text = { Text(passage.title.ifBlank { stringResource(R.string.passage) }) },
                    onClick = {
                        onSelect(passage.id)
                        expanded = false
                    }
                )
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.new_passage)) },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text(stringResource(R.string.passage_title)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor-new-passage-title")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreateNew(newTitle)
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("editor-new-passage-confirm")
                ) { Text(stringResource(R.string.add_tag_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DifficultyDropdown(
    difficulty: Difficulty,
    onSelect: (Difficulty) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = stringResource(difficulty.labelRes),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.difficulty)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Difficulty.entries.forEach { d ->
                DropdownMenuItem(
                    text = { Text(stringResource(d.labelRes)) },
                    onClick = {
                        onSelect(d)
                        expanded = false
                    }
                )
            }
        }
    }
}

private fun flattenCategories(
    nodes: List<CategoryNode>,
    depth: Int = 0
): List<FlatCategory> =
    nodes.flatMap { node ->
        listOf(FlatCategory(node.id, node.title, depth)) +
            flattenCategories(node.children, depth + 1)
    }

private data class FlatCategory(val id: String, val title: String, val depth: Int)

/**
 * Ordinal label for the option at [position]: A…Z, then AA… (bijective
 * base-26), matching the ids the ViewModel mints without exposing them.
 * The ViewModel reuses this with [lower] = true for its lowercase option ids.
 */
internal fun optionOrdinalLabel(position: Int, lower: Boolean = false): String {
    var n = position.coerceAtLeast(0)
    val sb = StringBuilder()
    val base = if (lower) 'a' else 'A'
    do {
        sb.append(base + n % 26)
        n = n / 26 - 1
    } while (n >= 0)
    return sb.reverse().toString()
}
