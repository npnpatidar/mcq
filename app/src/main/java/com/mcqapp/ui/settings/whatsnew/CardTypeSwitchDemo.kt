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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

/** The question row on the Browse list that the learner opens. */
private const val TARGET_ROW = "question-row"

/** The Flashcard type chip the learner taps to switch the card type. */
private const val TARGET_FLASHCARD = "flashcard-chip"

/** The Switch confirm button in the confirmation dialog. */
private const val TARGET_CONFIRM = "confirm-switch"

/**
 * The card-type switch (MCQ to flashcard) confirm, played as a scene.
 *
 * The learner starts on the paper's Browse list, opens a multiple-choice
 * question in the editor, and switches its type to Flashcard. Switching a
 * multiple-choice question that already has typed options to a flashcard would
 * clear those options, so the editor asks first. Confirming switches the type;
 * the options are removed and the back becomes the card's answer.
 *
 * The scene shows that whole flow in context: the Browse list, the editor with
 * its card-type picker and its first option row, the confirmation dialog, and
 * the switched flashcard state. The final frame holds the switched editor state
 * so the outcome is readable at rest. It uses the real editor and Browse strings
 * where the real screens use them, drawn with the app's theme tokens so it reads
 * in light and dark, at every text size and in both languages. The stage it sits
 * in clears the semantics and carries the written description instead, because an
 * animation cannot be read.
 */
@Composable
internal fun CardTypeSwitchDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showEditor by remember { mutableStateOf(false) }
    var isFlashcard by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    val browseScroll = remember { DemoScroll() }
    val editorScroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the editor is open and the question has been
            // switched to a flashcard, so the outcome (options gone, back shown)
            // is readable at rest.
            showEditor = true
            isFlashcard = true
            showDialog = false
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the Browse list.
            showEditor = false
            isFlashcard = false
            showDialog = false
            browseScroll.state.animateScrollTo(0)
            editorScroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)
            // 1. On the Browse list, tap the question to open it in the editor.
            finger.show(targets.center(TARGET_ROW) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_ROW))
            finger.tap()
            delay(200)
            showEditor = true
            finger.hide()
            delay(1000)
            // 2. In the editor, tap the Flashcard type chip.
            editorScroll.scrollToTarget(targets, TARGET_FLASHCARD)
            finger.show(targets.center(TARGET_FLASHCARD) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_FLASHCARD))
            finger.tap()
            // 3. The editor asks before clearing the options.
            showDialog = true
            delay(1400)
            // 4. Confirm the switch.
            finger.moveTo(targets.center(TARGET_CONFIRM))
            finger.tap()
            showDialog = false
            isFlashcard = true
            delay(1600)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (!showEditor) {
            DrawnBrowseScreen(targets = targets, scroll = browseScroll)
        } else {
            DrawnEditorScreen(
                isFlashcard = isFlashcard,
                targets = targets,
                scroll = editorScroll
            )
        }

        if (showDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                SwitchConfirmDialog(targets = targets)
            }
        }

        finger.Draw()
    }
}

/** A drawn stand-in for the paper Browse screen: top bar, search row, and question list. */
@Composable
private fun DrawnBrowseScreen(targets: DemoTargets, scroll: DemoScroll) {
    Column(modifier = Modifier.fillMaxSize()) {
        DrawnBrowseTopBar()
        Column(modifier = Modifier.weight(1f)) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                DrawnBrowseSearchRow()
            }
            // The question list scrolls in its own viewport, as Browse does;
            // the search row stays fixed above it.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .viewport(scroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                DrawnBrowseQuestionRow(
                    index = 1,
                    questionRes = R.string.demo_card_type_switch_question,
                    optionResList = listOf(
                        R.string.demo_card_type_switch_option_one,
                        R.string.demo_card_type_switch_option_two
                    ),
                    correctPos = 1,
                    modifier = Modifier.demoTarget(targets, TARGET_ROW)
                )
                Spacer(Modifier.height(8.dp))
                DrawnBrowseQuestionRow(
                    index = 2,
                    questionRes = R.string.demo_card_type_switch_other_question,
                    optionResList = listOf(
                        R.string.demo_card_type_switch_other_option_one,
                        R.string.demo_card_type_switch_other_option_two
                    ),
                    correctPos = 1,
                    modifier = Modifier
                )
                Spacer(Modifier.height(8.dp))
                DrawnBrowseQuestionRow(
                    index = 3,
                    questionRes = R.string.demo_card_type_switch_third_question,
                    optionResList = listOf(
                        R.string.demo_card_type_switch_third_option_one,
                        R.string.demo_card_type_switch_third_option_two
                    ),
                    correctPos = 0,
                    modifier = Modifier
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** A drawn stand-in for Browse's top app bar: back, paper name, and the real actions. */
@Composable
private fun DrawnBrowseTopBar() {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.demo_card_type_switch_paper_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Icon-only in Browse's normal top bar: Add, Duplicates (CopyAll)
            // and Select (Checklist) carry no visible text labels; the strings
            // remain their content descriptions for TalkBack.
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_question)
                )
            }
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.CopyAll,
                    contentDescription = stringResource(R.string.duplicates_title)
                )
            }
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Checklist,
                    contentDescription = stringResource(R.string.select)
                )
            }
        }
    }
}

/** A drawn stand-in for Browse's search row: field plus the filter toggle. */
@Composable
private fun DrawnBrowseSearchRow() {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = "",
            onValueChange = {},
            readOnly = true,
            label = {
                Text(
                    text = stringResource(R.string.search_text_tags_options),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            trailingIcon = {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.clear_search)
                )
            },
            singleLine = true,
            enabled = false,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.r2_browse_show_filters),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * A compact question row like the real Browse list card: the editor index,
 * the question at titleSmall, then one ✓/○ row per option.
 */
@Composable
private fun DrawnBrowseQuestionRow(
    index: Int,
    @StringRes questionRes: Int,
    optionResList: List<Int>,
    correctPos: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            optionResList.forEachIndexed { optionPos, textRes ->
                val isCorrect = optionPos == correctPos
                Row(modifier = Modifier.padding(vertical = 2.dp)) {
                    Text(
                        text = if (isCorrect) "✓" else "○",
                        fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.width(20.dp)
                    )
                    Text(
                        text = stringResource(textRes),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** A drawn stand-in for the question editor, showing the card-type switch in context. */
@Composable
private fun DrawnEditorScreen(
    isFlashcard: Boolean,
    targets: DemoTargets,
    scroll: DemoScroll
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            DrawnEditorTopBar()
            // The form scrolls in its own viewport, as the real editor's
            // column does; the top bar stays fixed above it.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // "Question" is a section heading; the field below belongs to
                // a Block 1 (Text) block and is labelled "Text", as the real
                // block list draws it.
                Text(
                    text = stringResource(R.string.question),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                DrawnBlockHeader(blockNumber = 1)
                OutlinedTextField(
                    value = stringResource(R.string.demo_card_type_switch_question),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.text)) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall,
                    minLines = 2
                )

                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.r2_editor_card_type),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !isFlashcard,
                        onClick = {},
                        label = { Text(stringResource(R.string.r2_editor_card_type_multiple_choice)) }
                    )
                    FilterChip(
                        selected = isFlashcard,
                        onClick = {},
                        label = { Text(stringResource(R.string.r2_editor_card_type_flashcard)) },
                        modifier = Modifier.demoTarget(targets, TARGET_FLASHCARD)
                    )
                }

                Spacer(Modifier.height(8.dp))
                if (!isFlashcard) {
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
                    Spacer(Modifier.height(4.dp))
                    DrawnOptionRow(
                        label = "A",
                        text = stringResource(R.string.demo_card_type_switch_option_one),
                        correct = false,
                        canMoveUp = false,
                        canMoveDown = true,
                        canRemove = false
                    )
                    Spacer(Modifier.height(8.dp))
                    DrawnOptionRow(
                        label = "B",
                        text = stringResource(R.string.demo_card_type_switch_option_two),
                        correct = true,
                        canMoveUp = true,
                        canMoveDown = false,
                        canRemove = false
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {}) {
                        Text(stringResource(R.string.add_option))
                    }
                }

                // Difficulty and marks are stacked full-width controls, in
                // that order, before the answer section: difficulty is an
                // exposed dropdown (trailing arrow), marks a plain typed
                // field with no arrow.
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = stringResource(R.string.r2_editor_difficulty_medium),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.difficulty)) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = null
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = "1",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.marks_default_1)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall
                )

                // The explanation/"Answer" block list comes after difficulty
                // and marks, as on the real screen. For a flashcard its
                // heading names the back; the switch clears the options and
                // the back starts empty, exactly as the editor leaves it —
                // never pre-filled with a cleared option's text.
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(
                        if (isFlashcard) R.string.r2_editor_flashcard_back else R.string.explanation
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                DrawnBlockHeader(blockNumber = 1)
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.text)) },
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = MaterialTheme.typography.bodySmall,
                    minLines = 1
                )

                Spacer(Modifier.height(12.dp))
                // After the switch the back is empty, and a flashcard cannot
                // save without one: Save is disabled with the real hint. The
                // MCQ form above (filled question and options) can save.
                if (isFlashcard) {
                    Text(
                        text = stringResource(R.string.r2_editor_save_blocked_flashcard_back),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
                // Save and Delete both live in the bottom row, as in the real
                // editor: the delete is an icon whose accessible name comes
                // from the real string.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {},
                        enabled = !isFlashcard,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.save))
                    }
                    OutlinedButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_question)
                        )
                    }
                }
            }
        }
    }
}

/** A drawn stand-in for the editor top bar: back, title, queue position, and prev/next. */
@Composable
private fun DrawnEditorTopBar() {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.edit_question_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.editor_queue_position, 1, 3),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.width(4.dp))
            // At 1/3 Prev has nowhere to go, so the real button is disabled.
            TextButton(onClick = {}, enabled = false) {
                Text(stringResource(R.string.prev))
            }
            TextButton(onClick = {}) {
                Text(stringResource(R.string.next))
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** A compact option row mirroring the editor: checkbox, label, text, and move/delete icons. */
@Composable
private fun DrawnOptionRow(
    label: String,
    text: String,
    correct: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = correct, onCheckedChange = null)
            Text(
                text = stringResource(R.string.option_label, label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.ArrowUpward,
                    contentDescription = stringResource(R.string.move_option_up_named, label),
                    tint = MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (canMoveUp) 1f else 0.38f
                    )
                )
            }
            Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.ArrowDownward,
                    contentDescription = stringResource(R.string.move_option_down_named, label),
                    tint = MaterialTheme.colorScheme.onSurface.copy(
                        alpha = if (canMoveDown) 1f else 0.38f
                    )
                )
            }
            if (canRemove) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = stringResource(R.string.remove_option_named, label)
                    )
                }
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.text)) },
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodySmall,
            minLines = 1
        )
    }
}

/** A Block N (Text) header with the real move/delete actions, dimmed when inert. */
@Composable
private fun DrawnBlockHeader(blockNumber: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(
                R.string.block_label, blockNumber, stringResource(R.string.text)
            ),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.ArrowUpward,
            contentDescription = stringResource(R.string.move_block_up_named, blockNumber),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            modifier = Modifier.padding(6.dp).size(18.dp)
        )
        Icon(
            imageVector = Icons.Default.ArrowDownward,
            contentDescription = stringResource(R.string.move_block_down_named, blockNumber),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            modifier = Modifier.padding(6.dp).size(18.dp)
        )
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = stringResource(R.string.remove_block_named, blockNumber),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(6.dp).size(18.dp)
        )
    }
}

/**
 * The confirmation dialog, mirroring the editor's real switch-confirm dialog.
 *
 * This is deliberately a custom [Card] on a scrim, not a real AlertDialog:
 * Material3's AlertDialog opens in a separate dialog window outside the
 * demo's fixed, clipped stage, escaping the bounds-tracked finger targets
 * and the one-fixed-stage size contract. The custom card keeps the real
 * dialog's copy, its Cancel-then-Switch button order, and the scrim behind
 * it, so what the learner reads and taps is the real dialog's own.
 */
@Composable
private fun SwitchConfirmDialog(targets: DemoTargets) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                text = stringResource(R.string.r2_editor_switch_to_flashcard_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.r2_editor_switch_to_flashcard_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM)
                ) {
                    Text(stringResource(R.string.r2_editor_switch_confirm))
                }
            }
        }
    }
}
