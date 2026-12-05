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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The Show answer button the script taps to reveal the answer. */
private const val TARGET_SHOW_ANSWER = "show-answer"

/**
 * Practice-mode reveal, played as a scene. In practice (not a strict exam) the
 * learner can tap Show answer: the correct option is highlighted and the
 * explanation appears, so they can learn from the question right away.
 *
 * The script follows that path. The end frame holds the revealed state with the
 * correct option highlighted and the explanation visible, so the scene still
 * explains the feature when it is not running. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun PracticeRevealDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var revealed by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the answer is revealed, so a parked stage
            // shows the correct highlight and the explanation.
            revealed = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the unanswered question.
            revealed = false
            finger.hide()
            delay(700)
            // 1. Reveal the answer.
            finger.show(targets.center(TARGET_SHOW_ANSWER) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_SHOW_ANSWER))
            finger.tap()
            revealed = true
            delay(2200)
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
                        text = stringResource(R.string.demo_practice_reveal_question),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            DemoOptionRow(
                label = stringResource(R.string.demo_practice_reveal_option_a),
                revealed = revealed,
                isCorrectOption = false
            )
            DemoOptionRow(
                label = stringResource(R.string.demo_practice_reveal_option_b),
                revealed = revealed,
                isCorrectOption = true
            )
            DemoOptionRow(
                label = stringResource(R.string.demo_practice_reveal_option_c),
                revealed = revealed,
                isCorrectOption = false
            )

            if (revealed) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.explanation),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.demo_practice_reveal_explanation),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Button(
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_SHOW_ANSWER)
                ) {
                    Text(stringResource(R.string.show_answer))
                }
            }
        }
        finger.Draw()
    }
}

/**
 * One option row, drawn with the same verdict colours the real practice reveal
 * uses. The scene never dispatches a click; the revealed state is a visual
 * moment the script drives.
 */
@Composable
private fun DemoOptionRow(
    label: String,
    revealed: Boolean,
    isCorrectOption: Boolean,
    modifier: Modifier = Modifier
) {
    val verdicts = verdictColors()
    val containerColor = when {
        revealed && isCorrectOption -> verdicts.correctContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        revealed && isCorrectOption -> verdicts.correctBorder
        else -> MaterialTheme.colorScheme.outline
    }
    val bodyColor = when {
        revealed && isCorrectOption -> verdicts.correctOnContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = if (revealed && isCorrectOption) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = false, onClick = {}, enabled = false)
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = bodyColor,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (revealed && isCorrectOption) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = stringResource(R.string.correct_answer),
                    tint = verdicts.correctBorder
                )
            }
        }
    }
}
