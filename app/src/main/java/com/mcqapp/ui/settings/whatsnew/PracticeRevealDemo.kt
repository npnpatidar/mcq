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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.ui.theme.gradePaletteFor
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The option the learner taps before revealing. */
private const val TARGET_OPTION_B = "option-b"

/** The Show answer button the script taps to reveal the answer. */
private const val TARGET_SHOW_ANSWER = "show-answer"

/** The Good grade button the script taps to move to the next question. */
private const val TARGET_GRADE_GOOD = "grade-good"

private data class PracticeRevealOption(val key: String, val textRes: Int, val target: String? = null)

/**
 * Practice-mode reveal, played as a scene. In practice (not a strict exam) the
 * learner can tap Show answer: the correct option is highlighted and the
 * explanation appears, so they can learn from the question right away.
 *
 * The script starts on the main Study screen, selects an option, reveals the
 * answer and explanation, then grades to move to the next question. The end
 * frame holds the revealed state with the correct option highlighted and the
 * explanation visible, so the scene still explains the feature when it is not
 * running. The finger is theatre and never dispatches a touch; the script
 * drives the scene's own state.
 */
@Composable
internal fun PracticeRevealDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var questionIndex by remember { mutableStateOf(0) }
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var graded by remember { mutableStateOf<ReviewGrade?>(null) }
    var reviewedCount by remember { mutableStateOf(0) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the answer is revealed, so a parked stage
            // shows the correct highlight and the explanation.
            questionIndex = 0
            selectedKey = "B"
            revealed = true
            graded = null
            reviewedCount = 0
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the unanswered question.
            questionIndex = 0
            selectedKey = null
            revealed = false
            graded = null
            reviewedCount = 0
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
            // 3. Grade to move to the next question.
            finger.moveTo(targets.center(TARGET_GRADE_GOOD))
            finger.tap()
            graded = ReviewGrade.GOOD
            delay(700)
            // 4. Next question appears.
            questionIndex = 1
            selectedKey = null
            revealed = false
            graded = null
            reviewedCount = 1
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    val questionRes = if (questionIndex == 0) {
        R.string.demo_practice_reveal_question
    } else {
        R.string.demo_practice_reveal_question_2
    }
    val options = if (questionIndex == 0) {
        listOf(
            PracticeRevealOption("A", R.string.demo_practice_reveal_option_a),
            PracticeRevealOption("B", R.string.demo_practice_reveal_option_b, TARGET_OPTION_B),
            PracticeRevealOption("C", R.string.demo_practice_reveal_option_c),
            PracticeRevealOption("D", R.string.demo_practice_reveal_option_d)
        )
    } else {
        listOf(
            PracticeRevealOption("A", R.string.demo_practice_reveal_q2_option_a),
            PracticeRevealOption("B", R.string.demo_practice_reveal_q2_option_b),
            PracticeRevealOption("C", R.string.demo_practice_reveal_q2_option_c),
            PracticeRevealOption("D", R.string.demo_practice_reveal_q2_option_d)
        )
    }
    val correctKey = if (questionIndex == 0) "B" else "C"

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoPracticeHeader(reviewedCount = reviewedCount)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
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
                            text = stringResource(R.string.new_question),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(questionRes),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        options.forEach { option ->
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
                            Spacer(Modifier.height(8.dp))
                        }

                        if (revealed && questionIndex == 0) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.explanation),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.demo_practice_reveal_explanation),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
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
                    Text(
                        text = stringResource(R.string.how_well_did_you_recall_it),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoGradePill(
                            label = stringResource(R.string.grade_again),
                            selected = graded == ReviewGrade.AGAIN,
                            grade = ReviewGrade.AGAIN,
                            modifier = Modifier.weight(1f)
                        )
                        DemoGradePill(
                            label = stringResource(R.string.grade_hard),
                            selected = graded == ReviewGrade.HARD,
                            grade = ReviewGrade.HARD,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoGradePill(
                            label = stringResource(R.string.grade_good),
                            selected = graded == ReviewGrade.GOOD,
                            grade = ReviewGrade.GOOD,
                            modifier = Modifier
                                .weight(1f)
                                .demoTarget(targets, TARGET_GRADE_GOOD)
                        )
                        DemoGradePill(
                            label = stringResource(R.string.grade_easy),
                            selected = graded == ReviewGrade.EASY,
                            grade = ReviewGrade.EASY,
                            modifier = Modifier.weight(1f)
                        )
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
private fun DemoPracticeHeader(reviewedCount: Int, modifier: Modifier = Modifier) {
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
                        text = stringResource(R.string.reviewed_this_session, reviewedCount),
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
                            text = "0:18",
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
 * One option row, drawn to match the real Study question card: a text marker,
 * rounded tinted background on reveal, and the verdict colours the real screen
 * uses. The scene never dispatches a click; selection and reveal are visual
 * moments the script drives.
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(containerColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = mark,
            style = MaterialTheme.typography.titleMedium,
            color = markColor,
            modifier = Modifier.width(28.dp)
        )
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
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (revealed && isCorrectOption) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = stringResource(R.string.correct_answer),
                tint = verdicts.correctBorder,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * One grade button, drawn with the same role pair the real Study grade buttons
 * use. The scene never dispatches a click; selection is a visual moment the
 * script drives.
 */
@Composable
private fun DemoGradePill(
    label: String,
    selected: Boolean,
    grade: ReviewGrade,
    modifier: Modifier = Modifier
) {
    val colors = gradePaletteFor(grade, MaterialTheme.colorScheme)
    val container = if (selected) colors.container else MaterialTheme.colorScheme.surfaceVariant
    val content = if (selected) colors.onContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Button(
        onClick = {},
        enabled = false,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = container,
            disabledContentColor = content
        )
    ) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
