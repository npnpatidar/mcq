package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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

/** The Add tag field the script taps before it types a draft. */
private const val TARGET_TAG_FIELD = "tag-field"

/** The Add button that turns the typed draft into a tag chip. */
private const val TARGET_ADD_TAG = "add-tag"

/** The difficulty field the script opens to pick a level. */
private const val TARGET_DIFFICULTY = "difficulty"

/** The Hard option in the difficulty field's menu. */
private const val TARGET_HARD = "difficulty-hard"

/** The marks field the script types into. */
private const val TARGET_MARKS = "marks"

/**
 * Tags, difficulty and marks in the question editor, played as a scene a script
 * loops through.
 *
 * The scene is the tags, difficulty and marks part of the real question editor
 * (top bar, tags row, difficulty, marks, save), drawn with the app's own
 * composables and theme tokens. A tag draft is typed and added as a chip — the
 * app keeps the spelling the learner typed and only refuses the same tag twice
 * — then the difficulty is picked from the field's own menu and the marks are
 * typed.
 *
 * The whole scene fits the stage without scrolling: the content is cut to this
 * part of the form, so the fitted scene renders at full size instead of being
 * shrunk by a long form. The final frame parks on the finished state with the
 * added chip and the adjusted difficulty and marks visible.
 *
 * The stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun TagsDifficultyDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The typed draft in the Add tag field; cleared once it becomes a chip.
    var draft by remember { mutableStateOf<Int?>(null) }
    // The tags currently shown as chips.
    var tags by remember { mutableStateOf(listOf<Int>()) }
    // The selected difficulty label res, and whether its picker is open.
    var difficultyRes by remember { mutableStateOf(R.string.r2_editor_difficulty_medium) }
    var difficultyOpen by remember { mutableStateOf(false) }
    // The marks value shown in the field.
    var marks by remember { mutableStateOf("1") }

    val typedTag = R.string.demo_tags_difficulty_tag_draft
    val addedTag = R.string.demo_tags_difficulty_tag_added

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the finished form (tag chip added,
            // difficulty and marks adjusted), with the picker closed.
            draft = null
            tags = listOf(addedTag)
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_hard
            marks = "2"
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the same form.
            draft = null
            tags = emptyList()
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_medium
            marks = "1"
            finger.hide()
            delay(1000)

            // 1. Tap the Add-tag field, then type a tag draft. The editor keeps
            //    the spelling that is typed.
            finger.show(targets.center(TARGET_TAG_FIELD) + Offset(0f, 140f))
            delay(150)
            finger.moveTo(targets.center(TARGET_TAG_FIELD))
            delay(300)
            finger.tap()
            delay(250)
            draft = typedTag
            delay(900)

            // 2. Tap Add to turn the draft into a chip. The chip shows the
            //    typed spelling; the same tag would not be kept twice.
            finger.moveTo(targets.center(TARGET_ADD_TAG))
            delay(200)
            finger.tap()
            tags = listOf(addedTag)
            draft = null
            delay(1000)

            // 3. Open the difficulty field's own menu.
            finger.moveTo(targets.center(TARGET_DIFFICULTY))
            delay(200)
            finger.tap()
            difficultyOpen = true
            delay(900)

            // 4. Tap Hard in the menu: a pick closes the menu and the field
            //    shows the level the real menu row was tapped on.
            finger.moveTo(targets.center(TARGET_HARD))
            delay(250)
            finger.tap()
            difficultyRes = R.string.r2_editor_difficulty_hard
            difficultyOpen = false
            delay(900)

            // 5. Type a new marks value. The real field is typed in, not tapped.
            finger.moveTo(targets.center(TARGET_MARKS))
            delay(200)
            marks = "2"
            delay(900)

            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        EditorTagsScene(
            draft = draft,
            tags = tags,
            difficultyRes = difficultyRes,
            difficultyOpen = difficultyOpen,
            marks = marks,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        finger.Draw()
    }
}

/**
 * The tags, difficulty and marks part of the real question editor: a top bar,
 * the tags row, the difficulty field with its own menu, the marks field and the
 * save/delete row.
 */
@Composable
private fun EditorTagsScene(
    draft: Int?,
    tags: List<Int>,
    @StringRes difficultyRes: Int,
    difficultyOpen: Boolean,
    marks: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top app bar, mirroring the real editor: back + "Edit question"
            // title + the queue position and Prev/Next.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.prev),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Text(
                    text = stringResource(R.string.next),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            HorizontalDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Tags: the real editor label, the chip, and the Add-tag row.
                Text(
                    text = stringResource(R.string.tags_comma_separated),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tags.forEach { labelRes ->
                            val label = stringResource(labelRes)
                            InputChip(
                                selected = false,
                                onClick = {},
                                // The chip carries the label as it was typed,
                                // which is what the editor stores and shows.
                                label = { Text(label) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.remove_tag, label),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft?.let { stringResource(it) }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.add_tag)) },
                        modifier = Modifier
                            .weight(1f)
                            .demoTarget(targets, TARGET_TAG_FIELD),
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {},
                        // The real action is enabled only while the draft is
                        // not blank, so the script taps the field first.
                        enabled = !draft?.let { stringResource(it) }.isNullOrBlank(),
                        modifier = Modifier.demoTarget(targets, TARGET_ADD_TAG)
                    ) {
                        Text(stringResource(R.string.add_tag_button))
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

                // Difficulty: a field whose menu opens under it, like the real
                // editor's dropdown, and closes on pick.
                OutlinedTextField(
                    value = stringResource(difficultyRes),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.difficulty)) },
                    trailingIcon = {
                        Icon(
                            if (difficultyOpen) Icons.Default.KeyboardArrowUp
                            else Icons.Default.KeyboardArrowDown,
                            contentDescription = null
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_DIFFICULTY)
                )

                if (difficultyOpen) {
                    DifficultyPicker(selectedRes = difficultyRes, targets = targets)
                }

                Spacer(Modifier.height(8.dp))

                // Marks, like the real editor: a typed field.
                OutlinedTextField(
                    value = marks,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.marks_default_1)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_MARKS),
                    textStyle = MaterialTheme.typography.bodySmall
                )

                Spacer(Modifier.height(20.dp))

                // Save / delete actions, like the real editor.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {},
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.save))
                    }
                    OutlinedButton(onClick = {}) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = stringResource(R.string.delete_question)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/**
 * A small menu under the difficulty field, showing the real difficulty labels.
 * The one option the script picks is the registered target, so the finger
 * taps the same row the learner taps.
 */
@Composable
private fun DifficultyPicker(@StringRes selectedRes: Int, targets: DemoTargets) {
    val options = listOf(
        R.string.r2_editor_difficulty_easy,
        R.string.r2_editor_difficulty_medium,
        R.string.r2_editor_difficulty_hard
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            options.forEach { optionRes ->
                val selected = optionRes == selectedRes
                // The script picks Hard, so that row carries the demo target.
                val picked = optionRes == R.string.r2_editor_difficulty_hard
                val container = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                }
                val content = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Surface(color = container, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(optionRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .then(if (picked) Modifier.demoTarget(targets, TARGET_HARD) else Modifier)
                    )
                }
            }
        }
    }
}