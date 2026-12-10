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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.data.export.ExportFormat
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The Select (Checklist) icon in the normal Browse top bar. */
private const val TARGET_SELECT = "select"

/** The first question row's checkbox area. */
private const val TARGET_ROW_ONE = "row-1"

/** The second question row's checkbox area. */
private const val TARGET_ROW_TWO = "row-2"

/** The Export action in selection mode. */
private const val TARGET_EXPORT = "export"

/** The format row the finger picks in the chooser. */
private const val TARGET_FORMAT = "format-pdf"

/** The Share action in the chooser (options context). */
private const val TARGET_SHARE = "share"

/** The option lines of the first row, drawn with their text. */
private val ROW_ONE_OPTIONS = listOf(
    R.string.demo_export_share_opt_a,
    R.string.demo_export_share_opt_b,
    R.string.demo_export_share_opt_c,
    R.string.demo_export_share_opt_d
)

/** A liquid and a solid are the correct statements of the first row. */
private val ROW_ONE_CORRECT = listOf(false, true, true, false)

/** The option lines of the second row, drawn with their text. */
private val ROW_TWO_OPTIONS = listOf(
    R.string.demo_export_share_opt_e,
    R.string.demo_export_share_opt_f,
    R.string.demo_export_share_opt_g,
    R.string.demo_export_share_opt_h
)

/** The newton, whose symbol is N, is the SI unit of force. */
private val ROW_TWO_CORRECT = listOf(false, true, false, false)

/**
 * The export/share selection feature, played as a scene a script loops through.
 *
 * It starts on the main Browse screen: the top bar, search row and question
 * list, the same screen a learner uses to read a paper. The script enters
 * selection mode, picks two questions, opens Export, chooses a format in the
 * in-app chooser, then rests on the Save/Share options. The real system picker
 * is never shown.
 *
 * The scene uses the same strings and format metadata the real Browse screen
 * and export dialog use, drawn with the app's theme tokens so it reads in
 * light and dark, at every text size and in both languages. The stage it sits
 * in clears the semantics and carries the written description instead, because
 * an animation cannot be read.
 */
@Composable
internal fun ExportShareDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedFirst by remember { mutableStateOf(false) }
    var selectedSecond by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    var selectedFormat by remember { mutableStateOf(ExportFormat.JSON_INLINE) }
    val scroll = remember { DemoScroll() }
    val formatScroll = remember { DemoScroll() }

    val selectedCount = listOf(selectedFirst, selectedSecond).count { it }

    // Every format the real chooser offers, in the real enum's entry order
    // (JSON_INLINE, ZIP, HTML, HTML_QUIZ, PDF, PDF_ANSWER_KEY, APKG, DOCX):
    // the chooser list scrolls (below) so the later formats stay reachable,
    // exactly as the real dialog's verticalScroll column keeps them so.
    val formats = remember { ExportFormat.entries }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: selection made and the chooser open with a
            // chosen format and the Save/Share actions visible.
            selectionMode = true
            selectedFirst = true
            selectedSecond = true
            dialogOpen = true
            selectedFormat = ExportFormat.PDF
            formatScroll.scrollToTarget(targets, TARGET_FORMAT)
            finger.hide()
        },
        script = {
            // 0. Start on the main Browse screen (normal mode).
            selectionMode = false
            selectedFirst = false
            selectedSecond = false
            dialogOpen = false
            selectedFormat = ExportFormat.JSON_INLINE
            scroll.state.animateScrollTo(0)
            formatScroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)

            // 1. Enter selection mode from the Browse top bar.
            finger.show(targets.center(TARGET_SELECT) + Offset(0f, 140f))
            delay(200)
            finger.moveTo(targets.center(TARGET_SELECT))
            finger.tap()
            selectionMode = true
            delay(800)

            // 2. Scroll the first row's checkbox into view and select it.
            // Only the Checkbox toggles selection in real Browse, so the
            // finger target is the checkbox itself, never the whole card.
            scroll.scrollToTarget(targets, TARGET_ROW_ONE)
            finger.moveTo(targets.center(TARGET_ROW_ONE))
            finger.tap()
            selectedFirst = true
            delay(700)

            // 3. Scroll the second row's checkbox into view and select it.
            scroll.scrollToTarget(targets, TARGET_ROW_TWO)
            finger.moveTo(targets.center(TARGET_ROW_TWO))
            finger.tap()
            selectedSecond = true
            delay(900)

            // 4. Tap Export in the selection bar.
            finger.moveTo(targets.center(TARGET_EXPORT))
            finger.tap()
            delay(500)

            // 5. The format chooser opens.
            dialogOpen = true
            delay(900)

            // 6. Scroll the PDF row (fifth in the real order) into view
            // inside the chooser's scrolling format list, then pick it.
            finger.hide()
            formatScroll.scrollToTarget(targets, TARGET_FORMAT)
            delay(200)
            finger.show(targets.center(TARGET_FORMAT))
            delay(250)
            finger.tap()
            selectedFormat = ExportFormat.PDF
            delay(900)

            // 7. Point to the Share option to show the save/share choices.
            finger.moveTo(targets.center(TARGET_SHARE))
            delay(900)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (selectionMode) {
                SelectionTopBar(
                    selectedCount = selectedCount,
                    targets = targets
                )
            } else {
                BrowseTopBar(targets = targets)
            }

            // The bulk action above the sticky search row, as real Browse
            // keeps it: it covers the whole result set, here the two rows.
            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                MatchInBulkBookmarkActions(
                    total = 2,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )
            }

            // Search row, like the real Browse screen keeps above the list.
            BrowseSearchRow(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DemoQuestionCard(
                    index = 1,
                    selected = selectedFirst,
                    selectionMode = selectionMode,
                    textRes = R.string.demo_export_share_question_one,
                    optionTexts = ROW_ONE_OPTIONS,
                    optionCorrect = ROW_ONE_CORRECT,
                    targetName = TARGET_ROW_ONE,
                    targets = targets
                )
                DemoQuestionCard(
                    index = 2,
                    selected = selectedSecond,
                    selectionMode = selectionMode,
                    textRes = R.string.demo_export_share_question_two,
                    optionTexts = ROW_TWO_OPTIONS,
                    optionCorrect = ROW_TWO_CORRECT,
                    targetName = TARGET_ROW_TWO,
                    targets = targets,
                    compact = true
                )
            }
        }

        if (dialogOpen) {
            // Scrim behind the chooser, so it reads as a dialog like the real one.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                // Title fixed, format list in a height-bounded scrolling
                // column (every format reachable, as in the real dialog's
                // verticalScroll), and the Save/Share actions fixed below.
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.export_n_selected,
                            selectedCount.coerceAtLeast(1),
                            selectedCount.coerceAtLeast(1)
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .viewport(formatScroll)
                    ) {
                        formats.forEach { format ->
                            val baseDescription = stringResource(format.descriptionRes)
                            val caveat = if (format.contentOnlyNoteRes != 0) {
                                stringResource(format.contentOnlyNoteRes)
                            } else {
                                ""
                            }
                            val descriptionWithNote = format.descriptionWithCaveat { id ->
                                if (id == format.contentOnlyNoteRes) caveat else baseDescription
                            }
                            val rowModifier = if (format == ExportFormat.PDF) {
                                Modifier.fillMaxWidth().demoTarget(targets, TARGET_FORMAT)
                            } else {
                                Modifier.fillMaxWidth()
                            }
                            Row(
                                modifier = rowModifier.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                RadioButton(
                                    selected = selectedFormat == format,
                                    onClick = null
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(format.titleRes),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    // Uncapped, as the real dialog draws it: the
                                    // content-only caveat rides in this text and
                                    // a line cap would ellipsise exactly it away.
                                    Text(
                                        text = descriptionWithNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    // Save/Share actions, as in the real export dialog. No system
                    // picker is shown in this demo.
                    // The real dialog's action row: Cancel first, then Save and
                    // Share. The real chooser always offers a way out.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.cancel))
                        }
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.share_save))
                        }
                        TextButton(
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_SHARE)
                        ) {
                            Text(stringResource(R.string.share_share))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}

/** Normal Browse top bar: back, paper title and icon-only main actions. */
@Composable
private fun BrowseTopBar(targets: DemoTargets) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 64 dp, the real TopAppBar's own height.
                .height(64.dp)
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
                text = stringResource(R.string.demo_export_share_paper_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Icon-only, like BrowseScreen: Add, Duplicates and Select are
            // IconButtons named only by their content descriptions. No visible
            // "Duplicates"/"Select" text is drawn here.
            IconButtonStandIn {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButtonStandIn {
                Icon(
                    Icons.Default.CopyAll,
                    contentDescription = stringResource(R.string.duplicates_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButtonStandIn(
                modifier = Modifier.demoTarget(targets, TARGET_SELECT)
            ) {
                Icon(
                    Icons.Default.Checklist,
                    contentDescription = stringResource(R.string.select),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Selection-mode top bar, like Browse shows when questions are selected. */
@Composable
private fun SelectionTopBar(selectedCount: Int, targets: DemoTargets) {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // 64 dp, the real TopAppBar's own height.
                .height(64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.n_selected, selectedCount),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButtonStandIn {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.of_more_actions),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButtonStandIn {
                Icon(
                    Icons.Default.SelectAll,
                    contentDescription = stringResource(R.string.select_all),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TopBarAction(R.string.edit)
            TopBarAction(R.string.move)
            TopBarAction(
                textRes = R.string.export,
                modifier = Modifier.demoTarget(targets, TARGET_EXPORT)
            )
            TopBarAction(R.string.delete)
        }
    }
}

@Composable
private fun TopBarAction(@StringRes textRes: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(horizontal = 6.dp, vertical = 8.dp),
        maxLines = 1
    )
}

@Composable
private fun IconButtonStandIn(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(modifier = modifier.size(40.dp), contentAlignment = Alignment.Center) {
        content()
    }
}

/**
 * Browse's own search row: the field with its floating label and its trailing
 * clear button, and the filter toggle beside it. A drawn 52 dp box read as the
 * label sitting inside an empty field, which Browse never draws.
 */
@Composable
private fun BrowseSearchRow(modifier: Modifier = Modifier) {
    var typed by remember { mutableStateOf("") }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = typed,
            onValueChange = { typed = it },
            label = {
                Text(
                    text = stringResource(R.string.search_text_tags_options),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            trailingIcon = {
                if (typed.isNotEmpty()) {
                    IconButton(onClick = { typed = "" }) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    }
                }
            },
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.r2_browse_show_filters),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * A Browse-style question card. The full card draws what the real question card
 * draws: its category title at the top, the index and the stem, the option
 * lines with their text, and the row's six actions. The compact row keeps the
 * category, the index and the stem, so the scene still fits the stage.
 */
@Composable
private fun DemoQuestionCard(
    index: Int,
    selected: Boolean,
    selectionMode: Boolean,
    @StringRes textRes: Int,
    optionTexts: List<Int> = emptyList(),
    optionCorrect: List<Boolean> = emptyList(),
    targetName: String,
    targets: DemoTargets,
    compact: Boolean = false
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The category title the real card draws at its top, in tertiary.
            Text(
                text = stringResource(R.string.demo_export_share_category),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.Top) {
                if (selectionMode) {
                    // The real row's Checkbox, at its own size: a shrunken one
                    // is a control the platform has to expand for the learner.
                    // Only the checkbox toggles selection in real Browse (the
                    // card has no click of its own), so only it is the target.
                    Checkbox(
                        checked = selected,
                        onCheckedChange = null,
                        modifier = Modifier.padding(end = 4.dp).demoTarget(targets, targetName)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.editor_index, index),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                    )
                }
                Text(
                    text = stringResource(textRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                optionTexts.forEachIndexed { position, optionRes ->
                    val isCorrect = optionCorrect[position]
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (isCorrect) "✓" else "○",
                            color = if (isCorrect) {
                                verdictColors().correctBorder
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isCorrect) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(20.dp)
                        )
                        Text(
                            text = stringResource(optionRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                // The explanation the real card draws under its lightbulb.
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Lightbulb,
                        contentDescription = stringResource(R.string.explanation),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp).size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.demo_export_share_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                // The row's six actions, in Browse's own order, hidden in
                // selection mode exactly as real Browse hides them.
                if (!selectionMode) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
                        DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
                        DrawnRowAction(Icons.Default.Edit, R.string.edit_question)
                        DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.browse_move_to_position)
                        DrawnRowAction(Icons.Default.BookmarkBorder, R.string.browse_add_bookmark)
                        DrawnRowAction(Icons.Default.Delete, R.string.delete_question)
                    }
                }
            }
        }
    }
}
