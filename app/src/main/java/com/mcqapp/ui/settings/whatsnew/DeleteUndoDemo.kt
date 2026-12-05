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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The delete icon on the first question row the learner taps. */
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
 * The scene starts on the main Browse screen (top bar, search row, and a list
 * of questions) so the starting point is the real screen. It then shows the
 * confirm step, the deleted state with the Undo snackbar, and finally taps Undo
 * to restore the row. The final frame holds the Undo snackbar over the list with
 * the row removed, so a parked stage still shows both the result and the way
 * back. The finger is theatre and never dispatches a touch; the script drives
 * the scene's own state.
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
            // Reset so every pass starts on the main Browse list with nothing open.
            showConfirm = false
            deleted = false
            snackbarVisible = false
            finger.hide()
            delay(900)
            // 1. Move to the delete icon on the first question row.
            finger.show(targets.center(TARGET_DELETE) + Offset(0f, 160f))
            delay(200)
            finger.moveTo(targets.center(TARGET_DELETE))
            delay(150)
            // 2. Tap delete — a confirmation dialog appears (never one tap).
            finger.tap()
            showConfirm = true
            delay(1200)
            // 3. Move to Delete in the dialog and confirm.
            finger.moveTo(targets.center(TARGET_CONFIRM_DELETE))
            delay(150)
            finger.tap()
            showConfirm = false
            deleted = true
            snackbarVisible = true
            delay(1400)
            // 4. The question is gone; tap Undo on the snackbar to bring it back.
            finger.moveTo(targets.center(TARGET_UNDO))
            delay(150)
            finger.tap()
            deleted = false
            snackbarVisible = false
            delay(1400)
            // Hold the restored list so the ending is clear.
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoBrowseTopBar()
            DemoSearchRow()
            if (!deleted) {
                DemoBrowseQuestionCard(
                    index = 1,
                    questionRes = R.string.demo_delete_undo_card_question,
                    targets = targets,
                    deleteTargetName = TARGET_DELETE
                )
            }
            DemoBrowseQuestionCard(
                index = if (deleted) 1 else 2,
                questionRes = R.string.demo_delete_undo_card_question_two,
                targets = targets,
                deleteTargetName = null
            )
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

/** Top bar mirroring Browse's normal (non-selection) mode. */
@Composable
private fun DemoBrowseTopBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(10.dp)
        )
        Text(
            text = stringResource(R.string.demo_delete_undo_paper_title),
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // Icon-only in Browse's normal top bar (no visible labels at 320 dp);
        // the strings stay as the icons' content descriptions for TalkBack.
        Icon(
            Icons.Default.Add,
            contentDescription = stringResource(R.string.add_question),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Icon(
            Icons.Default.CopyAll,
            contentDescription = stringResource(R.string.duplicates_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Icon(
            Icons.Default.Checklist,
            contentDescription = stringResource(R.string.select),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
    }
}

/** A small stand-in for Browse's search row, giving the normal-list context. */
@Composable
private fun DemoSearchRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shape = RoundedCornerShape(6.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(shape)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), shape)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.search_text_tags_options),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(R.string.r2_browse_show_filters),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(6.dp)
        )
    }
}

/** A Browse-style question card with the action row, like a real list row. */
@Composable
private fun DemoBrowseQuestionCard(
    index: Int,
    @StringRes questionRes: Int,
    targets: DemoTargets,
    deleteTargetName: String?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                )
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))
            DemoOptionRow(label = "A", correct = false)
            DemoOptionRow(label = "B", correct = true)
            DemoOptionRow(label = "C", correct = true)
            DemoOptionRow(label = "D", correct = false)

            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Default.Lightbulb,
                    contentDescription = stringResource(R.string.explanation),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.demo_delete_undo_explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.KeyboardArrowUp,
                    contentDescription = stringResource(R.string.move_up),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(6.dp).size(20.dp)
                )
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.move_down),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(6.dp).size(20.dp)
                )
                Icon(
                    Icons.Default.Edit,
                    contentDescription = stringResource(R.string.edit_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(6.dp).size(20.dp)
                )
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.browse_move_to_position),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(6.dp).size(20.dp)
                )
                Icon(
                    Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.browse_add_bookmark),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(6.dp).size(20.dp)
                )
                val deleteModifier = if (deleteTargetName != null) {
                    Modifier
                        .padding(6.dp)
                        .size(20.dp)
                        .demoTarget(targets, TARGET_DELETE)
                } else {
                    Modifier.padding(6.dp).size(20.dp)
                }
                Icon(
                    Icons.Default.Delete,
                    contentDescription = stringResource(R.string.delete_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = deleteModifier
                )
            }
        }
    }
}

/** One option line with a correct/incorrect marker, like Browse shows. */
@Composable
private fun DemoOptionRow(label: String, correct: Boolean) {
    val color = if (correct) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.padding(start = 28.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (correct) "✓" else "○",
            color = color,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (correct) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(20.dp)
        )
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.bodySmall
        )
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
        shape = MaterialTheme.shapes.extraSmall,
        shadowElevation = 6.dp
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
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_UNDO)
            ) {
                Text(
                    text = stringResource(R.string.undo),
                    color = MaterialTheme.colorScheme.inversePrimary
                )
            }
        }
    }
}
