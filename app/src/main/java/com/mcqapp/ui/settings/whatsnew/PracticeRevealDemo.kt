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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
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
 * The script starts on the Test practice screen, selects an option, reveals
 * the answer and explanation, then taps Next. The end frame holds the revealed
 * state with the correct option highlighted, the explanation and the real
 * bottom row visible, so the scene still explains the feature when it is not
 * running. The finger is theatre and never dispatches a touch; the script
 * drives the scene's own state.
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
            // 3. Advance to the next question: the revealed answer and the
            // explanation stay visible, exactly as the real Test bottom row.
            finger.moveTo(targets.center(TARGET_NEXT))
            finger.tap()
            delay(1600)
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
                            text = stringResource(R.string.learning_step),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.height(6.dp))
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
 * A faithful, static slice of the Study top bar: back, paper title, scope,
 * overflow, bookmark and "Done for now", plus the session/clock stats row. It is
 * visual only; the real screen owns the behaviour.
 */
@Composable
private fun DemoPracticeHeader(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_practice_reveal_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.demo_practice_reveal_scope),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.done_for_now))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, 0),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(R.plurals.session_elapsed_minutes, 1, 1),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = Dwell.format(18L),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.r2_study_clock_state,
                            stringResource(R.string.r2_study_pause),
                            stringResource(R.string.r2_study_band_neutral)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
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