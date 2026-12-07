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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.studyOptionStateRes
import kotlinx.coroutines.delay

/** The option the learner taps before revealing. */
private const val TARGET_OPTION_B = "option-b"

/** The Show answer button the script taps to reveal the answer. */
private const val TARGET_SHOW_ANSWER = "show-answer"

/** The Next button the script taps to advance to the next question. */
private const val TARGET_NEXT = "next"

/**
 * The mid-test position the bottom row shows, the way the real Test row does:
 * the learner is on question [TARGET_POSITION] of [TARGET_TOTAL].
 */
private const val TARGET_POSITION = 12
private const val TARGET_TOTAL = 50

private data class PracticeRevealOption(val key: String, val textRes: Int, val target: String? = null)

private val DEMO_OPTIONS = listOf(
    PracticeRevealOption("A", R.string.demo_practice_reveal_option_a),
    PracticeRevealOption("B", R.string.demo_practice_reveal_option_b, TARGET_OPTION_B),
    PracticeRevealOption("C", R.string.demo_practice_reveal_option_c)
)

/**
 * Practice-mode reveal, played as a scene. Practice is a Test mode: in practice
 * (not a strict exam) the learner can tap Show answer, the correct option is
 * highlighted and the explanation appears, so they can learn from the question
 * right away. A test is never graded afterwards, so the revealed frame carries
 * the real Test bottom row — the question position and the Next button — and
 * no recall question and no grade buttons.
 *
 * The top bar is the real Test session bar — back, the paper title, Save &
 * exit, the countdown and the flag and bookmark toggles — never Study's chrome.
 *
 * The question card is the real Test practice card too: the question, its
 * option rows and, after the reveal, the explanation. Nothing of Study's sits
 * above the question — no "Learning step" label — because a Test practice
 * sitting carries no card state to report.
 *
 * The script starts on the Test practice screen, selects an option and reveals
 * the answer and the explanation. The end frame holds that revealed state with
 * the correct option highlighted, the explanation and the real bottom row
 * visible, so the scene still explains the feature when it is not running.
 *
 * The Next button in that bottom row is drawn but never tapped: the real button
 * opens the next question, and this scene draws one question, so it cannot show
 * that question — a tap with no visible effect is worse than no tap. The finger
 * is theatre and never dispatches a touch; the script drives the scene's own
 * state.
 */
@Composable
internal fun PracticeRevealDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var revealed by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the answer is revealed, so a parked stage
            // shows the correct highlight, the explanation and the real bottom
            // row with the position and the Next button.
            selectedKey = "B"
            revealed = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the unanswered question.
            selectedKey = null
            revealed = false
            finger.hide()
            delay(900)
            // 1. Select an option.
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 140f))
            delay(200)
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selectedKey = "B"
            delay(900)
            // 2. Reveal the answer.
            finger.moveTo(targets.center(TARGET_SHOW_ANSWER))
            finger.tap()
            revealed = true
            delay(1800)
            // 3. Rest on the revealed frame. The real Next button in this bottom
            // row opens the next question; this scene draws one question, so it
            // has no next question to show, and the script does not tap it.
            finger.hide()
            delay(600)
        }
    )

    val correctKey = "B"
    val selected = DEMO_OPTIONS.firstOrNull { it.key == selectedKey }

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoPracticeHeader()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.demo_practice_reveal_question),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(10.dp))
                        DEMO_OPTIONS.forEach { option ->
                            DemoPracticeOptionRow(
                                label = stringResource(option.textRes),
                                selected = selectedKey == option.key,
                                revealed = revealed,
                                isCorrectOption = option.key == correctKey,
                                modifier = if (option.target != null) {
                                    Modifier.demoTarget(targets, option.target)
                                } else {
                                    Modifier
                                }
                            )
                        }

                        if (revealed) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.explanation),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.demo_practice_reveal_explanation),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                if (!revealed) {
                    Button(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_SHOW_ANSWER)
                    ) {
                        Text(stringResource(R.string.show_answer))
                    }
                } else {
                    // The real Test practice row after the reveal: the question
                    // position and the button that advances to the next
                    // question. A test is never graded, so there is no recall
                    // question and no grade row here.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.position_progress_text,
                                TARGET_POSITION,
                                TARGET_TOTAL
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Button(
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_NEXT)
                        ) {
                            Text(stringResource(R.string.next))
                        }
                    }
                }
            }
        }
        finger.Draw()
    }
}

/**
 * A faithful, static slice of the Test session top bar: back, the paper title,
 * Save & exit, the countdown readout and the flag and bookmark toggles — the
 * controls a live Test practice sitting shows. The parked frame sits before any
 * tap, so both toggles read their unchecked state. It is visual only; the real
 * screen owns the behaviour.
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
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back)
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
                Text(
                    text = stringResource(R.string.test_ux_save_and_exit),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
 * The countdown readout, drawn like the real Test timer: one merged node that
 * speaks `r2_test_time_remaining` and shows the mm:ss value.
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
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(2.dp))
        Text(
            text = stringResource(R.string.l_02d_02d).format(minutes, seconds),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * One option row, drawn to match the real Study question card: the real
 * `OptionMark` in a 32 dp column, rounded tinted background on reveal, and the
 * verdict colours the real screen uses. The row never dispatches a click;
 * selection and reveal are visual moments the script drives.
 */
@Composable
private fun DemoPracticeOptionRow(
    label: String,
    selected: Boolean,
    revealed: Boolean,
    isCorrectOption: Boolean,
    modifier: Modifier = Modifier
) {
    val containerColor = when {
        revealed && isCorrectOption -> MaterialTheme.colorScheme.primaryContainer
        revealed && selected -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val mark = when {
        revealed && isCorrectOption -> "✓"
        revealed && selected -> "✗"
        selected -> "●"
        else -> "○"
    }
    val markColor = when {
        revealed && isCorrectOption -> MaterialTheme.colorScheme.primary
        revealed && selected -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    val optionState = stringResource(
        studyOptionStateRes(revealed = revealed, isCorrect = isCorrectOption, isSelected = selected)
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(containerColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .semantics { stateDescription = optionState },
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(mark = mark, color = markColor)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (revealed && isCorrectOption) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else if (revealed && selected) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1f)
        )
    }
}