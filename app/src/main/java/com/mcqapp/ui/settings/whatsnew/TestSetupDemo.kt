package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material3.Slider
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.TestPlan
import com.mcqapp.domain.TestType
import com.mcqapp.ui.common.testTypeLabelRes
import com.mcqapp.ui.common.testTypeLabelText
import com.mcqapp.ui.library.examConditionLines
import com.mcqapp.ui.library.groupedTestTypes
import kotlinx.coroutines.delay

/** The Balanced type chip. */
private const val TARGET_TYPE_BALANCED = "test-setup-type-balanced"
/** One of the real length presets. */
private const val TARGET_COUNT_PRESET = "test-setup-count-preset"
/** The minutes field. */
private const val TARGET_MINUTES = "test-setup-minutes"
/** The Start button. */
private const val TARGET_START = "test-setup-start"

/**
 * Which half of the real setup sheet the scene shows. The real sheet is one
 * scrolling column: the choices first, then the preview sentence, the exam
 * conditions and the actions. Drawing both halves at once would put roughly
 * twice the stage height on screen, so the scene plays them as two states in
 * the same order.
 */
private enum class SetupPane { CHOICES, CONDITIONS }

/** The pool the sample paper offers: 120 questions cap the selectable lengths. */
private const val POOL_QUESTIONS = 120

/** The demo paper's sample settings, so the conditions read as the real ones. */
private const val STRICT_MODE = false
private const val AUTO_ADVANCE = false
private const val PRACTICE_MODE = false
private const val SHUFFLE_QUESTIONS = false
private const val NEGATIVE_MARKING = 0.0

/**
 * The test setup screen, played as a scene a script loops through.
 *
 * From the Library the learner taps Test and the Start-a-test setup sheet
 * opens for that paper. It shows the paper name, the test type (mock or
 * practice), the question count and its slider, the time, and — below those
 * choices — a preview sentence and the exam conditions the run will use. The
 * learner reviews the setup and taps Start to begin.
 *
 * This pass shows that real flow on a sample paper: the finger picks the
 * Balanced type, picks a length from the sheet's own presets, changes the
 * time, then the sheet's second part is shown and Start is tapped. The final
 * frame leaves the setup sheet ready to start, so a parked stage still shows
 * the feature's end state.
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
    // The chosen question count, always one of the sheet's selectable lengths.
    var count by remember { mutableIntStateOf(TestPlan.DEFAULT_LENGTH) }
    // The minutes value; null means "use suggested".
    var minutesOverride by remember { mutableStateOf<String?>(null) }
    // Which half of the real sheet the scene shows.
    var pane by remember { mutableStateOf(SetupPane.CHOICES) }

    val suggestedMinutes = count
    val minutesValue = minutesOverride ?: suggestedMinutes.toString()
    val minutesForStart = minutesOverride?.toIntOrNull()?.takeIf { it > 0 } ?: suggestedMinutes

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the setup is ready to start (Balanced, 50
            // questions, the suggested 50 minutes) with the Start action
            // visible under the conditions.
            randomSelected = false
            count = 50
            minutesOverride = null
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the choices half of the sheet.
            randomSelected = true
            count = TestPlan.DEFAULT_LENGTH
            minutesOverride = null
            pane = SetupPane.CHOICES
            finger.hide()
            delay(900)

            // 1. Pick the Balanced test type (mode).
            finger.show(targets.center(TARGET_TYPE_BALANCED) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_TYPE_BALANCED))
            finger.tap()
            randomSelected = false
            delay(900)

            // 2. Pick 50 questions from the sheet's own length presets.
            finger.moveTo(targets.center(TARGET_COUNT_PRESET))
            finger.tap()
            count = 50
            minutesOverride = null
            delay(900)

            // 3. Adjust the time.
            finger.moveTo(targets.center(TARGET_MINUTES))
            finger.tap()
            minutesOverride = "25"
            delay(900)

            // 4. The sheet's second half: the preview sentence and the exam
            // conditions the run will use.
            finger.hide()
            pane = SetupPane.CONDITIONS
            delay(1200)

            // 5. Tap Start to begin the test.
            finger.moveTo(targets.center(TARGET_START))
            finger.tap()
            delay(1600)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        SetupScreen(
            pane = pane,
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

/** A full-screen stand-in for the real test setup sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupScreen(
    pane: SetupPane,
    randomSelected: Boolean,
    count: Int,
    minutesValue: String,
    suggestedMinutes: Int,
    showUseSuggested: Boolean,
    minutesForStart: Int,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    // The sheet's own largest selectable length: the pool caps it, exactly as
    // TestSetupSheet computes its slider and its enabled presets.
    val maxSelectable = TestPlan.LENGTHS.last().coerceAtMost(POOL_QUESTIONS)
    val maxLengthIndex = TestPlan.LENGTHS.indexOf(maxSelectable).coerceAtLeast(0)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            // The sheet's own header: a back affordance and the title in the
            // real titleMedium style, with the paper under it.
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
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                stringResource(R.string.demo_test_setup_paper_name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 30.dp)
            )

            Spacer(Modifier.height(10.dp))

            when (pane) {
                // The choices half of the sheet: type, length, time.
                SetupPane.CHOICES -> {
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
                    // The real selectable mocks: Random, Balanced, Blueprint.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        groupedTestTypes().mocks.forEach { candidate ->
                            FilterChip(
                                selected = randomSelected == (candidate == TestType.RANDOM),
                                onClick = {},
                                label = { Text(stringResource(testTypeLabelRes(candidate))) },
                                modifier = if (candidate == TestType.BALANCED) {
                                    Modifier.demoTarget(targets, TARGET_TYPE_BALANCED)
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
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
                    // The practice chips stay hidden until the row is expanded
                    // or one of them is the selected type, so the row is empty
                    // on entry — the real sheet shows no chip here.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        pluralStringResource(R.plurals.test_setup_pool_questions, POOL_QUESTIONS, POOL_QUESTIONS),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(8.dp))

                    // --- length ---
                    Text(
                        stringResource(R.string.test_setup_length),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        pluralStringResource(R.plurals.test_setup_count_label, count, count),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    // The real slider, between the count sentence and the chips.
                    Slider(
                        value = TestPlan.LENGTHS.indexOf(count).coerceIn(0, maxLengthIndex).toFloat(),
                        onValueChange = {},
                        valueRange = 0f..maxLengthIndex.toFloat(),
                        // One stop between the selectable lengths: the slider
                        // lands on a length, never between two.
                        steps = maxLengthIndex - 1
                    )
                    Spacer(Modifier.height(4.dp))
                    // The sheet's own presets, in their order, with the ones
                    // beyond the pool disabled as the real sheet does.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TestPlan.PRESETS.forEach { preset ->
                            FilterChip(
                                selected = count == preset,
                                enabled = preset <= maxSelectable,
                                onClick = {},
                                label = { Text(preset.toString()) },
                                modifier = if (preset == 50) {
                                    Modifier.demoTarget(targets, TARGET_COUNT_PRESET)
                                } else {
                                    Modifier
                                }
                            )
                        }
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
                }

                // The second half of the sheet: what the run will be, how it
                // will be run, and the two actions.
                SetupPane.CONDITIONS -> {
                    // --- preview ---
                    Text(
                        buildString {
                            append(testTypeLabelText(if (randomSelected) TestType.RANDOM else TestType.BALANCED))
                            append(" · ")
                            append(pluralStringResource(R.plurals.test_setup_count_label, count, count))
                            append(" · ")
                            append(
                                if (minutesForStart <= 0) {
                                    stringResource(R.string.test_setup_untimed)
                                } else {
                                    stringResource(R.string.test_setup_minutes_label, minutesForStart)
                                }
                            )
                            append(" · ")
                            append(stringResource(R.string.test_preview_comparable))
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Spacer(Modifier.height(12.dp))

                    // --- exam conditions (finding 1) ---
                    // The preview says *what* will be asked; this says *how* it
                    // will be run, as the real sheet's own helper lists them.
                    Text(
                        stringResource(R.string.test_ux_conditions_title),
                        style = MaterialTheme.typography.labelLarge
                    )
                    examConditionLines(STRICT_MODE, AUTO_ADVANCE, PRACTICE_MODE, SHUFFLE_QUESTIONS, NEGATIVE_MARKING)
                        .forEach { line ->
                            Text(
                                if (line.arg != null) {
                                    stringResource(line.resId, line.arg)
                                } else {
                                    stringResource(line.resId)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.test_ux_condition_settings))
                    }

                    Spacer(Modifier.height(12.dp))

                    Button(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_START)
                    ) {
                        Text(
                            stringResource(R.string.test_setup_start, count, minutesForStart)
                        )
                    }
                    // The real sheet's dismiss action, after Start.
                    TextButton(
                        onClick = {},
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            }
        }
    }
}

