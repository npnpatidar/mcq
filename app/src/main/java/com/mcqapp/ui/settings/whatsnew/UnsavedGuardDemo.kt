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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.draw.clip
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
 * The learner is on the main question editor screen and has changed the question.
 * Tapping Back does not throw the work away: the editor asks whether to save the
 * changes, discard them, or cancel and keep editing. A save that is still in
 * progress blocks leaving, so an in-flight write is not lost. This scene starts on
 * the edited editor screen, points to the changed question, taps Back, and brings up
 * the real Save / Discard / Cancel dialog. The final frame leaves the dialog open so
 * the choices stay readable at rest.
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
        // The main question editor screen (full editor look), with an edit already made.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            EditorTopBar(targets = targets)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Category (read-only), like the real editor's dropdown.
                ReadOnlyField(
                    label = stringResource(R.string.demo_unsaved_guard_category_label),
                    value = stringResource(R.string.demo_unsaved_guard_category_value)
                )

                Spacer(Modifier.height(10.dp))
                SectionLabel(textRes = R.string.question)

                Spacer(Modifier.height(4.dp))
                // The edited question text. This is the change that makes the editor dirty.
                OutlinedTextField(
                    value = stringResource(R.string.demo_unsaved_guard_question_text),
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_QUESTION),
                    minLines = 2,
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.demo_unsaved_guard_edited_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(Modifier.height(10.dp))
                SectionLabel(textRes = R.string.preview)
                Spacer(Modifier.height(4.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Text(
                        text = stringResource(R.string.demo_unsaved_guard_question_text),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))
                SectionLabel(textRes = R.string.r2_editor_card_type)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    textRes = R.string.demo_unsaved_guard_option_a,
                    checked = true
                )
                Spacer(Modifier.height(6.dp))
                OptionRow(
                    textRes = R.string.demo_unsaved_guard_option_b,
                    checked = false
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_option))
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReadOnlyField(
                        label = stringResource(R.string.difficulty),
                        value = stringResource(R.string.demo_unsaved_guard_difficulty_value),
                        modifier = Modifier.weight(1f)
                    )
                    ReadOnlyField(
                        label = stringResource(R.string.marks_default_1),
                        value = "1",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.save))
                    }
                    OutlinedButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.delete_question))
                    }
                }
                Spacer(Modifier.height(8.dp))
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

/** A compact read-only field that looks like the editor's dropdown/text fields. */
@Composable
private fun ReadOnlyField(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        singleLine = true,
        label = { Text(label) },
        trailingIcon = {
            Icon(
                imageVector = Icons.Filled.ArrowDropDown,
                contentDescription = null
            )
        },
        modifier = modifier.fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodySmall
    )
}

/** One option row, mirroring the editor: correct-answer tick, text, and move/delete icons. */
@Composable
private fun OptionRow(@StringRes textRes: Int, checked: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 2.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowUp,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.Filled.Delete,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The unsaved-changes dialog, mirroring the real editor dialog. It uses the real
 * Save / Discard / Cancel strings and the same button layout (Save as confirm;
 * Cancel and Discard together as dismiss actions).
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
