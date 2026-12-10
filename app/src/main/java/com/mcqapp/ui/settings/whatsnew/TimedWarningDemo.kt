package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.ExamMode
import kotlinx.coroutines.delay

/** The warning dismiss action the script points to. */
private const val TARGET_DISMISS_WARNING = "dismiss-warning"

/** The option the script selects to answer the question. */
private const val TARGET_OPTION_B = "option-b"

/** Seconds left at the start, just before the five-minute warning (300 s). */
private const val SECONDS_START = 312

/** A mid countdown value, still above the five-minute threshold. */
private const val SECONDS_MID = 306

/** Seconds left when the five-minute warning fires. */
private const val SECONDS_AT_FIVE_MINUTES = 299

/** Seconds left once the countdown is nearing the one-minute warning. */
private const val SECONDS_NEAR_ONE_MINUTE = 72

/** Seconds left when the one-minute warning is shown (urgent). */
private const val SECONDS_AT_WARNING = 59

/** Dwell time shown in the question header, a small static stand-in. */
private const val DEMO_DWELL_SECONDS = 12

/** The scene's mode: a normal (not strict, not practice) timed test. */
private const val DEMO_PRACTICE_MODE = false
private const val DEMO_STRICT_MODE = false

private data class TimedWarningOption(val key: String, @StringRes val textRes: Int, val target: String? = null)

/** The three options for the sample question. */
private val DEMO_OPTIONS = listOf(
    TimedWarningOption("A", R.string.demo_timed_warning_option_a),
    TimedWarningOption("B", R.string.demo_timed_warning_option_b, TARGET_OPTION_B),
    TimedWarningOption("C", R.string.demo_timed_warning_option_c)
)

/**
 * The timed-test warnings, played as a full test screen the script loops through.
 *
 * During a timed test the countdown runs in the top bar. The real thresholds
 * are 300 seconds and 60 seconds (domain/TestTiming.kt): a warning appears at
 * five minutes left and again at one minute left, when the timer also turns
 * urgent, before the test submits on its own at zero. The learner can dismiss
 * either warning and keep working.
 *
 * The scene shows both crossings on the main timed test screen: the timer is
 * running, an option is picked, it counts down across 300 s, the five-minute
 * warning appears and is dismissed, then it counts down across 60 s and the
 * one-minute warning appears and is dismissed — the same dismiss effect the
 * real screen's action has. The question body scrolls between the top bar
 * (and warning card) and the pinned bottom rows, so a warning appearing never
 * moves the chrome or rescales the scene. The parked frame holds the
 * one-minute warning visible, so the scene still explains the feature when it
 * is not running. The finger is theatre and never dispatches a touch; the
 * script drives the scene's own state.
 */
@Composable
internal fun TimedWarningDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scroll = remember { DemoScroll() }
    var secondsLeft by remember { mutableIntStateOf(SECONDS_START) }
    // Minutes in the warning on screen: 5, then 1, or 0 when none is shown.
    var warningMinutes by remember { mutableIntStateOf(0) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var revealed by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the one-minute warning is on screen over
            // the real test.
            secondsLeft = SECONDS_AT_WARNING
            warningMinutes = 1
            selectedKey = "B"
            revealed = false
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main test screen before the
            // five-minute threshold.
            secondsLeft = SECONDS_START
            warningMinutes = 0
            selectedKey = null
            revealed = false
            finger.hide()
            delay(900)
            // 1. Answer the question while there is time.
            scroll.scrollToTarget(targets, TARGET_OPTION_B)
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selectedKey = "B"
            delay(700)
            // 2. The timer counts down toward the five-minute warning.
            secondsLeft = SECONDS_MID
            delay(700)
            // 3. It crosses 300 seconds: the five-minute warning appears.
            secondsLeft = SECONDS_AT_FIVE_MINUTES
            warningMinutes = 5
            delay(900)
            // 4. Dismiss the five-minute warning and keep working.
            finger.moveTo(targets.center(TARGET_DISMISS_WARNING))
            finger.tap()
            warningMinutes = 0
            delay(900)
            // 5. The countdown runs on toward the one-minute mark.
            secondsLeft = SECONDS_NEAR_ONE_MINUTE
            delay(700)
            // 6. It crosses the one-minute mark: the timer turns urgent and
            // the one-minute warning appears.
            secondsLeft = SECONDS_AT_WARNING
            warningMinutes = 1
            delay(900)
            // 7. Tap the dismiss action on the real warning card: the card goes
            // away, exactly as the real screen's dismiss action leaves the test
            // running without it.
            finger.moveTo(targets.center(TARGET_DISMISS_WARNING))
            finger.tap()
            warningMinutes = 0
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        TimedTestScreen(
            secondsLeft = secondsLeft,
            warningMinutes = warningMinutes,
            selectedKey = selectedKey,
            revealed = revealed,
            scroll = scroll,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/**
 * A faithful, compact stand-in for the real timed test screen: top bar with the
 * countdown, the warning card above a scrolling question body, and the pinned
 * bottom rows — the real screen's order, so a warning appearing compresses the
 * body instead of moving the chrome.
 */
@Composable
private fun TimedTestScreen(
    secondsLeft: Int,
    warningMinutes: Int,
    selectedKey: String?,
    revealed: Boolean,
    scroll: DemoScroll,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            TestTopBar(secondsLeft = secondsLeft)

            if (warningMinutes > 0) {
                WarningCard(minutes = warningMinutes, targets = targets)
            } else {
                Spacer(Modifier.height(8.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(scroll)
            ) {
                QuestionHeaderLine()
                Spacer(Modifier.height(6.dp))

                Text(
                    text = stringResource(R.string.demo_timed_warning_question),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(Modifier.height(10.dp))

                DEMO_OPTIONS.forEachIndexed { index, option ->
                    if (index > 0) {
                        Spacer(Modifier.height(8.dp))
                    }
                    DemoOptionRow(
                        textRes = option.textRes,
                        selected = option.key == selectedKey,
                        revealed = revealed,
                        modifier = if (option.target != null) {
                            Modifier.demoTarget(targets, option.target)
                        } else {
                            Modifier
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            BottomNavRow()
            Spacer(Modifier.height(6.dp))
            SubmitRow(revealed = revealed)
        }
    }
}

/** Top bar like the real test session: back, title, Save & exit, timer, flag, bookmark. */
@Composable
private fun TestTopBar(secondsLeft: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.demo_timed_warning_paper_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = {}) {
            Text(
                text = stringResource(R.string.test_ux_save_and_exit),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TimerReadout(secondsLeft = secondsLeft)
        IconToggleButton(checked = false, onCheckedChange = {}, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.Flag,
                contentDescription = stringResource(R.string.flag_question),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        IconToggleButton(checked = false, onCheckedChange = {}, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Default.BookmarkBorder,
                contentDescription = stringResource(R.string.bookmark_question),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * The countdown readout, drawn like the real test timer: an icon and a mm:ss
 * value that turn urgent (error colour) at 60 seconds or less. Merged into one
 * semantic node like the real screen.
 */
@Composable
private fun TimerReadout(secondsLeft: Int) {
    val minutes = secondsLeft / 60
    val remainder = secondsLeft % 60
    val urgent = secondsLeft <= 60
    val timerLabel = stringResource(R.string.r2_test_time_remaining, minutes, remainder)
    val tint = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .clearAndSetSemantics { contentDescription = timerLabel }
    ) {
        Icon(
            imageVector = Icons.Default.Timer,
            contentDescription = null,
            tint = tint
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.l_02d_02d).format(minutes, remainder),
            color = tint
        )
    }
}

/** A time-warning card, matching the real test screen's warning card. */
@Composable
private fun WarningCard(minutes: Int, targets: DemoTargets) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (minutes == 1) {
                    pluralStringResource(R.plurals.r2_test_warning_one_minute, 1, 1)
                } else {
                    pluralStringResource(R.plurals.r2_test_warning_minutes, minutes, minutes)
                },
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_DISMISS_WARNING)
            ) {
                Text(stringResource(R.string.dismiss))
            }
        }
    }
}

/**
 * The real question clock: a 48 dp control whose visible text is the progress,
 * marks and dwell pieces, speaking `question_clock` with its running state.
 */
@Composable
private fun QuestionHeaderLine() {
    val question = stringResource(R.string.question_progress_text, 1, 10)
    val marks = stringResource(R.string.marks_one, "1")
    val here = stringResource(R.string.dwell_here, Dwell.format(DEMO_DWELL_SECONDS.toLong()))
    val clockLabel = stringResource(R.string.question_clock)
    val clockState = stringResource(R.string.clock_running)
    TextButton(
        onClick = {},
        modifier = Modifier
            .height(48.dp)
            .semantics {
                contentDescription = clockLabel
                stateDescription = clockState
            }
    ) {
        Text(
            text = "$question · $marks · $here",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A single option row, drawn like the real test option (radio + text + border). */
@Composable
private fun DemoOptionRow(
    @StringRes textRes: Int,
    selected: Boolean,
    revealed: Boolean,
    modifier: Modifier = Modifier
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected || revealed) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(if (selected || revealed) 2.dp else 1.dp, border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = {})
            Text(
                text = stringResource(textRes),
                modifier = Modifier.weight(1f),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

/** Bottom navigation row like the real test: Previous, answered count, Next. */
@Composable
private fun BottomNavRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(onClick = {}, enabled = false) {
            Text(stringResource(R.string.previous))
        }
        TextButton(onClick = {}) {
            Text(stringResource(R.string.answered_progress_text, 1, 10))
        }
        Button(onClick = {}) {
            Text(stringResource(R.string.next))
        }
    }
}

/** The submit action row, present on the real test screen. */
@Composable
private fun SubmitRow(revealed: Boolean) {
    // Show answer only exists in a mode that can reveal, and it stays enabled
    // until the question has been revealed.
    val canReveal = ExamMode.canReveal(DEMO_PRACTICE_MODE, DEMO_STRICT_MODE)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (canReveal) {
            OutlinedButton(
                onClick = {},
                enabled = !revealed,
                modifier = Modifier.weight(1f)
            ) {
                Text(stringResource(R.string.show_answer))
            }
        }
        Button(onClick = {}, modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.submit_test_2))
        }
    }
}