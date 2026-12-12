package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.ExamMode
import com.mcqapp.domain.Feedback
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The option the learner taps; practice judges it instantly. */
private const val TARGET_OPTION_B = "option-b"

/** The Next button the real bottom row carries (drawn, never tapped here). */
private const val TARGET_NEXT = "next"

/** The explanation card the script points to after answering. */
private const val TARGET_EXPLANATION = "explanation"

/**
 * The mid-test position the header and bottom row show, the way the real Test
 * rows do: the learner is on question [TARGET_POSITION] of [TARGET_TOTAL], with
 * the questions before it already answered.
 */
private const val TARGET_POSITION = 12
private const val TARGET_TOTAL = 50

/** Dwell staged in the question-clock header. */
private const val DEMO_DWELL_SECONDS = 42L

private data class PracticeRevealOption(val key: String, val textRes: Int, val target: String? = null)

private val DEMO_OPTIONS = listOf(
    PracticeRevealOption("A", R.string.demo_practice_reveal_option_a),
    PracticeRevealOption("B", R.string.demo_practice_reveal_option_b, TARGET_OPTION_B),
    PracticeRevealOption("C", R.string.demo_practice_reveal_option_c),
    PracticeRevealOption("D", R.string.demo_practice_reveal_option_d)
)

/**
 * Practice-mode instant feedback, played as a scene.
 *
 * Practice is a Test mode, and real practice has no "Show answer" tap:
 * `ExamMode.canReveal` is false when practice mode is on (domain/ExamMode.kt),
 * and answers are live-revealed from the start — `Feedback.liveReveal` colours
 * the options and `Feedback.showExplanation` always shows the explanation in
 * practice (domain/Feedback.kt), under the "answers shown instantly" banner
 * (TestSessionScreen.kt). The scene therefore opens already marked: the correct
 * option carries its tick and the explanation sits under the options. The
 * finger picks an option and the radio fills — that selection is the tap's
 * whole effect, exactly as on the real screen.
 *
 * The body is the real Test practice body, not Study's: the 48 dp question
 * clock, the practice banner, the stem, Test option rows (radio button,
 * verdict containers and borders, trailing check/close icons when revealed)
 * and the secondary-container ExplanationCard with a titleSmall bold heading
 * and a bodyMedium body. The top bar is the real Test session bar — back, the
 * paper title, Save & exit, the countdown and the flag and bookmark toggles.
 *
 * The bottom chrome is the real pinned two-row chrome in every frame: the nav
 * row (Previous, the answered-count palette toggle, Next) and the second row,
 * where Show answer is gated off in practice so Submit test stands alone at
 * full weight. The body scrolls between the top bar and those rows, as the
 * real `weight(1f)` scroll body does.
 *
 * The Next button is drawn but never tapped: the real button opens the next
 * question, and this scene draws one question, so it cannot show that
 * question — a tap with no visible effect is worse than no tap. The finger is
 * theatre and never dispatches a touch; the script drives the scene's own
 * state.
 */
@Composable
internal fun PracticeRevealDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scroll = remember { DemoScroll() }
    var selectedKey by remember { mutableStateOf<String?>(null) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: option B picked, the live verdict and the
            // explanation on screen, scrolled so the correct option is centred.
            selectedKey = "B"
            finger.hide()
            delay(300)
            scroll.scrollToTarget(targets, TARGET_OPTION_B)
        },
        script = {
            // Reset so every pass starts on the unanswered (but already
            // live-revealed) practice question.
            selectedKey = null
            finger.hide()
            delay(900)
            // 1. Pick an option. Practice has no Show answer tap: the correct
            // option is already ticked and the explanation already shown, so
            // the tap only fills the radio, as on the real screen.
            scroll.scrollToTarget(targets, TARGET_OPTION_B)
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selectedKey = "B"
            delay(1100)
            // 2. Point at the explanation that practice always shows.
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_EXPLANATION)
            finger.show(targets.center(TARGET_EXPLANATION))
            finger.moveTo(targets.center(TARGET_EXPLANATION))
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    // Practice feedback is live from the first frame: the pure rules the real
    // screen reads, evaluated for a graded practice question.
    val revealed = Feedback.liveReveal(practiceMode = true, manuallyRevealed = false, ungraded = false)
    val answeredCount = (TARGET_POSITION - 1) + if (selectedKey != null) 1 else 0
    // The second bottom row's Show answer is gated off in practice
    // (ExamMode.canReveal), leaving Submit test alone at full weight.
    val canReveal = ExamMode.canReveal(practiceMode = true, strictMode = false)

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoPracticeHeader()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .viewport(scroll)
                .padding(16.dp)
        ) {
            QuestionClockHeader()
            Text(
                text = stringResource(R.string.practice_answers_shown_instantly),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.demo_practice_reveal_question),
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(16.dp))
            DEMO_OPTIONS.forEach { option ->
                DemoPracticeOptionRow(
                    label = stringResource(option.textRes),
                    selected = selectedKey == option.key,
                    revealed = revealed,
                    isCorrectOption = option.key == "B",
                    modifier = if (option.target != null) {
                        Modifier.demoTarget(targets, option.target)
                    } else {
                        Modifier
                    }
                )
                Spacer(Modifier.height(8.dp))
            }

            if (Feedback.showExplanation(practiceMode = true, manuallyRevealed = false)) {
                ExplanationCard(
                    modifier = Modifier.demoTarget(targets, TARGET_EXPLANATION)
                )
            }
        }

        // The real pinned nav row, present in every frame.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = {}) {
                Text(stringResource(R.string.previous))
            }
            TextButton(onClick = {}) {
                Text(stringResource(R.string.answered_progress_text, answeredCount, TARGET_TOTAL))
            }
            Button(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_NEXT)
            ) {
                Text(stringResource(R.string.next))
            }
        }

        // The real second row: in practice Show answer is gated off, so
        // Submit test is alone at full weight.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!canReveal) {
                Button(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.submit_test_2))
                }
            }
        }
        }
        finger.Draw()
    }
}

/**
 * The real Test question clock: a 48 dp control naming the position, marks and
 * dwell, speaking `question_clock` with its running state.
 */
@Composable
private fun QuestionClockHeader() {
    val progress = stringResource(R.string.question_progress_text, TARGET_POSITION, TARGET_TOTAL)
    val marks = stringResource(R.string.marks_one, "1")
    val here = stringResource(R.string.dwell_here, Dwell.format(DEMO_DWELL_SECONDS))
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
            text = "$progress · $marks · $here",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A faithful, static slice of the Test session top bar: back, the paper title,
 * Save & exit, the countdown readout and the flag and bookmark toggles — the
 * controls a live Test practice sitting shows. Both toggles read their
 * unchecked state on a fresh question. It is visual only; the real screen owns
 * the behaviour.
 */
@Composable
private fun DemoPracticeHeader(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // The real bar's back button, drawn unfocused: the script
            // never taps it.
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = stringResource(R.string.demo_practice_reveal_paper_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )
            TextButton(onClick = {}) {
                Text(stringResource(R.string.test_ux_save_and_exit))
            }
            DemoPracticeTimer()
            Spacer(Modifier.width(4.dp))
            // Flag and bookmark toggles, both unchecked: a fresh practice
            // sitting starts unflagged and unbookmarked.
            val flagState = stringResource(R.string.r2_test_unflagged)
            IconToggleButton(
                checked = false,
                onCheckedChange = {},
                modifier = Modifier
                    .size(48.dp)
                    .semantics { stateDescription = flagState }
            ) {
                Icon(
                    imageVector = Icons.Default.Flag,
                    contentDescription = stringResource(R.string.flag_question),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            val bookmarkState = stringResource(R.string.r2_test_not_bookmarked)
            IconToggleButton(
                checked = false,
                onCheckedChange = {},
                modifier = Modifier
                    .size(48.dp)
                    .semantics { stateDescription = bookmarkState }
            ) {
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_question),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * The countdown readout, drawn like the real Test timer: a default-size icon
 * and the mm:ss value in the on-surface colour, one merged node that speaks
 * `r2_test_time_remaining`.
 */
@Composable
private fun DemoPracticeTimer(
    minutes: Int = 42,
    seconds: Int = 18
) {
    val timerLabel = stringResource(R.string.r2_test_time_remaining, minutes, seconds)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = timerLabel }
    ) {
        Icon(
            imageVector = Icons.Default.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.l_02d_02d).format(minutes, seconds),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * One option row, drawn like the real Test option row: a radio button and the
 * option text inside a verdict-bordered card, with the trailing check or cross
 * when the live reveal marks it (TestSessionScreen.kt's OptionRow). The row
 * never dispatches a click; selection is a visual moment the script drives.
 */
@Composable
private fun DemoPracticeOptionRow(
    label: String,
    selected: Boolean,
    revealed: Boolean,
    isCorrectOption: Boolean,
    modifier: Modifier = Modifier
) {
    val verdicts = verdictColors()
    val containerColor = when {
        revealed && isCorrectOption -> verdicts.correctContainer
        revealed && selected && !isCorrectOption -> verdicts.wrongContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        revealed && isCorrectOption -> verdicts.correctBorder
        revealed && selected && !isCorrectOption -> verdicts.wrongBorder
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline
    }
    val bodyColor = when {
        revealed && isCorrectOption -> verdicts.correctOnContainer
        revealed && selected && !isCorrectOption -> verdicts.wrongOnContainer
        else -> LocalContentColor.current
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (selected || revealed) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            CompositionLocalProvider(LocalContentColor provides bodyColor) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
            }
            if (revealed) {
                when (Feedback.revealMarker(isCorrectOption, selected)) {
                    Feedback.RevealMarker.CORRECT -> Icon(
                        Icons.Default.Check,
                        contentDescription = stringResource(R.string.correct_answer),
                        tint = verdicts.correctBorder
                    )
                    Feedback.RevealMarker.WRONG -> Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.wrong_answer),
                        tint = verdicts.wrongBorder
                    )
                    Feedback.RevealMarker.NONE -> Unit
                }
            }
        }
    }
}

/**
 * The Test explanation card: a secondary-container card whose heading is
 * titleSmall bold and whose body is bodyMedium (TestSessionScreen.kt's
 * ExplanationCard).
 */
@Composable
private fun ExplanationCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.explanation),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.demo_practice_reveal_explanation),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
