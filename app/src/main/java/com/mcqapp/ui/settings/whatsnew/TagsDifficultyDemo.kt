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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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

/** The Add button that turns the typed draft into a tag chip. */
private const val TARGET_ADD_TAG = "add-tag"

/** The difficulty field the script opens to pick a level. */
private const val TARGET_DIFFICULTY = "difficulty"

/** The marks field the script adjusts. */
private const val TARGET_MARKS = "marks"

/**
 * Tags and difficulty/marks in the question editor, played as a scene a script
 * loops through.
 *
 * In the editor a learner can add tags one at a time: the typed value becomes a
 * chip (the real editor normalizes and validates tags before keeping them). The
 * same form holds the difficulty and the marks for the question. This scene
 * shows that real flow: a tag draft is added as a chip, then the difficulty and
 * marks are adjusted.
 *
 * The final frame leaves the added tag chip and the adjusted difficulty/marks
 * visible, so a parked stage still shows the end state of the feature.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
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
            // The explanatory frame: the tag chip is added and difficulty/marks
            // are adjusted, so a parked stage shows the finished form.
            draft = null
            tags = listOf(addedTag)
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_hard
            marks = "2"
            finger.hide()
        },
        script = {
            // Reset so every loop starts from the unedited form.
            draft = typedTag
            tags = emptyList()
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_medium
            marks = "1"
            finger.hide()
            delay(700)
            // 1. A tag is typed; tap Add to turn it into a chip.
            finger.show(targets.center(TARGET_ADD_TAG) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_ADD_TAG))
            finger.tap()
            tags = listOf(addedTag)
            draft = null
            delay(900)
            // 2. Open difficulty and pick a different level.
            finger.moveTo(targets.center(TARGET_DIFFICULTY))
            finger.tap()
            difficultyOpen = true
            delay(700)
            difficultyRes = R.string.r2_editor_difficulty_hard
            difficultyOpen = false
            delay(800)
            // 3. Adjust marks.
            finger.moveTo(targets.center(TARGET_MARKS))
            finger.tap()
            marks = "2"
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Card(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    stringResource(R.string.tags_comma_separated),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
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
                                label = { Text(label) },
                                trailingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = stringResource(R.string.remove_tag, label)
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
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_ADD_TAG)
                    ) {
                        Text(stringResource(R.string.add_tag_button))
                    }
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(10.dp))

                // Difficulty: a read-only field like the real editor's dropdown.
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

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = marks,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.marks_default_1)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_MARKS)
                )
            }
        }

        if (difficultyOpen) {
            DifficultyPicker(
                selectedRes = difficultyRes,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            )
        }

        finger.Draw()
    }
}

/** A small difficulty picker stand-in, showing the real difficulty labels. */
@Composable
private fun DifficultyPicker(@StringRes selectedRes: Int, modifier: Modifier = Modifier) {
    val options = listOf(
        R.string.r2_editor_difficulty_easy,
        R.string.r2_editor_difficulty_medium,
        R.string.r2_editor_difficulty_hard
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 6.dp,
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            options.forEach { optionRes ->
                val selected = optionRes == selectedRes
                val container = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}
