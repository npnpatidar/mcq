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
import androidx.compose.foundation.layout.fillMaxHeight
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
import com.mcqapp.domain.DailyGoal
import com.mcqapp.ui.common.DailyGoalIndicator
import kotlinx.coroutines.delay

/** The add-paper FAB on the library screen. */
private const val TARGET_FAB = "create-paper-fab"

/** The paper name field inside the new-paper dialog. */
private const val TARGET_NAME_FIELD = "create-paper-name"

/** The Save action inside the new-paper dialog. */
private const val TARGET_SAVE = "create-paper-save"

/**
 * The existing paper's counts. This is the one canonical demo-paper spec every
 * Library demo that draws the "General Science" paper agrees on (see
 * LibraryHomeDemo): 120 questions, 30 minutes, -0.25 negative marking, with
 * the school-course description its card shows.
 */
private const val EXISTING_QUESTIONS = 120
private const val EXISTING_MINUTES = 30
private const val EXISTING_NEGATIVE = 0.25

/**
 * The sample daily-goal gauge the real library list opens with, the same
 * values LibraryHomeDemo draws.
 */
private val SAMPLE_GOAL_PROGRESS = DailyGoal.progress(reviews = 12, count = 20, enabled = true)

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
    // The library list and the dialog's field column, each the region that
    // scrolls on the real screen (a LazyColumn and the dialog's own bounded
    // text slot).
    val listScroll = remember { DemoScroll() }
    val dialogScroll = remember { DemoScroll() }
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
            listScroll = listScroll,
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
                dialogScroll = dialogScroll,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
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
    listScroll: DemoScroll,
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

                // The real library list (LazyColumn, 16dp content padding,
                // 88dp bottom padding for the FAB) as a height-bounded scroll
                // viewport, opening with the daily-goal gauge the real list
                // always leads with.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .viewport(listScroll)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DailyGoalIndicator(SAMPLE_GOAL_PROGRESS)
                    if (paperCreated) {
                        // The created paper, drawn as the real card: its
                        // summary line, its actions, and — because a new paper
                        // has no questions — the empty-paper hint and the
                        // "Add your first question" action the real card shows.
                        LibraryPaperCard(
                            label = label,
                            questions = 0,
                            minutes = 0,
                            negative = 0.0,
                            descriptionRes = null
                        )
                    }
                    LibraryPaperCard(
                        label = stringResource(R.string.demo_create_paper_existing_paper),
                        questions = EXISTING_QUESTIONS,
                        minutes = EXISTING_MINUTES,
                        negative = EXISTING_NEGATIVE,
                        descriptionRes = R.string.demo_create_paper_existing_description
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
    negative: Double,
    @StringRes descriptionRes: Int?
) {
    // The real PaperCard's Card carries no container override, whichever card
    // it is: the created paper's first position already says it is new, so
    // no invented highlight colour may distinguish it.
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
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
                    // The real card's description line, shown when the paper
                    // has one (at most two lines, as the real card draws it).
                    if (descriptionRes != null) {
                        Text(
                            text = stringResource(descriptionRes),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    // The real card's summary line: the question plural, with
                    // the minute and negative terms appended only when they
                    // are non-zero — a zero duration or negative marking is
                    // not shown at all (LibraryPaperCard.kt:115-123), so the
                    // empty new paper reads "0 questions", never "0 min".
                    Text(
                        text = buildString {
                            append(
                                pluralStringResource(
                                    R.plurals.r2_lib_questions_count,
                                    questions,
                                    questions
                                )
                            )
                            if (minutes > 0) {
                                append(" • ")
                                append(stringResource(R.string.r2_lib_minutes, minutes))
                            }
                            if (negative > 0.0) {
                                append(" • ")
                                append(stringResource(R.string.r2_lib_negative, negative))
                            }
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
                // The compact Add icon exists only on a paper that already has
                // questions (LibraryPaperCard.kt:415-431); an empty paper's
                // add path is its first-question button above.
                if (questions > 0) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.add_question)
                        )
                    }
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
    dialogScroll: DemoScroll,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        // The dialog is height-bounded by the stage: its fields scroll inside
        // the bounded text slot while Save/Cancel stay pinned below, as the
        // real AlertDialog bounds its text.
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Text(
                text = stringResource(R.string.new_paper),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(16.dp))
            Column(modifier = Modifier.weight(1f).viewport(dialogScroll)) {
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
            // The real description field has no line limits: it grows from
            // one line as text is typed (LibraryDialogs.kt:67-72).
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.description)) },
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
            }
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