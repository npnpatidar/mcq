package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.ui.theme.gradePaletteFor
import kotlinx.coroutines.delay

/** The Show answer button the script taps to reveal the flashcard. */
private const val TARGET_SHOW_ANSWER = "show-answer"

/** The Good grade button the script taps after the answer is revealed. */
private const val TARGET_GRADE_GOOD = "grade-good"

/**
 * The flashcard / self-graded reveal of Study, played as a scene. A learner
 * sees the question, taps Show answer to reveal the answer, then grades how
 * well they recalled it with Again, Hard, Good or Easy — one tap, no Correct
 * or Incorrect result and no Guess or Check.
 *
 * The script follows that path. The end frame holds the revealed state with
 * the grade row visible, so the scene still explains the feature when it is
 * not running. The finger is theatre and never dispatches a touch; the script
 * drives the scene's own state.
 */
@Composable
internal fun FlashcardRevealDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var revealed by remember { mutableStateOf(false) }
    var selectedGrade by remember { mutableStateOf<ReviewGrade?>(null) }

    DemoLoop(
        active = active,
        finalFrame = {
            revealed = true
            selectedGrade = ReviewGrade.GOOD
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the unanswered card.
            revealed = false
            selectedGrade = null
            finger.hide()
            delay(700)
            // 1. Reveal the answer.
            finger.show(targets.center(TARGET_SHOW_ANSWER) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_SHOW_ANSWER))
            finger.tap()
            revealed = true
            delay(1200)
            // 2. Grade the recall as Good.
            finger.moveTo(targets.center(TARGET_GRADE_GOOD))
            finger.tap()
            selectedGrade = ReviewGrade.GOOD
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.demo_flashcard_reveal_card_question),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (revealed) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = stringResource(R.string.demo_flashcard_reveal_answer_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.demo_flashcard_reveal_card_answer),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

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
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DemoGradeButton(
                        grade = ReviewGrade.AGAIN,
                        selected = selectedGrade == ReviewGrade.AGAIN,
                        modifier = Modifier.weight(1f)
                    )
                    DemoGradeButton(
                        grade = ReviewGrade.HARD,
                        selected = selectedGrade == ReviewGrade.HARD,
                        modifier = Modifier.weight(1f)
                    )
                    DemoGradeButton(
                        grade = ReviewGrade.GOOD,
                        selected = selectedGrade == ReviewGrade.GOOD,
                        modifier = Modifier
                            .weight(1f)
                            .demoTarget(targets, TARGET_GRADE_GOOD)
                    )
                    DemoGradeButton(
                        grade = ReviewGrade.EASY,
                        selected = selectedGrade == ReviewGrade.EASY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        finger.Draw()
    }
}

/**
 * One grade button, drawn with the same role pair the real Study grade buttons
 * use. The scene never dispatches a click; selection is a visual moment the
 * script drives.
 */
@Composable
private fun DemoGradeButton(
    grade: ReviewGrade,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = gradePaletteFor(grade, MaterialTheme.colorScheme)
    val container = if (selected) palette.container else palette.container.copy(alpha = 0.88f)
    Button(
        onClick = {},
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = palette.onContainer
        ),
        contentPadding = ButtonDefaults.ContentPadding
    ) {
        Text(
            text = stringResource(studyGradeLabelRes(grade)),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Grade label from the real Study strings, never a literal. */
private fun studyGradeLabelRes(grade: ReviewGrade): Int = when (grade) {
    ReviewGrade.AGAIN -> R.string.grade_again
    ReviewGrade.HARD -> R.string.grade_hard
    ReviewGrade.GOOD -> R.string.grade_good
    ReviewGrade.EASY -> R.string.grade_easy
}
