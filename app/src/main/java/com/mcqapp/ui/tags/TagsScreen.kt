package com.mcqapp.ui.tags

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.mcqapp.R
import com.mcqapp.data.local.TagCount
import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.ui.importscreen.displayTitle

/**
 * The drawer's all-papers tag census. The list is deliberately scope-free;
 * actions appear only on a paper row in the sheet, because all three
 * destinations need a paper id and silently picking one would be a lie.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsScreen(
    repository: McqRepository,
    navController: NavController,
    viewModel: TagsViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visible = filterTagCensus(state.tags, state.query)
    val selected = state.selectedFolded
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tags_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = dropUnlessResumed { navController.popBackStack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQuery,
                label = { Text(stringResource(R.string.tags_screen_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("tags-search")
            )
            Spacer(Modifier.height(8.dp))
            when {
                state.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.testTag("tags-loading"))
                    }
                }
                state.error != null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // The polite liveRegion pattern Search's status
                            // lines use: a load failure announces itself once
                            // instead of sitting silently behind the spinner
                            // that just stopped.
                            Text(
                                state.error!!,
                                modifier = Modifier.semantics {
                                    liveRegion = LiveRegionMode.Polite
                                }
                            )
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = viewModel::reload) {
                                Text(stringResource(R.string.retry))
                            }
                        }
                    }
                }
                state.tags.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(
                                if (state.hasPapers) R.string.tags_screen_no_tags
                                else R.string.tags_screen_empty_library
                            ),
                            modifier = Modifier.testTag("tags-empty")
                        )
                    }
                }
                visible.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            stringResource(R.string.tags_screen_no_match, state.query),
                            modifier = Modifier.testTag("tags-no-match")
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("tags-list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
                    ) {
                        items(visible, key = { it.tagFolded }) { tag ->
                            // A clickable Card merges into a button to
                            // TalkBack with no spoken action otherwise; the
                            // label is resolved in composition (this BOM has
                            // no onClickLabel semantics setter) and names the
                            // tag the row opens, the same pattern Search's
                            // result rows use.
                            val openLabel = stringResource(R.string.tags_screen_open_tag, tag.tag)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClickLabel = openLabel, role = Role.Button) {
                                        viewModel.openTag(tag)
                                    }
                                    .testTag("tags-row-${tag.tagFolded}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        tag.tag,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        pluralStringResource(R.plurals.tags_screen_count, tag.count, tag.count),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // The sheet is keyed on the folded identity, not on the row object: a
    // reload replacing the list must not re-open a stale tag's breakdown.
    if (selected != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeTag,
            sheetState = sheetState
        ) {
            TagPaperSheetContent(
                label = state.selectedLabel,
                loading = state.breakdownLoading,
                rows = state.breakdown,
                sheetError = state.sheetError,
                onRetryBreakdown = viewModel::retryBreakdown,
                onStudy = { paperId ->
                    val route = TagActionRoutes.study(TagPaperScope(paperId, selected))
                    viewModel.closeTag()
                    navController.navigate(route)
                },
                onTest = { paperId ->
                    val route = TagActionRoutes.test(TagPaperScope(paperId, selected))
                    viewModel.closeTag()
                    navController.navigate(route)
                },
                onBrowse = { paperId ->
                    val route = TagActionRoutes.browse(TagPaperScope(paperId, selected))
                    viewModel.closeTag()
                    navController.navigate(route)
                }
            )
        }
    }
}

/**
 * Stateless sheet body so a UI test can host the exact rows without the app's
 * navigation graph. Every action names its paper row, never an arbitrary one.
 */
@Composable
internal fun TagPaperSheetContent(
    label: String,
    loading: Boolean,
    rows: List<TagPaperCount>,
    sheetError: String?,
    onRetryBreakdown: () -> Unit,
    onStudy: (String) -> Unit,
    onTest: (String) -> Unit,
    onBrowse: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(
            stringResource(R.string.tags_screen_papers_title, label),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.testTag("tags-sheet-title")
        )
        Spacer(Modifier.height(8.dp))
        when {
            loading -> CircularProgressIndicator(modifier = Modifier.testTag("tags-sheet-loading"))
            sheetError != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tags-sheet-error")
                    // The polite liveRegion pattern Search's status lines
                    // use: a failed breakdown announces itself once instead of
                    // leaving TalkBack on the silent empty list behind it.
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(sheetError)
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = onRetryBreakdown,
                    modifier = Modifier.testTag("tags-sheet-retry")
                ) { Text(stringResource(R.string.retry)) }
            }
            rows.isEmpty() -> Text(
                stringResource(R.string.tags_screen_no_papers),
                modifier = Modifier.testTag("tags-sheet-empty")
            )
            else -> LazyColumn(
                modifier = Modifier.testTag("tags-paper-list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(rows, key = { it.paperId }) { paper ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tags-paper-row-${paper.paperId}")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                displayTitle(paper.paperTitle),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(pluralStringResource(R.plurals.tags_screen_count, paper.count, paper.count))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // A disabled button announces only "disabled",
                            // so the reason travels with it: the same sentence
                            // the row shows under the buttons, named on the
                            // control's own semantics where TalkBack reads it.
                            val testDisabledReason =
                                stringResource(R.string.tags_screen_test_flashcards_only)
                            TextButton(
                                onClick = { onStudy(paper.paperId) },
                                modifier = Modifier.testTag("tags-study-${paper.paperId}")
                            ) { Text(stringResource(R.string.tags_screen_study)) }
                            OutlinedButton(
                                enabled = paper.canStartTest,
                                onClick = { onTest(paper.paperId) },
                                modifier = Modifier
                                    .testTag("tags-test-${paper.paperId}")
                                    .then(
                                        if (paper.canStartTest) Modifier else Modifier.semantics {
                                            stateDescription = testDisabledReason
                                        }
                                    )
                            ) { Text(stringResource(R.string.tags_screen_test)) }
                            TextButton(
                                onClick = { onBrowse(paper.paperId) },
                                modifier = Modifier.testTag("tags-browse-${paper.paperId}")
                            ) { Text(stringResource(R.string.tags_screen_browse)) }
                        }
                        if (!paper.canStartTest) {
                            Text(
                                stringResource(R.string.tags_screen_test_flashcards_only),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("tags-test-reason-${paper.paperId}")
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
