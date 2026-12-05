package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.stats.StatsAggregator
import com.mcqapp.ui.common.StatsRangeChips
import com.mcqapp.ui.stats.charts.MeterBar
import kotlinx.coroutines.delay

/** The paper scope chip the script taps to narrow the statistics. */
private const val TARGET_SCOPE_PAPER = "scope-paper"

/** The Progress tab (initial screen) target. */
private const val TARGET_TAB_PROGRESS = "tab-progress"

/** The Retention tab the script switches to. */
private const val TARGET_TAB_RETENTION = "tab-retention"

/** The weak category row the script taps to drill into details. */
private const val TARGET_CATEGORY_ROW = "category-row"

/** The Study action on the opened detail sheet. */
private const val TARGET_DETAIL_STUDY = "detail-study"

private const val TAB_OVERVIEW = 0
private const val TAB_RETENTION = 1
private const val TAB_WORKLOAD = 2
private const val TAB_SESSIONS = 3
private const val TAB_MEMORY = 4
private const val TAB_CARDS = 5
private const val TAB_GUESSING = 6
private const val TAB_TESTS = 7
private const val TAB_PROGRESS = 8

/**
 * The Statistics scope, tabs and card drill-down, played as a full screen.
 *
 * Statistics lets a learner pick one paper or all papers, switch between tabs,
 * and tap a category or stat row to open the details behind it. The detail view
 * shows that card's memory and review history. Each section appears only when
 * there is data to show.
 *
 * The scene starts on the main Statistics screen at the Progress tab, narrows
 * the scope to one paper, switches to the Retention tab, taps a weak category
 * row, and ends on the card details. The final frame holds the detail view so a
 * parked stage still shows the feature. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun StatsDrilldownDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var scopePaperSelected by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(StatsAggregator.Range.D30) }
    var tab by remember { mutableIntStateOf(TAB_PROGRESS) }
    var showSheet by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the weak card's details are open on the
            // Retention tab for a single paper.
            scopePaperSelected = true
            range = StatsAggregator.Range.D30
            tab = TAB_RETENTION
            showSheet = true
            finger.hide()
        },
        script = {
            // One pass. Reset at the top so a restart is identical to the first run.
            scopePaperSelected = false
            range = StatsAggregator.Range.D30
            tab = TAB_PROGRESS
            showSheet = false
            finger.hide()
            delay(900)
            // 1. Start on the main Progress/Stats screen (Progress tab) so the
            // learner sees the stats before drilling in.
            finger.show(targets.center(TARGET_TAB_PROGRESS) + Offset(0f, 140f))
            delay(700)
            finger.hide()
            delay(500)
            // 2. Narrow the statistics to one paper.
            finger.show(targets.center(TARGET_SCOPE_PAPER) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_SCOPE_PAPER))
            finger.tap()
            scopePaperSelected = true
            delay(900)
            // 3. Switch to the Retention tab to inspect categories.
            finger.moveTo(targets.center(TARGET_TAB_RETENTION))
            finger.tap()
            tab = TAB_RETENTION
            showSheet = false
            delay(1000)
            // 4. Tap a weak category row to drill down into details.
            finger.moveTo(targets.center(TARGET_CATEGORY_ROW))
            finger.tap()
            showSheet = true
            delay(900)
            // 5. Point at the Study action in the details, then settle.
            finger.moveTo(targets.center(TARGET_DETAIL_STUDY))
            delay(900)
            finger.hide()
            delay(1100)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            StatsTopBar()
            ScopeRow(paperSelected = scopePaperSelected, targets = targets)
            StatsTabRow(selectedTab = tab, targets = targets)
            if (tab != TAB_TESTS) {
                StatsRangeChips(selected = range, onSelect = { range = it })
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (tab) {
                    TAB_RETENTION -> RetentionPreview(targets = targets)
                    TAB_PROGRESS -> ProgressPreview()
                    else -> OverviewPreview()
                }
            }
        }

        if (showSheet) {
            // A scrim and a bottom panel stand in for the real detail sheet.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f))
            )
            CardDetailPreview(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                targets = targets
            )
        }

        finger.Draw()
    }
}

/** The real Statistics top bar: back arrow and title. */
@Composable
private fun StatsTopBar() {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.stats),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/** The scope chips at the top of Statistics: all papers, or one paper. */
@Composable
private fun ScopeRow(paperSelected: Boolean, targets: DemoTargets) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = !paperSelected,
            onClick = {},
            label = { Text(stringResource(R.string.stats_all_papers), maxLines = 1) }
        )
        FilterChip(
            selected = paperSelected,
            onClick = {},
            modifier = Modifier.demoTarget(targets, TARGET_SCOPE_PAPER),
            label = {
                Text(
                    stringResource(R.string.demo_stats_drilldown_paper_name),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )
    }
}

/** A tab row modelled on the real Statistics tabs. */
@Composable
private fun StatsTabRow(selectedTab: Int, targets: DemoTargets) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedTab,
        edgePadding = 0.dp,
        containerColor = MaterialTheme.colorScheme.surface,
        divider = {}
    ) {
        Tab(
            selected = selectedTab == TAB_OVERVIEW,
            onClick = {},
            text = { Text(stringResource(R.string.tab_overview), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_RETENTION,
            onClick = {},
            modifier = Modifier.demoTarget(targets, TARGET_TAB_RETENTION),
            text = { Text(stringResource(R.string.tab_retention), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_WORKLOAD,
            onClick = {},
            text = { Text(stringResource(R.string.tab_workload), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_SESSIONS,
            onClick = {},
            text = { Text(stringResource(R.string.tab_sessions), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_MEMORY,
            onClick = {},
            text = { Text(stringResource(R.string.tab_memory), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_CARDS,
            onClick = {},
            text = { Text(stringResource(R.string.tab_cards), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_GUESSING,
            onClick = {},
            text = { Text(stringResource(R.string.tab_guessing), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_TESTS,
            onClick = {},
            text = { Text(stringResource(R.string.tab_tests), maxLines = 1) }
        )
        Tab(
            selected = selectedTab == TAB_PROGRESS,
            onClick = {},
            modifier = Modifier.demoTarget(targets, TARGET_TAB_PROGRESS),
            text = { Text(stringResource(R.string.tab_progress), maxLines = 1) }
        )
    }
}

/** The Progress tab content: real-looking KPI grid showing stats to drill into. */
@Composable
private fun ProgressPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DemoCard(titleRes = R.string.stats_progress_title, subtitleRes = R.string.stats_progress_help) {
            Row(Modifier.fillMaxWidth()) {
                KpiTile(label = stringResource(R.string.stats_reviews), value = "148", modifier = Modifier.weight(1f))
                KpiTile(label = stringResource(R.string.stats_introduced), value = "24", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                KpiTile(label = stringResource(R.string.stats_progress_graduated), value = "18", modifier = Modifier.weight(1f))
                KpiTile(label = stringResource(R.string.stats_progress_relapsed), value = "6", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                KpiTile(label = stringResource(R.string.stats_progress_again), value = "12%", modifier = Modifier.weight(1f))
                KpiTile(label = stringResource(R.string.stats_progress_lapse_rate), value = "8%", modifier = Modifier.weight(1f))
            }
        }
        DemoCard(
            titleRes = R.string.stats_progress_comparison_title,
            subtitleRes = R.string.stats_progress_comparison_help
        ) {
            Row(Modifier.fillMaxWidth()) {
                KpiTile(label = stringResource(R.string.stats_progress_reviews_vs), value = "148 (+22)", modifier = Modifier.weight(1f))
                KpiTile(label = stringResource(R.string.stats_progress_pass_vs), value = "88% (+3 pts)", modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                KpiTile(label = stringResource(R.string.stats_progress_time_vs), value = "1h 12m (-6m)", modifier = Modifier.weight(1f))
                KpiTile(label = stringResource(R.string.stats_progress_days_vs), value = "5 (+1)", modifier = Modifier.weight(1f))
            }
        }
    }
}

/** A small Overview placeholder so other tabs feel real when visited. */
@Composable
private fun OverviewPreview() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DemoCard(titleRes = R.string.tab_overview) {
            Text(
                text = stringResource(R.string.demo_stats_drilldown_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The Retention tab: category bars that can be tapped to drill down. */
@Composable
private fun RetentionPreview(targets: DemoTargets) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DemoCard(
            titleRes = R.string.stats_by_category_all,
            subtitleRes = R.string.stats_by_category_all_help
        ) {
            Text(
                text = stringResource(R.string.stats_group_bar_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            RetentionBarRow(
                label = stringResource(R.string.demo_stats_drilldown_category_strong),
                retention = 0.92,
                reviews = 64,
                onClick = null
            )
            RetentionBarRow(
                label = stringResource(R.string.demo_stats_drilldown_category_weak),
                retention = 0.58,
                reviews = 41,
                onClick = null,
                modifier = Modifier.demoTarget(targets, TARGET_CATEGORY_ROW),
                highlight = true
            )
            RetentionBarRow(
                label = stringResource(R.string.demo_stats_drilldown_category_mid),
                retention = 0.76,
                reviews = 53,
                onClick = null
            )
        }
        DemoCard(titleRes = R.string.stats_by_interval, subtitleRes = R.string.stats_by_interval_help) {
            Text(
                text = stringResource(R.string.stats_group_bar_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            RetentionBarRow(
                label = stringResource(R.string.stats_interval_1_7),
                retention = 0.84,
                reviews = 38,
                onClick = null
            )
            RetentionBarRow(
                label = stringResource(R.string.stats_interval_8_21),
                retention = 0.71,
                reviews = 29,
                onClick = null
            )
        }
    }
}

@Composable
private fun DemoCard(
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int? = null,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitleRes != null) {
                Text(
                    text = stringResource(subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )
            } else {
                Spacer(Modifier.height(8.dp))
            }
            content()
        }
    }
}

@Composable
private fun KpiTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A category/stat row modelled on the real retention bar. */
@Composable
private fun RetentionBarRow(
    label: String,
    retention: Double,
    reviews: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val container = if (highlight) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(container)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(retention * 100).toInt()}% · $reviews",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        MeterBar(
            fraction = retention,
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_action_study_these),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.stats_action_retest),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
    Spacer(Modifier.height(4.dp))
}

/** The card details sheet preview, modelled on the real CardInfoSheet. */
@Composable
private fun CardDetailPreview(modifier: Modifier = Modifier, targets: DemoTargets) {
    Card(
        modifier = modifier.padding(top = 56.dp),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.demo_stats_drilldown_card_question),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(10.dp))
            DetailLine(label = stringResource(R.string.stats_state), value = stringResource(R.string.stats_review_kind))
            DetailLine(label = stringResource(R.string.stats_interval_label), value = "18 d")
            DetailLine(label = stringResource(R.string.stats_due_label), value = "5 Dec 26, 08:00")
            DetailLine(label = stringResource(R.string.stats_stability_label), value = "14.2")
            DetailLine(label = stringResource(R.string.stats_difficulty_label), value = "5.8")
            DetailLine(label = stringResource(R.string.stats_predicted), value = "72%")
            DetailLine(label = stringResource(R.string.stats_lapses), value = "3")
            DetailLine(label = stringResource(R.string.stats_reviews_label), value = "11")

            Spacer(Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.stats_history),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(6.dp))
            HistoryRowPreview(date = "4 Dec 26, 09:10", gradeRes = R.string.grade_again, gradeColor = MaterialTheme.colorScheme.error, detail = "12s · S 9.1 · D 5.6 · I 1d")
            HistoryRowPreview(date = "28 Nov 26, 07:40", gradeRes = R.string.grade_good, gradeColor = MaterialTheme.colorScheme.primary, detail = "8s · S 7.4 · D 5.4 · I 6d")

            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f).demoTarget(targets, TARGET_DETAIL_STUDY),
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.stats_action_study),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.stats_action_retest),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun HistoryRowPreview(date: String, @StringRes gradeRes: Int, gradeColor: androidx.compose.ui.graphics.Color, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = date,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(gradeRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = gradeColor
            )
        }
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
