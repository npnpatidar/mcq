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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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

/** The move-to-position action on the question row the learner taps. */
private const val TARGET_MOVE_TO_POSITION = "move-to-position"

/** The Apply button in the move-to-position dialog. */
private const val TARGET_CONFIRM_MOVE = "confirm-move"

/** A small row model for the demo: a stable id, a position label, and text. */
private data class MoveDemoRow(val id: String, val labelRes: Int)

/** The starting order: question 3 is last, so moving it to position 1 is visible. */
private val START_ORDER = listOf(
    MoveDemoRow("q1", R.string.demo_move_position_q1),
    MoveDemoRow("q2", R.string.demo_move_position_q2),
    MoveDemoRow("q3", R.string.demo_move_position_q3)
)

/** The order after moving question 3 to position 1. */
private val MOVED_ORDER = listOf(
    MoveDemoRow("q3", R.string.demo_move_position_q3),
    MoveDemoRow("q1", R.string.demo_move_position_q1),
    MoveDemoRow("q2", R.string.demo_move_position_q2)
)

/**
 * Move a question to an exact position in Browse, played as a scene. In a
 * passage group (sample "The Water Cycle", passage-1) the learner taps the
 * move-to-position action on a question, enters a reachable position in the
 * dialog, and confirms. The question moves to that position; the reachable range
 * keeps the move inside the group. The passage header's own up/down arrows
 * reorder the whole passage block (shown on the header for context).
 *
 * The scene shows the real dialog (title, reachable range, position field,
 * Apply/Cancel) and ends with the question at its moved position. The final
 * frame holds the reordered list so the outcome is readable at rest. The finger
 * is theatre and never dispatches a touch; the script drives the scene's own
 * state.
 */
@Composable
internal fun MovePositionDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var rows by remember { mutableStateOf(START_ORDER) }
    var showDialog by remember { mutableStateOf(false) }
    var positionText by remember { mutableStateOf("1") }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the move is done, so the list shows the
            // question at its new position and the dialog is closed.
            rows = MOVED_ORDER
            showDialog = false
            positionText = "1"
            finger.hide()
        },
        script = {
            // Reset so every pass starts at the original order.
            rows = START_ORDER
            showDialog = false
            positionText = "1"
            finger.hide()
            delay(700)
            // 1. Tap move-to-position on the last question (position 3).
            finger.show(targets.center(TARGET_MOVE_TO_POSITION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MOVE_TO_POSITION))
            finger.tap()
            showDialog = true
            positionText = "1"
            delay(1400)
            // 2. Confirm the move to position 1.
            finger.moveTo(targets.center(TARGET_CONFIRM_MOVE))
            finger.tap()
            showDialog = false
            rows = MOVED_ORDER
            delay(1400)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            PassageHeader()
            rows.forEachIndexed { index, row ->
                QuestionRow(
                    position = index + 1,
                    textRes = row.labelRes,
                    // The action target sits on the row that starts last (q3),
                    // so the finger always taps the question being moved.
                    targets = if (row.id == "q3") targets else null
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }

        if (showDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                MoveToPositionDialog(
                    targets = targets,
                    positionText = positionText,
                    onPositionChange = { positionText = it }
                )
            }
        }

        finger.Draw()
    }
}

/** A passage header, mirroring Browse's passage block header with reorder arrows. */
@Composable
private fun PassageHeader() {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.demo_move_position_passage_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Passage header reorder arrows (context): the whole block moves as a
            // unit. Shown but not interactive in this demo.
            IconButton(onClick = {}, enabled = false, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.move_passage_up)
                )
            }
            IconButton(onClick = {}, enabled = false, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.move_passage_down)
                )
            }
        }
    }
}

/** A simplified Browse question row with its position and a move-to-position action. */
@Composable
private fun QuestionRow(position: Int, textRes: Int, targets: DemoTargets?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = position.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(20.dp)
            )
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            // The real move-to-position affordance (same icon/content description
            // as Browse's row action).
            val iconModifier = if (targets != null) {
                Modifier.demoTarget(targets, TARGET_MOVE_TO_POSITION)
            } else {
                Modifier
            }
            Box(modifier = iconModifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.browse_move_to_position),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The move-to-position dialog, mirroring Browse's real dialog. */
@Composable
private fun MoveToPositionDialog(
    targets: DemoTargets,
    positionText: String,
    onPositionChange: (String) -> Unit
) {
    val rangeText = stringResource(R.string.browse_position_reachable_range, 1, 3)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.browse_move_to_position_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = rangeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = positionText,
                onValueChange = onPositionChange,
                label = { Text(rangeText) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM_MOVE)
                ) {
                    Text(stringResource(R.string.apply))
                }
            }
        }
    }
}
