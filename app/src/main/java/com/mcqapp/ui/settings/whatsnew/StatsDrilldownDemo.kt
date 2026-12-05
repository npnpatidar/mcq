package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The paper scope chip the script taps to narrow the statistics. */
private const val TARGET_SCOPE_PAPER = "scope-paper"

/** The Retention tab the script switches to. */
private const val TARGET_TAB_RETENTION = "tab-retention"

/** The weak interval bar the script taps to open the card details. */
private const val TARGET_WEAK_BAR = "weak-bar"

private const val TAB_OVERVIEW = 0
private const val TAB_RETENTION = 1
private const val TAB_WORKLOAD = 2

/**
 * The Statistics scope, tabs and card drill-down, played as a small scene.
 *
 * Statistics lets a learner pick one paper or all papers, switch between tabs
 * such as Retention, and tap a bar to open the card behind it. The detail view
 * shows that card's memory and review history. Each section appears only when
 * there is data to show.
 *
 * The scene switches scope to one paper, opens the Retention tab, taps a weak
 * interval bar, and ends on the card details. The final frame holds the detail
 * view so a parked stage still shows the feature. The finger is theatre and
 * never dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun StatsDrilldownDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var scopePaperSelected by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(TAB_OVERVIEW) }
    var showSheet by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the weak card's details are open on the
            // Retention tab for a single paper.
            scopePaperSelected = true
            tab = TAB_RETENTION
            showSheet = true
            finger.hide()
        },
        script = {
            // One pass. Reset at the top so a restart is identical to the first run.
            scopePaperSelected = false
            tab = TAB_OVERVIEW
            showSheet = false
            finger.hide()
            delay(700)
            // 1. Narrow the statistics to one paper.
            finger.show(targets.center(TARGET_SCOPE_PAPER) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_SCOPE_PAPER))
            finger.tap()
            scopePaperSelected = true
            delay(900)
            // 2. Switch to the Retention tab.
            finger.moveTo(targets.center(TARGET_TAB_RETENTION))
            finger.tap()
            tab = TAB_RETENTION
            showSheet = false
            delay(1000)
            // 3. Tap a weak bar to open the card behind it.
            finger.moveTo(targets.center(TARGET_WEAK_BAR))
            finger.tap()
            showSheet = true
            delay(900)
            finger.hide()
            delay(900)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScopeRow(
                paperSelected = scopePaperSelected,
                targets = targets
            )
            StatsTabRow(selectedTab = tab, targets = targets)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (tab == TAB_RETENTION) {
                    RetentionPreview(targets = targets)
                } else {
                    OverviewPreview()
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
            )
        }

        finger.Draw()
    }
}

/** The scope chips at the top of Statistics: all papers, or one paper. */
@Composable
private fun ScopeRow(paperSelected: Boolean, targets: DemoTargets) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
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

/** A small tab row modelled on the real Statistics tabs. */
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
    }
}

/** A quiet placeholder for the Overview tab so the tab switch is visible. */
@Composable
private fun OverviewPreview() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.tab_overview),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.stats_all_papers),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** A simplified Retention view with two interval bars, one of them weak. */
@Composable
private fun RetentionPreview(targets: DemoTargets) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.stats_by_interval),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.stats_group_bar_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )
            RetentionBarPreview(
                label = stringResource(R.string.stats_interval_1_7),
                value = "88% · 24",
                fraction = 0.88f,
                weak = false,
                modifier = Modifier
            )
            RetentionBarPreview(
                label = stringResource(R.string.stats_interval_8_21),
                value = "42% · 12",
                fraction = 0.42f,
                weak = true,
                modifier = Modifier.demoTarget(targets, TARGET_WEAK_BAR)
            )
        }
    }
}

/** One retention bar, drawn to echo the real Retention bar rows. */
@Composable
private fun RetentionBarPreview(
    label: String,
    value: String,
    fraction: Float,
    weak: Boolean,
    modifier: Modifier
) {
    val barColor = if (weak) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val container = MaterialTheme.colorScheme.surfaceVariant
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                value,
                style = MaterialTheme.typography.labelSmall,
                color = if (weak) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(container, RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .background(barColor, RoundedCornerShape(4.dp))
            )
        }
    }
}

/** A compact card-detail sheet, modelled on the real per-card drill-down. */
@Composable
private fun CardDetailPreview(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .background(
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(2.dp)
                    )
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.demo_stats_drilldown_card_question),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            DetailLine(
                label = stringResource(R.string.stats_state),
                value = stringResource(R.string.stats_review_kind)
            )
            DetailLine(
                label = stringResource(R.string.stats_interval_label),
                value = "12 d"
            )
            DetailLine(
                label = stringResource(R.string.stats_due_label),
                value = "20 Jun 26, 08:00"
            )
            DetailLine(
                label = stringResource(R.string.stats_predicted),
                value = "42%"
            )
            DetailLine(
                label = stringResource(R.string.stats_reviews_label),
                value = "5"
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.stats_history),
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(6.dp))
            HistoryPreviewRow(date = "18 Jun 26, 09:10", gradeRes = R.string.grade_again, isAgain = true)
            HistoryPreviewRow(date = "12 Jun 26, 08:30", gradeRes = R.string.grade_good, isAgain = false)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetAction(
                    label = stringResource(R.string.stats_action_study),
                    primary = true,
                    modifier = Modifier.weight(1f)
                )
                SheetAction(
                    label = stringResource(R.string.stats_action_retest),
                    primary = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun HistoryPreviewRow(date: String, gradeRes: Int, isAgain: Boolean) {
    val grade = stringResource(gradeRes)
    val gradeColor = if (isAgain) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            date,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Text(
            grade,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = gradeColor
        )
    }
}

@Composable
private fun SheetAction(label: String, primary: Boolean, modifier: Modifier = Modifier) {
    val background = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val content = if (primary) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val borderColor = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = background,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
