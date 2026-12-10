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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.mcqapp.domain.FsrsOptimizer
import com.mcqapp.domain.SchedulerConfig
import kotlinx.coroutines.delay

/** The "Restore defaults" action in the FSRS area. */
private const val TARGET_RESTORE_DEFAULTS = "restore-defaults"
/** The correctness-only switch row, the mid-scroll landmark. */
private const val TARGET_CORRECTNESS = "fsrs-correctness"
/** Fixed anchor (outside the scrolled content) for scroll-gesture positioning. */
private const val TARGET_SCENE_CENTER = "scene-center"

/** The review count the scene's fitted result is built on: above the real gate. */
private const val DEMO_FIT_POINTS = 1240
private const val DEMO_FIT_CARDS = 180

/** The review-log count the scene reports, also above the real gate. */
private const val DEMO_REVIEW_COUNT = DEMO_FIT_POINTS

/**
 * The FSRS reset guardrail, played as a scene a script loops through.
 *
 * Restoring the default FSRS weights discards the weights fitted to the learner's
 * own review history, so the real Settings screen asks for confirmation before
 * doing it. This scene starts on the main Settings screen (full screen, with the
 * top bar and section cards), scrolls down through the Study & scheduling section
 * to the FSRS optimise area, taps Restore defaults, and brings up the confirmation
 * dialog with the warning visible. No reset is performed; the final frame holds
 * the guardrail dialog so the warning stays readable at rest.
 *
 * The scene uses the same strings the real Settings screen uses, and the real
 * gate: the Optimize button only unlocks after FsrsOptimizer.MIN_REVIEWS reviews,
 * so the fitted result on screen sits above that gate. The Appearance and Tests
 * sections are drawn collapsed as stand-ins: the real screen expands them, and
 * the FSRS-7 upgrade notice only appears after an upgrade that could not convert
 * the old weights, so the scene does not claim that state.
 *
 * The stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun FsrsResetGuardDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: scrolled to the FSRS area with the confirmation
            // open and the guardrail visible.
            scroll.scrollToTarget(targets, TARGET_RESTORE_DEFAULTS)
            dialogOpen = true
            finger.hide()
        },
        script = {
            // Reset: main Settings screen at the top.
            dialogOpen = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)

            // 1. Main Settings screen is visible (Appearance/Tests collapsed, Study open).
            val mid = targets.center(TARGET_SCENE_CENTER)
            finger.show(mid + Offset(0f, 180f))
            delay(350)

            // 2. Scroll down to reveal the Study section controls.
            finger.moveTo(mid + Offset(0f, 40f), 450)
            scroll.scrollToTarget(targets, TARGET_CORRECTNESS)
            delay(600)

            // 3. Scroll further down to the FSRS / study-algorithm area.
            finger.moveTo(mid + Offset(0f, -60f), 450)
            scroll.scrollToTarget(targets, TARGET_RESTORE_DEFAULTS)
            delay(600)

            // 4. Tap Restore defaults in the FSRS area.
            finger.moveTo(targets.center(TARGET_RESTORE_DEFAULTS))
            delay(150)
            finger.tap()
            dialogOpen = true
            delay(2400)

            // Final frame holds the guardrail dialog. No destructive action is performed.
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // Fixed anchor for scroll gestures (not inside the scrolled content).
        Box(Modifier.align(Alignment.Center).size(1.dp).demoTarget(targets, TARGET_SCENE_CENTER))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // Top app bar — faithful to the real Settings screen.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.padding(12.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // The settings list scrolls in its own region under the top bar;
            // the script drives the scroll.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .viewport(scroll)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                    // Collapsed sections above Study, so this reads as the main Settings screen.
                    CollapsedSectionCard(titleRes = R.string.settings_section_appearance)
                    CollapsedSectionCard(titleRes = R.string.settings_section_tests)

                    // Study & scheduling section (expanded) — the real destination.
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            SectionHeader(
                                titleRes = R.string.settings_section_study,
                                expanded = true
                            )
                            Spacer(Modifier.height(6.dp))

                            // "Spaced repetition" row with the section Reset action.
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
                            Text(
                                text = stringResource(R.string.fsrs_scheduling_help),
                                style = MaterialTheme.typography.bodySmall
                            )

                            Spacer(Modifier.height(8.dp))
                            DemoSwitchRow(
                                label = stringResource(R.string.simplified_study),
                                help = stringResource(R.string.grade_study_cards_automatically_from_your_answers_instead_of_),
                                checked = true
                            )
                            Spacer(Modifier.height(4.dp))
                            DemoSwitchRow(
                                label = stringResource(R.string.confirm_grade_before_next),
                                help = stringResource(R.string.confirm_grade_before_next_help),
                                checked = false
                            )

                            Spacer(Modifier.height(8.dp))
                            // The daily goal block the real section carries above
                            // the study-tuning controls.
                            DemoSwitchRow(
                                label = stringResource(R.string.daily_goal_title),
                                help = stringResource(R.string.daily_goal_switch_help),
                                checked = true
                            )
                            Spacer(Modifier.height(4.dp))
                            DailyGoalCountRow()

                            Spacer(Modifier.height(8.dp))

                            // Study tuning controls (nitty-gritty) above the FSRS area.
                            Text(
                                text = stringResource(R.string.study_section),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.target_retention_value, 90),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Slider(
                                value = 0.90f,
                                onValueChange = {},
                                valueRange = 0.75f..0.97f,
                                steps = 21
                            )
                            Text(
                                text = stringResource(R.string.target_retention_help),
                                style = MaterialTheme.typography.bodySmall
                            )

                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.ranking_mode),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = true,
                                    onClick = {},
                                    label = { Text(stringResource(R.string.memory_first)) }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = {},
                                    label = { Text(stringResource(R.string.explore_new_cards)) }
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.ranking_mode_help),
                                style = MaterialTheme.typography.bodySmall
                            )

                            Spacer(Modifier.height(8.dp))
                            DemoSwitchRow(
                                label = stringResource(R.string.introduce_new_cards),
                                help = stringResource(R.string.introduce_new_cards_help),
                                checked = true
                            )
                            Spacer(Modifier.height(4.dp))
                            DemoSwitchRow(
                                label = stringResource(R.string.grade_correctness_only),
                                help = stringResource(R.string.grade_correctness_only_help),
                                checked = false,
                                modifier = Modifier.demoTarget(targets, TARGET_CORRECTNESS)
                            )

                            // With correctness-only grading off (as shown), the
                            // real section draws the two response-time cut rows
                            // and their help before the optimizer: mandatory
                            // Easy/Hard thresholds at the domain defaults.
                            Spacer(Modifier.height(8.dp))
                            ThresholdRow(
                                labelRes = R.string.easy_answer_threshold,
                                helpRes = R.string.easy_answer_threshold_help,
                                value = SchedulerConfig().fastSeconds.toString()
                            )
                            Spacer(Modifier.height(4.dp))
                            ThresholdRow(
                                labelRes = R.string.hard_answer_threshold,
                                helpRes = R.string.hard_answer_threshold_help,
                                value = SchedulerConfig().slowSeconds.toString()
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.response_time_thresholds_help),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))

                            // FSRS optimise / restore-defaults area (the guardrail lives here).
                            Text(
                                text = stringResource(R.string.optimize_fsrs_parameters),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                // The real gate, straight from the optimizer: the
                                // button unlocks after MIN_REVIEWS reviews.
                                text = stringResource(
                                    R.string.optimize_fsrs_parameters_help,
                                    FsrsOptimizer.MIN_REVIEWS
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(6.dp))
                            Button(
                                onClick = {},
                                // The real button is disabled below the gate; the
                                // scene's count sits above it.
                                enabled = DEMO_REVIEW_COUNT >= FsrsOptimizer.MIN_REVIEWS,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors()
                            ) {
                                Text(stringResource(R.string.optimize_fsrs_parameters))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                // A fitted result the real screen can actually
                                // show: above the MIN_REVIEWS gate.
                                text = stringResource(
                                    R.string.optimize_fsrs_done,
                                    DEMO_FIT_POINTS,
                                    DEMO_FIT_CARDS,
                                    "0.3200",
                                    "0.2800"
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row {
                                TextButton(
                                    onClick = {},
                                    modifier = Modifier.demoTarget(targets, TARGET_RESTORE_DEFAULTS)
                                ) {
                                    Text(stringResource(R.string.restore_defaults))
                                }
                                TextButton(onClick = {}) {
                                    Text(stringResource(R.string.ok))
                                }
                            }

                            Spacer(Modifier.height(2.dp))
                            // Collapsed advanced block, as in the real screen.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.advanced_anki_settings),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    // A collapsed section below, reinforcing the main-screen context.
                    CollapsedSectionCard(titleRes = R.string.settings_section_backup_data)
            }
        }

        if (dialogOpen) {
            // Scrim behind the confirmation, so it reads as a dialog like the real one.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = stringResource(R.string.restore_defaults),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.restore_fsrs_defaults_confirm),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(24.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.restore_defaults))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}

/** A collapsed settings section card (chevron + title), like the real screen. */
@Composable
private fun CollapsedSectionCard(@StringRes titleRes: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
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

/** A section header row (chevron + title) used inside an expanded card. */
@Composable
private fun SectionHeader(@StringRes titleRes: Int, expanded: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (expanded) Icons.Default.KeyboardArrowDown
            else Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(stringResource(titleRes), style = MaterialTheme.typography.titleSmall)
    }
}

/** A static switch row, mirroring the real settings switch row look. Help text renders in full, as on the real row. */
@Composable
private fun DemoSwitchRow(
    label: String,
    help: String,
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                help,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The daily goal count row, drawn like the real stepper: field between Add and Remove. */
@Composable
private fun DailyGoalCountRow() {
    val label = stringResource(R.string.daily_goal_count_label)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.daily_goal_count_help),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Remove,
                contentDescription = stringResource(R.string.decrease_label, label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = "20",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            modifier = Modifier.width(88.dp)
        )
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.increase_label, label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * One Easy/Hard response-time cut row, drawn like the real number row: label
 * and help, steppers around an 88 dp field carrying the seconds suffix.
 */
@Composable
private fun ThresholdRow(
    @StringRes labelRes: Int,
    @StringRes helpRes: Int,
    value: String
) {
    val label = stringResource(labelRes)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(helpRes),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Remove,
                contentDescription = stringResource(R.string.decrease_label, label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = {},
            singleLine = true,
            suffix = { Text("s") },
            modifier = Modifier.width(88.dp)
        )
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.increase_label, label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}