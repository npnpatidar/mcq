package com.mcqapp.ui.study

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.data.repository.SuspendedCard

/** The list's own ceiling: several rows fit, and the dialog keeps its shape. */
private val LIST_MAX_HEIGHT = 280.dp

/**
 * The name the delete confirmation uses. `card.text` is the whole flattened
 * stem, and the confirmation's text slot does not scroll, so cap it the way
 * the question editor does — otherwise a long stem pushes "This cannot be
 * undone." out of sight. The ellipsis says the quoted stem was cut.
 */
private fun confirmName(text: String): String {
    val trimmed = text.trim()
    return if (trimmed.length > 80) trimmed.take(80) + "…" else trimmed
}

/**
 * The name a row's TalkBack descriptions use. One row is described four times
 * (state, restore, delete), so this one is capped shorter than the confirm
 * body and marked with an ellipsis when it was cut.
 */
private fun spokenName(text: String): String {
    val trimmed = text.trim()
    return if (trimmed.length > 40) trimmed.take(40) + "…" else trimmed
}

/**
 * The route back for hidden cards. Browse and the card editor are owned by
 * another work stream, so this small dialog lives in Study and is opened from
 * its card menu; a suspended card can never reach the pull, so without a route
 * like this one it would be unrecoverable from the UI.
 *
 * A buried card is listed too — marked with its own icon — so hiding a card
 * for the day never strands it with no way back before the boundary.
 *
 * The list is bounded: a paper can hide a lot of cards, and the old list had
 * no height cap at all, so the dialog grew with the paper out to the window's
 * edge. [LIST_MAX_HEIGHT] keeps it a dialog on a small screen.
 */
@Composable
internal fun SuspendedCardsDialog(
    cards: List<SuspendedCard>,
    onUnsuspend: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
    /** A failed card action, rendered inside the dialog where the learner can see it. */
    errorMessage: String? = null
) {
    // The card waiting for a delete confirmation, or null while no
    // confirmation is open. The confirmation belongs to this dialog, so it is
    // local state rather than something the screen behind it has to carry.
    var pendingDelete by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        // While the confirmation is up, only the confirmation may close: the
        // list stays put underneath it.
        onDismissRequest = { if (pendingDelete == null) onDismiss() },
        title = { Text(stringResource(R.string.suspend_dialog_title)) },
        text = {
            Column {
                // The modal covers the screen's grade/action error line, so a
                // failed delete has to say so in here or it reads as a tap that
                // did nothing.
                errorMessage?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .testTag("study-suspended-error")
                    )
                }
                if (cards.isEmpty()) {
                    Text(stringResource(R.string.suspend_dialog_empty))
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .heightIn(max = LIST_MAX_HEIGHT)
                            .testTag("study-suspended-list")
                    ) {
                        items(cards, key = { it.questionId }) { card ->
                            SuspendedRow(
                                card = card,
                                onUnsuspend = onUnsuspend,
                                onDelete = { pendingDelete = card.questionId }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )

    // A delete takes the question, its schedule and its review history with
    // it, so it asks first: the card itself is still the learner's until the
    // confirmation is accepted. The confirmation reuses the app's one
    // delete-question copy so it warns about everything that goes with it.
    pendingDelete?.let { questionId ->
        val card = cards.firstOrNull { it.questionId == questionId }
        val questionName = confirmName(card?.text.orEmpty()).takeIf { it.isNotBlank() }
            ?: stringResource(R.string.delete_question_fallback_name)
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.delete_question_title)) },
            text = { Text(stringResource(R.string.delete_question_confirm, questionName)) },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(questionId)
                    }
                ) {
                    Text(
                        stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        )
    }
}

/**
 * One hidden card: its text, a small status mark, and the two actions the
 * learner has here — put it back, or delete it for good. The status is an
 * icon rather than a repeated word: the list can be long, and spelling out
 * "Suspended" on every row was the noise this dialog was opened to remove.
 *
 * Every action and mark names its card in its description. TalkBack reads a
 * list row by row, and rows that all say the same thing leave the learner
 * unable to tell which one they are on.
 */
@Composable
private fun SuspendedRow(
    card: SuspendedCard,
    onUnsuspend: (String) -> Unit,
    onDelete: () -> Unit
) {
    // A blank stem still needs a name, so the row falls back to the app's
    // existing blank-text copy for what it shows, and to the existing
    // "this question" fallback for what its actions and state are called.
    val questionName = spokenName(card.text).takeIf { it.isNotBlank() }
        ?: stringResource(R.string.delete_question_fallback_name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            card.text.ifBlank { stringResource(R.string.r2_browse_blank_text) },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 2.dp)
                .testTag("study-suspended-row-" + card.questionId)
        )
        // The status mark: suspended is an eye with a slash, not a pause
        // glyph — next to the PlayArrow that puts the card back, a pause mark
        // read as half of a pause/play pair. Buried keeps the clock. Both name
        // the card, so TalkBack says which card is in which state.
        Icon(
            imageVector = if (card.suspended) Icons.Filled.VisibilityOff
            else Icons.Filled.Schedule,
            contentDescription = stringResource(
                if (card.suspended) R.string.suspend_status_suspended
                else R.string.suspend_status_buried,
                questionName
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 2.dp, end = 8.dp)
                .size(18.dp)
        )
        // These 40 dp boxes are a deliberate owner-requested density trade.
        // Dropping the 48 dp *layout* reservation is what evens the row's
        // glyph gaps and gives the question text 8 dp back; the system still
        // expands the hit region to about 48 dp. Do not "fix" them back.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
            IconButton(
                onClick = { onUnsuspend(card.questionId) },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("study-suspended-unsuspend-" + card.questionId)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        R.string.suspend_dialog_unsuspend,
                        questionName
                    ),
                    modifier = Modifier.size(24.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("study-suspended-delete-" + card.questionId)
            ) {
                // Untinted, like Browse's row delete; only the confirmation's
                // Delete is error-coloured.
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.suspend_row_delete, questionName),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
