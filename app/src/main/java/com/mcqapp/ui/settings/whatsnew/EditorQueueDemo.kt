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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
 * The editor queue navigation, played as a full editor scene.
 *
 * When a question is opened from a list (Browse or search), the editor keeps
 * that queue: the top bar shows the position (for example 2 of 5) and Prev/Next
 * buttons. Tapping Next saves the current edit and moves to the next question,
 * so a learner can fix several questions in a row without going back to the
 * list. The scene opens on the main editor screen with queue context, shows
 * the question being edited, taps Next to save and move to the next queued
 * question, then moves again to show the flow continuing.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light and
 * dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun EditorQueueDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // 0-based index in the demo queue (2 of 5 -> index 1, ..., 4 of 5 -> index 3).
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

            // Next saves, then the editor moves to question 3 of 5.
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

            // Now on question 4 of 5.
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
            savedFlash = savedFlash,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/** The editor scene: a full editor screen with queue position/Prev/Next. */
@Composable
private fun EditorQueueScene(
    index: Int,
    queueSize: Int,
    busy: Boolean,
    savedFlash: Boolean,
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
    val optionCRes = when (index) {
        1 -> R.string.demo_editor_queue_q2_opt_c
        2 -> R.string.demo_editor_queue_q3_opt_c
        else -> R.string.demo_editor_queue_q4_opt_c
    }
    val optionDRes = when (index) {
        1 -> R.string.demo_editor_queue_q2_opt_d
        2 -> R.string.demo_editor_queue_q3_opt_d
        else -> R.string.demo_editor_queue_q4_opt_d
    }
    val correctIndex = when (index) {
        1 -> 1 // Mars
        2 -> 2 // 7 continents
        else -> 0 // Pacific
    }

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
                    contentDescription = null,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Category (dropdown look) - gives the real editor context.
            FakeDropdownField(
                label = stringResource(R.string.category),
                value = stringResource(R.string.demo_editor_queue_paper_name)
            )
            FakeDropdownField(
                label = stringResource(R.string.passage),
                value = stringResource(R.string.no_passage)
            )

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

            Spacer(Modifier.height(2.dp))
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
                text = stringResource(optionARes),
                checked = correctIndex == 0,
                canMoveUp = false,
                canMoveDown = true
            )
            EditorOptionRow(
                label = "B",
                text = stringResource(optionBRes),
                checked = correctIndex == 1,
                canMoveUp = true,
                canMoveDown = true,
                modifier = Modifier.demoTarget(targets, TARGET_OPTION_B)
            )
            EditorOptionRow(
                label = "C",
                text = stringResource(optionCRes),
                checked = correctIndex == 2,
                canMoveUp = true,
                canMoveDown = true
            )
            EditorOptionRow(
                label = "D",
                text = stringResource(optionDRes),
                checked = correctIndex == 3,
                canMoveUp = true,
                canMoveDown = false
            )

            OutlinedButton(onClick = {}, enabled = false) {
                Text(stringResource(R.string.add_option))
            }

            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FakeDropdownField(
                    label = stringResource(R.string.difficulty),
                    value = "Medium",
                    modifier = Modifier.weight(1f)
                )
                FakeDropdownField(
                    label = stringResource(R.string.marks_default_1),
                    value = "1",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(R.string.explanation),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            OutlinedFieldBox(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.demo_editor_queue_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (busy) {
                Text(
                    text = stringResource(R.string.moving_progress),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (savedFlash) {
                Text(
                    text = stringResource(R.string.saved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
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
            Spacer(Modifier.height(8.dp))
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

/** A compact dropdown-like field (label + value + trailing arrow). */
@Composable
private fun FakeDropdownField(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(4.dp)
                )
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** One option row mirroring the editor: checkbox, text, and row controls. */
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
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = null,
                    tint = if (canMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    modifier = Modifier.padding(4.dp).size(16.dp)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = null,
                    tint = if (canMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    modifier = Modifier.padding(4.dp).size(16.dp)
                )
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(4.dp).size(16.dp)
                )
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
