package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Balanced type chip. */
private const val TARGET_TYPE_BALANCED = "test-setup-type-balanced"
/** The 30-question length chip. */
private const val TARGET_COUNT_30 = "test-setup-count-30"
/** The minutes field. */
private const val TARGET_MINUTES = "test-setup-minutes"
/** The Start button. */
private const val TARGET_START = "test-setup-start"

/**
 * The test setup screen, played as a scene a script loops through.
 *
 * From the Library the learner taps Test and the Start-a-test setup screen
 * opens for that paper. It shows the paper name, the test type (mock or
 * practice), the question count, the time, and the exam conditions. The learner
 * reviews the setup and taps Start to begin.
 *
 * This pass shows that real flow on a sample paper: the full setup screen is
 * visible, then the finger picks the Balanced type, raises the length to 30
 * questions, adjusts the time, and taps Start. The final frame leaves the setup
 * screen ready to start, so a parked stage still shows the feature's end state.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun TestSetupDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }

    // The type: true = Random, false = Balanced (the mode the learner picks).
    var randomSelected by remember { mutableStateOf(true) }
    // The chosen question count.
    var count by remember { mutableIntStateOf(20) }
    // The minutes value; null means "use suggested".
    var minutesOverride by remember { mutableStateOf<String?>(null) }

    val suggestedMinutes = count
    val minutesValue = minutesOverride ?: suggestedMinutes.toString()
    val minutesForStart = minutesOverride?.toIntOrNull()?.takeIf { it > 0 } ?: suggestedMinutes

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the setup is ready to start (Balanced, 30
            // questions, 30 minutes) with the Start action visible.
            randomSelected = false
            count = 30
            minutesOverride = null
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the main setup screen with defaults.
            randomSelected = true
            count = 20
            minutesOverride = null
            finger.hide()
            delay(900)

            // 1. Pick the Balanced test type (mode).
            finger.show(targets.center(TARGET_TYPE_BALANCED) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_TYPE_BALANCED))
            finger.tap()
            randomSelected = false
            delay(900)

            // 2. Raise the question count to 30.
            finger.moveTo(targets.center(TARGET_COUNT_30))
            finger.tap()
            count = 30
            minutesOverride = null
            delay(900)

            // 3. Adjust the time.
            finger.moveTo(targets.center(TARGET_MINUTES))
            finger.tap()
            minutesOverride = "25"
            delay(900)

            // 4. Tap Start to begin the test.
            finger.moveTo(targets.center(TARGET_START))
            finger.tap()
            delay(1600)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        SetupScreen(
            randomSelected = randomSelected,
            count = count,
            minutesValue = minutesValue,
            suggestedMinutes = suggestedMinutes,
            showUseSuggested = minutesOverride != null,
            minutesForStart = minutesForStart,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/** A full-screen stand-in for the real test setup screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupScreen(
    randomSelected: Boolean,
    count: Int,
    minutesValue: String,
    suggestedMinutes: Int,
    showUseSuggested: Boolean,
    minutesForStart: Int,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            // Top bar: back affordance + title, like the real setup screen.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.test_setup_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                stringResource(R.string.demo_test_setup_paper_name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 30.dp)
            )

            Spacer(Modifier.height(10.dp))

            // --- type ---
            Text(
                stringResource(R.string.test_setup_type),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.test_ux_group_mocks),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = randomSelected,
                    onClick = {},
                    label = { Text(stringResource(R.string.test_setup_type_random)) }
                )
                FilterChip(
                    selected = !randomSelected,
                    onClick = {},
                    label = { Text(stringResource(R.string.test_setup_type_balanced)) },
                    modifier = Modifier.demoTarget(targets, TARGET_TYPE_BALANCED)
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.test_ux_group_practice),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    stringResource(R.string.test_ux_practice_more),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.test_setup_type_mistakes)) }
                )
            }
            Text(
                stringResource(
                    if (randomSelected) R.string.test_setup_type_random_help
                    else R.string.test_setup_type_balanced_help
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))

            // --- scope & pool ---
            Text(
                stringResource(R.string.test_setup_scope_whole_paper),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                pluralStringResource(R.plurals.test_setup_pool_questions, 120, 120),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))

            // --- length ---
            Text(
                stringResource(R.string.test_setup_length),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                pluralStringResource(R.plurals.test_setup_count_label, count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = count == 10,
                    onClick = {},
                    label = { Text("10") }
                )
                FilterChip(
                    selected = count == 20,
                    onClick = {},
                    label = { Text("20") }
                )
                FilterChip(
                    selected = count == 30,
                    onClick = {},
                    label = { Text("30") },
                    modifier = Modifier.demoTarget(targets, TARGET_COUNT_30)
                )
                FilterChip(
                    selected = count == 50,
                    onClick = {},
                    label = { Text("50") }
                )
            }

            Spacer(Modifier.height(8.dp))

            // --- time ---
            Text(
                stringResource(R.string.test_setup_time),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = minutesValue,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.test_setup_minutes)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_MINUTES)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.test_setup_suggested, suggestedMinutes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (showUseSuggested) {
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.test_setup_use_suggested))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // --- conditions (nitty-gritty the real screen shows before Start) ---
            Text(
                stringResource(R.string.test_ux_conditions_title),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(2.dp))
            ConditionLine(textRes = R.string.test_ux_condition_not_strict)
            ConditionLine(textRes = R.string.test_ux_condition_shuffle)
            ConditionLine(textRes = R.string.test_ux_condition_no_negative)

            Spacer(Modifier.height(10.dp))

            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_START)
            ) {
                Text(stringResource(R.string.test_setup_start, count, minutesForStart))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** One exam-condition line, matching the real setup sheet's small muted style. */
@Composable
private fun ConditionLine(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
