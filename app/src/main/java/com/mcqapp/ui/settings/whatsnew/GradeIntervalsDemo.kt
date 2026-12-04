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

/** The grade buttons the finger can land on. */
private const val TARGET_GRADE_AGAIN = "grade-again"
private const val TARGET_GRADE_HARD = "grade-hard"
private const val TARGET_GRADE_GOOD = "grade-good"
private const val TARGET_GRADE_EASY = "grade-easy"

/**
 * The 4-button grading row with interval previews, played as a scene. After a
 * self-graded / flashcard answer is revealed, Study shows Again, Hard, Good and
 * Easy with a small preview under each button telling you when that choice would
 * bring the card back. The real previews change with your history; this demo
 * uses fixed sample intervals to show the idea.
 *
 * The answer is already revealed so the scene focuses on the grade row. The
 * script moves the finger to Good and taps it. The end frame holds the revealed
 * card and the grade row with the intervals visible, so the feature is still
 * clear when the scene is not running. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun GradeIntervalsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var selectedGrade by remember { mutableStateOf<ReviewGrade?>(null) }

    DemoLoop(
        active = active,
        finalFrame = {
            selectedGrade = ReviewGrade.GOOD
            finger.hide()
        },
        script = {
            // Reset so every pass starts with no grade chosen yet.
            selectedGrade = null
            finger.hide()
            delay(700)
            // Move to Good and tap it, showing how a grade is picked.
            finger.show(targets.center(TARGET_GRADE_GOOD) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_GRADE_GOOD))
            finger.tap()
            selectedGrade = ReviewGrade.GOOD
            delay(1800)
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
                        text = stringResource(R.string.demo_grade_intervals_card_question),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Text(
                        text = stringResource(R.string.demo_grade_intervals_answer_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.demo_grade_intervals_card_answer),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = stringResource(R.string.how_well_did_you_recall_it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DemoGradeIntervalButton(
                    grade = ReviewGrade.AGAIN,
                    preview = "<10m",
                    selected = selectedGrade == ReviewGrade.AGAIN,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_GRADE_AGAIN)
                )
                DemoGradeIntervalButton(
                    grade = ReviewGrade.HARD,
                    preview = "2d",
                    selected = selectedGrade == ReviewGrade.HARD,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_GRADE_HARD)
                )
                DemoGradeIntervalButton(
                    grade = ReviewGrade.GOOD,
                    preview = "5d",
                    selected = selectedGrade == ReviewGrade.GOOD,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_GRADE_GOOD)
                )
                DemoGradeIntervalButton(
                    grade = ReviewGrade.EASY,
                    preview = "12d",
                    selected = selectedGrade == ReviewGrade.EASY,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_GRADE_EASY)
                )
            }
        }
        finger.Draw()
    }
}

/**
 * One grade button with its interval preview, drawn with the same role pair the
 * real Study grade buttons use. The preview sits under the label, like the real
 * grade row. The scene never dispatches a click; selection is a visual moment
 * the script drives.
 */
@Composable
private fun DemoGradeIntervalButton(
    grade: ReviewGrade,
    preview: String,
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
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(studyGradeIntervalLabelRes(grade)),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preview,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Grade label from the real Study strings, never a literal. */
private fun studyGradeIntervalLabelRes(grade: ReviewGrade): Int = when (grade) {
    ReviewGrade.AGAIN -> R.string.grade_again
    ReviewGrade.HARD -> R.string.grade_hard
    ReviewGrade.GOOD -> R.string.grade_good
    ReviewGrade.EASY -> R.string.grade_easy
}
