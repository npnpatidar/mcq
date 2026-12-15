package com.mcqapp.ui.stats

import android.os.SystemClock
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.mcqapp.R
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.stats.CardReference
import com.mcqapp.domain.stats.StatsAggregator
import com.mcqapp.ui.common.StatsRangeChips
import com.mcqapp.ui.stats.sections.CardsSection
import com.mcqapp.ui.stats.sections.GuessingSection
import com.mcqapp.ui.stats.sections.MemorySection
import com.mcqapp.ui.stats.sections.OverviewSection
import com.mcqapp.ui.stats.sections.ProgressSection
import com.mcqapp.ui.stats.sections.RetentionSection
import com.mcqapp.ui.stats.sections.SessionsSection
import com.mcqapp.ui.stats.sections.StatsAction
import com.mcqapp.ui.stats.sections.StatsActionScope
import com.mcqapp.ui.stats.sections.TestsSection
import com.mcqapp.ui.stats.sections.WorkloadSection
import com.mcqapp.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A tapped finding may not push another destination inside this window. */
private const val ACTION_GUARD_MS = 600L

/**
 * The statistics page: scope and range selectors on top, nine tabs of graphs
 * below, and a per-card drill-down sheet reachable from every ranked list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    repository: McqRepository,
    navController: NavController,
    viewModel: StatsViewModel = viewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cardDetail by viewModel.cardDetail.collectAsStateWithLifecycle()
    val dailyGoal by viewModel.dailyGoal.collectAsStateWithLifecycle()

    val actionScope = rememberCoroutineScope()
    val lastActionAt = remember { mutableStateOf(0L) }
    fun go(scope: StatsActionScope, action: StatsAction) {
        // Two quick taps on neighbouring bars must not push two destinations:
        // both the direct and the resolved-category path land here.
        val now = SystemClock.elapsedRealtime()
        if (now - lastActionAt.value < ACTION_GUARD_MS) return
        lastActionAt.value = now
        // Close the drill-down first: without this, Back would land on
        // Statistics with the same sheet open again instead of on the page.
        viewModel.dismissCard()
        navController.navigate(
            if (action == StatsAction.STUDY) scope.studyRoute() else scope.testRoute()
        )
    }

    /**
     * A category bar knows a title, not an id, and the routes take ids. Resolve
     * the id from a card inside that bar; if the card has moved on or the read
     * fails, fall back to the paper rather than leaving the tap with no step.
     */
    fun goCategory(ref: CardReference, action: StatsAction) {
        actionScope.launch {
            val categoryId = try {
                withContext(Dispatchers.IO) {
                    repository.db().questionDao().getCategoryIdById(ref.questionId)
                }
            } catch (e: Exception) {
                Logger.e("STATS", "Could not resolve the category for a stats action", e)
                null
            }
            val scope = if (categoryId.isNullOrBlank()) {
                StatsActionScope.fromPaper(ref.paperId)
            } else {
                StatsActionScope.fromCategory(ref.paperId, categoryId)
            }
            go(scope, action)
        }
    }

    // Reviews logged elsewhere (a study session) must show up when coming back.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.stats)) },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (state.papers.size > 1) {
                ScopeSelector(
                    papers = state.papers,
                    selected = state.scopePaperId,
                    onSelect = viewModel::setScope
                )
            }
            PrimaryScrollableTabRow(
                selectedTabIndex = state.tab.ordinal,
                edgePadding = 0.dp
            ) {
                listOf(
                    R.string.tab_overview,
                    R.string.tab_retention,
                    R.string.tab_workload,
                    R.string.tab_sessions,
                    R.string.tab_memory,
                    R.string.tab_cards,
                    R.string.tab_guessing,
                    R.string.tab_tests,
                    R.string.tab_progress
                ).forEachIndexed { index, titleRes ->
                    val section = StatsViewModel.Tab.entries[index]
                    Tab(
                        selected = state.tab == section,
                        onClick = { viewModel.selectTab(section) },
                        text = { Text(stringResource(titleRes)) }
                    )
                }
            }
            if (state.tab != StatsViewModel.Tab.TESTS) {
                RangeSelector(state.range, viewModel::setRange)
            } else {
                // Tests is lifetime-only: say so where the chips would have
                // been, instead of leaving the picker's absence unexplained.
                Text(
                    stringResource(R.string.stats_tests_all_time),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            when {
                state.loadError != null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    // Retryable: a bare error text left a dead page until the
                    // user left and came back (consolidated_bugs.md E8).
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.stats_load_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        androidx.compose.material3.Button(onClick = viewModel::refresh) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
                !state.visibleSliceLoaded -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
                else -> {
                    val openCard: (String, String) -> Unit = { paperId, questionId ->
                        viewModel.openCard(paperId, questionId)
                    }
                    val questionText = state.questionText
                    key(state.tab) {
                        when (state.tab) {
                            StatsViewModel.Tab.OVERVIEW -> state.overview?.let { data ->
                                OverviewSection(
                                    bundle = data,
                                    dailyGoal = dailyGoal,
                                    questionText = questionText,
                                    onOpenCard = { openCard(it.paperId, it.questionId) },
                                    onOpenSettings = { navController.navigate("settings") }
                                )
                            }
                            StatsViewModel.Tab.RETENTION -> state.retention?.let { retention ->
                                RetentionSection(
                                    bundle = retention,
                                    scopePaperId = state.scopePaperId,
                                    onOpenCard = { ref ->
                                        openCard(ref.paperId, ref.questionId)
                                    },
                                    onStudy = { go(it, StatsAction.STUDY) },
                                    onRetest = { go(it, StatsAction.RETEST) },
                                    onStudyCategory = { goCategory(it, StatsAction.STUDY) },
                                    onRetestCategory = { goCategory(it, StatsAction.RETEST) }
                                )
                            }
                            StatsViewModel.Tab.WORKLOAD -> state.workload?.let { data ->
                                WorkloadSection(
                                    bundle = data,
                                    questionText = questionText,
                                    onOpenCard = { openCard(it.paperId, it.questionId) }
                                )
                            }
                            StatsViewModel.Tab.SESSIONS -> state.sessions?.let { data ->
                                SessionsSection(data)
                            }
                            StatsViewModel.Tab.MEMORY -> state.memory?.let { MemorySection(it) }
                            StatsViewModel.Tab.CARDS -> state.cards?.let { data ->
                                CardsSection(
                                    bundle = data,
                                    questionText = questionText,
                                    onOpenCard = { openCard(it.paperId, it.questionId) }
                                )
                            }
                            StatsViewModel.Tab.GUESSING -> state.guessing?.let { data ->
                                GuessingSection(
                                    bundle = data,
                                    questionText = questionText,
                                    onOpenCard = { openCard(it.paperId, it.questionId) },
                                    onOpenTopicCard = { ref ->
                                        openCard(ref.paperId, ref.questionId)
                                    }
                                )
                            }
                            StatsViewModel.Tab.TESTS -> state.testProgress?.let { data ->
                                TestsSection(
                                    data = data,
                                    onOpenAttempt = { attemptId ->
                                        navController.navigate(
                                            com.mcqapp.ui.navigation.resultsRoute(attemptId)
                                        )
                                    }
                                )
                            }
                            StatsViewModel.Tab.PROGRESS -> state.progress?.let { data ->
                                ProgressSection(data)
                            }
                        }
                    }
                }
            }
        }
    }

    cardDetail?.let { detail ->
        val detailScope = StatsActionScope.fromCard(CardReference(detail.paperId, detail.questionId))
        CardInfoSheet(
            detail = detail,
            onDismiss = viewModel::dismissCard,
            onRetry = viewModel::retryCard,
            onStudy = { go(detailScope, StatsAction.STUDY) },
            onRetest = { go(detailScope, StatsAction.RETEST) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScopeSelector(
    papers: List<com.mcqapp.domain.Paper>,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text(stringResource(R.string.stats_all_papers)) }
        )
        papers.forEach { paper ->
            FilterChip(
                selected = selected == paper.id,
                onClick = { onSelect(paper.id) },
                label = { Text(paper.title, maxLines = 1) }
            )
        }
    }
}

@Composable
private fun RangeSelector(
    selected: StatsAggregator.Range,
    onSelect: (StatsAggregator.Range) -> Unit
) {
    StatsRangeChips(selected = selected, onSelect = onSelect)
}
