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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
 * (top bar, difficulty, marks, tags, save — the real order), drawn with the
 * app's own composables and theme tokens. The difficulty is picked from the
 * field's own popup menu, the marks are tapped and typed, then a tag draft is
 * typed and added as a chip — the app keeps the spelling the learner typed and
 * only refuses the same tag twice. The tag field's live catalogue suggestions
 * are trimmed from this scene; its trailing dropdown icon is drawn.
 *
 * The form body scrolls in its own viewport, as the real form scrolls; the
 * difficulty menu is a popup overlay that never pushes the form down. The
 * final frame parks on the finished state with the added chip and the
 * adjusted difficulty and marks visible.
 *
 * The stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun TagsDifficultyDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // Typing progress of the tag draft as a fraction (0f..1f): the script is
    // not a composable and cannot know the locale-specific draft length.
    var draftFraction by remember { mutableFloatStateOf(0f) }
    // The tags currently shown as chips.
    var tags by remember { mutableStateOf(listOf<Int>()) }
    // The selected difficulty label res, and whether its picker is open.
    var difficultyRes by remember { mutableStateOf(R.string.r2_editor_difficulty_medium) }
    var difficultyOpen by remember { mutableStateOf(false) }
    // The marks value shown in the field.
    var marks by remember { mutableStateOf("1") }
    val scroll = remember { DemoScroll() }
    val menuScroll = remember { DemoScroll() }

    val addedTag = R.string.demo_tags_difficulty_tag_added

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the finished form (tag chip added,
            // difficulty and marks adjusted), with the picker closed.
            draftFraction = 0f
            tags = listOf(addedTag)
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_hard
            marks = "2"
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the same form.
            draftFraction = 0f
            tags = emptyList()
            difficultyOpen = false
            difficultyRes = R.string.r2_editor_difficulty_medium
            marks = "1"
            scroll.state.animateScrollTo(0)
            menuScroll.state.animateScrollTo(0)
            finger.hide()
            delay(1000)

            // 1. Open the difficulty field's own popup menu.
            finger.show(targets.center(TARGET_DIFFICULTY) + Offset(0f, 140f))
            delay(150)
            finger.moveTo(targets.center(TARGET_DIFFICULTY))
            delay(200)
            finger.tap()
            difficultyOpen = true
            delay(900)

            // 2. Scroll Hard into view inside the bounded picker, then tap
            //    it: a pick closes the menu and the field shows the level
            //    the real menu row was tapped on.
            finger.hide()
            menuScroll.scrollToTarget(targets, TARGET_HARD)
            delay(200)
            finger.show(targets.center(TARGET_HARD))
            delay(250)
            finger.moveTo(targets.center(TARGET_HARD))
            delay(250)
            finger.tap()
            difficultyRes = R.string.r2_editor_difficulty_hard
            difficultyOpen = false
            delay(900)

            // 3. Tap the marks field to focus it, then type the new value —
            //    the real field is tapped first, then typed in.
            scroll.scrollToTarget(targets, TARGET_MARKS)
            finger.moveTo(targets.center(TARGET_MARKS))
            delay(200)
            finger.tap()
            delay(250)
            marks = "2"
            delay(900)

            // 4. Tap the Add-tag field, then type a tag draft. The editor keeps
            //    the spelling that is typed.
            scroll.scrollToTarget(targets, TARGET_TAG_FIELD)
            finger.moveTo(targets.center(TARGET_TAG_FIELD))
            delay(300)
            finger.tap()
            delay(250)
            for (step in 1..10) {
                draftFraction = step / 10f
                delay(45)
            }
            delay(700)

            // 5. Tap Add to turn the draft into a chip. The chip shows the
            //    typed spelling; the same tag would not be kept twice.
            scroll.scrollToTarget(targets, TARGET_ADD_TAG)
            finger.moveTo(targets.center(TARGET_ADD_TAG))
            delay(200)
            finger.tap()
            tags = listOf(addedTag)
            draftFraction = 0f
            delay(1000)

            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        EditorTagsScene(
            draftFraction = draftFraction,
            tags = tags,
            difficultyRes = difficultyRes,
            difficultyOpen = difficultyOpen,
            marks = marks,
            targets = targets,
            scroll = scroll,
            menuScroll = menuScroll,
            modifier = Modifier.fillMaxSize()
        )

        finger.Draw()
    }
}

/**
 * The tags, difficulty and marks part of the real question editor, in the
 * real order: difficulty, marks, then tags, then the save/delete row. The
 * difficulty menu is a popup overlay anchored under its field, exactly as
 * the real exposed dropdown behaves, so opening it never pushes the form.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorTagsScene(
    draftFraction: Float,
    tags: List<Int>,
    @StringRes difficultyRes: Int,
    difficultyOpen: Boolean,
    marks: String,
    targets: DemoTargets,
    scroll: DemoScroll,
    menuScroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    // Where the scene root and the difficulty field sit, so the popup menu
    // can hang below the field without pushing the form down.
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var fieldBounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current
    val fullDraft = stringResource(R.string.demo_tags_difficulty_tag_draft)
    val draftText = if (draftFraction > 0f) {
        fullDraft.substring(0, (fullDraft.length * draftFraction).toInt())
    } else {
        ""
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInRoot() }
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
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

                // The form body scrolls in its own viewport, as the real
                // editor's column does; the top bar stays fixed above it.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .viewport(scroll)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Difficulty first, like the real form: an exposed
                    // dropdown whose menu is a popup under the field.
                    OutlinedTextField(
                        value = stringResource(difficultyRes),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.difficulty)) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = difficultyOpen)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_DIFFICULTY)
                            .onGloballyPositioned { fieldBounds = it.boundsInRoot() }
                    )

                    Spacer(Modifier.height(8.dp))

                    // Marks, like the real editor: a plain typed field. The
                    // script taps it to focus, then types the value in.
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

                    Spacer(Modifier.height(16.dp))

                    // Tags, after marks as on the real form: the real label,
                    // the chip, and the Add-tag row. The field carries the
                    // real trailing dropdown icon; its live catalogue
                    // suggestions are trimmed from this scene.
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
                            value = draftText,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text(stringResource(R.string.add_tag)) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = null
                                )
                            },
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
                            enabled = draftFraction > 0f,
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

        // The difficulty menu as a popup hanging below its field, anchored by
        // measured bounds: it overlays the form and never pushes it down.
        if (difficultyOpen && fieldBounds != Rect.Zero) {
            val belowFieldPx = fieldBounds.bottom - rootBounds.top
            // The picker cannot hang past the stage's bottom: its height is
            // bounded by the space the field leaves below it, and its rows
            // scroll inside that bound — the real exposed-dropdown popup
            // has its own max height and internal scroll, independent of
            // the space below the field. This keeps every row reachable at
            // the 260 dp floor in Hindi / large font as well as English.
            val maxMenuHeightPx = (rootBounds.bottom - fieldBounds.bottom).coerceAtLeast(0f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = with(density) { belowFieldPx.toDp() }
                    )
            ) {
                DifficultyPicker(
                    selectedRes = difficultyRes,
                    targets = targets,
                    scroll = menuScroll,
                    modifier = Modifier.heightIn(max = with(density) { maxMenuHeightPx.toDp() })
                )
            }
        }
    }
}

/**
 * The difficulty popup menu, showing the real difficulty labels as plain
 * menu rows with no selected-row highlight, exactly as the real dropdown
 * draws them. The one option the script picks is the registered target, so
 * the finger taps the same row the learner taps.
 */
@Composable
private fun DifficultyPicker(
    @StringRes selectedRes: Int,
    targets: DemoTargets,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        R.string.r2_editor_difficulty_easy,
        R.string.r2_editor_difficulty_medium,
        R.string.r2_editor_difficulty_hard
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.viewport(scroll).padding(vertical = 4.dp)) {
            options.forEach { optionRes ->
                // The script picks Hard, so that row carries the demo target.
                val picked = optionRes == R.string.r2_editor_difficulty_hard
                Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(optionRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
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
