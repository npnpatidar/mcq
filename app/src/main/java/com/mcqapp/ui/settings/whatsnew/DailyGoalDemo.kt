package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.mcqapp.domain.DailyGoal
import com.mcqapp.domain.stats.StatsAggregator
import com.mcqapp.ui.common.DailyGoalIndicator
import com.mcqapp.ui.common.StatsRangeChips
import kotlinx.coroutines.delay

private const val TARGET_GOAL_GAUGE = "goal-gauge"
private const val TARGET_GOAL_SETTING = "goal-setting"
private const val TARGET_GOAL_PLUS = "goal-plus"

/** The full-screen Progress/Stats view is shown first; Settings shows the adjust control. */
private enum class DailyGoalScreen { STATS, SETTINGS }

/**
 * The reporting-only daily goal, played as a full-screen scene.
 *
 * It starts on the main Progress/Statistics screen (Overview tab) so the learner
 * sees the goal exactly where it lives: the "x / y reviews today" gauge at the
 * top of Overview. The script then shows progress climbing, celebrates the goal
 * being reached, and moves to Settings to adjust the target — making clear that
 * the goal is a report you set yourself, not a limit.
 *
 * The final frame rests on the Progress screen with the adjusted goal and
 * today's progress visible, so a parked stage still explains the feature. The
 * finger is theatre and never dispatches a touch; the script drives the scene.
 */
@Composable
internal fun DailyGoalDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var screen by remember { mutableStateOf(DailyGoalScreen.STATS) }
    var reviews by remember { mutableIntStateOf(8) }
    var goalCount by remember { mutableIntStateOf(20) }
    var goalEnabled by remember { mutableStateOf(true) }
    var gaugeHighlighted by remember { mutableStateOf(false) }
    var settingHighlighted by remember { mutableStateOf(false) }
    var plusHighlighted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // Meaningful still: the Progress screen shows today's count against
            // the adjusted goal, so the gauge and its "report only" nature read.
            screen = DailyGoalScreen.STATS
            reviews = 20
            goalCount = 25
            goalEnabled = true
            gaugeHighlighted = false
            settingHighlighted = false
            plusHighlighted = false
            finger.hide()
        },
        script = {
            // Reset: start on the main Progress/Stats screen.
            screen = DailyGoalScreen.STATS
            reviews = 8
            goalCount = 20
            goalEnabled = true
            gaugeHighlighted = false
            settingHighlighted = false
            plusHighlighted = false
            finger.hide()
            delay(900)

            // 1. Point to the daily-goal gauge on the Progress screen.
            finger.show(targets.center(TARGET_GOAL_GAUGE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_GOAL_GAUGE))
            finger.tap()
            gaugeHighlighted = true
            delay(900)

            // 2. Progress grows as reviews are done today.
            reviews = 12
            delay(700)
            reviews = 14
            delay(800)

            // 3. Reach the goal: the bar fills (celebrate goal state).
            reviews = 20
            delay(1600)

            // 4. Move to Settings to adjust the goal target.
            gaugeHighlighted = false
            screen = DailyGoalScreen.SETTINGS
            delay(500)
            finger.show(targets.center(TARGET_GOAL_SETTING) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_GOAL_SETTING))
            finger.tap()
            settingHighlighted = true
            delay(1000)

            // 5. Adjust the target upward.
            finger.moveTo(targets.center(TARGET_GOAL_PLUS))
            finger.tap()
            plusHighlighted = true
            goalCount = 21
            delay(450)
            finger.tap()
            goalCount = 23
            delay(450)
            finger.tap()
            goalCount = 25
            delay(1100)

            // 6. Back to Progress: the same 20 reviews now sit against 25.
            plusHighlighted = false
            settingHighlighted = false
            screen = DailyGoalScreen.STATS
            delay(500)
            finger.show(targets.center(TARGET_GOAL_GAUGE) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_GOAL_GAUGE))
            gaugeHighlighted = true
            delay(1600)

            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (screen) {
            DailyGoalScreen.STATS -> StatsProgressScreen(
                reviews = reviews,
                goalCount = goalCount,
                goalEnabled = goalEnabled,
                gaugeHighlighted = gaugeHighlighted,
                targets = targets
            )

            DailyGoalScreen.SETTINGS -> SettingsGoalScreen(
                goalEnabled = goalEnabled,
                goalCount = goalCount,
                settingHighlighted = settingHighlighted,
                plusHighlighted = plusHighlighted,
                targets = targets
            )
        }
        finger.Draw()
    }
}

/** A faithful, full-screen redraw of the Statistics (Progress) screen, Overview tab. */
@Composable
private fun StatsProgressScreen(
    reviews: Int,
    goalCount: Int,
    goalEnabled: Boolean,
    gaugeHighlighted: Boolean,
    targets: DemoTargets
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top app bar (real icons/labels).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
            Text(
                text = stringResource(R.string.stats),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Scope selector (faithful when more than one paper exists).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DemoFilterChip(label = stringResource(R.string.stats_all_papers), selected = true)
            DemoFilterChip(
                label = stringResource(R.string.demo_daily_goal_paper_name),
                selected = false
            )
        }

        // Tab row: Overview is selected.
        StatsTabRow()

        // Range selector (real composable), 30 days selected like a common default.
        StatsRangeChips(
            selected = StatsAggregator.Range.D30,
            onSelect = {}
        )

        // Overview content (top of the real Overview list).
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The daily goal gauge — the feature, right where it lives.
            val gaugeBorder = if (gaugeHighlighted) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                null
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_GOAL_GAUGE),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = gaugeBorder
            ) {
                DailyGoalIndicator(
                    progress = DailyGoal.Progress(
                        reviews = reviews,
                        count = goalCount,
                        enabled = goalEnabled
                    )
                )
            }

            // Today card (faithful compact summary below the goal).
            TodayPreviewCard(reviews = reviews)

            // A peek of the next Overview card so the screen reads as full.
            KpisPeekCard()
        }
    }
}

@Composable
private fun StatsTabRow() {
    val tabs = listOf(
        R.string.tab_overview,
        R.string.tab_retention,
        R.string.tab_workload,
        R.string.tab_sessions,
        R.string.tab_memory,
        R.string.tab_cards
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        tabs.forEachIndexed { index, labelRes ->
            val selected = index == 0
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .height(3.dp)
                        .width(28.dp)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surface,
                            RoundedCornerShape(2.dp)
                        )
                )
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun DemoFilterChip(label: String, selected: Boolean) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A compact, faithful Today card (Overview) so the Progress screen reads as real. */
@Composable
private fun TodayPreviewCard(reviews: Int) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.period_today),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                KpiCell(
                    label = stringResource(R.string.stats_reviews),
                    value = reviews.toString(),
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = stringResource(R.string.stats_recall),
                    value = "78%",
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = stringResource(R.string.stats_time_studied),
                    value = "12m",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                KpiCell(
                    label = stringResource(R.string.stats_introduced),
                    value = "4",
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = stringResource(R.string.stats_due_now),
                    value = "6",
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = stringResource(R.string.stats_backlog),
                    value = "2",
                    valueColor = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.stats_today_kinds, 5, 9, 0),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun KpiCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = modifier.padding(end = 8.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A small peek of the next Overview card so the screen feels full, not a snippet. */
@Composable
private fun KpisPeekCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.stats_overview),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                KpiCell(
                    label = stringResource(R.string.stats_retention),
                    value = "82%",
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = stringResource(R.string.stats_streak_current_days),
                    value = "5",
                    modifier = Modifier.weight(1f)
                )
                KpiCell(
                    label = stringResource(R.string.stats_reviews_total),
                    value = "148",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/** A faithful Settings view showing the Daily goal control where the target is adjusted. */
@Composable
private fun SettingsGoalScreen(
    goalEnabled: Boolean,
    goalCount: Int,
    settingHighlighted: Boolean,
    plusHighlighted: Boolean,
    targets: DemoTargets
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top app bar.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // The Study / Spaced repetition section, expanded (faithful card).
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "▾",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_section_study),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Context row above (real setting) so the screen feels genuine.
                    SwitchSettingPreview(
                        label = stringResource(R.string.confirm_grade_before_next),
                        help = stringResource(R.string.confirm_grade_before_next_help),
                        checked = false
                    )

                    Spacer(Modifier.height(12.dp))

                    // The daily goal controls (the feature being adjusted).
                    val settingBorder = if (settingHighlighted) {
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_GOAL_SETTING),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(8.dp),
                        border = settingBorder
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            SwitchSettingPreview(
                                label = stringResource(R.string.daily_goal_title),
                                help = stringResource(R.string.daily_goal_switch_help),
                                checked = goalEnabled
                            )
                            if (goalEnabled) {
                                Spacer(Modifier.height(8.dp))
                                GoalCountRow(
                                    count = goalCount,
                                    plusHighlighted = plusHighlighted,
                                    targets = targets
                                )
                            }
                        }
                    }
                }
            }

            // A peek of another settings section below for full-screen feel.
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "▸",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.settings_section_appearance),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchSettingPreview(
    label: String,
    help: String,
    checked: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = help,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun GoalCountRow(
    count: Int,
    plusHighlighted: Boolean,
    targets: DemoTargets
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .demoTarget(targets, TARGET_GOAL_PLUS)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.daily_goal_count_label),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.daily_goal_count_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Default.Remove,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(6.dp))
        Surface(
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.surface
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.width(6.dp))
        val plusTint = if (plusHighlighted) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
        Surface(
            modifier = Modifier.demoTarget(targets, TARGET_GOAL_PLUS),
            shape = RoundedCornerShape(12.dp),
            color = if (plusHighlighted) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
            border = if (plusHighlighted) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = plusTint,
                modifier = Modifier.padding(4.dp).size(24.dp)
            )
        }
    }
}
