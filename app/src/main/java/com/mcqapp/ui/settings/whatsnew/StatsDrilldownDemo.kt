package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.stats.StatsAggregator
import com.mcqapp.ui.common.StatsRangeChips
import com.mcqapp.ui.stats.charts.MeterBar
import com.mcqapp.ui.stats.charts.formatPct
import com.mcqapp.ui.stats.charts.formatSeconds
import kotlinx.coroutines.delay

/** The paper scope chip the script taps to narrow the statistics. */
private const val TARGET_SCOPE_PAPER = "scope-paper"

/** The Progress tab the script switches to. */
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
 * The scene starts on the main Statistics screen at the Overview tab — the tab
 * the real screen opens on — switches to Progress, narrows the scope to one
 * paper, switches to the Retention tab, taps a weak category row, and ends on
 * the card details. The final frame holds the detail view so a parked stage
 * still shows the feature. The finger is theatre and never dispatches a touch;
 * the script drives the scene's own state.
 */
@Composable
internal fun StatsDrilldownDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var scopePaperSelected by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(StatsAggregator.Range.D30) }
    var tab by remember { mutableIntStateOf(TAB_OVERVIEW) }
    var showSheet by remember { mutableStateOf(false) }
    // The tab row's own horizontal scroll, the tab-content scroll region and
    // the detail sheet's scroll region.
    val tabScroll = remember { ScrollState(0) }
    val contentScroll = remember { DemoScroll() }
    val sheetScroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the weak card's details are open on the
            // Retention tab for a single paper.
            scopePaperSelected = true
            range = StatsAggregator.Range.D30
            tab = TAB_RETENTION
            showSheet = true
            tabScroll.animateScrollTo(0)
            finger.hide()
        },
        script = {
            // One pass. Reset at the top so a restart is identical to the first run.
            scopePaperSelected = false
            range = StatsAggregator.Range.D30
            tab = TAB_OVERVIEW
            showSheet = false
            tabScroll.animateScrollTo(0)
            contentScroll.state.animateScrollTo(0)
            sheetScroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)
            // 1. Start on the main Statistics screen, on the tab it opens on.
            // The ninth tab starts off-viewport, so the tab row scrolls
            // sideways to reveal Progress before the finger is shown at all —
            // the swipe a learner must make first.
            finger.hide()
            tabScroll.animateScrollTo(Int.MAX_VALUE)
            delay(600)
            finger.show(targets.center(TARGET_TAB_PROGRESS) + Offset(0f, 140f))
            delay(700)
            // 2. Switch to the Progress tab to see the stats it carries.
            finger.moveTo(targets.center(TARGET_TAB_PROGRESS))
            finger.tap()
            tab = TAB_PROGRESS
            delay(1100)
            // 3. Narrow the statistics to one paper.
            finger.show(targets.center(TARGET_SCOPE_PAPER) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_SCOPE_PAPER))
            finger.tap()
            scopePaperSelected = true
            delay(900)
            // 4. Scroll the tab row back and switch to the Retention tab.
            finger.hide()
            tabScroll.animateScrollTo(0)
            delay(500)
            finger.show(targets.center(TARGET_TAB_RETENTION) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_TAB_RETENTION))
            finger.tap()
            tab = TAB_RETENTION
            showSheet = false
            delay(1000)
            // 4b. Retention opens on its trend and calibration cards; scroll
            // down past them to the category card before pointing at a row.
            finger.hide()
            contentScroll.scrollToTarget(targets, TARGET_CATEGORY_ROW)
            delay(300)
            // 5. Tap a weak category row to drill down into details.
            finger.show(targets.center(TARGET_CATEGORY_ROW) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_CATEGORY_ROW))
            finger.tap()
            showSheet = true
            delay(900)
            // 6. Point at the Study action in the details, then settle.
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
            StatsTabRow(selectedTab = tab, targets = targets, tabScroll = tabScroll)
            if (tab != TAB_TESTS) {
                StatsRangeChips(selected = range, onSelect = { range = it })
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (tab) {
                    TAB_RETENTION -> RetentionPreview(targets = targets, scroll = contentScroll)
                    TAB_PROGRESS -> ProgressPreview(scroll = contentScroll)
                    else -> OverviewPreview(scroll = contentScroll)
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
                    .fillMaxWidth()
                    .fillMaxHeight(0.92f),
                targets = targets,
                scroll = sheetScroll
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

/**
 * A tab row modelled on the real Statistics tabs: nine tabs in a sideways
 * scroll the scene owns, so the script can scroll the row to reveal a tab
 * before the finger points at it. The selected tab carries the same primary
 * underline the real row draws.
 */
@Composable
private fun StatsTabRow(selectedTab: Int, targets: DemoTargets, tabScroll: ScrollState) {
    val tabs = listOf(
        R.string.tab_overview,
        R.string.tab_retention,
        R.string.tab_workload,
        R.string.tab_sessions,
        R.string.tab_memory,
        R.string.tab_cards,
        R.string.tab_guessing,
        R.string.tab_tests,
        R.string.tab_progress
    )
    val indicatorColor = MaterialTheme.colorScheme.primary
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(tabScroll)
        ) {
            tabs.forEachIndexed { index, labelRes ->
                val target = when (index) {
                    TAB_RETENTION -> TARGET_TAB_RETENTION
                    TAB_PROGRESS -> TARGET_TAB_PROGRESS
                    else -> null
                }
                val selected = selectedTab == index
                Tab(
                    selected = selected,
                    onClick = {},
                    modifier = (if (target != null) Modifier.demoTarget(targets, target) else Modifier)
                        .drawBehind {
                            if (selected) {
                                val indicatorHeight = 3.dp.toPx()
                                drawRect(
                                    color = indicatorColor,
                                    topLeft = Offset(0f, size.height - indicatorHeight),
                                    size = Size(size.width, indicatorHeight)
                                )
                            }
                        },
                    text = { Text(stringResource(labelRes), maxLines = 1) }
                )
            }
        }
        HorizontalDivider()
    }
}

/** The Progress tab content: the totals card, with its deltas against the previous window. */
@Composable
private fun ProgressPreview(scroll: DemoScroll) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .viewport(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DemoCard(titleRes = R.string.stats_progress_title, subtitleRes = R.string.stats_progress_help) {
            Row(Modifier.fillMaxWidth()) {
                KpiTile(
                    label = stringResource(R.string.stats_reviews),
                    value = "148",
                    delta = "+22",
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = stringResource(R.string.stats_introduced),
                    value = "24",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                KpiTile(
                    label = stringResource(R.string.stats_progress_graduated),
                    value = "18",
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = stringResource(R.string.stats_progress_relapsed),
                    value = "6",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                KpiTile(
                    label = stringResource(R.string.stats_progress_again),
                    value = "12%",
                    delta = stringResource(R.string.demo_stats_drilldown_again_delta, "+2"),
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = stringResource(R.string.stats_progress_lapse_rate),
                    value = "8%",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * The Overview tab: the honest headline card whole, then today's numbers, as
 * the real tab opens. The list scrolls; the stage shows the top of it.
 */
@Composable
private fun OverviewPreview(scroll: DemoScroll) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .viewport(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DemoCard(titleRes = R.string.stats_honest_headline_title) {
            Text(
                text = stringResource(
                    R.string.stats_honest_headline_value,
                    formatPct(0.71)
                ),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.stats_honest_headline_gap,
                    formatPct(0.90),
                    stringResource(R.string.stats_honest_headline_points, "-19")
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = stringResource(R.string.stats_honest_headline_reviews, 148),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.stats_honest_headline_help),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DemoCard(titleRes = R.string.period_today) {
            Row(Modifier.fillMaxWidth()) {
                KpiTile(
                    label = stringResource(R.string.stats_reviews),
                    value = "12",
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    label = stringResource(R.string.stats_recall),
                    value = formatPct(0.78),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * The Retention tab in its real order: the trend card, the calibration card,
 * then the by-group category card — reached only by scrolling past the two
 * chart cards above it. This scene is scoped to one paper, so the category
 * card carries the group subtitle, as the real scoped view does.
 */
@Composable
private fun RetentionPreview(targets: DemoTargets, scroll: DemoScroll) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .viewport(scroll)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DemoCard(
            titleRes = R.string.stats_retention_trend,
            subtitleRes = R.string.stats_retention_trend_help
        ) {
            MeterBar(fraction = 0.72, color = MaterialTheme.colorScheme.primary)
        }
        DemoCard(
            titleRes = R.string.stats_calibration,
            subtitleRes = R.string.stats_calibration_help
        ) {
            Text(
                text = stringResource(
                    R.string.stats_calibration_summary,
                    formatPct(0.72),
                    formatPct(0.78),
                    180,
                    "0.2140"
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        DemoCard(
            titleRes = R.string.stats_by_category_all,
            subtitleRes = R.string.stats_by_group_help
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
                onClick = null,
                showActions = false
            )
            RetentionBarRow(
                label = stringResource(R.string.demo_stats_drilldown_category_weak),
                retention = 0.58,
                reviews = 41,
                onClick = {},
                showActions = true,
                modifier = Modifier.demoTarget(targets, TARGET_CATEGORY_ROW)
            )
            RetentionBarRow(
                label = stringResource(R.string.demo_stats_drilldown_category_mid),
                retention = 0.76,
                reviews = 53,
                onClick = null,
                showActions = false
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

/** One KPI tile, drawn like the real one: value, caption, and the signed delta. */
@Composable
private fun KpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    delta: String? = null
) {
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
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (delta != null) {
            Text(
                text = delta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * A category/stat row modelled on the real retention bar. The Study/Retest
 * actions are drawn only on the row that carries them — the tapped weak row,
 * whose drill card and paper scope the real screen requires — as the real
 * TextButtons, never as plain text on every row.
 */
@Composable
private fun RetentionBarRow(
    label: String,
    retention: Double,
    reviews: Int,
    onClick: (() -> Unit)?,
    showActions: Boolean,
    modifier: Modifier = Modifier
) {
    val container = MaterialTheme.colorScheme.surfaceContainerLow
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
                text = "${formatPct(retention)} · $reviews",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        MeterBar(
            fraction = retention,
            color = MaterialTheme.colorScheme.primary
        )
        if (showActions) {
            val studySpoken = stringResource(R.string.stats_action_study_these_a11y, label)
            val retestSpoken = stringResource(R.string.stats_action_retest_these_a11y, label)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = {},
                    modifier = Modifier.semantics { contentDescription = studySpoken }
                ) {
                    Text(stringResource(R.string.stats_action_study_these))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.semantics { contentDescription = retestSpoken }
                ) {
                    Text(stringResource(R.string.stats_action_retest))
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}

/**
 * The card details sheet, modelled on the real CardInfoSheet: a modal bottom
 * sheet with its drag handle, a scrolling body of memory lines and history,
 * and the Study/Retest actions pinned below the scroll, as the real sheet
 * pins them. One history row is drawn, captioned as such.
 */
@Composable
private fun CardDetailPreview(
    modifier: Modifier = Modifier,
    targets: DemoTargets,
    scroll: DemoScroll
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .viewport(scroll)
                    .padding(horizontal = 24.dp)
            ) {
                Text(
                text = stringResource(R.string.demo_stats_drilldown_card_question),
                style = MaterialTheme.typography.titleSmall
                )
                Spacer(Modifier.height(10.dp))
                DetailLine(label = stringResource(R.string.stats_state), value = stringResource(R.string.stats_review_kind))
                DetailLine(label = stringResource(R.string.stats_interval_label), value = "18 d")
                DetailLine(label = stringResource(R.string.stats_due_label), value = "5 Dec 26, 08:00")
                DetailLine(label = stringResource(R.string.stats_stability_label), value = "14.2")
                DetailLine(label = stringResource(R.string.stats_stability_fast_label), value = "—")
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
                // The two summary lines the real sheet shows above the rows.
                DetailLine(label = stringResource(R.string.stats_card_again_rate), value = "18%")
                DetailLine(label = stringResource(R.string.stats_card_mean_time), value = formatSeconds(9.2))

                Spacer(Modifier.height(4.dp))
                HistoryRowPreview(date = "4 Dec 26, 09:10", gradeRes = R.string.grade_again, gradeColor = MaterialTheme.colorScheme.error, detail = "12s · S 9.1 · D 5.6 · I 1d")
                Text(
                text = stringResource(R.string.demo_stats_drilldown_one_review_shown),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            Spacer(Modifier.height(12.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {},
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_DETAIL_STUDY)
                ) {
                    Text(stringResource(R.string.stats_action_study))
                }
                OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.stats_action_retest))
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