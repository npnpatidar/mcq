package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Flashcard type chip the learner taps to switch the card type. */
private const val TARGET_FLASHCARD = "flashcard-chip"

/** The Switch confirm button in the confirmation dialog. */
private const val TARGET_CONFIRM = "confirm-switch"

/**
 * The card-type switch (MCQ to flashcard) confirm, played as a scene.
 *
 * In the editor a question can be a multiple-choice question or a flashcard.
 * Switching a multiple-choice question that already has typed options to a
 * flashcard would clear those options, so the editor asks first. Confirming
 * switches the type; the options are removed and the back becomes the card's
 * answer. Cancelling keeps the question as it was.
 *
 * The scene shows that flow on a sample question: tap the Flashcard chip, the
 * confirmation dialog appears, then Switch is confirmed and the editor ends in
 * the flashcard state. The final frame holds the switched state so the outcome
 * is readable at rest. It uses the real editor strings for the type picker and
 * the dialog, drawn with the app's theme tokens so it reads in light and dark,
 * at every text size and in both languages. The stage it sits in clears the
 * semantics and carries the written description instead, because an animation
 * cannot be read.
 */
@Composable
internal fun CardTypeSwitchDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var isFlashcard by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the confirm guardrail is open, so the
            // multiple-choice question and its options are still present.
            isFlashcard = false
            showDialog = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts as a multiple-choice question.
            isFlashcard = false
            showDialog = false
            finger.hide()
            delay(700)
            // 1. Tap the Flashcard type chip.
            finger.show(targets.center(TARGET_FLASHCARD) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_FLASHCARD))
            finger.tap()
            // 2. The editor asks before clearing the options.
            showDialog = true
            delay(1400)
            // 3. Confirm the switch.
            finger.moveTo(targets.center(TARGET_CONFIRM))
            finger.tap()
            showDialog = false
            isFlashcard = true
            delay(1400)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // A small editor fragment: the question and the card-type picker.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.demo_card_type_switch_question),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.r2_editor_card_type),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !isFlashcard,
                            onClick = {},
                            label = { Text(stringResource(R.string.r2_editor_card_type_multiple_choice)) }
                        )
                        FilterChip(
                            selected = isFlashcard,
                            onClick = {},
                            label = { Text(stringResource(R.string.r2_editor_card_type_flashcard)) },
                            modifier = Modifier.demoTarget(targets, TARGET_FLASHCARD)
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    if (!isFlashcard) {
                        // The options that would be cleared by the switch.
                        Text(
                            text = stringResource(R.string.options),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        DemoOptionRow(textRes = R.string.demo_card_type_switch_option_one)
                        Spacer(Modifier.height(6.dp))
                        DemoOptionRow(textRes = R.string.demo_card_type_switch_option_two)
                    } else {
                        // After the switch the card has a back (its answer) instead
                        // of options.
                        HorizontalDivider()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.r2_editor_flashcard_back),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.demo_card_type_switch_option_two),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        if (showDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                SwitchConfirmDialog(targets = targets)
            }
        }

        finger.Draw()
    }
}

/** A small read-only option row, standing in for an editor option. */
@Composable
private fun DemoOptionRow(textRes: Int) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = false, onClick = null)
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The confirmation dialog, mirroring the editor's real switch-confirm dialog. */
@Composable
private fun SwitchConfirmDialog(targets: DemoTargets) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.r2_editor_switch_to_flashcard_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.r2_editor_switch_to_flashcard_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM)
                ) {
                    Text(stringResource(R.string.r2_editor_switch_confirm))
                }
            }
        }
    }
}
