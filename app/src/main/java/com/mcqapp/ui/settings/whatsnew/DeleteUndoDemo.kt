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
import androidx.compose.material.icons.filled.Delete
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
import kotlinx.coroutines.delay

/** The delete icon on the question row the learner taps first. */
private const val TARGET_DELETE = "delete-row"

/** The Delete button in the confirmation dialog. */
private const val TARGET_CONFIRM_DELETE = "confirm-delete"

/** The Undo action on the snackbar after the row is deleted. */
private const val TARGET_UNDO = "undo-action"

/**
 * The per-row delete flow in Browse, played as a scene. Deleting a question is
 * never one tap: the learner taps the delete icon on the row, confirms in a
 * dialog, the question is removed, and a snackbar offers Undo to bring it back.
 *
 * The scene follows that real path. It shows the confirm step, then the deleted
 * state with the Undo snackbar, and then taps Undo to restore the row. The
 * final frame holds the Undo snackbar over the deleted row, so a parked stage
 * still shows both the confirmation result and the way back. The finger is
 * theatre and never dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun DeleteUndoDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showConfirm by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    var snackbarVisible by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the row is deleted and the Undo snackbar is
            // visible, so the confirm-then-undo flow is readable at rest.
            showConfirm = false
            deleted = true
            snackbarVisible = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts with the row present and nothing open.
            showConfirm = false
            deleted = false
            snackbarVisible = false
            finger.hide()
            delay(700)
            // 1. Tap the delete icon on the row. Deleting is never one tap.
            finger.show(targets.center(TARGET_DELETE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_DELETE))
            finger.tap()
            showConfirm = true
            delay(1200)
            // 2. Confirm the delete in the dialog.
            finger.moveTo(targets.center(TARGET_CONFIRM_DELETE))
            finger.tap()
            showConfirm = false
            deleted = true
            snackbarVisible = true
            delay(1400)
            // 3. Tap Undo to bring the question back.
            finger.moveTo(targets.center(TARGET_UNDO))
            finger.tap()
            deleted = false
            snackbarVisible = false
            delay(1200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                text = stringResource(R.string.demo_delete_undo_paper_title),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
            if (!deleted) {
                QuestionRow(targets = targets)
            } else {
                // The row is gone after delete; keep the space calm and empty.
                Spacer(modifier = Modifier.weight(1f))
            }
        }

        // The confirmation dialog. Drawn inside the scene (not a real window)
        // so it stays clipped to the demo stage.
        if (showConfirm) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                ConfirmDeleteDialog(targets = targets)
            }
        }

        // The Undo snackbar shown after the row is deleted.
        if (snackbarVisible) {
            UndoSnackbar(
                targets = targets,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
            )
        }

        finger.Draw()
    }
}

/** A simplified Browse question row with a delete icon, the tap target. */
@Composable
private fun QuestionRow(targets: DemoTargets) {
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
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = stringResource(R.string.demo_delete_undo_card_question),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .demoTarget(targets, TARGET_DELETE),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The delete confirmation dialog, mirroring Browse's real confirm step. */
@Composable
private fun ConfirmDeleteDialog(targets: DemoTargets) {
    val deleteCount = 1
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                text = pluralStringResource(R.plurals.delete_n_questions, deleteCount, deleteCount),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.browse_delete_with_undo, deleteCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM_DELETE)
                ) {
                    Text(stringResource(R.string.delete))
                }
            }
        }
    }
}

/** A snackbar-like bar with the deleted message and an Undo action. */
@Composable
private fun UndoSnackbar(targets: DemoTargets, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.small,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.browse_single_deleted),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_UNDO)
            ) {
                Text(
                    text = stringResource(R.string.undo),
                    color = MaterialTheme.colorScheme.inversePrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
