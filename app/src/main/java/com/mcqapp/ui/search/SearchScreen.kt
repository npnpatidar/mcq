package com.mcqapp.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.previewText
import com.mcqapp.domain.isFlashcard
import com.mcqapp.R
import com.mcqapp.ui.common.LocalUiMessageSender
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.common.MatchInFilterChips
import com.mcqapp.ui.common.MatchKindPill
import com.mcqapp.ui.common.PagingAppendErrorItem
import com.mcqapp.ui.common.PagingErrorRow
import com.mcqapp.ui.common.UiMessage
import com.mcqapp.ui.common.UiMessageTone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    navController: NavController,
    viewModel: SearchViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val debouncing by viewModel.debouncing.collectAsStateWithLifecycle()
    // The query the visible rows were actually produced for. The snippet below
    // explains a row's match, so it must use this, not the live text field.
    val committedQuery by viewModel.committedQuery.collectAsStateWithLifecycle()
    val resultCount by viewModel.resultCount.collectAsStateWithLifecycle()
    val papers by viewModel.papers.collectAsStateWithLifecycle()
    val bookmarkedIds by viewModel.bookmarkedIds.collectAsStateWithLifecycle()
    val bulkRunning by viewModel.bulkBookmarkRunning.collectAsStateWithLifecycle()
    val bulkSummary by viewModel.bulkSummary.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    // The match-in ticks are the search screen's own filter, so they are saved
    // and restored exactly as Browse saves its chips (B7): a rotation keeps the
    // ViewModel and needs no restore, but a process death recreates it with all
    // six fields on, and silently widening a learner's narrow filter is not
    // what they asked for. Restored once on entry, then kept in sync so a later
    // process death saves what is actually ticked. Only the ticks travel this
    // way; the query and the scope sheet are unchanged.
    var savedTicks by rememberSaveable { mutableStateOf<SearchMatchSnapshot?>(null) }
    // Plain remember, NOT saveable: a per-composition one-shot guard, as on
    // Browse — saving it would let a replayed restore skip and then overwrite
    // the saved ticks with the fresh defaults.
    var ticksRestored by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (ticksRestored) return@LaunchedEffect
        savedTicks?.let { snapshot -> viewModel.selectMatchFields(snapshot.fields) }
        ticksRestored = true
    }
    LaunchedEffect(state.matchFields) {
        if (ticksRestored) savedTicks = SearchMatchSnapshot(state.matchFields)
    }
    // Resolved in composition: the snackbar lambdas below are not @Composable.
    val undoLabel = stringResource(R.string.undo)
    // The app's one feedback channel (snackbar + announcement), provided at the
    // nav root and a no-op in a test that does not provide it. The plurals are
    // resolved through the configuration-aware Resources (not a @Composable
    // plural lookup) so the callback below stays a plain function.
    val sendMessage = LocalUiMessageSender.current
    val platformResources = LocalResources.current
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
            // The removal half of the pair keeps an Undo, the same
            // affordance the Bookmarks screen's bulk removal and Browse's
            // row-delete snackbar already use.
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
    val hits = viewModel.pagingData.collectAsLazyPagingItems()
    LaunchedEffect(hits.itemSnapshotList.items) {
        viewModel.observeBookmarks(hits.itemSnapshotList.items.map { it.question.id })
    }

    // Sheet choreography is view state: which step, and which paper step 2 is
    // about. Both survive rotation. The step is initialised only by the OPENING
    // event — an effect keyed on showScopeSheet also ran on rotation and sent a
    // sheet the user had backed to step 1 straight back to step 2.
    var showScopeSheet by rememberSaveable { mutableStateOf(false) }
    var scopeStep by rememberSaveable { mutableStateOf(SearchScopeStep.PAPERS) }
    var chosenPaperId by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.search_all_papers)) },
                navigationIcon = {
                    IconButton(onClick = dropUnlessResumed { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::updateQuery,
                label = { Text(stringResource(R.string.search_text_or_tags)) },
                singleLine = true,
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_search))
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            // One "match in" row replaces the old All/Questions/Options chips,
            // which were three presets of exactly these six ticks (see
            // QuestionSearch.scopeFor). Same chip row, same debounce: a tick is
            // just one more change to the debounced request.
            //
            // The strip scrolls SIDEWAYS instead of wrapping: six chips plus
            // "All six" wrapped to three lines on a 320 dp phone (~150-190 dp),
            // pushing the bulk action and the first result out of the viewport.
            // Under horizontalScroll the shared chips' incoming max width is
            // infinite, so they lay out on one line (~48 dp) — the same
            // treatment Browse's strip has had, from the same shared composable.
            //
            // It is a SIBLING of the list, not a row inside it, exactly as on
            // Browse: the strip's own ScrollBy node sits outside the list's
            // scroll region, so `search-list` stays the only vertical
            // scrollable and the two never compete for a fling. A test selector
            // must therefore name the list by its tag rather than match any
            // scroll action — there are two scrollables in this tree now.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("search-match-chips")
            ) {
                com.mcqapp.ui.common.MatchInFilterChips(
                    selected = state.matchFields,
                    onToggle = viewModel::toggleMatchField,
                    onSelectAll = viewModel::selectAllMatchFields
                )
            }
            Spacer(Modifier.height(2.dp))
            // The bulk action covers the WHOLE result set, and its count is the
            // exact total once the count walk has finished — never the loaded
            // page's size.
            MatchInBulkBookmarkActions(
                total = bulkSummary.total,
                allBookmarked = bulkSummary.allBookmarked,
                busy = bulkRunning,
                onBookmarkAll = {
                    viewModel.bookmarkAll { changed -> onBulkDone(changed, cleared = false) }
                },
                onClearAll = {
                    viewModel.clearAllBookmarks { changed -> onBulkDone(changed, cleared = true) }
                }
            )
            // One entry point for *which cards* are searched. The chips above
            // still narrow *where in a card* to look, so they stay as chips.
            Spacer(Modifier.height(6.dp))
            SearchScopeTrigger(
                state = state,
                papers = papers,
                onClick = {
                    val appliedPaper = state.paperFilterIds.singleOrNull()
                    chosenPaperId = appliedPaper
                    scopeStep = if (appliedPaper != null) {
                        SearchScopeStep.CATEGORIES
                    } else {
                        SearchScopeStep.PAPERS
                    }
                    showScopeSheet = true
                }
            )
            val refresh = hits.loadState.refresh
            val append = hits.loadState.append
            val appending = append is LoadState.Loading
            Spacer(Modifier.height(8.dp))
            // B6: announce status changes politely, not just the result count.
            val announced = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            when {
                debouncing ->
                    Text(
                        stringResource(R.string.searching),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = announced
                    )
                // A blank query used to fall through to a silent empty list.
                searchShowsTypeHint(state.query, debouncing) ->
                    Text(
                        stringResource(R.string.followup_search_type_to_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = announced
                    )
                refresh is LoadState.Loading && hits.itemCount == 0 ->
                    Text(
                        stringResource(R.string.searching),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = announced
                    )
                refresh is LoadState.NotLoading &&
                    resultCount?.exact == true && resultCount!!.lowerBound == 0 &&
                    state.query.isNotBlank() ->
                    Text(
                        stringResource(R.string.no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = announced
                    )
                resultCount != null && resultCount!!.lowerBound > 0 ->
                    Text(
                        // A bounded lower bound shows "N+" while the full
                        // walk finishes, then settles on the exact total from
                        // the same two-phase pipeline the pages use.
                        pluralStringResource(
                            searchCountLabelRes(resultCount!!.exact),
                            resultCount!!.lowerBound, resultCount!!.lowerBound
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
            }
            Spacer(Modifier.height(8.dp))
            // A failed refresh used to fall through every branch and leave a
            // blank list with no way back (consolidated_bugs.md F6).
            if (refresh is LoadState.Error) {
                PagingErrorRow(
                    messageRes = R.string.paging_refresh_failed,
                    onRetry = { hits.retry() }
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    // Tagged so a test can scroll a specific result into view
                    // before asserting on its row: a LazyColumn only composes
                    // what the viewport holds, so an off-screen result has no
                    // semantics at all.
                    .testTag("search-list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    count = hits.itemCount,
                    key = hits.itemKey { it.question.id },
                    contentType = { "hit" }
                ) { index ->
                    val hit = hits[index] ?: return@items
                    // B6: a clickable Card is a button to TalkBack, with a
                    // spoken action; without this it is just a group. The
                    // label is resolved in composition and passed to the
                    // clickable overload (its semantics lambda is not
                    // @Composable, and this BOM has no onClickLabel setter).
                    val openLabel = stringResource(R.string.r2_browse_open_question)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = openLabel, role = Role.Button) {
                                navController.navigate(com.mcqapp.ui.navigation.browseRoute(hit.paperId, hit.question.id))
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                    // Where the term matched, computed by SQL
                                    // and stamped on the row. A row found only
                                    // through a wrong answer option, a tag or
                                    // its passage therefore says so instead of
                                    // looking like a question about the word.
                                    hit.matchKind?.let { kind ->
                                        MatchKindPill(
                                            kind = kind,
                                            isFlashcard = hit.question.isFlashcard,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                Text(
                                    // previewText, not text: the row shows the
                                    // visible text (what the search matched),
                                    // while `text` is the stored shape, markup
                                    // and all.
                                    hit.question.previewText.ifBlank {
                                        stringResource(R.string.r2_browse_blank_text)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                // A hit whose only match is in the back must say
                                // so, or the row looks like a false positive:
                                // the snippet is the back text around the match,
                                // never the whole back. The label is type-aware —
                                // a card's back is its Answer, an MCQ's is its
                                // Explanation — and it reads the committed query,
                                // not `state.query`: the rows are the debounced
                                // request's, and the field may already hold the
                                // next one.
                                com.mcqapp.domain.QuestionSearch
                                    .backSnippet(hit.question, committedQuery)
                                    ?.let { snippet ->
                                        Text(
                                            stringResource(
                                                backSnippetLabelRes(hit.question.isFlashcard),
                                                snippet
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (hit.question.isFlashcard) {
                                        Text(
                                            stringResource(R.string.r2_flashcard_label),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            modifier = Modifier.padding(end = 8.dp)
                                        )
                                    }
                                    Text(
                                        hit.paperTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.toggleBookmark(hit.question.id) }) {
                                Icon(
                                    if (hit.question.id in bookmarkedIds) Icons.Default.Bookmark
                                    else Icons.Default.BookmarkBorder,
                                    contentDescription = stringResource(
                                        if (hit.question.id in bookmarkedIds)
                                            R.string.browse_remove_bookmark
                                        else R.string.browse_add_bookmark
                                    )
                                )
                            }
                        }
                    }
                }
                if (appending) {
                    item(key = "search-load-more", contentType = "load-more") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.width(20.dp).height(20.dp)
                            )
                        }
                    }
                }
                if (hits.loadState.append is LoadState.Error) {
                    item(key = "search-append-error", contentType = "append-error") {
                        PagingAppendErrorItem(hits)
                    }
                }
            }
        }
    }

    // One error at a time, the same contract Browse's rows keep: a failed
    // bookmark write (or a failed bulk one) is reported instead of leaving the
    // icon showing a state the database never took.
    error?.let { shown ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            title = { Text(stringResource(shown.titleRes)) },
            text = { Text(stringResource(shown.messageRes)) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) {
                    Text(stringResource(R.string.ok))
                }
            }
        )
    }

    if (showScopeSheet) {
        SearchScopeSheet(
            papers = papers,
            selectedCategoryIds = state.categoryFilterIds,
            showCategories = scopeStep == SearchScopeStep.CATEGORIES,
            chosenPaperId = chosenPaperId,
            onChoosePaper = { paperId ->
                viewModel.choosePaper(paperId)
                chosenPaperId = paperId
                scopeStep = SearchScopeStep.CATEGORIES
            },
            onToggleCategory = viewModel::toggleCategory,
            onClearCategoriesInPaper = viewModel::clearCategoriesInPaper,
            onClearScope = viewModel::clearScopeFilters,
            onBackToPapers = { scopeStep = SearchScopeStep.PAPERS },
            onDismiss = { showScopeSheet = false }
        )
    }
}

/**
 * The saved match-in ticks, as a serialisable snapshot — the same shape and the
 * same reason as Browse's [com.mcqapp.ui.browse.BrowseFilterSnapshot]: the
 * state survives a process death, which a `rememberSaveable` of an enum set
 * would not (an enum set is not directly bundle-safe across a SavedStateHandle).
 */
internal data class SearchMatchSnapshot(
    val fields: Set<MatchField>
) : java.io.Serializable

/**
 * The label a back-only result row puts in front of its snippet, chosen by the
 * type of the question that matched: a flashcard's back is its **Answer**, a
 * multiple-choice question's back is its **Explanation**. The rest of the app
 * makes the same distinction (Study's revealed card, Browse's back heading), so
 * an MCQ explanation hit must not be announced as an answer.
 *
 * `internal` and type-only so the rule is unit-testable; the caller already
 * knows the card type ([com.mcqapp.domain.isFlashcard]) from the hit it holds.
 */
@androidx.annotation.StringRes
internal fun backSnippetLabelRes(isFlashcard: Boolean): Int =
    if (isFlashcard) R.string.r2_browse_answer_snippet
    else R.string.r2_browse_explanation_snippet

/**
 * The live result-count line: the exact total once the full walk finished, or
 * the bounded "N+" form while it is still counting. A pure choice so both
 * branches are unit-testable without a composition — the "+" is the only
 * visible difference, and it used to be decided inline in the composable.
 */
@androidx.annotation.PluralsRes
internal fun searchCountLabelRes(exact: Boolean): Int =
    if (exact) R.plurals.search_result_count else R.plurals.search_result_count_more

