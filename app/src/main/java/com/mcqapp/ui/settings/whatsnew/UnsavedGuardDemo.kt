package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
/** The edited question field, so the finger can point out the change. */
private const val TARGET_QUESTION = "question-field"
/** The unsaved-changes dialog, so the finger can point to the choices. */
private const val TARGET_DIALOG = "dialog-card"

/**
 * The unsaved-changes guard in the question editor, played as a scene.
 *
 * The learner is on the main question editor screen and has changed the
 * question. No answer is marked correct in this form, but that does not block
 * Save: the real save gate needs a filled question and filled options, not a
 * tick, so Save stays enabled and the dialog offers it. Tapping Back does not
 * throw the work away: the editor asks whether to save the changes, discard
 * them, or cancel and keep editing. This scene starts on the edited editor
 * screen, points to the changed question, taps Back, and brings up the real
 * Save / Discard / Cancel dialog. The final frame leaves the dialog open so
 * the choices stay readable at rest. The editor body is trimmed to the parts
 * shown and scrolls in its own viewport, as the real form scrolls.
 *
 * The dialog uses the same strings the real editor uses
 * ([R.string.unsaved_changes_title], [R.string.unsaved_changes_message],
 * [R.string.save], [R.string.cancel], [R.string.discard]). The finger is
 * theatre and never dispatches a touch; the script drives the scene's state.
 */
@Composable
internal fun UnsavedGuardDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scroll = remember { DemoScroll() }
    var showLeaveDialog by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the unsaved-changes dialog is open over the editor.
            showLeaveDialog = true
            finger.hide()
        },
        script = {
            // Reset: editor visible, edit already made, no dialog.
            showLeaveDialog = false
            finger.hide()
            delay(900)
            // 1. Point to the edited question so the change is noticed.
            finger.show(targets.center(TARGET_QUESTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_QUESTION))
            delay(800)
            // 2. Move up to the Back button to leave the editor.
            finger.moveTo(targets.center(TARGET_BACK))
            delay(350)
            // 3. Tap Back.
            finger.tap()
            // 4. The unsaved-changes guard appears instead of leaving.
            showLeaveDialog = true
            delay(1400)
            // 5. Drift to the dialog so the three choices are noticed.
            finger.moveTo(targets.center(TARGET_DIALOG))
            delay(900)
            // Hold the dialog open as the end state, then loop.
            finger.hide()
            delay(1000)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The main question editor screen (the editor's key sections), with an
        // edit already made.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            EditorTopBar(targets = targets)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                SectionLabel(textRes = R.string.question)
                Spacer(Modifier.height(4.dp))
                // The question is a block list, like the real editor: a
                // Block 1 (Text) header, then the edited field labelled
                // "Text". The edit makes the editor dirty; the finger points
                // at it, because the real form carries no extra hint.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.demo_unsaved_guard_block_label, 1, stringResource(R.string.demo_unsaved_guard_text)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowUpward,
                        contentDescription = stringResource(R.string.demo_unsaved_guard_move_block_up, 1),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        modifier = Modifier.padding(6.dp).size(18.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDownward,
                        contentDescription = stringResource(R.string.demo_unsaved_guard_move_block_down, 1),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        modifier = Modifier.padding(6.dp).size(18.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = stringResource(R.string.demo_unsaved_guard_remove_block, 1),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(6.dp).size(18.dp)
                    )
                }
                OutlinedTextField(
                    value = stringResource(R.string.demo_unsaved_guard_question_text),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.demo_unsaved_guard_text)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_QUESTION),
                    minLines = 2,
                    textStyle = MaterialTheme.typography.bodyMedium
                )

                Spacer(Modifier.height(12.dp))
                SectionLabel(textRes = R.string.r2_editor_card_type)
                Spacer(Modifier.height(4.dp))
                // A FlowRow, as the real picker is: at a large text size the
                // two labels no longer fit side by side and a Row would clip.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        label = { Text(stringResource(R.string.r2_editor_card_type_multiple_choice)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {},
                        label = { Text(stringResource(R.string.r2_editor_card_type_flashcard)) }
                    )
                }

                Spacer(Modifier.height(12.dp))
                SectionLabel(textRes = R.string.options)
                Text(
                    text = stringResource(R.string.tick_the_correct_answer_s),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                OptionRow(
                    label = "A",
                    textRes = R.string.demo_unsaved_guard_option_a,
                    checked = false,
                    canMoveUp = false,
                    canMoveDown = true
                )
                Spacer(Modifier.height(6.dp))
                OptionRow(
                    label = "B",
                    textRes = R.string.demo_unsaved_guard_option_b,
                    checked = false,
                    canMoveUp = true,
                    canMoveDown = false
                )
                // No answer is ticked, so the real editor shows its warning
                // line — but a tick is not part of the save gate: this form
                // has a filled question and filled options, so it can save.
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.no_correct_answer_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {},
                        // Enabled: both options are filled, and a correct tick
                        // is not required to save (EditorViewModel.canSave).
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.save))
                    }
                    OutlinedButton(onClick = {}) {
                        // The real delete action is an icon; the string is only
                        // its accessible name.
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_question),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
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
                UnsavedChangesDialogCard(
                    modifier = Modifier.demoTarget(targets, TARGET_DIALOG)
                )
            }
        }

        finger.Draw()
    }
}

/** The editor top bar: Back, title, queue position and Prev/Next, like the real screen. */
@Composable
private fun EditorTopBar(targets: DemoTargets) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 4.dp, vertical = 2.dp),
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
            text = stringResource(R.string.edit_question_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.editor_queue_position, 1, 3),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = {}, enabled = false) {
            Text(stringResource(R.string.prev))
        }
        TextButton(onClick = {}) {
            Text(stringResource(R.string.next))
        }
    }
}

/** A small bold section label, matching the editor's section headings. */
@Composable
private fun SectionLabel(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold
    )
}

/**
 * One option row, mirroring the real OptionEditorRow: a header row (the
 * correct-answer tick, the "Option A/B" label and the move actions), then the
 * option's own block list — a full-width field labelled "Text" below the
 * header. The real editor disables the first row's move-up and the last row's
 * move-down, so a disabled action is drawn dimmed.
 */
@Composable
private fun OptionRow(
    label: String,
    @StringRes textRes: Int,
    checked: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Text(
                text = stringResource(R.string.option_label, label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = stringResource(R.string.move_option_up_named, label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (canMoveUp) 1f else 0.38f
                ),
                modifier = Modifier.padding(6.dp).size(20.dp)
            )
            Icon(
                imageVector = Icons.Default.ArrowDownward,
                contentDescription = stringResource(R.string.move_option_down_named, label),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (canMoveDown) 1f else 0.38f
                ),
                modifier = Modifier.padding(6.dp).size(20.dp)
            )
            // A row of two options cannot be removed, so the real editor draws
            // no delete action for it.
        }
        OutlinedTextField(
            value = stringResource(textRes),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.demo_unsaved_guard_text)) },
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodySmall
        )
    }
}

/**
 * The unsaved-changes dialog, mirroring the real editor dialog. It uses the
 * real Save / Discard / Cancel strings and the same button layout (Save as
 * confirm; Cancel and Discard together as dismiss actions). This form can be
 * saved — the options are filled and no tick is required — so the dialog
 * shows only its message and an enabled Save, with no invalid-draft line.
 */
@Composable
private fun UnsavedChangesDialogCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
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