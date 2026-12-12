package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.DailyGoal
import com.mcqapp.domain.stats.StatsAggregator
import com.mcqapp.ui.common.DailyGoalIndicator
import com.mcqapp.ui.common.StatsRangeChips
import com.mcqapp.ui.stats.KpiGrid
import com.mcqapp.ui.stats.KpiItem
import com.mcqapp.ui.stats.charts.formatPct
import kotlinx.coroutines.delay

private const val TARGET_GOAL_GAUGE = "goal-gauge"
private const val TARGET_GOAL_SETTING = "goal-setting"
private const val TARGET_GOAL_PLUS = "goal-plus"
private const val TARGET_TODAY = "goal-today"

/** The full-screen Statistics view is shown first; Settings shows the adjust control. */
private enum class DailyGoalScreen { STATS, SETTINGS }

/** The papers the scene's library holds: the scope selector only shows with more than one. */
private val DEMO_PAPERS = listOf(R.string.stats_all_papers, R.string.demo_daily_goal_paper_name)

/**
 * The reporting-only daily goal, played as a full-screen scene.
 *
 * It starts on the main Statistics screen (Overview tab) so the learner sees the
 * goal exactly where it lives: the "x / y reviews today" gauge at the top of
 * Overview. The script then shows progress climbing, celebrates the goal being
 * reached, and moves to Settings to adjust the target — making clear that the
 * goal is a report you set yourself, not a limit.
 *
 * The final frame rests on the Statistics screen with the adjusted goal and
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
    // The two real scroll regions: the Overview list and the Settings list.
    val overviewScroll = remember { DemoScroll() }
    val settingsScroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // Meaningful still: the Statistics screen shows today's count against
            // the adjusted goal, so the gauge and its "report only" nature read.
            screen = DailyGoalScreen.STATS
            reviews = 20
            goalCount = 25
            goalEnabled = true
            overviewScroll.state.animateScrollTo(0)
            finger.hide()
        },
        script = {
            // Reset: start on the main Statistics screen.
            screen = DailyGoalScreen.STATS
            reviews = 8
            goalCount = 20
            goalEnabled = true
            overviewScroll.state.animateScrollTo(0)
            settingsScroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)

            // 1. Point to the daily-goal gauge on the Statistics screen.
            finger.show(targets.center(TARGET_GOAL_GAUGE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_GOAL_GAUGE))
            delay(900)

            // 2. Progress grows as reviews are done today.
            reviews = 12
            delay(700)
            reviews = 14
            delay(800)

            // 3. Reach the goal: the bar fills (celebrate goal state).
            reviews = 20
            delay(1600)

            // 3b. The Overview list scrolls on, to the Today card below it.
            finger.hide()
            overviewScroll.scrollToTarget(targets, TARGET_TODAY)
            delay(900)

            // 4. Move to Settings to adjust the goal target. The Settings list
            // scrolls the goal rows into view before the finger points at them.
            screen = DailyGoalScreen.SETTINGS
            delay(500)
            finger.hide()
            settingsScroll.scrollToTarget(targets, TARGET_GOAL_PLUS)
            delay(300)
            finger.show(targets.center(TARGET_GOAL_SETTING) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_GOAL_SETTING))
            delay(1000)

            // 5. Adjust the target upward, one step per tap like the real stepper.
            finger.moveTo(targets.center(TARGET_GOAL_PLUS))
            finger.tap()
            goalCount = 21
            delay(450)
            finger.tap()
            goalCount = 22
            delay(450)
            finger.tap()
            goalCount = 23
            delay(450)
            finger.tap()
            goalCount = 24
            delay(450)
            finger.tap()
            goalCount = 25
            delay(1100)

            // 6. Back to Statistics: the same 20 reviews now sit against 25.
            screen = DailyGoalScreen.STATS
            delay(500)
            overviewScroll.state.animateScrollTo(0)
            delay(300)
            finger.show(targets.center(TARGET_GOAL_GAUGE) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_GOAL_GAUGE))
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
                targets = targets,
                scroll = overviewScroll
            )

            DailyGoalScreen.SETTINGS -> SettingsGoalScreen(
                goalEnabled = goalEnabled,
                goalCount = goalCount,
                onCountChange = { goalCount = it },
                targets = targets,
                scroll = settingsScroll
            )
        }
        finger.Draw()
    }
}

/** A faithful, full-screen redraw of the Statistics screen, Overview tab. */
@Composable
private fun StatsProgressScreen(
    reviews: Int,
    goalCount: Int,
    goalEnabled: Boolean,
    targets: DemoTargets,
    scroll: DemoScroll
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

        // Scope selector, shown only when the library holds more than one paper.
        if (DEMO_PAPERS.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DEMO_PAPERS.forEachIndexed { index, labelRes ->
                    DemoFilterChip(
                        label = stringResource(labelRes),
                        selected = index == 0
                    )
                }
            }
        }

        // Tab row: the real scrollable row, with all nine Statistics tabs.
        StatsTabRow()

        // Range selector (real composable), 30 days selected like a common default.
        StatsRangeChips(
            selected = StatsAggregator.Range.D30,
            onSelect = {}
        )

        // Overview content: the real Overview list, in its own scroll region.
        // The list continues below Today (families, true retention, calendar);
        // the families card is drawn as the peek below Today and the card copy
        // says the list goes on.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .viewport(scroll)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The daily goal gauge — the feature, right where it lives. No
            // highlight border: the real indicator has none, and the finger
            // alone marks the part being pointed at.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_GOAL_GAUGE),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                DailyGoalIndicator(
                    progress = DailyGoal.Progress(
                        reviews = reviews,
                        count = goalCount,
                        enabled = goalEnabled
                    )
                )
            }

            // The honest headline the real Overview puts directly under the gauge.
            HonestHeadlineCard()

            // The Today card (the real KPI grid, two columns).
            TodayCard(
                reviews = reviews,
                modifier = Modifier.demoTarget(targets, TARGET_TODAY)
            )

            // The families legend, the real next card on Overview.
            FamiliesPeekCard()
        }
    }
}

/** The real Statistics tab row: nine tabs in a scrollable row. */
@Composable
private fun StatsTabRow() {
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
    PrimaryScrollableTabRow(
        selectedTabIndex = 0,
        edgePadding = 0.dp
    ) {
        tabs.forEachIndexed { index, labelRes ->
            Tab(
                selected = index == 0,
                onClick = {},
                text = { Text(stringResource(labelRes), maxLines = 1) }
            )
        }
    }
}

/** The honest headline card, drawn with the same strings the real Overview uses. */
@Composable
private fun HonestHeadlineCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.stats_honest_headline_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.stats_honest_headline_value, formatPct(0.71)),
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
                // A negative gap is error-tinted on the real card.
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
    }
}

/** The families legend card, drawn as on Overview below the Today card. */
@Composable
private fun FamiliesPeekCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.stats_legend_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.stats_legend_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            listOf(
                R.string.stats_legend_mock,
                R.string.stats_legend_fresh,
                R.string.stats_legend_practice,
                R.string.stats_legend_short,
                R.string.stats_legend_legacy
            ).forEach { lineRes ->
                Text(
                    text = stringResource(lineRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The Today card, with the real KPI grid: two columns per row. */
@Composable
private fun TodayCard(reviews: Int, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.period_today),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            KpiGrid(
                items = listOf(
                    KpiItem(R.string.stats_reviews, reviews.toString()),
                    KpiItem(R.string.stats_recall, "78%"),
                    KpiItem(R.string.stats_time_studied, "12m"),
                    KpiItem(R.string.stats_introduced, "4"),
                    KpiItem(R.string.stats_due_now, "6"),
                    KpiItem(
                        R.string.stats_backlog,
                        "2",
                        valueColor = MaterialTheme.colorScheme.error
                    )
                )
            )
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
private fun DemoFilterChip(label: String, selected: Boolean) {
    FilterChip(
        selected = selected,
        onClick = {},
        label = { Text(label, maxLines = 1) }
    )
}

/**
 * A redraw of the Settings screen, opened on the Study section where the goal
 * target is adjusted. The section order is the real one — Appearance, then
 * Tests, then Study — but only the goal rows are drawn in full: the scene's
 * subject is the goal, and the section's own height budget is spent on it.
 *
 * Why the rows below the goal are not drawn: the stage is a fixed height and
 * never scales the scene, so the screen reads through its own scroll region
 * instead — the same reading a learner gets scrolling the real screen. The
 * collapsed Appearance/Tests cards are stand-ins (the real Settings opens
 * every section expanded); both cuts are named here, inside the card and in
 * the card copy, so they are stated omissions, not claims of faithfulness.
 */
@Composable
private fun SettingsGoalScreen(
    goalEnabled: Boolean,
    goalCount: Int,
    onCountChange: (Int) -> Unit,
    targets: DemoTargets,
    scroll: DemoScroll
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
                .weight(1f)
                .fillMaxWidth()
                .viewport(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Appearance comes before Study on the real Settings screen, and Tests
            // sits between the two (`SettingsScreen.kt` renders Appearance, then
            // TestsSection, then StudySchedulerSection), so both collapsed cards
            // are drawn above the Study section.
            CollapsedSectionCard(titleRes = R.string.settings_section_appearance)
            CollapsedSectionCard(titleRes = R.string.settings_section_tests)

            // The Study / Spaced repetition section, drawn as far as the goal
            // rows: the feature being adjusted sits in this section, so the card
            // holds it. Its other controls are a cut, named above and in the card
            // copy — the redraw is not the whole real section.
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.settings_section_study),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // The "Spaced repetition" heading, with the section's Reset.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.spaced_repetition),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.reset))
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.fsrs_scheduling_help),
                        style = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(12.dp))

                    // The two switch rows the real section carries above the goal,
                    // in the real section's order.
                    SwitchSettingPreview(
                        label = stringResource(R.string.simplified_study),
                        help = stringResource(R.string.grade_study_cards_automatically_from_your_answers_instead_of_),
                        checked = true
                    )

                    Spacer(Modifier.height(12.dp))

                    SwitchSettingPreview(
                        label = stringResource(R.string.confirm_grade_before_next),
                        help = stringResource(R.string.confirm_grade_before_next_help),
                        checked = false
                    )

                    Spacer(Modifier.height(12.dp))

                    // The daily goal controls (the feature being adjusted). No
                    // highlight border: the real row has none.
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_GOAL_SETTING),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(8.dp)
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
                                    targets = targets,
                                    onCountChange = onCountChange
                                )
                            }
                        }
                    }

                    // The card stops at the goal rows. The real section continues
                    // below with the retention slider, the ranking mode, the new
                    // cards and grading rules, the Easy/Hard response-time cuts, and
                    // the collapsed advanced knobs. That cut is named here and in
                    // the card copy, so no reader takes this card for the whole
                    // section.
                }
            }
        }
    }
}

/** A collapsed settings section card (real chevron icon + title). */
@Composable
private fun CollapsedSectionCard(@StringRes titleRes: Int) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(titleRes), style = MaterialTheme.typography.titleSmall)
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
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * The daily-goal count row, drawn like the real stepper: the label and help, a
 * Remove and an Add IconButton with their content descriptions (disabled at
 * the real bounds), and an editable 88 dp text field between them — a learner
 * can type a number just as on the real row. One tap moves the count by one.
 */
@Composable
private fun GoalCountRow(
    count: Int,
    targets: DemoTargets,
    onCountChange: (Int) -> Unit
) {
    val label = stringResource(R.string.daily_goal_count_label)
    var text by remember(count) { mutableStateOf(count.toString()) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.daily_goal_count_help),
                style = MaterialTheme.typography.bodySmall
            )
        }
        IconButton(
            onClick = { onCountChange(count - 1) },
            enabled = count > DailyGoal.MIN_COUNT
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = stringResource(R.string.decrease_label, label)
            )
        }
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                val filtered = input.filter { it.isDigit() }
                text = filtered
                filtered.toIntOrNull()
                    ?.takeIf { it in DailyGoal.MIN_COUNT..DailyGoal.MAX_COUNT }
                    ?.let(onCountChange)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(88.dp)
        )
        // Registered here only: the real row targets the Add button.
        IconButton(
            onClick = { onCountChange(count + 1) },
            enabled = count < DailyGoal.MAX_COUNT,
            modifier = Modifier.demoTarget(targets, TARGET_GOAL_PLUS)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.increase_label, label)
            )
        }
    }
}