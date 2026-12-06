package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

private const val TARGET_QUESTION = "question"
private const val TARGET_OPTION_B = "option-b"
private const val TARGET_NEXT = "next"
private const val TARGET_PREV = "prev"
private const val TARGET_SAVE = "save"

/**
 * The editor queue navigation, played as a scene.
 *
 * When a question is opened from a list (Browse or search), the editor keeps
 * that queue: the top bar shows the position (for example 2/5) and Prev/Next
 * buttons. Tapping Next saves the current edit and moves to the next question,
 * so a learner can fix several questions in a row without going back to the
 * list. The scene opens on the editor with queue context, shows the question
 * being edited, taps Next to save and move on, then moves again to show the
 * flow continuing.
 *
 * The scene is cut to the parts that carry the feature — the top bar, the
 * question and its options, and the save row — so its natural height stays near
 * the stage height instead of being shrunk by a long form.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light and
 * dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun EditorQueueDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // 0-based index in the demo queue (2/5 -> index 1, ..., 4/5 -> index 3).
    var index by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var savedFlash by remember { mutableStateOf(false) }
    val queueSize = 5

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: moved forward in the queue, editor ready.
            index = 2
            busy = false
            savedFlash = false
            finger.hide()
        },
        script = {
            // Reset to the starting question so every pass begins the same way.
            index = 1
            busy = false
            savedFlash = false
            finger.hide()
            delay(900)

            // Show the main editor: point at the question being edited.
            finger.show(targets.center(TARGET_QUESTION) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_QUESTION))
            delay(700)

            // Point at the marked correct answer (the nitty-gritty of the form).
            finger.moveTo(targets.center(TARGET_OPTION_B))
            delay(700)

            // Move to Next to save and go to the next queued question.
            finger.moveTo(targets.center(TARGET_NEXT))
            delay(350)
            finger.tap()
            busy = true
            savedFlash = false
            delay(550)

            // Next saves, then the editor moves to question 3/5.
            index = 2
            busy = false
            savedFlash = true
            delay(1400)
            savedFlash = false
            delay(250)

            // Continue through the queue: move to the next question again.
            finger.moveTo(targets.center(TARGET_NEXT))
            delay(300)
            finger.tap()
            busy = true
            delay(550)

            // Now on question 4/5.
            index = 3
            busy = false
            savedFlash = true
            delay(1500)

            // Show Prev is available for going back.
            finger.moveTo(targets.center(TARGET_PREV))
            delay(900)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        EditorQueueScene(
            index = index,
            queueSize = queueSize,
            busy = busy,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (savedFlash) {
            // A saved move is reported as a snackbar on the real screen.
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = stringResource(R.string.saved),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        finger.Draw()
    }
}

/** The editor scene: the editor with its queue position and Prev/Next. */
@Composable
private fun EditorQueueScene(
    index: Int,
    queueSize: Int,
    busy: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val questionTextRes = when (index) {
        1 -> R.string.demo_editor_queue_question_two
        2 -> R.string.demo_editor_queue_question_three
        else -> R.string.demo_editor_queue_question_four
    }
    val optionARes = when (index) {
        1 -> R.string.demo_editor_queue_q2_opt_a
        2 -> R.string.demo_editor_queue_q3_opt_a
        else -> R.string.demo_editor_queue_q4_opt_a
    }
    val optionBRes = when (index) {
        1 -> R.string.demo_editor_queue_q2_opt_b
        2 -> R.string.demo_editor_queue_q3_opt_b
        else -> R.string.demo_editor_queue_q4_opt_b
    }
    val correctIndex = when (index) {
        1 -> 1 // Mars
        2 -> 2 // 7 continents
        else -> 0 // Pacific
    }
    // The queue is two options wide in this scene: the first row cannot move
    // up, the last cannot move down, and neither can be removed while only two
    // remain.
    val optionTexts = listOf(stringResource(optionARes), stringResource(optionBRes))

    Column(modifier = modifier.background(MaterialTheme.colorScheme.surface)) {
        // Top bar, mirroring the real editor: back, title, position, Prev/Next.
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp).size(22.dp)
                )
                Text(
                    text = stringResource(R.string.edit_question_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = stringResource(R.string.editor_queue_position, index + 1, queueSize),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                QueueNavLabel(
                    textRes = R.string.prev,
                    enabled = index > 0 && !busy,
                    modifier = Modifier.demoTarget(targets, TARGET_PREV)
                )
                QueueNavLabel(
                    textRes = R.string.next,
                    enabled = index < queueSize - 1 && !busy,
                    modifier = Modifier.demoTarget(targets, TARGET_NEXT)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.question),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedFieldBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_QUESTION)
            ) {
                Text(
                    text = stringResource(questionTextRes),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = stringResource(R.string.options),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.tick_the_correct_answer_s),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            EditorOptionRow(
                label = "A",
                text = optionTexts[0],
                checked = correctIndex == 0,
                canMoveUp = false,
                canMoveDown = true
            )
            EditorOptionRow(
                label = "B",
                text = optionTexts[1],
                checked = correctIndex == 1,
                canMoveUp = true,
                canMoveDown = false,
                modifier = Modifier.demoTarget(targets, TARGET_OPTION_B)
            )

            // The real Add option action is always enabled.
            OutlinedButton(onClick = {}) {
                Text(stringResource(R.string.add_option))
            }

            if (busy) {
                // An in-flight move is named on the real screen.
                Text(
                    text = stringResource(R.string.moving_progress),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {},
                    enabled = !busy,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_SAVE),
                    colors = ButtonDefaults.buttonColors()
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.save))
                }
                OutlinedButton(onClick = {}, enabled = !busy) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.delete_question),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** A Prev/Next label styled like the editor's top-bar text buttons. */
@Composable
private fun QueueNavLabel(
    @StringRes textRes: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(horizontal = 10.dp, vertical = 10.dp)
    )
}

/** Outlined box mimicking a read-only/filled text field in the editor. */
@Composable
private fun OutlinedFieldBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        content()
    }
}

/**
 * One option row mirroring the editor: the tick, the option label as a plain
 * text that takes the row width (not a chip), and the row actions. A disabled
 * action is drawn dimmed, as the real editor's are.
 */
@Composable
private fun EditorOptionRow(
    label: String,
    text: String,
    checked: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.padding(top = 2.dp).size(36.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.option_label, label),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = stringResource(R.string.move_option_up_named, label),
                    tint = if (canMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    modifier = Modifier.padding(4.dp).size(16.dp)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = stringResource(R.string.move_option_down_named, label),
                    tint = if (canMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    modifier = Modifier.padding(4.dp).size(16.dp)
                )
                // A row of two options cannot be removed, so the real editor
                // draws no delete action here.
            }
            OutlinedFieldBox(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}