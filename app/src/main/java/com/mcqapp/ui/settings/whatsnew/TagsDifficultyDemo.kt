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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
 * The scene is a faithful, full question-editor screen (top bar, question, card
 * type, options, difficulty, marks, explanation, tags, save) drawn with the
 * app's own composables and theme tokens. It starts on that editor screen, then
 * scrolls to the tags area and shows the real flow: a tag draft is typed and
 * added as a chip (the real editor normalizes and validates tags before keeping
 * them), then the difficulty and marks are adjusted in the same form.
 *
 * The final frame leaves the editor scrolled to the tags/difficulty area with
 * the added tag chip and the adjusted difficulty/marks visible, so a parked
 * stage still shows the end state of the feature in context.
 *
 * The stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun TagsDifficultyDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scrollState = rememberScrollState()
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
            // The explanatory frame: the editor is scrolled to the tags/difficulty
            // area and shows the finished form (tag chip added, difficulty and
            // marks adjusted), so a parked stage shows the feature in context.
            draft = null
            tags = listOf(addedTag)
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_hard
            marks = "2"
            // Scroll to the bottom so the tags/difficulty/save area is in view.
            scrollState.scrollTo(scrollState.maxValue)
            finger.hide()
        },
        script = {
            // Reset to the top of the main editor screen so every loop starts the
            // same way: a real editor, before the learner reaches the tags area.
            draft = null
            tags = emptyList()
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_medium
            marks = "1"
            finger.hide()
            scrollState.scrollTo(0)
            delay(1000)

            // 1. Scroll down the editor to bring the tags area into view.
            scrollState.animateScrollTo(scrollState.maxValue)
            delay(350)

            // 2. Focus the Add-tag field and type a tag draft.
            finger.show(targets.center(TARGET_ADD_TAG) + Offset(-120f, 120f))
            delay(150)
            finger.moveTo(targets.center(TARGET_ADD_TAG) + Offset(-160f, 0f))
            delay(300)
            draft = typedTag
            delay(900)

            // 3. Tap Add to turn the draft into a chip (the editor tidies it up).
            finger.moveTo(targets.center(TARGET_ADD_TAG))
            delay(200)
            finger.tap()
            tags = listOf(addedTag)
            draft = null
            delay(1000)

            // 4. Scroll back up a little so the difficulty and marks fields are in view.
            val difficultyY = targets.center(TARGET_DIFFICULTY).y
            if (difficultyY < 180f || difficultyY > 900f) {
                val delta = (difficultyY - 420f).toInt()
                scrollState.animateScrollTo((scrollState.value + delta).coerceIn(0, scrollState.maxValue))
                delay(300)
            }

            // 5. Open the difficulty picker.
            finger.moveTo(targets.center(TARGET_DIFFICULTY))
            delay(200)
            finger.tap()
            difficultyOpen = true
            delay(900)

            // 6. Pick a different difficulty level.
            difficultyRes = R.string.r2_editor_difficulty_hard
            difficultyOpen = false
            delay(900)

            // 7. Adjust the marks.
            finger.moveTo(targets.center(TARGET_MARKS))
            delay(200)
            finger.tap()
            marks = "2"
            delay(900)

            // Settle the view so the tag chip and adjusted difficulty/marks are visible.
            val marksY = targets.center(TARGET_MARKS).y
            if (marksY < 120f) {
                scrollState.animateScrollTo((scrollState.value + (marksY - 260f).toInt()).coerceIn(0, scrollState.maxValue))
            } else {
                scrollState.animateScrollTo(scrollState.maxValue)
            }
            delay(1200)

            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        EditorScreenScene(
            scrollState = scrollState,
            draft = draft,
            tags = tags,
            difficultyRes = difficultyRes,
            difficultyOpen = difficultyOpen,
            marks = marks,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (difficultyOpen) {
            DifficultyPicker(
                selectedRes = difficultyRes,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        finger.Draw()
    }
}

/**
 * A faithful, compact stand-in for the main question-editor screen. It shows the
 * real editor structure (top bar, question, card type, options, difficulty,
 * marks, explanation, tags, save) using the app's own strings and icons.
 */
@Composable
private fun EditorScreenScene(
    scrollState: androidx.compose.foundation.ScrollState,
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
            // Top app bar, mirroring the real editor: back + "Edit question" title.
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
            }
            HorizontalDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Question text (read-only stand-in for the rich question editor).
                Text(
                    text = stringResource(R.string.question),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = stringResource(R.string.demo_tags_difficulty_question_text),
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 2
                )

                Spacer(Modifier.height(10.dp))

                // Card type picker, like the real editor.
                Text(
                    text = stringResource(R.string.r2_editor_card_type),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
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

                Spacer(Modifier.height(10.dp))

                // Options, like the real editor.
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
                DemoOptionRow(label = "A", textRes = R.string.demo_tags_difficulty_option_a, selected = false)
                DemoOptionRow(label = "B", textRes = R.string.demo_tags_difficulty_option_b, selected = true)
                DemoOptionRow(label = "C", textRes = R.string.demo_tags_difficulty_option_c, selected = false)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = {}) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.add_option))
                }

                Spacer(Modifier.height(16.dp))
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))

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

                // Marks, like the real editor.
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

                Spacer(Modifier.height(12.dp))

                // Explanation (short stand-in).
                Text(
                    text = stringResource(R.string.explanation),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = stringResource(R.string.demo_tags_difficulty_explanation),
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 2
                )

                Spacer(Modifier.height(12.dp))

                // Tags: the real editor label, chips, and Add-tag row.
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

/** A compact option row, mirroring the editor's option row (radio + label + text). */
@Composable
private fun DemoOptionRow(label: String, @StringRes textRes: Int, selected: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        OutlinedTextField(
            value = stringResource(textRes),
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            modifier = Modifier.weight(1f),
            textStyle = MaterialTheme.typography.bodyMedium
        )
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
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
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
