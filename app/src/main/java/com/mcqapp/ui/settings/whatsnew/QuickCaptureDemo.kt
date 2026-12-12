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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableFloatStateOf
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

private const val TARGET_MORE = "quick-capture-more"
private const val TARGET_MENU_ITEM = "quick-capture-menu-item"
private const val TARGET_FRONT = "quick-capture-front"
private const val TARGET_BACK = "quick-capture-back"
private const val TARGET_TAG = "quick-capture-tag"
private const val TARGET_SAVE = "quick-capture-save"

/**
 * The two library papers' real counts. Their summary lines are built with
 * the real card's terms (questions · minutes · negative), never an invented
 * "categories" meta.
 */
private const val FIRST_QUESTIONS = 18
private const val FIRST_MINUTES = 20
private const val FIRST_NEGATIVE = 0.25
private const val SECOND_QUESTIONS = 9
private const val SECOND_MINUTES = 15
private const val SECOND_NEGATIVE = 0.0

/**
 * The quick-capture flow, played as a scene.
 *
 * Starts on the main Library screen so the learner sees where the capture entry
 * point lives. Opening the top-bar overflow menu reveals "Quick capture"; tapping
 * it opens the Save to bank dialog. The learner fills the front and back, adds a
 * tag, and saves the card. The final frame returns to the library with the saved
 * confirmation visible, so a parked stage shows the result of the flow.
 *
 * Everything is drawn with the app's own composables and theme tokens. The stage
 * carries the written description instead of semantics, because an animation
 * cannot be read.
 */
@Composable
internal fun QuickCaptureDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The library list and the dialog's field column: the regions that scroll
    // on the real screens (the LazyColumn and the dialog's verticalScroll).
    val listScroll = remember { DemoScroll() }
    val dialogScroll = remember { DemoScroll() }
    var menuOpen by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    // Typing progress as fractions (0f..1f), not character counts: the script
    // is not a composable and must not query resources, so it cannot know the
    // locale-specific lengths. The dialog resolves the full text itself and
    // shows the fraction of it typed so far; 1f is always the full text.
    var frontFraction by remember { mutableFloatStateOf(0f) }
    var backFraction by remember { mutableFloatStateOf(0f) }
    var tagFraction by remember { mutableFloatStateOf(0f) }
    var saved by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the card was saved and the confirmation is
            // visible on the library screen.
            menuOpen = false
            dialogOpen = false
            frontFraction = 1f
            backFraction = 1f
            tagFraction = 1f
            saved = true
            listScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the plain Library screen.
            menuOpen = false
            dialogOpen = false
            frontFraction = 0f
            backFraction = 0f
            tagFraction = 0f
            saved = false
            finger.hide()
            listScroll.state.scrollTo(0)
            dialogScroll.state.scrollTo(0)
            delay(900)

            // 1. On the Library screen, open the top-bar overflow menu.
            finger.show(targets.center(TARGET_MORE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MORE))
            finger.tap()
            menuOpen = true
            delay(900)

            // 2. Tap Quick capture in the menu.
            finger.moveTo(targets.center(TARGET_MENU_ITEM))
            finger.tap()
            menuOpen = false
            dialogOpen = true
            dialogScroll.state.scrollTo(0)
            delay(1000)

            // 3. Tap the front (question) field.
            finger.moveTo(targets.center(TARGET_FRONT))
            finger.tap()
            delay(450)

            // 4. Type the question, in the same 4 steps and at the same
            // per-step delay as the character-count version.
            for (step in 1..4) {
                frontFraction = step / 4f
                delay(140)
            }
            delay(700)

            // 5. Tap the back (answer) field. Typing the front pushed it
            // down the scrolling dialog, so scroll it back into view first.
            finger.hide()
            dialogScroll.scrollToTarget(targets, TARGET_BACK)
            finger.show(targets.center(TARGET_BACK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BACK))
            finger.tap()
            delay(400)

            // 6. Type the answer, in 3 steps.
            for (step in 1..3) {
                backFraction = step / 3f
                delay(140)
            }
            delay(700)

            // 7. Tap the tag field, scrolling it into view first.
            finger.hide()
            dialogScroll.scrollToTarget(targets, TARGET_TAG)
            finger.show(targets.center(TARGET_TAG) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_TAG))
            finger.tap()
            delay(350)

            // 8. Type a tag, in 2 steps.
            for (step in 1..2) {
                tagFraction = step / 2f
                delay(140)
            }
            delay(700)

            // 9. Tap Save card.
            finger.moveTo(targets.center(TARGET_SAVE))
            finger.tap()
            delay(250)
            dialogOpen = false
            saved = true
            delay(1700)

            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        LibraryFrame(
            saved = saved,
            listScroll = listScroll,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (menuOpen) {
            OverflowMenuFrame(
                targets = targets,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 4.dp)
            )
        }

        if (dialogOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            QuickCaptureDialogFrame(
                frontFraction = frontFraction,
                backFraction = backFraction,
                tagFraction = tagFraction,
                dialogScroll = dialogScroll,
                paperName = R.string.demo_quick_capture_paper_name,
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
private fun LibraryFrame(
    saved: Boolean,
    listScroll: DemoScroll,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top app bar, like the real Library screen.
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
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .demoTarget(targets, TARGET_MORE)
                            .size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.library_more_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                // The real library list (LazyColumn, 16dp content padding,
                // 88dp bottom padding for the FAB) as a scroll viewport.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .viewport(listScroll)
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickCapturePaperCard(
                        paperName = R.string.demo_quick_capture_paper_name,
                        questions = FIRST_QUESTIONS,
                        minutes = FIRST_MINUTES,
                        negative = FIRST_NEGATIVE,
                        due = 3,
                        fresh = 2
                    )
                    QuickCapturePaperCard(
                        paperName = R.string.demo_quick_capture_paper_name_2,
                        questions = SECOND_QUESTIONS,
                        minutes = SECOND_MINUTES,
                        negative = SECOND_NEGATIVE,
                        due = 1,
                        fresh = 0
                    )
                }
            }

            // The real add action is a FAB.
            FloatingActionButton(
                onClick = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.new_paper)
                )
            }

            if (saved) {
                // The saved confirmation is a UiMessage on the message bus, so
                // the real app shows it as the app's own snackbar. The colours
                // and the position are the snackbar's, and the copy is its.
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 24.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = stringResource(R.string.of_quick_capture_saved),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    )
                }
            }
        }
    }
}

/** A paper card, modelled on the real library card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCapturePaperCard(
    @StringRes paperName: Int,
    questions: Int,
    minutes: Int,
    negative: Double,
    due: Int,
    fresh: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(paperName),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    // The real card's summary line (questions · minutes ·
                    // negative, zero terms dropped), never a category meta.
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
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = stringResource(R.string.show_categories)
                    )
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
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
                Text(
                    when {
                        due > 0 && fresh > 0 -> stringResource(R.string.paper_study_due_new, due, fresh)
                        due > 0 -> stringResource(R.string.paper_study_due, due)
                        fresh > 0 -> stringResource(R.string.paper_study_new, fresh)
                        else -> stringResource(R.string.study)
                    }
                )
            }

            Spacer(Modifier.height(8.dp))
            // Mirrors the real paper card's action row exactly as shipped:
            // Test and Browse are labelled buttons, everything else is
            // icon-only, and Add question sits icon-only after Browse. The
            // leech and Mistakes icons only appear on a real card when their
            // counts are non-zero; these demo papers have neither, so — like
            // a real card with zero leeches and mistakes — they are omitted.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(onClick = {}) {
                    Icon(Icons.Default.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_test))
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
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
                // Add question: icon-only, positioned after Browse (the real
                // card's compact Add IconButton), labelled only by its
                // content description — no visible text, no Button.
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question)
                    )
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.CreateNewFolder,
                        contentDescription = stringResource(R.string.add_category)
                    )
                }
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit_paper)
                    )
                }
                // Every real card ends with the overflow that opens Move
                // up/down/Delete.
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.of_more_actions)
                    )
                }
            }
        }
    }
}
/** The top-bar overflow menu, like the real Library screen menu. */
@Composable
private fun OverflowMenuFrame(
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.width(220.dp),
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_MENU_ITEM)
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.quick_capture_action),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.reload_sample_paper),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** A faithful stand-in for the real Quick capture dialog. */
@Composable
private fun QuickCaptureDialogFrame(
    frontFraction: Float,
    backFraction: Float,
    tagFraction: Float,
    dialogScroll: DemoScroll,
    @StringRes paperName: Int,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val fullFront = stringResource(R.string.demo_quick_capture_front_value)
    val fullBack = stringResource(R.string.demo_quick_capture_back_value)
    val fullTag = stringResource(R.string.demo_quick_capture_tag_value)

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        // Height-bounded like the real dialog: the fields scroll in the
        // bounded text slot (QuickCaptureDialog.kt:94) while Cancel/Save
        // stay pinned below.
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Text(
                text = stringResource(R.string.of_quick_capture_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(16.dp))

            Column(modifier = Modifier.weight(1f).viewport(dialogScroll)) {
            OutlinedTextField(
                value = fullFront.substring(0, (fullFront.length * frontFraction).toInt()),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.of_quick_capture_front)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_FRONT)
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = fullBack.substring(0, (fullBack.length * backFraction).toInt()),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.of_quick_capture_back)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_BACK)
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = stringResource(paperName),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.of_quick_capture_paper)) },
                trailingIcon = {
                    IconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(Modifier.height(8.dp))

            // With no category selected the real field is the editable
            // new-category name box (readOnly only once a category is
            // chosen, QuickCaptureDialog.kt:172) — the demo's state.
            OutlinedTextField(
                value = "",
                onValueChange = {},
                label = { Text(stringResource(R.string.of_quick_capture_category)) },
                trailingIcon = {
                    IconButton(onClick = {}, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = fullTag.substring(0, (fullTag.length * tagFraction).toInt()),
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.of_quick_capture_tag)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_TAG),
                singleLine = true
            )

            }
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_SAVE)
                ) {
                    Text(stringResource(R.string.of_quick_capture_save))
                }
            }
        }
    }
}
