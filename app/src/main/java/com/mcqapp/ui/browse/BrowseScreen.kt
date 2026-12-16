package com.mcqapp.ui.browse

import android.content.ActivityNotFoundException
import android.content.Intent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowDown
import androidx.compose.material.icons.filled.KeyboardDoubleArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.mcqapp.ui.theme.verdictColors
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.mcqapp.data.local.TagCount
import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.repository.clampMoveTarget
import com.mcqapp.data.repository.reachableMoveRange
import com.mcqapp.domain.CategorySelection
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Question
import com.mcqapp.domain.isFlashcard
import com.mcqapp.ui.BrowseViewModelFactory
import com.mcqapp.ui.common.LocalUiMessageSender
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.common.MatchInFilterChips
import com.mcqapp.ui.common.MatchKindPill
import com.mcqapp.ui.common.UiMessage
import com.mcqapp.ui.common.UiMessageTone
import com.mcqapp.util.ContentElements
import com.mcqapp.util.parseNonNegativeDecimal
import com.mcqapp.util.QuestionImage
import com.mcqapp.R

/**
 * Stable identity for a duplicate group's keeper choice. `contentHash` is NOT
 * unique: `groupDuplicates` confirms candidates with an element-level
 * fingerprint after the hash has narrowed them, so two unrelated groups can
 * share one stale hash. Keying the keepers by hash made picking a keeper in one
 * group silently change the keeper of every other group with that hash.
 */
internal fun duplicateGroupKeeperKey(questionIds: Collection<String>): String =
    questionIds.sorted().joinToString("\u0000")

/**
 * Short name for one duplicate candidate, used on its keeper chip's content
 * description and in the merge action. A blank preview must fall back to the
 * id, otherwise every unloaded candidate reads as the same empty label.
 */
internal fun duplicateCandidatePreview(preview: String?, id: String): String {
    val text = preview?.takeUnless { it.isNullOrBlank() }?.trim() ?: id
    return if (text.length > 24) text.take(23) + "…" else text
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowseScreen(
    repository: McqRepository,
    paperId: String,
    focusQuestionId: String = "",
    initialCategoryIds: List<String> = emptyList(),
    /** Folded tag from a deep link; blank keeps today's unfiltered list. */
    initialTagFolded: String = "",
    /** Multiple folded tags from deep link/navigation. */
    initialTagFoldeds: List<String> = emptyList(),
    /** OR/AND for multi-tag deep link. */
    initialTagMatchMode: String = "OR",
    navController: NavController,
    viewModel: BrowseViewModel = viewModel(
        key = "browse-$paperId-${initialCategoryIds.joinToString(",")}-${(listOf(initialTagFolded)+initialTagFoldeds).joinToString(",")}-$initialTagMatchMode",
        factory = BrowseViewModelFactory(
            androidx.compose.ui.platform.LocalContext.current.applicationContext as android.app.Application,
            paperId,
            initialCategoryIds,
            initialTagFolded,
            initialTagFoldeds,
            if (initialTagMatchMode.equals("AND", ignoreCase = true)) TagMatchMode.AND else TagMatchMode.OR
        )
    )
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val allPapers by viewModel.papers.collectAsStateWithLifecycle()
    // Collected here (not inside the Scaffold content) so the process-death
    // restore effect below can read and overwrite it before the list composes.
    val filterState by viewModel.filterState.collectAsStateWithLifecycle()
    // rememberSaveable: a config change used to discard a multi-select, and
    // process death with the picker up made export silently no-op
    // (consolidated_bugs.md F10). Sets and enums are Serializable.
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedIds by rememberSaveable { mutableStateOf(setOf<String>()) }
    // One confirmation for DELETE, shared by the row action (one id) and the
    // bulk action (many). Null = no dialog. Saveable so a rotation while the
    // dialog is up does not silently drop the choice (B1).
    var pendingDeleteIds by rememberSaveable { mutableStateOf<Set<String>?>(null) }
    var showMoveDialog by remember { mutableStateOf(false) }
    // Saveable: a rotation mid-render must not close the dialog while the VM
    // keeps rendering in its own scope (B3).
    var showExportDialog by rememberSaveable { mutableStateOf(false) }
    // The id set is captured at pick time: CreateDocument hands back a Uri
    // later, by which point selection mode may already be over.
    var exportIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var exportFormat by rememberSaveable {
        mutableStateOf(com.mcqapp.data.export.ExportFormat.JSON_INLINE)
    }
    // Saved filter chips, restored into the VM on process death (B7). Null
    // means "nothing saved yet", so the route-seeded category filter wins.
    var savedFilters by rememberSaveable { mutableStateOf<BrowseFilterSnapshot?>(null) }
    // Plain remember, NOT saveable: this is a per-composition one-shot guard.
    // Saving it made a process-death recreation skip the restore and then let
    // the sync effect overwrite the saved chips with the fresh VM's defaults.
    var filtersRestored by remember { mutableStateOf(false) }
    val isSharing by viewModel.isSharing.collectAsStateWithLifecycle()
    val platformContext = androidx.compose.ui.platform.LocalContext.current
    // LocalResources (not LocalContext.current) keeps the chooser title
    // configuration-aware: LocalContext.getString() is not re-read when the
    // Configuration changes (LocalContextGetResourceValueCall).
    val platformResources = LocalResources.current
    val sendMessage = LocalUiMessageSender.current
    // Resolved in composition so the action callbacks stay plain lambdas.
    val shareNoAppText = stringResource(R.string.share_no_app)
    val selectedLabel = stringResource(R.string.r2_browse_selected)
    // Count label resolved here (not inside exportTitle) so the plain callback
    // stays non-composable; it recomposes when the captured id set changes.
    val exportCountText = pluralStringResource(
        R.plurals.r2_browse_question_count, exportIds.size, exportIds.size
    )
    val moveCollisionToast = stringResource(R.string.r2_browse_move_collision_toast)
    val undoLabel = stringResource(R.string.undo)
    // Resolved in composition: the snackbar lambdas below are not @Composable.
    val bookmarkAddedText = stringResource(R.string.browse_bulk_bookmark)
    val assignText = stringResource(R.string.browse_bulk_assign_passage)
    val unassignText = stringResource(R.string.browse_bulk_unassign_passage)
    val mergeText = stringResource(R.string.duplicates_merge_history)
    val deleteOthersText = stringResource(R.string.duplicates_delete_others)
    val deletedOneText = stringResource(R.string.browse_single_deleted)
    // Where a one-tap Add lands. A single selected category filter wins;
    // "all categories" or a multi-category filter falls back to the paper's
    // first category, the same default the Library uses for a new paper.
    val addQuestionCategoryId = remember(filterState.categoryFilterIds, state.paper) {
        val selected = filterState.categoryFilterIds
        if (selected.size == 1) selected.first()
        else state.paper?.categories?.firstOrNull()?.id.orEmpty()
    }

    val error by viewModel.error.collectAsStateWithLifecycle()
    val moveAffectedCount by viewModel.moveAffectedCount.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsStateWithLifecycle()
    val exportProgress by viewModel.exportProgress.collectAsStateWithLifecycle()
    val isExporting by viewModel.isExporting.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val duplicatesLoading by viewModel.duplicatesLoading.collectAsStateWithLifecycle()
    val duplicatePreviews by viewModel.duplicatePreviews.collectAsStateWithLifecycle()
    val allPassages by viewModel.allPassages.collectAsStateWithLifecycle()
    val bulkRunning by viewModel.bulkBookmarkRunning.collectAsStateWithLifecycle()
    val bulkSummary by viewModel.bulkSummary.collectAsStateWithLifecycle()

    // Range selection: the first tap in range mode sets the anchor, the next
    // selects everything between them (a file-manager gesture, no modifier key
    // needed on a phone). Invert works over the visible window.
    var rangeAnchor by rememberSaveable { mutableStateOf<String?>(null) }
    var rangeMode by rememberSaveable { mutableStateOf(false) }
    var showAssignDialog by remember { mutableStateOf(false) }
    var showDuplicatesDialog by remember { mutableStateOf(false) }
    var unassignMode by remember { mutableStateOf(false) }
    var movePositionId by remember { mutableStateOf<String?>(null) }
    var positionText by remember { mutableStateOf("") }
    var duplicateKeepers by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var resetCards by remember { mutableStateOf<List<com.mcqapp.data.repository.ResetCard>>(emptyList()) }

    // Shared by the export dialog's own finish and the one-shot share-result
    // collector, so closing on success is always done in one place (B3).
    // The app's one feedback channel (snackbar + announcement). The plurals are
    // resolved through the configuration-aware Resources so this callback stays
    // a plain function, exactly as the bulk-delete message above does.
    fun onBulkDone(changed: Int, cleared: Boolean) {
        if (changed <= 0) return
        val text = platformResources.getQuantityString(
            if (cleared) R.plurals.bookmarks_removed_count
            else R.plurals.search_bookmarked_count,
            changed, changed
        )
        if (!cleared) {
            sendMessage(UiMessage(text, UiMessageTone.Success))
        } else {
            // The removal half of the pair keeps an Undo, the same affordance
            // Browse's row delete and the Bookmarks screen's bulk removal use.
            sendMessage(
                UiMessage(
                    text,
                    UiMessageTone.Info,
                    actionLabel = undoLabel,
                    onAction = { viewModel.undoClearAllBookmarks() }
                )
            )
        }
    }

    fun finishSelectionExport() {
        showExportDialog = false
        selectionMode = false
        selectedIds = emptySet()
    }

    // A rotation keeps the VM, so its filter state is current; only a process
    // death recreates it empty. Restore the saved chips once per composition,
    // then keep the snapshot in sync with the VM from then on (B7). Only fields
    // that actually differ are written: a rotation replays this effect against
    // a VM that already holds the filters, and writing equal values would
    // rebuild the pager for no reason.
    LaunchedEffect(Unit) {
        if (filtersRestored) return@LaunchedEffect
        val plan = planBrowseFilterRestore(savedFilters, filterState)
        if (plan.query != null) viewModel.updateQuery(plan.query)
        if (plan.cardFilters != null) viewModel.setCardFilters(plan.cardFilters)
        if (plan.categoryFilterIds != null) {
            viewModel.updateCategoryFilters(plan.categoryFilterIds)
        }
        // The match-in ticks are restored as a whole: the snapshot holds exactly
        // what was saved, and applying only one of the six would leave a set the
        // learner never chose.
        plan.matchFields?.let { fields ->
            viewModel.selectMatchFields(fields)
        }
        if (plan.tagFoldeds != null || plan.tagMatchMode != null) {
            viewModel.setTagFilters(
                plan.tagFoldeds ?: filterState.tagFoldeds,
                plan.tagMatchMode ?: filterState.tagMatchMode
            )
        }
        filtersRestored = true
    }
    LaunchedEffect(
        filterState.query,
        filterState.cardFilters,
        filterState.categoryFilterIds,
        filterState.matchFields,
        filterState.tagFoldeds,
        filterState.tagMatchMode
    ) {
        if (filtersRestored) savedFilters = BrowseFilterSnapshot.of(filterState)
    }

    // One-shot handoff from the VM's share render. The render runs in the VM's
    // scope, so leaving composition can no longer cancel it; we only start the
    // chooser once it is ready (B3). A replayed StateFlow (not a plain
    // SharedFlow) covers the recreation gap: an event emitted before this
    // screen exists is still seen, and consume(id) stops a second showing.
    val shareEvent by viewModel.shareEvents.latest.collectAsStateWithLifecycle()
    LaunchedEffect(shareEvent) {
        val event = shareEvent ?: return@LaunchedEffect
        finishSelectionExport()
        val intent = event.value
        if (intent != null) {
            try {
                platformContext.startActivity(
                    Intent.createChooser(
                        intent,
                        platformResources.getString(R.string.share_chooser_title)
                    )
                )
            } catch (_: ActivityNotFoundException) {
                sendMessage(UiMessage(shareNoAppText, UiMessageTone.Error))
            }
        }
        viewModel.shareEvents.consume(event.id)
    }

    fun exportTitle(): String {
        val paper = state.paper?.title ?: selectedLabel
        return "$paper $exportCountText"
    }

    fun onExportDocument(uri: android.net.Uri?) {
        val format = exportFormat
        val ids = exportIds
        if (uri != null && ids.isNotEmpty()) viewModel.exportSelection(uri, ids, exportTitle(), format)
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(com.mcqapp.data.export.ExportFormat.JSON_INLINE.mimeType)
    ) { uri: android.net.Uri? -> onExportDocument(uri) }
    val exportZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(com.mcqapp.data.export.ExportFormat.ZIP.mimeType)
    ) { uri: android.net.Uri? -> onExportDocument(uri) }
    val exportHtmlLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(com.mcqapp.data.export.ExportFormat.HTML.mimeType)
    ) { uri: android.net.Uri? -> onExportDocument(uri) }
    val exportPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(com.mcqapp.data.export.ExportFormat.PDF.mimeType)
    ) { uri: android.net.Uri? -> onExportDocument(uri) }
    val exportApkgLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(com.mcqapp.data.export.ExportFormat.APKG.mimeType)
    ) { uri: android.net.Uri? -> onExportDocument(uri) }
    val exportDocxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(com.mcqapp.data.export.ExportFormat.DOCX.mimeType)
    ) { uri: android.net.Uri? -> onExportDocument(uri) }

    fun exportSaver(format: com.mcqapp.data.export.ExportFormat) = when (format) {
        com.mcqapp.data.export.ExportFormat.JSON_INLINE -> exportJsonLauncher
        com.mcqapp.data.export.ExportFormat.ZIP -> exportZipLauncher
        com.mcqapp.data.export.ExportFormat.HTML, com.mcqapp.data.export.ExportFormat.HTML_QUIZ ->
            exportHtmlLauncher
        com.mcqapp.data.export.ExportFormat.PDF, com.mcqapp.data.export.ExportFormat.PDF_ANSWER_KEY ->
            exportPdfLauncher
        com.mcqapp.data.export.ExportFormat.APKG -> exportApkgLauncher
        com.mcqapp.data.export.ExportFormat.DOCX -> exportDocxLauncher
    }
    // Select-mode's secondary actions share one overflow menu; keeping it in
    // state here means a rotation does not leave a menu hanging over the list.
    var selectOverflowOpen by remember { mutableStateOf(false) }
    var showBulkDialog by remember { mutableStateOf(false) }
    var bulkMarks by remember { mutableStateOf("") }
    var bulkTags by remember { mutableStateOf("") }
    var bulkDifficulty by remember { mutableStateOf<com.mcqapp.domain.Difficulty?>(null) }
    var bulkTagMode by remember { mutableStateOf(BulkTagMode.REPLACE) }
    // Add-tag is non-destructive, so it keeps the selection; only the dialog's
    // own text is saveable (a rotation mid-typing must not lose the label).
    var showAddTagDialog by rememberSaveable { mutableStateOf(false) }
    var addTagInput by rememberSaveable { mutableStateOf("") }
    // Go-to-question dialog state, saveable like the add-tag dialog's so a
    // rotation mid-typing keeps both the dialog and the typed number.
    var showGoToQuestionDialog by rememberSaveable { mutableStateOf(false) }
    var goToQuestionInput by rememberSaveable { mutableStateOf("") }
    // Collected above the Scaffold (not inside its content) so the top bar
    // can hide its go-to-question action while the current results are
    // empty; the content below reads the same instance.
    val items = viewModel.pagingData.collectAsLazyPagingItems()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val title = if (selectionMode)
                        stringResource(R.string.n_selected, selectedIds.size)
                    else state.paper?.title ?: stringResource(R.string.browse_title)
                    // A long paper title used to wrap into a column of broken
                    // words beside the actions, pushing them off a 320 dp
                    // screen. One ellipsized line keeps the actions in place;
                    // TalkBack still gets the untruncated title.
                    Text(
                        title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .testTag("browse-title")
                            .semantics { contentDescription = title }
                    )
                },
                navigationIcon = {
                    // dropUnlessResumed: a second tap while this destination is
                    // exiting (< RESUMED) must not pop the library start
                    // destination too, which empties the NavHost (blank window).
                    IconButton(onClick = dropUnlessResumed {
                        if (selectionMode) {
                            selectionMode = false
                            selectedIds = emptySet()
                        } else {
                            navController.popBackStack()
                        }
                    }) {
                        Icon(
                            if (selectionMode) Icons.Default.Close
                            else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                actions = {
                    if (selectionMode) {
                        // Twelve text buttons in the top bar pushed Export and
                        // Delete off the right edge of a phone. One labelled
                        // overflow holds the secondary actions; the primary set
                        // below is short and stays on screen (TopAppBar places
                        // the last actions closest to the edge). All labels and
                        // tags remain reachable — only their location changed.
                        IconButton(
                            onClick = { selectOverflowOpen = true },
                            modifier = Modifier.testTag("browse-select-overflow")
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.of_more_actions)
                            )
                        }
                        DropdownMenu(
                            expanded = selectOverflowOpen,
                            onDismissRequest = { selectOverflowOpen = false }
                        ) {
                            // Range mode and invert work over the rows the
                            // window currently holds, so a giant paper never
                            // has to materialise its whole list to select a block.
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_select_range)) },
                                onClick = {
                                    selectOverflowOpen = false
                                    rangeMode = !rangeMode
                                    rangeAnchor = null
                                },
                                modifier = Modifier.testTag("browse-select-range")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_invert_selection)) },
                                onClick = {
                                    selectOverflowOpen = false
                                    selectedIds = viewModel.invertSelection(selectedIds)
                                },
                                modifier = Modifier.testTag("browse-select-invert")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_bulk_bookmark)) },
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    selectOverflowOpen = false
                                    viewModel.setBookmarks(selectedIds, true) { changed ->
                                        if (changed > 0) sendMessage(
                                            UiMessage(bookmarkAddedText, UiMessageTone.Success)
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("browse-select-bookmark")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.r2_browse_add_tag)) },
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    selectOverflowOpen = false
                                    addTagInput = ""
                                    showAddTagDialog = true
                                },
                                modifier = Modifier.testTag("browse-select-add-tag")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_bulk_duplicate)) },
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    selectOverflowOpen = false
                                    viewModel.bulkDuplicate(selectedIds) { done ->
                                        if (done > 0) sendMessage(
                                            UiMessage(
                                                platformResources.getQuantityString(
                                                    R.plurals.questions_copied_count, done, done
                                                ),
                                                UiMessageTone.Success
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.testTag("browse-select-duplicate")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_bulk_assign_passage)) },
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    selectOverflowOpen = false
                                    viewModel.passageResetCards(selectedIds) { cards -> resetCards = cards }
                                    unassignMode = false
                                    showAssignDialog = true
                                },
                                modifier = Modifier.testTag("browse-select-assign")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse_bulk_unassign_passage)) },
                                enabled = selectedIds.isNotEmpty(),
                                onClick = {
                                    selectOverflowOpen = false
                                    viewModel.passageResetCards(selectedIds) { cards -> resetCards = cards }
                                    unassignMode = true
                                    showAssignDialog = true
                                },
                                modifier = Modifier.testTag("browse-select-unassign")
                            )
                        }
                        // Select all in the current queue: resolves the live
                        // filter so a selection never includes hidden rows.
                        IconButton(
                            onClick = {
                                viewModel.selectAllInScope { ids -> selectedIds = ids }
                            },
                            modifier = Modifier.testTag("browse-select-all")
                        ) {
                            Icon(
                                Icons.Default.SelectAll,
                                contentDescription = stringResource(R.string.select_all)
                            )
                        }
                        TextButton(
                            onClick = {
                                bulkMarks = ""
                                bulkTags = ""
                                bulkDifficulty = null
                                bulkTagMode = BulkTagMode.REPLACE
                                showBulkDialog = true
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) { Text(stringResource(R.string.edit)) }
                        TextButton(
                            onClick = {
                                // Resolve passage siblings before the dialog
                                // opens, so it can count what will move
                                // (question_actions_audit.md QA-02). Clear the
                                // previous scope first: a stale count must not
                                // describe a different selection.
                                viewModel.clearMoveScope()
                                viewModel.prepareMove(selectedIds)
                                showMoveDialog = true
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) { Text(stringResource(R.string.move)) }
                        TextButton(
                            onClick = {
                                exportFormat = com.mcqapp.data.export.ExportFormat.JSON_INLINE
                                exportIds = selectedIds
                                showExportDialog = true
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) { Text(stringResource(R.string.export)) }
                        TextButton(
                            onClick = {
                                pendingDeleteIds = BrowseDeleteConfirmation.request(
                                    pendingDeleteIds, selectedIds
                                )
                            },
                            enabled = selectedIds.isNotEmpty()
                        ) { Text(stringResource(R.string.delete)) }
                    } else {
                        // Labelled for TalkBack by their content descriptions.
                        // Icon-only buttons keep Duplicates, Add question and
                        // Select fully reachable at 320 dp; a visible label for
                        // any of them would leave the title almost no room
                        // beside them.
                        // Hidden when the paper has no category to land in.
                        if (addQuestionCategoryId.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    com.mcqapp.ui.editor.EditorSession.clear()
                                    navController.navigate(
                                        com.mcqapp.ui.navigation.editorRoute(
                                            "", paperId, addQuestionCategoryId
                                        )
                                    )
                                },
                                modifier = Modifier.testTag("browse-add-question")
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = stringResource(R.string.add_question)
                                )
                            }
                        }
                        // Icon-only: a stack of documents reads as duplicates,
                        // and dropping the label keeps the title reachable at
                        // 320 dp. The string still names it for TalkBack.
                        IconButton(
                            onClick = {
                                showDuplicatesDialog = true
                                viewModel.loadDuplicates()
                            },
                            modifier = Modifier.testTag("browse-duplicates")
                        ) {
                            Icon(
                                Icons.Default.CopyAll,
                                contentDescription = stringResource(R.string.duplicates_title)
                            )
                        }
                        // Go to a numbered question in the current results.
                        // Icon-only like its neighbours, and hidden while
                        // there is nothing to jump to (selection mode never
                        // reaches this branch). A buried overflow item would
                        // cost the same icon slot for its menu button, so
                        // the action stays one tap away.
                        if (items.itemCount > 0) {
                            IconButton(
                                onClick = {
                                    goToQuestionInput = ""
                                    showGoToQuestionDialog = true
                                },
                                modifier = Modifier.testTag("browse-go-to-question")
                            ) {
                                Icon(
                                    Icons.Default.MyLocation,
                                    contentDescription = stringResource(R.string.browse_go_to_question)
                                )
                            }
                        }
                        // A checklist reads as "pick rows", and dropping the
                        // label keeps the title reachable at 320 dp. The same
                        // string still names the action for TalkBack.
                        IconButton(
                            onClick = {
                                rangeMode = false
                                selectionMode = true
                            },
                            modifier = Modifier.testTag("browse-select")
                        ) {
                            Icon(
                                Icons.Default.Checklist,
                                contentDescription = stringResource(R.string.select)
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        // The field shows what was typed; the list's query follows 300 ms later.
        var searchInput by remember { mutableStateOf("") }
        // Whether the field holds the user's focus: the sync-back below must
        // not touch it while they are typing.
        var searchFocused by remember { mutableStateOf(false) }
        // The chips + category panel start collapsed on every visit to Browse.
        // Plain remember, NOT saveable: neither a rotation nor process death
        // may restore an expanded panel from an earlier visit.
        var filtersExpanded by remember { mutableStateOf(false) }
        LaunchedEffect(searchInput) {
            if (searchInput != filterState.query) {
                delay(300)
                viewModel.updateQuery(searchInput)
            }
        }
        LaunchedEffect(filterState.query) {
            // A keystroke landing in the frame after a debounced commit used
            // to be overwritten by this sync-back, reverting the field
            // (consolidated_bugs.md B4). Sync only an unfocused field — a
            // focused one is ahead of the committed query by design.
            if (filterState.query != searchInput && !searchFocused) {
                searchInput = filterState.query
            }
        }
        // A filter change re-scopes the list: a selection made under the old
        // scope would let bulk Delete/Edit act on rows now hidden — the chips
        // stay tappable in selection mode (consolidated_bugs.md F7). The
        // selection is dropped wholesale; pruning to the visible window cannot
        // work, because paging hides rows beyond the loaded pages too.
        // Match fields re-scope the very same SQL, so they belong in this key:
        // unticking a chip in selection mode used to leave a selection that the
        // bulk actions would apply to rows no longer in the result set. The Set
        // is structural (enum values), so Compose can compare it as a key.
        LaunchedEffect(
            filterState.query,
            filterState.categoryFilterIds,
            filterState.cardFilters,
            filterState.matchFields,
            filterState.tagFoldeds,
            filterState.tagMatchMode
        ) {
            if (selectionMode) {
                selectionMode = false
                selectedIds = emptySet()
            }
        }

        val flatCategories = remember(state.paper) {
            CategorySelection.flatten(state.paper?.categories ?: emptyList())
        }
        // The category each row belongs to (label on the card).
        val categoryTitles = remember(flatCategories) {
            flatCategories.associate { it.first.id to it.first.title }
        }
        // The drawer's reorder, answered inline: whether a category can move
        // among its siblings (same parent) — the section-edge buttons use it.
        val categoryMove = remember(state.paper, flatCategories) {
            fun canMove(categoryId: String, up: Boolean): Boolean {
                val self = flatCategories.firstOrNull { it.first.id == categoryId } ?: return false
                val siblings = flatCategories.filter { it.first.parentId == self.first.parentId }
                val index = siblings.indexOfFirst { it.first.id == categoryId }
                if (index < 0) return false
                return if (up) index > 0 else index < siblings.size - 1
            }
            ::canMove
        }
        var categoryMenuOpen by remember { mutableStateOf(false) }
        val categoryFilterIds = filterState.categoryFilterIds
        // One applied category names itself; several say how many; none says
        // "All categories". A stale single id falls back to the same word (its
        // scope is unfiltered, see BrowseViewModel.subtreeIds).
        val selectedCategoryLabel = when {
            categoryFilterIds.isEmpty() -> stringResource(R.string.all_categories)
            categoryFilterIds.size == 1 -> categoryFilterIds.first().let { id ->
                flatCategories.firstOrNull { it.first.id == id }?.first?.title
            } ?: stringResource(R.string.all_categories)
            else -> pluralStringResource(R.plurals.study_scope_many, categoryFilterIds.size, categoryFilterIds.size)
        }

        // The tag chips offer the tags of the CURRENT category scope, expanded
        // to subtrees exactly as the list's own scope is (a ticked parent must
        // offer its children's tags). Study's count variant is deliberate: it
        // includes flashcards, which Browse also lists, whereas the Test-facing
        // count silently drops them.
        val tagScopeCategoryIds = remember(flatCategories, categoryFilterIds) {
            if (categoryFilterIds.isEmpty()) emptyList()
            else categoryFilterIds.flatMapTo(LinkedHashSet()) { id ->
                subtreeIdsOf(flatCategories, id).orEmpty()
            }.toList()
        }
        var tagCounts by remember { mutableStateOf(emptyList<TagCount>()) }
        LaunchedEffect(paperId, tagScopeCategoryIds) {
            tagCounts = repository.tagCountsForStudyScope(paperId, tagScopeCategoryIds)
        }
        // The chip label keeps the index's display spelling, not the folded
        // identity a route or snapshot carries (which may be only lowercase).
        val activeTagName = filterState.tagFoldeds.map { folded ->
            tagCounts.firstOrNull { it.tagFolded == folded }?.tag ?: folded
        }.joinToString(", ")

        // Delayed spinner: fast loads show blank instead of flashing text.
        val refreshing = items.loadState.refresh is LoadState.Loading
        val showLoading = com.mcqapp.util.rememberDelayedVisibility(refreshing && items.itemCount == 0)
        // The whole-screen early return is the FIRST load's business only:
        // the same condition is true during every filter-change refresh, and
        // returning here unmounted the search field, the chips and the
        // dialogs for as long as a big paper took to refresh
        // (consolidated_bugs.md K1).
        var firstLoadDone by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(items.loadState.refresh) {
            if (items.loadState.refresh is LoadState.NotLoading) firstLoadDone = true
        }
        if (showLoading && !firstLoadDone) {
            Text(
                stringResource(R.string.loading),
                modifier = Modifier
                    .padding(padding)
                    .padding(16.dp)
            )
            return@Scaffold
        }

        // Section (whole-category) moves need the rendered list to *be* the
        // paper-wide list: any filter hides rows, so those buttons only show
        // unfiltered (the pre-category-filter contract). Question- and
        // passage-block moves are computed against the question's own
        // category list, which no filter reorders.
        val categorySectionMoveEnabled = filterState.cardFilters.isEmpty() &&
            filterState.query.isBlank() && categoryFilterIds.isEmpty()
        val questionMoveEnabled = filterState.cardFilters.isEmpty() &&
            filterState.query.isBlank()

        val listState = rememberLazyListState()
        // The controls are a sticky header now, so a card scrolled to the top
        // of the viewport lands underneath them. Measure their real height
        // after layout: it depends on density and on whether the empty-state
        // line is present, so a fixed dp offset cannot be safe. The deep-link
        // effect keys on this value so a first pass before the header was laid
        // out retries once the measurement arrives.
        var controlsHeaderHeightPx by remember { mutableStateOf(0) }
        // Deep link from global search: highlight persists on screen.
        val highlightId = focusQuestionId
        // The list is a paging window, so on the first composition it has no
        // items at all, and a question far down a long paper lies past
        // everything the window holds. A scroll asked for then went to a list
        // that did not exist yet and was never asked again, which is why a
        // search hit landed at the top. Read the count here, in composition, so
        // the effect runs again once the list has one — paging then jumps to
        // the row only because PagingConfig.jumpThreshold is set (jumps are off
        // by default), and reloads the page around it instead of walking there.
        //
        // The scroll is one-shot per focus id: every filter chip and every
        // write elsewhere rebuilds the pager, flipping itemCount 0→>0 again,
        // and the effect used to yank the list back to the focused row each
        // time (consolidated_bugs.md F5). The flag is set only once the
        // anchor has actually resolved, so a first pass that runs before the
        // list has rows still gets its scroll.
        var scrolledTo by rememberSaveable(focusQuestionId) { mutableStateOf(false) }
        val listHasRows = items.itemCount > 0
        LaunchedEffect(focusQuestionId, listHasRows, controlsHeaderHeightPx) {
            if (focusQuestionId.isBlank() || !listHasRows || controlsHeaderHeightPx <= 0 || scrolledTo) {
                return@LaunchedEffect
            }
            viewModel.browseIndexOf(focusQuestionId) { index ->
                // +1 for the sticky controls header at index 0. With no offset
                // the card's top lands at the viewport top, underneath the
                // pinned header, hiding its index and stem. A negative offset
                // drops it just below the header instead. The list clamps the
                // request near its end; the one-shot flag keeps that from
                // turning into a repeat/overscroll loop on later rebuilds.
                if (index >= 0) {
                    listState.scrollToItem(index + 1, scrollOffset = -controlsHeaderHeightPx)
                    scrolledTo = true
                }
            }
        }
        // Explicit jumps (the go-to dialog and a released scrollbar drag):
        // a 1-based question number, consumed once here. Question n sits at
        // lazy index n (the sticky header owns 0), and the scroll offsets by
        // the measured header height exactly like the deep link above.
        // Keying on that height means a request made before the header was
        // laid out retries once it is measured; clearing after applying
        // keeps it a single scrollToItem per request, which is what lets
        // paging jump straight to far rows instead of walking there.
        // Saveable so a jump requested just before a rotation is not lost.
        var pendingJumpQuestion by rememberSaveable { mutableStateOf<Int?>(null) }
        LaunchedEffect(pendingJumpQuestion, listHasRows, controlsHeaderHeightPx) {
            val target = pendingJumpQuestion ?: return@LaunchedEffect
            if (!listHasRows || controlsHeaderHeightPx <= 0) return@LaunchedEffect
            if (target !in 1..items.itemCount) {
                pendingJumpQuestion = null
                return@LaunchedEffect
            }
            listState.scrollToItem(target, scrollOffset = -controlsHeaderHeightPx)
            pendingJumpQuestion = null
        }
        // Keep the rows around the viewport loaded, cards and passages
        // included. A row that is already complete when it scrolls in cannot
        // grow under the finger, and a passage header is known before its row
        // is laid out instead of being inserted afterwards and pushing the
        // rows below it down. snapshotFlow keeps the window read out of
        // composition, and reading it through peek() makes the flow re-run
        // when a placeholder's page lands, not only when the scroll moves.
        LaunchedEffect(items, listState, state.contextsVersion) {
            snapshotFlow {
                val info = listState.layoutInfo
                browseWindow(
                    peek = { index -> items.peek(index) },
                    itemCount = items.itemCount,
                    firstVisible = info.visibleItemsInfo.firstOrNull()?.index ?: -1,
                    lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                )
            }
                .distinctUntilChanged()
                .collect { rows -> if (rows.isNotEmpty()) viewModel.onVisibleRows(rows) }
        }
        // The Scaffold's content has ONE child that draws anything: this
        // Column. Two top-level children are placed at (0,0) with the same
        // zIndex by ScaffoldLayout, so a full-size list second in the lambda was
        // drawn over the chips above it and, because hit-testing goes to the
        // topmost sibling, took every tap meant for them — the chips were
        // visible but dead. Material3 requires the content lambda to wrap its
        // children in a layout and apply `padding` to that layout's root, which
        // SearchScreen already does and Browse now does too. The dialogs below
        // stay outside it: they render in their own windows, not in this
        // layout.
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {

            // The bulk action covers the WHOLE result set — the ids the scope's
            // own SQL returns, never only the loaded page — and hides itself
            // when that set is empty. It sits between the strip and the list,
            // the same relative position as on SearchScreen.
            MatchInBulkBookmarkActions(
                total = bulkSummary.total,
                allBookmarked = bulkSummary.allBookmarked,
                busy = bulkRunning,
                onBookmarkAll = { viewModel.bookmarkAll { changed -> onBulkDone(changed, false) } },
                onClearAll = {
                    viewModel.clearAllBookmarks { changed -> onBulkDone(changed, true) }
                }
            )
            // The scrollbar overlays the list's end edge, so the list sits
            // in a Box that carries the column weight; the thumb is drawn
            // over the list (last child) without joining its semantics.
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        // Stable anchor for tests that must scroll a row into view: a
                        // lazy list only composes what the viewport holds, so a row
                        // below the fold has no semantics until the list is scrolled.
                        .testTag("browse-list"),
                    // End gutter reserves the scrollbar's 48 dp hit strip so no row
                    // (and no sticky-header control) sits under it. The header's
                    // height is unchanged; only its width is inset.
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp,
                        end = BROWSE_SCROLLBAR_HIT_WIDTH_DP.dp,
                        top = 8.dp,
                        bottom = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // A later refresh keeps the controls composed and notes the load
                    // above the list instead of replacing the screen (K1).
                    if (showLoading) {
                        item(key = "browse-loading", contentType = "loading") {
                            Text(
                                stringResource(R.string.loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    // Pinned so search, the chips and the category filter stay reachable
                    // deep in a long paper. A sticky header is still item 0 in the
                    // LazyColumn's index space (cards start at 1), so the deep-link
                    // scrollToItem(index + 1) and browseWindow's lazyIndex-1 mapping
                    // are unchanged. The opaque surface keeps rows scrolling under the
                    // header from showing through its gaps.
                    stickyHeader(key = "browse-controls") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .testTag("browse-controls-header")
                                .onSizeChanged { controlsHeaderHeightPx = it.height }
                        ) {
                            // Search stays visible and sticky at item 0; only the
                            // chips + category panel below it collapses. The toggle is
                            // its own button to the right of the field, not a trailing
                            // icon — the clear-text X already owns that slot.
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                androidx.compose.material3.OutlinedTextField(
                                    // The field shows what was typed; the list follows 300 ms
                                    // later, so the filter does not run on every keystroke.
                                    value = searchInput,
                                    onValueChange = { searchInput = it },
                                    label = {
                                        // singleLine=true holds the field's own text to one
                                        // line, but the LABEL is a separate Text: a long
                                        // copy ("Search text, tags, options, explanations,
                                        // passages" and its Hindi counterpart) wraps to two
                                        // or three lines and grows the field with it, even
                                        // though nothing the learner types can. One
                                        // ellipsized line keeps the sticky header short.
                                        Text(
                                            stringResource(R.string.search_text_tags_options),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    singleLine = true,
                                    trailingIcon = {
                                        if (searchInput.isNotEmpty()) {
                                            IconButton(onClick = { searchInput = "" }) {
                                                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        // Tagged so an instrumentation test can reach the
                                        // field after the list has been scrolled to the end.
                                        .testTag("browse-search")
                                        .onFocusChanged { searchFocused = it.isFocused }
                                )
                                Spacer(Modifier.width(8.dp))
                                IconButton(
                                    onClick = { filtersExpanded = !filtersExpanded },
                                    modifier = Modifier.testTag("browse-filter-toggle")
                                ) {
                                    Icon(
                                        if (filtersExpanded) Icons.Default.KeyboardArrowUp
                                        else Icons.Default.KeyboardArrowDown,
                                        contentDescription = stringResource(
                                            if (filtersExpanded) R.string.r2_browse_hide_filters
                                            else R.string.r2_browse_show_filters
                                        )
                                    )
                                }
                            }
                            // The active tag is readable even with the panel collapsed:
                            // a filtered list that looks otherwise normal must say why
                            // rows are missing. It appears only when a tag is active.
                            if (filterState.tagFoldeds.isNotEmpty()) {
                                Text(
                                    stringResource(R.string.r2_browse_tag_active, activeTagName),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier
                                        .padding(top = 4.dp)
                                        .testTag("browse-tag-active")
                                )
                            }
                            // Composed only while expanded: a collapsed visit keeps the
                            // chips and category dropdown out of semantics entirely.
                            if (filtersExpanded) {
                                Spacer(Modifier.height(8.dp))
                                // Match-in is part of the collapsible filter area (hidden when
                                // collapsed) so search field stays visible but filter controls
                                // do not consume space permanently.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("browse-match-chips")
                                ) {
                                    MatchInFilterChips(
                                        selected = filterState.matchFields,
                                        onToggle = viewModel::toggleMatchField,
                                        onSelectAll = viewModel::selectAllMatchFields
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                // ONE horizontally scrolling strip, like the match-in strip
                                // above it and the tag strip below it: a wrapping FlowRow
                                // stacked the four card filters over several lines on a
                                // 320 dp phone (~150-190 dp), pushing the first card out
                                // of the viewport and making the lesser chips need a
                                // scroll of their own. Under horizontalScroll the Row's
                                // incoming max width is infinite, so the chips lay out
                                // inline and the strip scrolls sideways instead. Unlike
                                // the match-in strip, this one is INSIDE the stickyHeader
                                // — a horizontal scrollable nested in the list's own
                                // scroll region, which keeps it pinned while the list
                                // stays the only vertical scrollable and browseWindow's
                                // lazyIndex-1 mapping is unchanged.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("browse-filter-strip"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val allCardFiltersOn = filterState.cardFilters.isEmpty()
                                    val allLabel = stringResource(R.string.r2_browse_filter_all)
                                    val allDesc = stringResource(
                                        R.string.search_match_chip_state,
                                        allLabel,
                                        stringResource(
                                            if (allCardFiltersOn) R.string.search_match_chip_on
                                            else R.string.search_match_chip_off
                                        )
                                    )
                                    FilterChip(
                                        selected = allCardFiltersOn,
                                        onClick = { viewModel.clearCardFilters() },
                                        label = { Text(allLabel, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier
                                            .testTag("browse-filter-all")
                                            .semantics { contentDescription = allDesc }
                                    )
                                    listOf(
                                        stringResource(R.string.r2_browse_filter_no_answer) to BrowseListFilter.NO_ANSWER,
                                        stringResource(R.string.r2_browse_filter_no_explanation) to BrowseListFilter.NO_EXPLANATION,
                                        null to BrowseListFilter.UNCATEGORIZED
                                    ).forEach { (label, kind) ->
                                        val isOn = kind in filterState.cardFilters
                                        val chipLabel = label ?: stringResource(R.string.uncategorized)
                                        val state = stringResource(
                                            if (isOn) R.string.search_match_chip_on
                                            else R.string.search_match_chip_off
                                        )
                                        val description = stringResource(
                                            R.string.search_match_chip_state,
                                            chipLabel,
                                            state
                                        )
                                        FilterChip(
                                            selected = isOn,
                                            onClick = { viewModel.toggleCardFilter(kind) },
                                            label = {
                                                Text(
                                                    chipLabel,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier
                                                .testTag("browse-filter-${kind.name.lowercase()}")
                                                .semantics { contentDescription = description }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                // One horizontal line of chips, not a FlowRow: a paper
                                // with dozens of tags must not push the search field
                                // and the first card off a 320 dp phone. The first
                                // chip is the clear action ("all tags"), so a chosen
                                // tag can always be undone without typing.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("browse-tag-chips")
                                ) {
                                    val availableFolded = tagCounts.map { it.tagFolded }
                                    val allTagsLabel = stringResource(R.string.r2_browse_tag_all)
                                    val allTagsOn = availableFolded.isNotEmpty() &&
                                        filterState.tagFoldeds.containsAll(availableFolded.toSet()) &&
                                        filterState.tagFoldeds.size == availableFolded.toSet().size
                                    val allTagsDescription = stringResource(
                                        R.string.r2_browse_tag_chip_state,
                                        allTagsLabel,
                                        stringResource(
                                            if (allTagsOn) R.string.r2_browse_tag_chip_on
                                            else R.string.r2_browse_tag_chip_off
                                        )
                                    )
                                    FilterChip(
                                        selected = allTagsOn,
                                        onClick = { viewModel.toggleAllTags(availableFolded) },
                                        label = {
                                            Text(
                                                allTagsLabel,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier
                                            .testTag("browse-tag-chip-all")
                                            .semantics { contentDescription = allTagsDescription }
                                    )
                                    if (filterState.tagFoldeds.size >= 2) {
                                        FilterChip(
                                            selected = filterState.tagMatchMode == TagMatchMode.AND,
                                            onClick = {
                                                viewModel.setTagMatchMode(
                                                    if (filterState.tagMatchMode == TagMatchMode.OR) {
                                                        TagMatchMode.AND
                                                    } else {
                                                        TagMatchMode.OR
                                                    }
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = when (filterState.tagMatchMode) {
                                                        TagMatchMode.OR -> stringResource(R.string.r2_browse_tag_mode_or)
                                                        TagMatchMode.AND -> stringResource(R.string.r2_browse_tag_mode_and)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier.testTag("browse-tag-match-mode")
                                        )
                                    }
                                    tagCounts.forEach { count ->
                                        val isOn = count.tagFolded in filterState.tagFoldeds
                                        val state = stringResource(
                                            if (isOn) R.string.r2_browse_tag_chip_on
                                            else R.string.r2_browse_tag_chip_off
                                        )
                                        val description = stringResource(
                                            R.string.r2_browse_tag_chip_state,
                                            count.tag,
                                            state
                                        )
                                        FilterChip(
                                            selected = isOn,
                                            onClick = { viewModel.toggleTagFilter(count.tagFolded) },
                                            label = {
                                                Text(
                                                    stringResource(
                                                        R.string.r2_browse_tag_chip,
                                                        count.tag,
                                                        count.count
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            modifier = Modifier
                                                .testTag("browse-tag-chip-${count.tagFolded}")
                                                .semantics { contentDescription = description }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                // One category at a time: a paper with dozens of categories
                                // otherwise needs endless scrolling to reach a single one.
                                ExposedDropdownMenuBox(
                                    expanded = categoryMenuOpen,
                                    onExpandedChange = { categoryMenuOpen = it }
                                ) {
                                    OutlinedTextField(
                                        value = selectedCategoryLabel,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text(stringResource(R.string.category)) },
                                        trailingIcon = {
                                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuOpen)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            // Tagged: the field shows a category title, and a
                                            // scoped list renders that same title as a row
                                            // label, so text alone is not unique.
                                            .testTag("browse-category-filter")
                                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    )
                                    ExposedDropdownMenu(
                                        expanded = categoryMenuOpen,
                                        onDismissRequest = { categoryMenuOpen = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.all_categories)) },
                                            onClick = {
                                                viewModel.updateCategoryFilter(null)
                                                categoryMenuOpen = false
                                            }
                                        )
                                        flatCategories.forEach { (node, depth) ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        stringResource(R.string.label).repeat(depth) + node.title,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                },
                                                onClick = {
                                                    viewModel.updateCategoryFilter(node.id)
                                                    categoryMenuOpen = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                            // The empty state is not part of the collapsible panel: a
                            // filter that matches nothing must explain itself even
                            // while the chips + category are hidden.
                            if (!refreshing && items.itemCount == 0) {
                                val unfiltered = filterState.cardFilters.isEmpty() &&
                                    filterState.query.isBlank() && categoryFilterIds.isEmpty() &&
                                    filterState.tagFoldeds.isEmpty()
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(
                                        if (unfiltered) R.string.no_questions_in_this_paper
                                        else R.string.no_questions_match_this_filter
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(vertical = 16.dp)
                                )
                            }
                        }
                    }
                    items(
                        count = items.itemCount,
                        key = items.itemKey { it.id },
                        contentType = { "question" }
                    ) { index ->
                        val question = items[index]
                        if (question == null) {
                            // A row whose page has not been loaded yet. The list knows
                            // the paper's whole length (placeholders are on), so the
                            // number is already the right one; the block stands in —
                            // card-shaped, so that the page landing does not resize the
                            // row under the scroll — until the page arrives, so a
                            // deep-link jump or a fast fling never leaves a blank gap
                            // where questions are.
                            BrowseRowSkeleton(index = index + 1)
                            return@items
                        }
                        val context = state.categoryContexts[question.categoryId]
                        val categoryList = context?.refs.orEmpty()
                        // Index and enable state are precomputed once per window; the
                        // tap handlers below still compute the new order on demand.
                        val moves = state.rowMoves[question.id]
                        // A section's first/last rows carry the category moves (their
                        // own question is pinned at the edge anyway), matched by id
                        // from the category's context rather than a rendered index.
                        val isCategoryFirst = categorySectionMoveEnabled && context != null &&
                            context.firstId == question.id
                        val isCategoryLast = categorySectionMoveEnabled && context != null &&
                            context.lastId == question.id
                        val moveOrder: (Boolean) -> Unit = { up ->
                            com.mcqapp.domain.PassageReorder
                                .moveQuestion(categoryList, question.id, up, { it.id }, { it.passageId })
                                ?.let { viewModel.renumberCategory(question.categoryId, it) }
                        }
                        // Header inline above the first member of each passage group;
                        // later members carry a small label so the membership is
                        // visible mid-group too.
                        val passageId = question.passageId
                        val isPassageFirst = passageId != null &&
                            state.passageFirstIds[passageId] == question.id
                        val passage = passageId?.let { state.passages[it] }
                        if (isPassageFirst && passage != null) {
                            PassageHeaderCard(
                                passage = passage,
                                canMoveUp = questionMoveEnabled && moves?.passageCanMoveUp == true,
                                canMoveDown = questionMoveEnabled && moves?.passageCanMoveDown == true,
                                onEdit = {
                                    navController.navigate(
                                        com.mcqapp.ui.navigation.passagesRoute(passageId)
                                    )
                                },
                                onMoveUp = {
                                    com.mcqapp.domain.PassageReorder
                                        .movePassageBlock(categoryList, passageId, up = true, { it.id }, { it.passageId })
                                        ?.let { viewModel.renumberCategory(question.categoryId, it) }
                                },
                                onMoveDown = {
                                    com.mcqapp.domain.PassageReorder
                                        .movePassageBlock(categoryList, passageId, up = false, { it.id }, { it.passageId })
                                        ?.let { viewModel.renumberCategory(question.categoryId, it) }
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                        } else if (passageId != null && passage != null) {
                            Text(
                                stringResource(
                                    R.string.in_passage_label,
                                    passage.title.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.passage)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                            Spacer(Modifier.height(2.dp))
                        }
                        // The row's full card, read with the viewport window (ahead of
                        // the row becoming visible) rather than by the row itself: a
                        // card fetched when its row composes grows after it has been
                        // laid out, which is what the scroll felt like while it settled.
                        val rowContent = state.contentById[question.id]
                        rowContent?.let { content ->
                            BrowseQuestionCard(
                                index = index + 1,
                                question = content,
                                categoryTitle = categoryTitles[question.categoryId],
                                selectionMode = selectionMode,
                                selected = question.id in selectedIds,
                                bookmarked = question.id in bookmarkedIds,
                                onToggleBookmark = { viewModel.toggleBookmark(question.id) },
                                // Where the term matched, stamped by the SQL itself so a
                                // row found only through a wrong answer option, a tag or
                                // its passage says so instead of looking like a question
                                // about the word. Only a non-zero code yields a pill.
                                matchKind = MatchField.of(question.matchKind),
                                onMoveToPosition = {
                                    movePositionId = question.id
                                    positionText = (state.categoryContexts[question.categoryId]?.refs
                                        ?.indexOfFirst { it.id == question.id } ?: 0).plus(1).toString()
                                },
                                highlighted = question.id == highlightId,
                                moveUpIsCategory = isCategoryFirst,
                                moveDownIsCategory = isCategoryLast,
                                canMoveUp = if (isCategoryFirst) {
                                    categoryMove(question.categoryId, true)
                                } else {
                                    questionMoveEnabled && moves?.canMoveUp == true
                                },
                                canMoveDown = if (isCategoryLast) {
                                    categoryMove(question.categoryId, false)
                                } else {
                                    questionMoveEnabled && moves?.canMoveDown == true
                                },
                                onMoveUp = {
                                    if (isCategoryFirst) viewModel.moveCategory(question.categoryId, -1)
                                    else moveOrder(true)
                                },
                                onMoveDown = {
                                    if (isCategoryLast) viewModel.moveCategory(question.categoryId, +1)
                                    else moveOrder(false)
                                },
                                onToggleSelect = {
                                    if (rangeMode) {
                                        if (rangeAnchor == null) {
                                            rangeAnchor = question.id
                                            selectedIds = selectedIds + question.id
                                        } else {
                                            selectedIds = viewModel.selectRange(rangeAnchor, question.id, selectedIds)
                                            rangeAnchor = null
                                        }
                                    } else {
                                        selectedIds = selectedIds.toMutableSet().apply {
                                            if (!add(question.id)) remove(question.id)
                                        }
                                    }
                                },
                                onEdit = {
                                    viewModel.openEditor(question.id) { cursor ->
                                        com.mcqapp.ui.editor.EditorSession.startCursor(cursor)
                                        navController.navigate(
                                            com.mcqapp.ui.navigation.editorRoute(question.id, paperId, question.categoryId)
                                        )
                                    }
                                },
                                // B1: a single row delete asks for the same confirmation
                                // as the bulk action, with a count of one. No one-tap
                                // destructive action.
                                onDelete = {
                                    pendingDeleteIds = BrowseDeleteConfirmation.request(
                                        pendingDeleteIds, setOf(question.id)
                                    )
                                }
                            )
                        }
                        if (rowContent == null) {
                            // The ref has landed but its card has not. The seat used to
                            // hold the stem text: that reads as a card that lost its
                            // options, and a three-line stem is not the card's shape, so
                            // the row resized the moment the card arrived. A card-shaped
                            // block keeps the height instead, and the request below
                            // covers the one case the window cannot — a landing between
                            // two equal windows, where nothing new is emitted and the row
                            // would otherwise wait for a read that never comes.
                            BrowseRowSkeleton(index = index + 1)
                            LaunchedEffect(question.id) { viewModel.requestRow(question) }
                        }
                    }
                }
                // Last child of the Box, so the thumb draws (and hit-tests) over
                // the list's end edge; it joins none of the list's semantics.
                BrowseListScrollbar(
                    listState = listState,
                    onJumpToQuestion = { pendingJumpQuestion = it }
                )
            }
        }

        if (showBulkDialog) {
            val marksError = bulkMarks.trim().isNotEmpty() &&
                parseNonNegativeDecimal(bulkMarks) == null
            AlertDialog(
                onDismissRequest = { showBulkDialog = false },
                title = { Text(pluralStringResource(R.plurals.edit_n_questions, selectedIds.size, selectedIds.size)) },
                text = {
                    Column {
                        Text(
                            stringResource(R.string.blank_fields_keep_existing_values),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.OutlinedTextField(
                            value = bulkMarks,
                            onValueChange = { bulkMarks = it },
                            label = { Text(stringResource(R.string.marks_blank_keep)) },
                            singleLine = true,
                            isError = marksError,
                            supportingText = if (marksError) {
                                { Text(stringResource(R.string.marks_must_be_non_negative)) }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.difficulty), style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = bulkDifficulty == null,
                                onClick = { bulkDifficulty = null },
                                label = { Text(stringResource(R.string.keep)) }
                            )
                            com.mcqapp.domain.Difficulty.entries.forEach { d ->
                                FilterChip(
                                    selected = bulkDifficulty == d,
                                    onClick = { bulkDifficulty = d },
                                    label = { Text(d.label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.bulk_tags_mode_label), style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = bulkTagMode == BulkTagMode.REPLACE,
                                onClick = { bulkTagMode = BulkTagMode.REPLACE },
                                label = { Text(stringResource(R.string.bulk_tag_mode_replace)) }
                            )
                            FilterChip(
                                selected = bulkTagMode == BulkTagMode.ADD,
                                onClick = { bulkTagMode = BulkTagMode.ADD },
                                label = { Text(stringResource(R.string.bulk_tag_mode_add)) }
                            )
                            FilterChip(
                                selected = bulkTagMode == BulkTagMode.CLEAR,
                                onClick = { bulkTagMode = BulkTagMode.CLEAR },
                                label = { Text(stringResource(R.string.bulk_tag_mode_clear)) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        if (bulkTagMode == BulkTagMode.CLEAR) {
                            Text(
                                stringResource(R.string.bulk_tags_clear_help),
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            if (bulkTagMode == BulkTagMode.ADD) {
                                Text(
                                    stringResource(R.string.bulk_tags_add_help),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            androidx.compose.material3.OutlinedTextField(
                                value = bulkTags,
                                onValueChange = { bulkTags = it },
                                label = {
                                    Text(
                                        stringResource(
                                            if (bulkTagMode == BulkTagMode.ADD) R.string.bulk_tags_add_hint
                                            else R.string.tags_comma_separated_blank_keep
                                        )
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.bulkEdit(selectedIds, bulkMarks, bulkDifficulty, bulkTags, bulkTagMode)
                            selectedIds = emptySet()
                            selectionMode = false
                            showBulkDialog = false
                        },
                        enabled = !marksError
                    ) { Text(stringResource(R.string.apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { showBulkDialog = false }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }

        if (showAddTagDialog) {
            AlertDialog(
                onDismissRequest = { showAddTagDialog = false },
                title = { Text(stringResource(R.string.r2_browse_add_tag_title)) },
                text = {
                    Column {
                        Text(
                            stringResource(R.string.r2_browse_add_tag_help),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.material3.OutlinedTextField(
                            value = addTagInput,
                            onValueChange = { addTagInput = it },
                            label = { Text(stringResource(R.string.r2_browse_add_tag_label)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("browse-add-tag-field")
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val ids = selectedIds
                            val tag = addTagInput.trim()
                            showAddTagDialog = false
                            viewModel.addTagToSelection(ids, tag) { changed ->
                                // A failed write already has its own error dialog.
                                // A null count must not also produce a success
                                // snackbar ("added to 0 of N") beside it.
                                if (changed == null) return@addTagToSelection
                                sendMessage(
                                    UiMessage(
                                        platformResources.getQuantityString(
                                            R.plurals.r2_browse_tag_added_count,
                                            changed, changed, ids.size
                                        ),
                                        UiMessageTone.Success
                                    )
                                )
                            }
                        },
                        // The trimmed value governs the button: whitespace-only
                        // input isNotBlank() and so enabled the confirm, which then
                        // trimmed to "" and wrote nothing — while reporting
                        // "Tag added to 0 of N selected questions" as a success. A
                        // blank tag is not a tag, so it is disabled here instead.
                        enabled = addTagInput.trim().isNotEmpty(),
                        modifier = Modifier.testTag("browse-add-tag-confirm")
                    ) { Text(stringResource(R.string.add_tag_button)) }
                },
                dismissButton = {
                    TextButton(onClick = { showAddTagDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        // One confirmation for both entry points. The count comes from the
        // captured pending set, NOT from the live selection: the row action
        // deletes one question while a selection may still be ticked (B1).
        val pendingDelete = pendingDeleteIds
        if (BrowseDeleteConfirmation.showing(pendingDelete)) {
            val deleteCount = BrowseDeleteConfirmation.count(pendingDelete)
            AlertDialog(
                onDismissRequest = { pendingDeleteIds = null },
                title = { Text(pluralStringResource(R.plurals.delete_n_questions, deleteCount, deleteCount)) },
                text = { Text(stringResource(R.string.browse_delete_with_undo, deleteCount)) },
                confirmButton = {
                    TextButton(onClick = {
                        // The token comes back with this deletion, so the
                        // Undo below restores this one — not whichever delete
                        // happened to be latest when the snackbar was tapped.
                        viewModel.deleteQuestionsWithUndo(pendingDelete.orEmpty()) { deleted, token ->
                            if (deleted > 0) {
                                sendMessage(
                                    UiMessage(
                                        text = if (deleted == 1) deletedOneText
                                        else platformResources.getQuantityString(
                                            R.plurals.browse_bulk_deleted, deleted, deleted
                                        ),
                                        tone = UiMessageTone.Info,
                                        actionLabel = undoLabel,
                                        onAction = {
                                            viewModel.undoDelete(token) { restored ->
                                                if (restored > 0) {
                                                    sendMessage(
                                                        UiMessage(
                                                            text = platformResources.getQuantityString(
                                                                R.plurals.browse_bulk_restored,
                                                                restored, restored
                                                            ),
                                                            tone = UiMessageTone.Success
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    )
                                )
                            }
                        }
                        selectedIds = emptySet()
                        selectionMode = false
                        pendingDeleteIds = null
                    }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingDeleteIds = null }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }

        // One error channel: a bulk edit, a question action (including Select
        // all) and an export can each fail, but only one dialog is ever shown.
        error?.let { shown ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissError() },
                title = { Text(stringResource(shown.titleRes)) },
                text = { Text(shown.message) },
                confirmButton = {
                    TextButton(onClick = { viewModel.dismissError() }) {
                        Text(stringResource(R.string.ok))
                    }
                }
            )
        }

        if (showExportDialog) {
            fun saveSelectionToFile() {
                showExportDialog = false
                exportSaver(exportFormat).launch(
                    com.mcqapp.data.export.PaperExporter.fileNameFor(
                        exportTitle(), exportFormat
                    )
                )
                // Selection mode ends with the export: the ids are now held by
                // exportIds, and the user asked for a file.
                selectionMode = false
                selectedIds = emptySet()
            }

            AlertDialog(
                onDismissRequest = {
                    if (isExporting) viewModel.cancelExport()
                    showExportDialog = false
                },
                title = { Text(pluralStringResource(R.plurals.export_n_selected, exportIds.size, exportIds.size)) },
                text = {
                    // All formats must be reachable on a phone: an unscrollable
                    // column leaves the lower ones off-screen and untappable.
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (isExporting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(exportProgress ?: stringResource(R.string.sharing))
                            }
                        }
                        if (isSharing) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.sharing))
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        com.mcqapp.data.export.ExportFormat.entries.forEach { format ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("export-format-${format.name}")
                                    .clickable { exportFormat = format }
                                    .semantics { selected = exportFormat == format }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = exportFormat == format,
                                    onClick = { exportFormat = format }
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(stringResource(format.titleRes), style = MaterialTheme.typography.bodyMedium)
                                    // stringResource is @Composable, so resolve both pieces in
                                    // composition and hand the helper already-localized values.
                                    val baseDescription = stringResource(format.descriptionRes)
                                    val caveat = if (format.contentOnlyNoteRes != 0) {
                                        stringResource(format.contentOnlyNoteRes)
                                    } else ""
                                    val descriptionWithNote = format.descriptionWithCaveat { id ->
                                        if (id == format.contentOnlyNoteRes) caveat else baseDescription
                                    }
                                    Text(
                                        descriptionWithNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Row {
                        TextButton(enabled = !isSharing && !isExporting, onClick = { saveSelectionToFile() }) {
                            Text(stringResource(R.string.share_save))
                        }
                        TextButton(
                            enabled = !isSharing && !isExporting,
                            onClick = { viewModel.shareSelection(exportIds, exportTitle(), exportFormat) }
                        ) {
                            Text(stringResource(R.string.share_share))
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            if (isExporting) viewModel.cancelExport()
                            showExportDialog = false
                        }
                    ) {
                        Text(stringResource(if (isExporting) R.string.browse_cancel_export else R.string.cancel))
                    }
                }
            )
        }

        if (showMoveDialog) {
            // Local to the dialog: forgotten on dismiss, so every open starts fresh.
            var moveIsCopy by remember { mutableStateOf(false) }
            var movePaperId by remember { mutableStateOf(paperId) }
            var paperMenuOpen by remember { mutableStateOf(false) }
            val movePaper = remember(allPapers, movePaperId) {
                allPapers.find { it.id == movePaperId }
            }
            val targets = remember(movePaper) {
                CategorySelection.flatten(movePaper?.categories ?: emptyList())
            }
            AlertDialog(
                onDismissRequest = {
                    showMoveDialog = false
                    viewModel.clearMoveScope()
                },
                title = {
                    Text(pluralStringResource(
                        if (moveIsCopy) R.plurals.copy_n_questions_to else R.plurals.move_n_questions_to,
                        selectedIds.size, selectedIds.size
                    ))
                },
                text = {
                    Column {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !moveIsCopy,
                                onClick = { moveIsCopy = false },
                                label = { Text(stringResource(R.string.move)) }
                            )
                            FilterChip(
                                selected = moveIsCopy,
                                onClick = { moveIsCopy = true },
                                label = { Text(stringResource(R.string.copy)) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        ExposedDropdownMenuBox(
                            expanded = paperMenuOpen,
                            onExpandedChange = { paperMenuOpen = it }
                        ) {
                            OutlinedTextField(
                                value = movePaper?.title ?: stringResource(R.string.select_paper),
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                label = { Text(stringResource(R.string.paper)) },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = paperMenuOpen)
                                },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            DropdownMenu(
                                expanded = paperMenuOpen,
                                onDismissRequest = { paperMenuOpen = false }
                            ) {
                                allPapers.forEach { paper ->
                                    DropdownMenuItem(
                                        text = { Text(paper.title) },
                                        onClick = {
                                            movePaperId = paper.id
                                            paperMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                        // Moving to another paper keeps each card's schedule
                        // and review history and carries them to the new
                        // paper's statistics, and a shared passage takes its
                        // siblings along (QA-02). Both are said before the
                        // tap, not discovered after it. B2: the collision
                        // exception is disclosed too — a destination card that
                        // already exists wins and the source history is dropped.
                        if (!moveIsCopy && movePaperId != paperId) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.move_cross_paper_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                stringResource(R.string.r2_browse_move_collision_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        val affected = moveAffectedCount
                        if (!moveIsCopy && affected != null && affected > selectedIds.size) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                pluralStringResource(R.plurals.move_includes_passage, affected, affected),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val movedCount = selectedIds.size
                        targets.forEach { (node, depth) ->
                            TextButton(
                                onClick = {
                                    if (moveIsCopy) {
                                        viewModel.copyQuestions(selectedIds, node.id) { copied ->
                                            if (copied) {
                                                sendMessage(
                                                    UiMessage(
                                                        platformResources.getQuantityString(
                                                            R.plurals.questions_copied_count,
                                                            movedCount,
                                                            movedCount
                                                        ),
                                                        UiMessageTone.Success
                                                    )
                                                )
                                            }
                                        }
                                    } else {
                                        // The move reports the real scope it
                                        // touched (passage siblings included),
                                        // never a stale dialog count or just the
                                        // ticked rows.
                                        viewModel.moveQuestions(selectedIds, node.id) { total ->
                                            if (total != null) {
                                                // B2: a cross-paper move can drop
                                                // source history on a collision;
                                                // say so instead of implying a
                                                // clean carry-over.
                                                val moved = platformResources.getQuantityString(
                                                    R.plurals.questions_moved_count, total, total
                                                )
                                                val message = if (movePaperId != paperId) {
                                                    "$moved $moveCollisionToast"
                                                } else {
                                                    moved
                                                }
                                                sendMessage(UiMessage(message, UiMessageTone.Success))
                                            }
                                        }
                                    }
                                    selectedIds = emptySet()
                                    selectionMode = false
                                    showMoveDialog = false
                                    viewModel.clearMoveScope()
                                }
                            ) {
                                Text(
                                    "${"— ".repeat(depth)}${node.title} (${node.questionCount})",
                                    maxLines = 1
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = {
                        showMoveDialog = false
                        viewModel.clearMoveScope()
                    }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }

        // One reset disclosure for the whole bulk passage action, naming the
        // cards whose study schedules it will restart (or saying none will).
        if (showAssignDialog) {
            var newPassageTitle by remember { mutableStateOf("") }
            val selectedCategoryIds = remember(selectedIds, state.categoryContexts) {
                state.categoryContexts.entries
                    .filter { (_, ctx) -> ctx.refs.any { it.id in selectedIds } }
                    .map { it.key }
                    .toSet()
            }
            val canCreatePassage = selectedCategoryIds.size == 1
            AlertDialog(
                onDismissRequest = { showAssignDialog = false },
                title = {
                    Text(stringResource(
                        if (unassignMode) R.string.browse_bulk_unassign_passage
                        else R.string.browse_bulk_assign_passage
                    ))
                },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(
                            if (resetCards.isEmpty()) stringResource(R.string.browse_passage_no_reset)
                            else stringResource(
                                R.string.browse_passage_reset_disclosure,
                                resetCards.take(8).joinToString(", ") { it.preview }
                                    .let { if (resetCards.size > 8) "$it…" else it }
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        if (!unassignMode) {
                            Text(stringResource(R.string.new_passage), style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(4.dp))
                            androidx.compose.material3.OutlinedTextField(
                                value = newPassageTitle,
                                onValueChange = { newPassageTitle = it },
                                label = { Text(stringResource(R.string.passage_title)) },
                                singleLine = true,
                                enabled = canCreatePassage,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("browse-new-passage-title")
                            )
                            if (!canCreatePassage) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    stringResource(R.string.browse_new_passage_needs_one_category),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            TextButton(
                                onClick = {
                                    val ids = selectedIds.toSet()
                                    val title = newPassageTitle
                                    viewModel.createPassageAndAssign(title, ids) { ok ->
                                        if (ok) sendMessage(
                                            UiMessage(assignText, UiMessageTone.Success)
                                        )
                                    }
                                    selectedIds = emptySet()
                                    selectionMode = false
                                    showAssignDialog = false
                                },
                                enabled = canCreatePassage,
                                modifier = Modifier.testTag("browse-new-passage-create")
                            ) {
                                Text(stringResource(R.string.new_passage_ellipsis))
                            }
                            Spacer(Modifier.height(8.dp))
                            androidx.compose.material3.HorizontalDivider()
                            Spacer(Modifier.height(8.dp))
                            allPassages.forEach { passage ->
                                TextButton(
                                    onClick = {
                                        viewModel.assignToPassage(selectedIds, passage.id) { ok ->
                                            if (ok) sendMessage(
                                                UiMessage(assignText, UiMessageTone.Success)
                                            )
                                        }
                                        selectedIds = emptySet()
                                        selectionMode = false
                                        showAssignDialog = false
                                    }
                                ) {
                                    Text(passage.title.ifBlank { stringResource(R.string.passage) }, maxLines = 1)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    if (unassignMode) {
                        TextButton(onClick = {
                            viewModel.unassignFromPassage(selectedIds) { ok ->
                                if (ok) sendMessage(
                                    UiMessage(unassignText, UiMessageTone.Success)
                                )
                            }
                            selectedIds = emptySet()
                            selectionMode = false
                            showAssignDialog = false
                        }) { Text(stringResource(R.string.apply)) }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAssignDialog = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        // "Move to position…" computes the full order once in the ViewModel and
        // writes it once, so the group stays contiguous. The dialog advertises
        // the positions that are actually reachable and snaps the input to one
        // of them before asking for the write.
        if (movePositionId != null) {
            val moveContext = state.categoryContexts.values.firstOrNull {
                it.refs.any { ref -> ref.id == movePositionId }
            }
            val moveRefs = moveContext?.refs.orEmpty()
            val reachable = reachableMoveRange(moveRefs, movePositionId.orEmpty())
            val rangeText = if (reachable != null) {
                stringResource(R.string.browse_position_reachable_range, reachable.first, reachable.last)
            } else {
                stringResource(R.string.browse_position_range, moveRefs.size)
            }
            AlertDialog(
                onDismissRequest = { movePositionId = null },
                title = { Text(stringResource(R.string.browse_move_to_position_title)) },
                text = {
                    Column {
                        Text(rangeText)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = positionText,
                            onValueChange = { positionText = it },
                            label = { Text(rangeText) },
                            singleLine = true
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val id = movePositionId
                        val categoryId = state.categoryContexts.entries
                            .firstOrNull { it.value.refs.any { ref -> ref.id == id } }?.key
                        val requested = positionText.toIntOrNull()?.minus(1)
                        // Validate/clamp against the passage-group edges: asking
                        // for the inside of a group must move to its nearest edge
                        // and report THAT position, not the requested number.
                        val target = if (id != null) requested?.let {
                            clampMoveTarget(moveRefs, id, it)
                        } else null
                        if (id != null && categoryId != null && target != null) {
                            viewModel.moveToPosition(id, categoryId, target) { actual ->
                                if (actual != null) {
                                    sendMessage(
                                        UiMessage(
                                            platformResources.getString(
                                                R.string.browse_moved_to_position, actual + 1
                                            ),
                                            UiMessageTone.Success
                                        )
                                    )
                                }
                            }
                        }
                        movePositionId = null
                    }) { Text(stringResource(R.string.apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { movePositionId = null }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        // Jump to a numbered question in the current results. Confirming
        // hands the number to the pending-jump effect above the list, which
        // owns the single scrollToItem (and its header offset). Dismiss only
        // on a real empty result (refresh settled at 0). A transient 0 during
        // rotation or an in-flight refresh must not close the dialog or lose
        // the typed number.
        LaunchedEffect(items.itemCount, items.loadState.refresh) {
            val refreshDone = items.loadState.refresh is LoadState.NotLoading
            if (items.itemCount <= 0 && refreshDone) showGoToQuestionDialog = false
        }
        if (showGoToQuestionDialog) {
            BrowseGoToQuestionDialog(
                questionCount = items.itemCount,
                input = goToQuestionInput,
                onInputChange = { goToQuestionInput = it },
                onDismiss = { showGoToQuestionDialog = false },
                onConfirm = { question ->
                    pendingJumpQuestion = question
                    showGoToQuestionDialog = false
                }
            )
        }

        // Duplicate finder: exact duplicates grouped by content hash and
        // confirmed element-by-element. The chosen card keeps its schedule.
        if (showDuplicatesDialog) {
            AlertDialog(
                onDismissRequest = { showDuplicatesDialog = false },
                title = { Text(stringResource(R.string.duplicates_title)) },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        if (duplicatesLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        } else if (duplicateGroups.isEmpty()) {
                            Text(stringResource(R.string.duplicates_none))
                        } else {
                            duplicateGroups.forEach { group ->
                                val keeperKey = duplicateGroupKeeperKey(group.questionIds)
                                val keeper = duplicateKeepers[keeperKey]
                                    ?: group.questionIds.first()
                                Text(
                                    pluralStringResource(
                                        R.plurals.duplicates_group_size,
                                        group.questionIds.size, group.questionIds.size
                                    ),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(stringResource(R.string.duplicates_kept_schedule),
                                    style = MaterialTheme.typography.labelSmall)
                                // Side-by-side compare of the chosen keeper and
                                // the first copy, before any delete or merge.
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    group.questionIds.take(2).forEach { id ->
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                stringResource(
                                                    if (id == keeper) R.string.duplicates_column_original
                                                    else R.string.duplicates_column_copy
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                duplicatePreviews[id].takeUnless { it.isNullOrBlank() }
                                                    ?: id,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                                val keeperPreview = duplicateCandidatePreview(
                                    duplicatePreviews[keeper], keeper
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    group.questionIds.forEachIndexed { index, id ->
                                        // Identical "Keep this one" chips were
                                        // indistinguishable beyond the first two
                                        // previews. Number every candidate and
                                        // name it in the accessibility label.
                                        val candidate = duplicateCandidatePreview(duplicatePreviews[id], id)
                                        val description = stringResource(
                                            R.string.duplicates_keep_candidate,
                                            index + 1, candidate
                                        )
                                        FilterChip(
                                            selected = id == keeper,
                                            onClick = {
                                                duplicateKeepers = duplicateKeepers + (keeperKey to id)
                                            },
                                            label = {
                                                Text(
                                                    stringResource(
                                                        R.string.duplicates_keep_numbered,
                                                        index + 1
                                                    )
                                                )
                                            },
                                            modifier = Modifier
                                                .testTag("duplicates-keeper-chip-$index")
                                                .semantics { contentDescription = description }
                                        )
                                    }
                                }
                                // N chips can wrap to several lines; keep the
                                // destructive/merge actions on their own block
                                // so they never sit off the right edge. The
                                // merge label carries the keeper's preview, so
                                // side by side on a phone it pushed Delete
                                // others past the dialog's edge. Stacked, each
                                // label wraps inside the dialog instead.
                                Column {
                                    TextButton(
                                        onClick = {
                                            viewModel.resolveDuplicates(group, keeper, merge = true) { changed ->
                                                if (changed > 0) sendMessage(
                                                    UiMessage(mergeText, UiMessageTone.Success)
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("duplicates-merge")
                                    ) {
                                        Text(
                                            stringResource(
                                                R.string.duplicates_merge_history_into,
                                                keeperPreview
                                            )
                                        )
                                    }
                                    TextButton(
                                        onClick = {
                                            viewModel.resolveDuplicates(group, keeper, merge = false) { changed ->
                                                if (changed > 0) sendMessage(
                                                    UiMessage(deleteOthersText, UiMessageTone.Success)
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("duplicates-delete-others")
                                    ) { Text(stringResource(R.string.duplicates_delete_others)) }
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                    }
                },
                confirmButton = {
                    // One way out. The groups already sit side by side in the
                    // dialog body, so "Done" is the only exit: a second
                    // "Cancel" beside it said the same thing twice. Back and an
                    // outside tap still dismiss through onDismissRequest.
                    TextButton(
                        onClick = { showDuplicatesDialog = false },
                        modifier = Modifier.testTag("duplicates-done")
                    ) {
                        Text(stringResource(R.string.duplicates_done))
                    }
                }
            )
        }
    }
}

/**
 * A card-shaped stand-in for a row whose page has not landed. The number is
 * already the right one (placeholders are on, so the list knows the paper's
 * whole length); the block is the shape of the card it becomes, so a page
 * arriving does not resize the row under the scroll — a 14 dp bar growing into
 * a 300 dp card is what settling felt like.
 */
@Composable
private fun BrowseRowSkeleton(index: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
                SkeletonBar(Modifier.weight(0.8f).height(14.dp))
            }
            Spacer(Modifier.height(10.dp))
            repeat(4) { line ->
                SkeletonBar(
                    Modifier
                        .fillMaxWidth(if (line % 2 == 0) 0.9f else 0.7f)
                        .height(12.dp)
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SkeletonBar(modifier: Modifier) {
    Spacer(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

@Composable
private fun BrowseQuestionCard(
    index: Int,
    question: com.mcqapp.domain.Question,
    /** Where the search term matched this row; null when it is not a hit. */
    matchKind: MatchField? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    bookmarked: Boolean = false,
    onToggleBookmark: () -> Unit = {},
    onMoveToPosition: () -> Unit = {},
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    /** Section edges: the button moves the whole category, not the question. */
    moveUpIsCategory: Boolean = false,
    moveDownIsCategory: Boolean = false,
    /** The row's category, labelled so a section's bounds (and its pinned
     *  edge buttons) explain themselves. */
    categoryTitle: String? = null,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onToggleSelect: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    highlighted: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("browse-row-${question.id}"),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (highlighted) MaterialTheme.colorScheme.tertiaryContainer
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The category on the left, the card type on the right. A
            // flashcard's type is a rendered label, not a description only: it
            // tells the reader why there are no options below.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Where the term matched, drawn only when the SQL named a
                // genuine location: MatchField.of(NO_MATCH) is null, so a row
                // that is not a search result renders no pill rather than a
                // guess. On Browse that means a blank query: unlike global
                // Search's prefilter, pagingRefsByCategories has no fragment
                // arm, and a non-blank query only returns rows that matched a
                // ticked field. Same composable, copy and colours as Search.
                if (matchKind != null) {
                    MatchKindPill(
                        kind = matchKind,
                        isFlashcard = question.isFlashcard,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                if (categoryTitle != null) {
                    Text(
                        categoryTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (question.isFlashcard) {
                    Text(
                        stringResource(R.string.r2_flashcard_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectionMode) {
                    // B6: an unlabeled checkbox is announced as just
                    // "checkbox, checked". Name the question it selects.
                    // Resolved here, in composition: the semantics lambda is
                    // not a @Composable context.
                    val selectLabel = stringResource(R.string.r2_browse_select_question, index)
                    Checkbox(
                        checked = selected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.semantics { contentDescription = selectLabel }
                    )
                } else {
                    Text(
                        stringResource(R.string.editor_index, index),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
                ContentElements(
                    question.elements,
                    textStyle = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
            }
            QuestionImage(
                src = question.image,
                contentDescription = stringResource(R.string.question_image),
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(Modifier.height(8.dp))
            question.options.forEach { option ->
                val isCorrect = option.id in question.correctOptionIds
                // B6: the glyph alone is meaningless to a screen reader.
                // Replace it with a spoken correct/incorrect label so the
                // answer is available without seeing the tick. Resolved in
                // composition; the semantics lambda is not @Composable.
                val correctnessLabel = stringResource(
                    if (isCorrect) R.string.r2_browse_correct_option
                    else R.string.r2_browse_other_option
                )
                Row(modifier = Modifier.padding(vertical = 2.dp)) {
                    Text(
                        if (isCorrect) "✓" else "○",
                        color = if (isCorrect) verdictColors().correctBorder else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .width(20.dp)
                            .clearAndSetSemantics { contentDescription = correctnessLabel },
                        fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal
                    )
                    ContentElements(option.elements, textStyle = MaterialTheme.typography.bodyMedium)
                }
                if (option.image != null) {
                    QuestionImage(
                        src = option.image,
                        modifier = Modifier.padding(start = 20.dp, top = 2.dp)
                    )
                }
            }

            if (question.explanationElements.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        Icons.Default.Lightbulb,
                        // A card's back is its answer, not an explanation: same
                        // distinction Study makes on the revealed card.
                        contentDescription = stringResource(
                            if (question.isFlashcard) R.string.r2_study_answer_heading
                            else R.string.explanation
                        ),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    ContentElements(
                        question.explanationElements,
                        textStyle = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            QuestionImage(
                src = question.explanationImage,
                contentDescription = stringResource(
                    if (question.isFlashcard) R.string.r2_study_answer_image
                    else R.string.explanation_image
                )
            )

            Spacer(Modifier.height(8.dp))
            if (!selectionMode) {
                // Scrollable so the six-button row never clips on a narrow screen
                // (the 48 dp scrollbar gutter narrows the card, and the row is
                // already wider than a 320 dp card at icon size).
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canMoveUp || canMoveDown) {
                        // Double arrows mark a section move: the button
                        // carries the whole category past its sibling, like
                        // the drawer's category reorder.
                        IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                            Icon(
                                if (moveUpIsCategory) Icons.Default.KeyboardDoubleArrowUp
                                else Icons.Default.KeyboardArrowUp,
                                contentDescription = stringResource(
                                    if (moveUpIsCategory) R.string.move_category_up
                                    else R.string.move_up
                                )
                            )
                        }
                        IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                            Icon(
                                if (moveDownIsCategory) Icons.Default.KeyboardDoubleArrowDown
                                else Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(
                                    if (moveDownIsCategory) R.string.move_category_down
                                    else R.string.move_down
                                )
                            )
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_question))
                    }
                    IconButton(onClick = onMoveToPosition) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.browse_move_to_position)
                        )
                    }
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = stringResource(
                                if (bookmarked) R.string.browse_remove_bookmark
                                else R.string.browse_add_bookmark
                            )
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("browse-delete-${question.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete_question))
                    }
                }
            }
        }
    }
}

/** The shared-context card above a passage group in the browse list. */
@Composable
private fun PassageHeaderCard(
    passage: com.mcqapp.domain.Passage,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onEdit: () -> Unit = {},
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {}
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    passage.title.ifBlank { stringResource(R.string.passage) },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                // Deliberately live in selection/bulk mode too: this edits the
                // passage context, not a row action, so it does NOT follow the
                // arrows' disabled state.
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("browse-edit-passage-" + passage.id)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit_passage))
                }
                // The whole group — passage plus its questions — moves as a
                // block; a member's own up/down stay inside the group.
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.move_passage_up))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.move_passage_down))
                }
            }
            Spacer(Modifier.height(4.dp))
            ContentElements(passage.elements, textStyle = MaterialTheme.typography.bodyMedium)
            QuestionImage(
                src = passage.image,
                contentDescription = stringResource(R.string.passage_image),
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * The ids of [rootId] plus every descendant, read from the pre-order
 * [flatCategories] list: a node's subtree is exactly the nodes that follow it
 * until the next node of depth <= its own. A null [rootId] means "no filter"
 * (null); a non-null but unknown id filters to nothing (empty set) rather than
 * showing everything.
 *
 * The contract and the scan live in [CategorySelection.subtreeIds]; this keeps
 * the name its callers and tests already use.
 */
internal fun subtreeIdsOf(
    flatCategories: List<Pair<com.mcqapp.domain.CategoryNode, Int>>,
    rootId: String?
): Set<String>? = CategorySelection.subtreeIds(flatCategories, rootId)

/**
 * B1 — the one Delete confirmation, shared by the row action (one id) and the
 * bulk action (many). Kept as a pure seam so the "never confirm an empty set,
 * count the captured scope, not the live selection" contract is testable
 * without a Compose test. [request] ignores an empty [ids], so a stale
 * selection can never put up a "Delete 0 questions?" dialog.
 */
internal object BrowseDeleteConfirmation {
    fun request(current: Set<String>?, ids: Set<String>): Set<String>? =
        if (ids.isEmpty()) current else ids

    fun count(pending: Set<String>?): Int = pending?.size ?: 0

    fun showing(pending: Set<String>?): Boolean = !pending.isNullOrEmpty()
}

/**
 * B7 — a serializable snapshot of the filter chips, saved from the screen and
 * restored into the freshly created VM after process death. Serializable so the
 * default `rememberSaveable` registry can store it in the saved-state Bundle.
 *
 * Newer fields default so older saved-state Bundles restore safely.
 */
internal data class BrowseFilterSnapshot(
    val query: String,
    /** Legacy single card filter (pre multi-select). */
    val filter: BrowseListFilter = BrowseListFilter.ALL,
    val categoryFilterIds: Set<String>,
    /** The "match in" ticks, so a process death does not silently widen them. */
    val matchFields: Set<MatchField>,
    /** Legacy single exact tag, folded; blank means none. */
    val tagFolded: String = "",
    /** Multi-select card filters; empty means no restriction. */
    val cardFilters: Set<BrowseListFilter> = emptySet(),
    /** Multi-select exact folded tags. */
    val tagFoldeds: Set<String> = emptySet(),
    /** Tag combine mode. */
    val tagMatchMode: TagMatchMode = TagMatchMode.OR
) : java.io.Serializable {
    companion object {
        fun of(state: BrowseFilterState): BrowseFilterSnapshot = BrowseFilterSnapshot(
            query = state.query,
            filter = BrowseListFilter.ALL,
            categoryFilterIds = state.categoryFilterIds,
            matchFields = state.matchFields,
            tagFolded = "",
            cardFilters = state.cardFilters,
            tagFoldeds = state.tagFoldeds,
            tagMatchMode = state.tagMatchMode
        )
    }
}

internal fun restoreBrowseFilters(
    saved: BrowseFilterSnapshot?,
    initial: BrowseFilterState
): BrowseFilterState = saved?.let {
    val legacyFilter = (it.filter as BrowseListFilter?) ?: BrowseListFilter.ALL
    val legacyTags = (it.tagFoldeds as Set<String>?) ?: emptySet()
    val legacyTag = (it.tagFolded as String?).orEmpty()
    val restoredCardFilters = when {
        ((it.cardFilters as Set<BrowseListFilter>?)?.isNotEmpty() == true) -> it.cardFilters
        legacyFilter != BrowseListFilter.ALL -> setOf(legacyFilter)
        else -> emptySet()
    }
    val restoredTags = when {
        legacyTags.isNotEmpty() -> legacyTags
        legacyTag.isNotBlank() -> setOf(legacyTag)
        else -> emptySet()
    }
    BrowseFilterState(
        query = (it.query as String?).orEmpty(),
        cardFilters = restoredCardFilters,
        categoryFilterIds = (it.categoryFilterIds as Set<String>?) ?: emptySet(),
        // Legacy snapshot missing matchFields: preserve old "all six" behavior.
        matchFields = (it.matchFields as Set<MatchField>?) ?: MatchField.All,
        tagFoldeds = restoredTags,
        tagMatchMode = (it.tagMatchMode as TagMatchMode?) ?: TagMatchMode.OR
    )
} ?: initial

/**
 * Only the fields that differ from the live VM state. Process death starts
 * from the route seed and applies all saved chips; a rotation replays against
 * a VM that already holds them and applies nothing.
 */
internal data class BrowseFilterRestore(
    val query: String? = null,
    val categoryFilterIds: Set<String>? = null,
    val matchFields: Set<MatchField>? = null,
    val cardFilters: Set<BrowseListFilter>? = null,
    val tagFoldeds: Set<String>? = null,
    val tagMatchMode: TagMatchMode? = null
) {
    val hasChanges: Boolean
        get() = query != null || categoryFilterIds != null || matchFields != null ||
            cardFilters != null || tagFoldeds != null || tagMatchMode != null
}

internal fun planBrowseFilterRestore(
    saved: BrowseFilterSnapshot?,
    current: BrowseFilterState
): BrowseFilterRestore {
    if (saved == null) return BrowseFilterRestore()
    val restored = restoreBrowseFilters(saved, current)
    return BrowseFilterRestore(
        query = restored.query.takeIf { it != current.query },
        categoryFilterIds = restored.categoryFilterIds.takeIf { it != current.categoryFilterIds },
        matchFields = restored.matchFields.takeIf { it != current.matchFields },
        cardFilters = restored.cardFilters.takeIf { it != current.cardFilters },
        tagFoldeds = restored.tagFoldeds.takeIf { it != current.tagFoldeds },
        tagMatchMode = restored.tagMatchMode.takeIf { it != current.tagMatchMode && restored.tagFoldeds.size >= 2 }
    )
}
