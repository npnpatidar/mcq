package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import kotlinx.coroutines.delay

/** The add-paper FAB on the library screen. */
private const val TARGET_FAB = "create-paper-fab"

/** The paper name field inside the new-paper dialog. */
private const val TARGET_NAME_FIELD = "create-paper-name"

/** The Save action inside the new-paper dialog. */
private const val TARGET_SAVE = "create-paper-save"

/** A real paper's counts, for the paper that already exists in the library. */
private const val EXISTING_QUESTIONS = 12
private const val EXISTING_MINUTES = 30

/**
 * The create-paper flow, played as a scene.
 *
 * Starts on the main Library screen so the learner sees where papers live and
 * where the add action is. Tapping the add button opens the New paper dialog;
 * the learner types a name and taps Save. The paper is created and appears in
 * the library as an empty paper, with the real card's hint and its "Add your
 * first question" action. The final frame holds the library with the new paper
 * visible so a parked stage still shows the result of the flow.
 */
@Composable
internal fun CreatePaperDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(false) }
    var typedName by remember { mutableStateOf("") }
    var paperCreated by remember { mutableStateOf(false) }

    val fullName = stringResource(R.string.demo_create_paper_name_value)

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the paper was created and is visible in
            // the library as an empty paper.
            dialogOpen = false
            typedName = fullName
            paperCreated = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Library screen.
            dialogOpen = false
            typedName = ""
            paperCreated = false
            finger.hide()
            delay(900)

            // 1. The learner is on the Library screen and taps Add paper.
            finger.show(targets.center(TARGET_FAB) + Offset(-40f, -120f))
            delay(200)
            finger.moveTo(targets.center(TARGET_FAB))
            finger.tap()
            dialogOpen = true
            delay(900)

            // 2. The New paper dialog opens; the learner taps the title field.
            finger.moveTo(targets.center(TARGET_NAME_FIELD))
            finger.tap()
            delay(500)

            // 3. The learner types the paper name.
            val step = (fullName.length / 3).coerceAtLeast(1)
            var i = step
            while (i < fullName.length) {
                typedName = fullName.substring(0, i)
                delay(180)
                i += step
            }
            typedName = fullName
            delay(700)

            // 4. The name is ready; the learner taps Save.
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            delay(250)
            dialogOpen = false
            paperCreated = true
            delay(1800)

            finger.hide()
            delay(500)
        }
    )

    val createdPaperLabel = typedName.ifBlank { fullName }

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        LibraryScreenFrame(
            paperCreated = paperCreated,
            label = createdPaperLabel,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (dialogOpen) {
            // Scrim behind the dialog, like a real modal dialog.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            NewPaperDialogFrame(
                typedName = typedName,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            )
        }

        finger.Draw()
    }
}

/** A faithful stand-in for the main Library screen. */
@Composable
private fun LibraryScreenFrame(
    paperCreated: Boolean,
    label: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top app bar, like the real Library screen's TopAppBar.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.List,
                            contentDescription = stringResource(R.string.open_menu),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.mcq_app),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.library_more_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (paperCreated) {
                        // The created paper, drawn as the real card: its
                        // summary line, its actions, and — because a new paper
                        // has no questions — the empty-paper hint and the
                        // "Add your first question" action the real card shows.
                        LibraryPaperCard(
                            label = label,
                            questions = 0,
                            minutes = 0,
                            highlighted = true
                        )
                    }
                    LibraryPaperCard(
                        label = stringResource(R.string.demo_create_paper_existing_paper),
                        questions = EXISTING_QUESTIONS,
                        minutes = EXISTING_MINUTES,
                        highlighted = false
                    )
                }
            }

            // The real add action is a FAB.
            FloatingActionButton(
                onClick = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .demoTarget(targets, TARGET_FAB),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.new_paper)
                )
            }
        }
    }
}

/**
 * The real library paper card. A paper with no questions is an empty paper, so
 * the card carries the empty-paper hint and the first-question action the real
 * card shows in that state.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryPaperCard(
    label: String,
    questions: Int,
    minutes: Int,
    highlighted: Boolean
) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    // The real card's summary line: the question plural and the
                    // minute term joined with the real " • ".
                    Text(
                        text = buildString {
                            append(
                                pluralStringResource(
                                    R.plurals.r2_lib_questions_count,
                                    questions,
                                    questions
                                )
                            )
                            append(" • ")
                            append(stringResource(R.string.r2_lib_minutes, minutes))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = stringResource(R.string.show_categories)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = stringResource(R.string.manage)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {},
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.study))
            }
            // An empty paper cannot be studied or tested yet, so the real card
            // says so and offers the editor here.
            if (questions == 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.of_empty_paper_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.of_add_first_question))
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = {}) {
                    Icon(Icons.Default.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_test))
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.FileDownload,
                        contentDescription = stringResource(R.string.export)
                    )
                }
                Button(onClick = {}) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_browse))
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.CreateNewFolder,
                        contentDescription = stringResource(R.string.add_category)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit_paper)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.of_more_actions)
                    )
                }
            }
        }
    }
}

/** A faithful stand-in for the real New paper dialog. */
@Composable
private fun NewPaperDialogFrame(
    typedName: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.new_paper),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(16.dp))
            // The real dialog's name field carries a label only, no placeholder.
            OutlinedTextField(
                value = typedName,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.title)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_NAME_FIELD)
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.description)) },
                singleLine = false,
                minLines = 2,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.duration_minutes_0_untimed)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.negative_marking_e_g_0_33)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {},
                    enabled = typedName.isNotBlank(),
                    modifier = Modifier.demoTarget(targets, TARGET_SAVE)
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}