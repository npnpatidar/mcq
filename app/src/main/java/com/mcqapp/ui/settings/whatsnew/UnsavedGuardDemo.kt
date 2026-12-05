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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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

/** The back arrow in the editor top bar. */
private const val TARGET_BACK = "back-button"

/**
 * The unsaved-changes guard in the question editor, played as a scene.
 *
 * When the learner edits a question and taps Back, the editor does not throw the
 * work away. It asks whether to save the changes, discard them, or cancel and keep
 * editing. A save that is still in progress blocks leaving, so an in-flight write is
 * not lost. This scene shows an edited question, taps Back, and brings up the real
 * Save / Discard / Cancel dialog. The final frame leaves the dialog open so the
 * choices stay readable at rest.
 *
 * The dialog uses the same strings the real editor uses
 * ([R.string.unsaved_changes_title], [R.string.unsaved_changes_message],
 * [R.string.save], [R.string.cancel], [R.string.discard]). The finger is theatre and
 * never dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun UnsavedGuardDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showLeaveDialog by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the unsaved-changes dialog is open.
            showLeaveDialog = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the edited question with no dialog.
            showLeaveDialog = false
            finger.hide()
            delay(700)
            // 1. Tap Back to leave the edited question.
            finger.show(targets.center(TARGET_BACK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BACK))
            finger.tap()
            showLeaveDialog = true
            delay(1800)
            // Hold the dialog as the end state, then loop.
            finger.hide()
            delay(800)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // A small editor-like top bar.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .demoTarget(targets, TARGET_BACK),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.edit_question),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // The edited question, so the scene reads as "I changed something".
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                OutlinedTextField(
                    value = stringResource(R.string.demo_unsaved_guard_question_text),
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.demo_unsaved_guard_edited_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showLeaveDialog) {
            // Scrim behind the dialog, as a real dialog would have.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                UnsavedChangesDialogCard()
            }
        }

        finger.Draw()
    }
}

/**
 * The unsaved-changes dialog, mirroring the real editor dialog. It uses the real
 * Save / Discard / Cancel strings and the same button layout (Save as confirm;
 * Cancel and Discard together as dismiss actions).
 */
@Composable
private fun UnsavedChangesDialogCard() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.unsaved_changes_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.unsaved_changes_message),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.discard))
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}
