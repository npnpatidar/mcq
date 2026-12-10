package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The delete icon on the first question row the learner taps. */
private const val TARGET_DELETE = "delete-row"

/** The Delete button in the confirmation dialog. */
private const val TARGET_CONFIRM_DELETE = "confirm-delete"

/** The Undo action on the snackbar after the row is deleted. */
private const val TARGET_UNDO = "undo-action"

/** The option lines of the full row, drawn with their text. */
private val ROW_OPTIONS = listOf(
    R.string.demo_delete_undo_opt_a,
    R.string.demo_delete_undo_opt_b,
    R.string.demo_delete_undo_opt_c,
    R.string.demo_delete_undo_opt_d
)

/** A liquid and a solid are the correct statements. */
private val ROW_CORRECT = listOf(false, true, true, false)

/**
 * The per-row delete flow in Browse, played as a scene. Deleting a question is
 * never one tap: the learner taps the delete icon on the row, confirms in a
 * dialog, the question is removed, and a snackbar offers Undo to bring it back.
 *
 * The scene starts on the main Browse screen (top bar, search row, and a list
 * of questions) so the starting point is the real screen. It then shows the
 * confirm step, the deleted state with the Undo snackbar, and finally taps Undo
 * to restore the row — after which Browse sends its second, "Restored"
 * confirmation message before the ending. The final frame holds the Undo
 * snackbar over the list with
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
    var showRestored by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the row is deleted and the Undo snackbar is
            // visible, so the confirm-then-undo flow is readable at rest.
            showConfirm = false
            deleted = true
            snackbarVisible = true
            showRestored = false
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Browse list with nothing open.
            showConfirm = false
            deleted = false
            snackbarVisible = false
            showRestored = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)
            // 1. Scroll the first row's delete icon into view and move to it.
            scroll.scrollToTarget(targets, TARGET_DELETE)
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
            // Undo restores the row and Browse confirms it with a second
            // success message ("Restored 1 question"), held here ~1.4 s.
            showRestored = true
            delay(1400)
            showRestored = false
            delay(400)
            // Hold the restored list so the ending is clear.
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoBrowseTopBar()
            // The bulk action above the sticky search row, as real Browse
            // keeps it: it covers the whole result set (here the rows left
            // after any deletion).
            Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                MatchInBulkBookmarkActions(
                    total = if (deleted) 1 else 2,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )
            }
            DemoSearchRow()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
            ) {
            if (!deleted) {
                DemoBrowseQuestionCard(
                    index = 1,
                    questionRes = R.string.demo_delete_undo_card_question,
                    explanationRes = R.string.demo_delete_undo_explanation,
                    targets = targets,
                    deleteTargetName = TARGET_DELETE
                )
            }
            // The compact row: its own stem and its own explanation, no option
            // lines and no action row, so the scene stays readable at unity.
            DemoBrowseQuestionCard(
                index = if (deleted) 1 else 2,
                questionRes = R.string.demo_delete_undo_card_question_two,
                explanationRes = R.string.demo_delete_undo_explanation_two,
                targets = targets,
                deleteTargetName = null,
                compact = true
            )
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

        // The restored confirmation shown after Undo brings the row back.
        if (showRestored) {
            RestoredSnackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(8.dp)
            )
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

/**
 * Browse's own search row: the field with its floating label and its trailing
 * clear button, and the filter toggle beside it. A drawn 44 dp box read as the
 * label sitting inside an empty field, which Browse never draws.
 */
@Composable
private fun DemoSearchRow() {
    var typed by remember { mutableStateOf("") }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            label = {
                Text(
                    text = stringResource(R.string.search_text_tags_options),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            trailingIcon = {
                if (typed.isNotEmpty()) {
                    IconButton(onClick = { typed = "" }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    }
                }
            },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(R.string.r2_browse_show_filters),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(6.dp)
        )
    }
}

/**
 * A Browse-style question card. The full card draws what the real question card
 * draws: its category title at the top, the index and the stem, the option lines
 * with their text, the explanation with its lightbulb, and the row's six
 * actions. The compact row keeps the category, the stem and its own
 * explanation, so the scene still fits the stage.
 */
@Composable
private fun DemoBrowseQuestionCard(
    index: Int,
    @StringRes questionRes: Int,
    @StringRes explanationRes: Int,
    targets: DemoTargets,
    deleteTargetName: String?,
    compact: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The category title the real card draws at its top, in tertiary.
            Text(
                text = stringResource(R.string.demo_delete_undo_category),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                )
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!compact) {
                Spacer(Modifier.height(8.dp))
                ROW_OPTIONS.forEachIndexed { position, optionRes ->
                    DemoOptionRow(
                        text = stringResource(optionRes),
                        correct = ROW_CORRECT[position]
                    )
                }
            }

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
                    // Each row shows its own back, as the real card does.
                    text = stringResource(explanationRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!compact) {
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
}

/** One option line: the real option text with its correct/other marker. */
@Composable
private fun DemoOptionRow(text: String, correct: Boolean) {
    // Real Browse colours only the correct glyph; the option text itself
    // stays onSurface at every correctness.
    val glyphColor = if (correct) verdictColors().correctBorder
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.padding(start = 28.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (correct) "✓" else "○",
            color = glyphColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (correct) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(20.dp)
        )
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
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

/** The snackbar-like confirmation Browse sends after Undo restores a row. */
@Composable
private fun RestoredSnackbar(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.extraSmall,
        shadowElevation = 6.dp
    ) {
        Text(
            text = pluralStringResource(R.plurals.browse_bulk_restored, 1, 1),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 16.dp)
        )
    }
}
