package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.Marks
import com.mcqapp.domain.TestPlan
import com.mcqapp.domain.TestType
import com.mcqapp.ui.common.testTypeLabelRes
import com.mcqapp.ui.common.testTypeLabelText
import com.mcqapp.ui.library.examConditionLines
import com.mcqapp.ui.library.groupedTestTypes
import com.mcqapp.ui.test.questionProgressLabel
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
 * Which part of the flow the scene shows. The real setup sheet is one
 * scrolling column: the choices first, then the preview sentence, the exam
 * conditions and the actions. Drawing both halves at once would put roughly
 * twice the stage height on screen, so the scene plays them as two states in
 * the same order. The third state is the real effect of Start: the run begins
 * on the test screen.
 */
private enum class SetupPane { CHOICES, CONDITIONS, TEST }

/**
 * The pool the sample paper offers: 120 questions cap the selectable lengths.
 * This is the one canonical demo-paper spec every Library demo that draws the
 * "General Science" paper agrees on (see LibraryHomeDemo): 120 questions,
 * 30 minutes, -0.25 negative marking.
 */
private const val POOL_QUESTIONS = 120

/** The demo paper's sample settings, so the conditions read as the real ones. */
private const val STRICT_MODE = false
private const val AUTO_ADVANCE = false
private const val PRACTICE_MODE = false
private const val SHUFFLE_QUESTIONS = false
private const val NEGATIVE_MARKING = 0.25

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
 * time, then the sheet's second part is shown and Start is tapped, which
 * begins the test on the real test screen. The final frame leaves the setup
 * sheet ready to start, so a parked stage still shows the feature's end state.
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
    // The setup sheet's one scrolling column (TestSetupSheet.kt:768-774), played
    // here as two states of the same scroll region.
    val sheetScroll = remember { DemoScroll() }

    // The selected test type itself, exactly as the real sheet tracks it
    // (`selected = type == candidate`, TestSetupSheet.kt:799): exactly one
    // chip is ever lit. A boolean "is Random" also lit Blueprint once Balanced
    // was picked, which is a state the real sheet can never show.
    var selectedType by remember { mutableStateOf(TestType.RANDOM) }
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
            selectedType = TestType.BALANCED
            count = 50
            minutesOverride = null
            pane = SetupPane.CONDITIONS
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the choices half of the sheet.
            selectedType = TestType.RANDOM
            count = TestPlan.DEFAULT_LENGTH
            minutesOverride = null
            pane = SetupPane.CHOICES
            finger.hide()
            sheetScroll.state.scrollTo(0)
            delay(900)

            // 1. Pick the Balanced test type (mode).
            finger.show(targets.center(TARGET_TYPE_BALANCED) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_TYPE_BALANCED))
            finger.tap()
            selectedType = TestType.BALANCED
            delay(900)

            // 2. Pick 50 questions from the sheet's own length presets. The
            // presets sit below the fold of the scrolling sheet, so scroll
            // first and only then re-read the chip's centre.
            finger.hide()
            sheetScroll.scrollToTarget(targets, TARGET_COUNT_PRESET)
            finger.show(targets.center(TARGET_COUNT_PRESET) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_COUNT_PRESET))
            finger.tap()
            count = 50
            minutesOverride = null
            delay(900)

            // 3. Adjust the time, typing the digits one at a time into the
            // editable minutes field, as the real field is typed.
            finger.hide()
            sheetScroll.scrollToTarget(targets, TARGET_MINUTES)
            finger.show(targets.center(TARGET_MINUTES) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MINUTES))
            finger.tap()
            delay(400)
            minutesOverride = "2"
            delay(350)
            minutesOverride = "25"
            delay(900)

            // 4. The sheet's second half: the preview sentence and the exam
            // conditions the run will use. The real sheet is one scroll column,
            // so the second half starts at its top.
            finger.hide()
            pane = SetupPane.CONDITIONS
            sheetScroll.state.scrollTo(0)
            delay(1200)

            // 5. Tap Start: the run begins on the test screen, with its real
            // top bar, the first question and its bottom row.
            finger.hide()
            sheetScroll.scrollToTarget(targets, TARGET_START)
            finger.show(targets.center(TARGET_START) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_START))
            finger.tap()
            delay(250)
            pane = SetupPane.TEST
            delay(350)
            finger.hide()
            delay(1400)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        SetupScreen(
            pane = pane,
            selectedType = selectedType,
            sheetScroll = sheetScroll,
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
    selectedType: TestType,
    sheetScroll: DemoScroll,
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
                // The real sheet's own 24dp horizontal padding
                // (TestSetupSheet.kt:772).
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            // The sheet's own header: the title in the real titleMedium style,
            // with the paper under it. The real sheet is a ModalBottomSheet
            // whose top is the title only (TestSetupSheet.kt:767-781) — a
            // Library screen draws no back arrow — so the header has no back
            // affordance and the paper line starts at the edge, unsuspended.
            // Once Start is tapped the sheet is gone: the TEST pane draws the
            // test screen instead, with its own top bar.
            if (pane != SetupPane.TEST) {
                Text(
                    stringResource(R.string.test_setup_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.demo_test_setup_paper_name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))
            }

            when (pane) {
                // The choices half of the sheet: type, length, time. The real
                // sheet is one verticalScroll column, so this half scrolls in
                // a height-bounded viewport instead of being scaled down.
                SetupPane.CHOICES -> Column(
                    modifier = Modifier.weight(1f).viewport(sheetScroll)
                ) {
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
                                selected = selectedType == candidate,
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
                        // The real toggle that expands the practice chips
                        // (TestSetupSheet.kt:817-824); the script never taps
                        // it, so the practice row stays empty on entry.
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.test_ux_practice_more))
                        }
                    }
                    // The practice chips stay hidden until the row is expanded
                    // or one of them is the selected type, so the row is empty
                    // on entry — the real sheet shows no chip here.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    }
                    // The selected type's own help line, as the real sheet
                    // resolves it per type (TestSetupSheet.kt:845-864).
                    Text(
                        stringResource(
                            when (selectedType) {
                                TestType.BALANCED -> R.string.test_setup_type_balanced_help
                                TestType.BLUEPRINT -> R.string.test_setup_type_blueprint_help
                                else -> R.string.test_setup_type_random_help
                            }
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
                // will be run, and the two actions. The same scrolling column
                // as the choices half, scrolled back to its top.
                SetupPane.CONDITIONS -> Column(
                    modifier = Modifier.weight(1f).viewport(sheetScroll)
                ) {
                    // --- preview ---
                    Text(
                        buildString {
                            append(testTypeLabelText(selectedType))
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

                // The real effect of Start: the run begins on the test
                // screen. A faithful slice of the shipped screen — its top
                // bar with Save & exit, the countdown and the flag and
                // bookmark toggles, the question header, the first question
                // with its options, and the bottom row with the answered
                // count and the Next action (TestSessionScreen.kt:446-546,
                // 817-880, 1030-1067).
                SetupPane.TEST -> TestRunFrame(count, minutesForStart)
            }
        }
    }
}

/**
 * The real test screen, opened by the setup sheet's Start action. The title
 * is titleSmall here, one step under the real TopAppBar's own title style, so
 * the action row beside it keeps room on a narrow stage; the real screen's
 * copy, controls and icons are its own.
 */
@Composable
private fun TestRunFrame(count: Int, minutes: Int, modifier: Modifier = Modifier) {
    // The question body scrolls on the real screen; the bottom row is fixed
    // below the scroll (TestSessionScreen.kt:806-813, 1006-1067).
    val testScroll = remember { DemoScroll() }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // The real Test top bar: back, the paper title, Save & exit, the
            // countdown, and the flag and bookmark toggles.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    stringResource(R.string.demo_test_setup_paper_name),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                TextButton(onClick = {}) {
                    Text(
                        stringResource(R.string.test_ux_save_and_exit),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // The countdown: the Timer icon and the real mm:ss readout.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Icon(
                        Icons.Default.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.width(4.dp))
                    // The run's clock is the setup's minutes (setup.minutes()),
                    // here the 25 the script typed: 25:00, not a hardcoded 50.
                    Text(stringResource(R.string.l_02d_02d).format(minutes, 0))
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Flag,
                        contentDescription = stringResource(R.string.flag_question),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            HorizontalDivider()

            // The scrolling question body: the question header and the card
            // scroll together, as on the real screen.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(testScroll)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                // The question header: progress · marks · dwell time here,
                // composed with the real screen's own label helper
                // (TestSessionScreen.kt:1334-1372). A just-opened card has
                // banked no dwell yet, so the clock reads 0:00.
                val demoMarks = 1.0
                TextButton(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        questionProgressLabel(
                            question = stringResource(R.string.question_progress_text, 1, count),
                            marks = stringResource(
                                if (demoMarks == 1.0) R.string.marks_one else R.string.marks_many,
                                Marks.format(demoMarks)
                            ),
                            here = stringResource(R.string.dwell_here, Dwell.format(0))
                        )
                    )
                }
                Spacer(Modifier.height(8.dp))

                // The first question, as the test card draws it: the stem
                // and the option rows, all unanswered.
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            stringResource(R.string.demo_test_setup_question),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(16.dp))
                        TestOptionRow(textRes = R.string.demo_test_setup_option_a)
                        Spacer(Modifier.height(8.dp))
                        TestOptionRow(textRes = R.string.demo_test_setup_option_b)
                        Spacer(Modifier.height(8.dp))
                        TestOptionRow(textRes = R.string.demo_test_setup_option_c)
                    }
                }

            }

            // The real bottom row, fixed below the scroll: Previous, the
            // answered-progress button, and Next. The middle slot is
            // exclusive on the real screen (TestSessionScreen.kt:1022-1050):
            // this run is non-strict, so it shows the answered-progress
            // button only — the position text belongs to the strict and
            // jump branches and can never appear beside it. Previous stays
            // disabled on the first question, exactly as the real screen does.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = {}, enabled = false) {
                    Text(stringResource(R.string.previous))
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.answered_progress_text, 0, count))
                }
                Button(onClick = {}) {
                    Text(stringResource(R.string.next))
                }
            }
        }
    }
}

/** One test option row, as the real test card draws it: a radio and the text. */
@Composable
private fun TestOptionRow(textRes: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = false, onClick = {})
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(textRes),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

