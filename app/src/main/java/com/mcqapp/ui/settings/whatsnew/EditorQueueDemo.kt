package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

/** The Next button in the editor top bar. */
private const val TARGET_NEXT = "next"

/**
 * The editor queue navigation, played as a small scene.
 *
 * When a question is opened from a list (Browse or search), the editor keeps
 * that queue: the top bar shows the position (for example 2 of 5) and Prev/Next
 * buttons. Tapping Next saves the current edit and moves to the next question,
 * so a learner can fix several questions in a row without going back to the
 * list. The scene shows this: the editor is on question 2 of 5, the finger taps
 * Next, and the editor moves to question 3 of 5.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light and
 * dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun EditorQueueDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // 0-based index in the demo queue (2 of 5 -> index 1, 3 of 5 -> index 2).
    var index by remember { mutableIntStateOf(1) }
    val queueSize = 5

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: moved to the next question in the queue.
            index = 2
            finger.hide()
        },
        script = {
            // Reset to the starting question so every pass begins the same way.
            index = 1
            finger.hide()
            delay(900)
            // Tap Next to move to the next question in the queue.
            finger.show(targets.center(TARGET_NEXT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_NEXT))
            finger.tap()
            index = 2
            delay(2200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        EditorQueueScene(
            index = index,
            queueSize = queueSize,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/** The editor scene: top bar with queue position/Prev/Next and the question. */
@Composable
private fun EditorQueueScene(
    index: Int,
    queueSize: Int,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val questionTextRes = if (index == 1) {
        R.string.demo_editor_queue_question_two
    } else {
        R.string.demo_editor_queue_question_three
    }
    val optionARes = if (index == 1) R.string.demo_editor_queue_q2_opt_a else R.string.demo_editor_queue_q3_opt_a
    val optionBRes = if (index == 1) R.string.demo_editor_queue_q2_opt_b else R.string.demo_editor_queue_q3_opt_b
    val optionCRes = if (index == 1) R.string.demo_editor_queue_q2_opt_c else R.string.demo_editor_queue_q3_opt_c
    val optionDRes = if (index == 1) R.string.demo_editor_queue_q2_opt_d else R.string.demo_editor_queue_q3_opt_d

    Column(
        modifier = modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Top bar, mirroring the real editor: back, title, position, Prev/Next.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.edit_question_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.editor_queue_position, index + 1, queueSize),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            QueueNavLabel(text = stringResource(R.string.prev), enabled = index > 0)
            QueueNavLabel(
                text = stringResource(R.string.next),
                enabled = index < queueSize - 1,
                modifier = Modifier.demoTarget(targets, TARGET_NEXT)
            )
        }

        Text(
            text = stringResource(R.string.demo_editor_queue_paper_name),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // The question being edited (simplified editor card).
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_editor_queue_question_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(questionTextRes),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(10.dp))
                EditorOptionRow(label = "A", text = stringResource(optionARes))
                Spacer(Modifier.height(4.dp))
                EditorOptionRow(label = "B", text = stringResource(optionBRes))
                Spacer(Modifier.height(4.dp))
                EditorOptionRow(label = "C", text = stringResource(optionCRes))
                Spacer(Modifier.height(4.dp))
                EditorOptionRow(label = "D", text = stringResource(optionDRes))
            }
        }
    }
}

/** A Prev/Next label styled like the editor's text buttons. */
@Composable
private fun QueueNavLabel(
    text: String,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val color = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp)
    )
}

/** One option row in the simplified editor. */
@Composable
private fun EditorOptionRow(label: String, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            shape = RoundedCornerShape(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
