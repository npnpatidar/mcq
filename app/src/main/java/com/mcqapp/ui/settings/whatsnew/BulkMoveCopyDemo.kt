package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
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
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The Select affordance in the normal Browse top bar. */
private const val TARGET_SELECT = "select"

/** The first question row's checkbox area. */
private const val TARGET_ROW_ONE = "row-1"

/** The second question row's checkbox area. */
private const val TARGET_ROW_TWO = "row-2"

/** The Move action in the selection bar. */
private const val TARGET_MOVE_ACTION = "move-action"

/** The Copy mode chip inside the move dialog. */
private const val TARGET_COPY_CHIP = "copy-chip"

/** The Move mode chip inside the move dialog. */
private const val TARGET_MOVE_CHIP = "move-chip"

/** The destination-paper field inside the move dialog. */
private const val TARGET_PAPER_FIELD = "paper-field"

/** The other-paper option in the paper dropdown. */
private const val TARGET_DEST_PAPER = "dest-paper"

/** A destination category the script confirms. */
private const val TARGET_DESTINATION = "destination-algebra"

/** The option lines of the first row, drawn with their text. */
private val ROW_ONE_OPTIONS = listOf(
    R.string.demo_bulk_move_copy_q1_a,
    R.string.demo_bulk_move_copy_q1_b,
    R.string.demo_bulk_move_copy_q1_c,
    R.string.demo_bulk_move_copy_q1_d
)

/** A liquid and a solid are the correct statements of the first row. */
private val ROW_ONE_CORRECT = listOf(false, true, true, false)

/** The option lines of the second row, drawn with their text. */
private val ROW_TWO_OPTIONS = listOf(
    R.string.demo_bulk_move_copy_q2_a,
    R.string.demo_bulk_move_copy_q2_b,
    R.string.demo_bulk_move_copy_q2_c,
    R.string.demo_bulk_move_copy_q2_d
)

/** A molecule of water holds three atoms, so the third line is correct. */
private val ROW_TWO_CORRECT = listOf(false, false, true, false)

/**
 * Bulk Move/Copy in Browse, played as a scene a script loops through.
 *
 * In Browse the learner starts on the normal question list, taps Select to
 * enter selection mode, picks the questions to move, taps Move, chooses Move or
 * Copy, picks a destination paper, then picks a destination category. Moving to
 * another paper warns that the schedule and review history move with the cards,
 * and discloses that a destination card that already exists keeps its own
 * history while the source history for that question is discarded. The
 * confirmation names how many questions moved.
 *
 * The scene shows that real flow from the main Browse screen through the move
 * confirmation. It uses the real sample questions (q-sci-1, q-sci-2) and the
 * real Move/Copy dialog strings and disclosure. The final frame leaves the
 * moved confirmation visible so a parked stage still explains the feature.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun BulkMoveCopyDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedOne by remember { mutableStateOf(false) }
    var selectedTwo by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    var showPaperMenu by remember { mutableStateOf(false) }
    var moveIsCopy by remember { mutableStateOf(false) }
    var paperPicked by remember { mutableStateOf(false) }
    var showConfirmation by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }
    val dialogScroll = remember { DemoScroll() }

    val selectedCount = listOf(selectedOne, selectedTwo).count { it }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the moved confirmation is visible after the
            // full flow, so a parked stage shows the end result. The move has
            // left the selection, so Browse is back in its normal mode and its
            // bar is icon-only again, exactly as the real screen is once the
            // questions have moved away.
            selectionMode = false
            selectedOne = false
            selectedTwo = false
            showDialog = false
            showPaperMenu = false
            moveIsCopy = false
            paperPicked = true
            showConfirmation = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run: the normal Browse screen, nothing selected.
            selectionMode = false
            selectedOne = false
            selectedTwo = false
            showDialog = false
            showPaperMenu = false
            moveIsCopy = false
            paperPicked = false
            showConfirmation = false
            scroll.state.animateScrollTo(0)
            dialogScroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)

            // 1. Normal Browse list is visible. Enter selection mode via Select.
            finger.show(targets.center(TARGET_SELECT) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_SELECT))
            finger.tap()
            selectionMode = true
            delay(900)

            // 2. Scroll the first row's checkbox into view and pick it. Only
            // the Checkbox toggles selection in real Browse, so the finger
            // target is the checkbox itself.
            scroll.scrollToTarget(targets, TARGET_ROW_ONE)
            finger.moveTo(targets.center(TARGET_ROW_ONE))
            finger.tap()
            selectedOne = true
            delay(700)

            // 3. Scroll the second row's checkbox into view and pick it.
            scroll.scrollToTarget(targets, TARGET_ROW_TWO)
            finger.moveTo(targets.center(TARGET_ROW_TWO))
            finger.tap()
            selectedTwo = true
            delay(900)

            // 4. Open the bulk Move action from the selection bar.
            finger.moveTo(targets.center(TARGET_MOVE_ACTION))
            finger.tap()
            showDialog = true
            delay(1200)

            // 5. Show the Copy choice, then return to Move.
            finger.moveTo(targets.center(TARGET_COPY_CHIP))
            finger.tap()
            moveIsCopy = true
            delay(900)
            finger.moveTo(targets.center(TARGET_MOVE_CHIP))
            finger.tap()
            moveIsCopy = false
            delay(800)

            // 6. Pick a different destination paper so the cross-paper warning shows.
            finger.moveTo(targets.center(TARGET_PAPER_FIELD))
            finger.tap()
            showPaperMenu = true
            delay(900)
            finger.moveTo(targets.center(TARGET_DEST_PAPER))
            finger.tap()
            paperPicked = true
            showPaperMenu = false
            delay(1300)

            // 7. Scroll the destination into view inside the dialog's
            // scrolling body (the cross-paper warnings above it may have
            // pushed it below the fold), then pick it to confirm the move.
            dialogScroll.scrollToTarget(targets, TARGET_DESTINATION)
            delay(200)
            finger.moveTo(targets.center(TARGET_DESTINATION))
            finger.tap()
            showDialog = false
            // The move also empties the selection and leaves selection mode,
            // the way Browse does once the questions have moved away: the
            // top bar returns to its normal icon-only state and the rows lose
            // their checkboxes. Only the moved confirmation is left on screen.
            selectedOne = false
            selectedTwo = false
            selectionMode = false
            showConfirmation = true
            delay(2400)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoBrowseTopBar(
                selectionMode = selectionMode,
                selectedCount = selectedCount,
                targets = targets
            )
            // The bulk action above the sticky search row, as real Browse
            // keeps it: it covers the whole result set, here the two rows.
            Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                MatchInBulkBookmarkActions(
                    total = 2,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )
            }
            DemoSearchRow()
            // The question list scrolls under the fixed chrome, as the real
            // Browse LazyColumn does.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
            ) {
                DemoQuestionCard(
                    targets = targets,
                    targetName = TARGET_ROW_ONE,
                    index = 1,
                    selectionMode = selectionMode,
                    selected = selectedOne,
                    textRes = R.string.demo_bulk_move_copy_question_one,
                    optionTexts = ROW_ONE_OPTIONS,
                    optionCorrect = ROW_ONE_CORRECT
                )
                DemoQuestionCard(
                    targets = targets,
                    targetName = TARGET_ROW_TWO,
                    index = 2,
                    selectionMode = selectionMode,
                    selected = selectedTwo,
                    textRes = R.string.demo_bulk_move_copy_question_two,
                    optionTexts = ROW_TWO_OPTIONS,
                    optionCorrect = ROW_TWO_CORRECT,
                    compact = true
                )
            }
        }

        if (showDialog) {
            MoveDialogFrame(
                targets = targets,
                dialogScroll = dialogScroll,
                selectedCount = selectedCount,
                moveIsCopy = moveIsCopy,
                paperPicked = paperPicked,
                showPaperMenu = showPaperMenu,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }

        if (showConfirmation) {
            MovedConfirmation(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(10.dp)
            )
        }

        finger.Draw()
    }
}

/** Top bar: mirrors Browse's real normal and selection-mode affordances. */
@Composable
private fun DemoBrowseTopBar(
    selectionMode: Boolean,
    selectedCount: Int,
    targets: DemoTargets
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, top = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (selectionMode) Icons.Default.Close
            else Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(10.dp)
        )
        Text(
            text = if (selectionMode) {
                stringResource(R.string.n_selected, selectedCount)
            } else {
                stringResource(R.string.demo_bulk_move_copy_source_paper)
            },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selectionMode) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.of_more_actions),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp).size(20.dp)
            )
            Icon(
                Icons.Default.SelectAll,
                contentDescription = stringResource(R.string.select_all),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp).size(20.dp)
            )
            DemoSelectionBarAction(R.string.edit)
            TextButton(
                onClick = {},
                modifier = Modifier
                    .padding(horizontal = 1.dp)
                    .demoTarget(targets, TARGET_MOVE_ACTION)
            ) {
                Text(
                    text = stringResource(R.string.move),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DemoSelectionBarAction(R.string.export)
            DemoSelectionBarAction(R.string.delete)
        } else {
            // Icon-only, as on the real Browse top bar: Add, Duplicates and
            // Select each keep their spoken name as the icon's content
            // description, and dropping the visible labels leaves the paper
            // title room beside them.
            Icon(
                Icons.Default.Add,
                contentDescription = stringResource(R.string.add_question),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Icon(
                Icons.Default.CopyAll,
                contentDescription = stringResource(R.string.duplicates_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Icon(
                Icons.Default.Checklist,
                contentDescription = stringResource(R.string.select),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .demoTarget(targets, TARGET_SELECT)
            )
        }
    }
}

/**
 * Browse's own search row: the field with its floating label and its trailing
 * clear button, and the filter toggle beside it. A drawn 44 dp box read as the
 * label sitting inside an empty field, which Browse never draws.
 */
@Composable
private fun DemoSearchRow() {
    var typed by remember { mutableStateOf("") }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
        Spacer(Modifier.width(6.dp))
        Icon(
            Icons.Default.KeyboardArrowDown,
            contentDescription = stringResource(R.string.r2_browse_show_filters),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(6.dp)
        )
    }
}

/**
 * A Browse-style question card. The full card draws what the real question card
 * draws: its category title at the top, the index and the stem, the option lines
 * with their text, and the row's six actions. The compact row keeps the category,
 * the index and the stem, so the scene still fits the stage.
 */
@Composable
private fun DemoQuestionCard(
    targets: DemoTargets,
    targetName: String,
    index: Int,
    selectionMode: Boolean,
    selected: Boolean,
    @StringRes textRes: Int,
    optionTexts: List<Int>,
    optionCorrect: List<Boolean>,
    compact: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The category title the real card draws at its top, in tertiary.
            Text(
                text = stringResource(R.string.demo_bulk_move_copy_category),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                if (selectionMode) {
                    // The real row's Checkbox, at its own size: a shrunken one
                    // is a control the platform has to expand for the learner.
                    // Only the checkbox toggles selection in real Browse (the
                    // card has no click of its own), so only it is the target.
                    Checkbox(
                        checked = selected,
                        onCheckedChange = null,
                        modifier = Modifier.demoTarget(targets, targetName)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                } else {
                    Text(
                        stringResource(R.string.editor_index, index),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                    )
                }
                Text(
                    text = stringResource(textRes),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                optionTexts.forEachIndexed { position, optionRes ->
                    DemoOptionRow(
                        text = stringResource(optionRes),
                        correct = optionCorrect[position]
                    )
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
                        text = stringResource(R.string.demo_bulk_move_copy_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                // The row's six actions, in Browse's own order. Real Browse
                // hides the whole action row in selection mode (the options
                // above it stay), so picking questions never shows it.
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

/** One option line: the real option text with its correct/other marker. */
@Composable
private fun DemoOptionRow(text: String, correct: Boolean) {
    // Real Browse colours only the correct glyph; the option text itself
    // stays onSurface at every correctness.
    val glyphColor = if (correct) verdictColors().correctBorder
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.padding(start = 28.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (correct) "✓" else "○",
            color = glyphColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (correct) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(20.dp)
        )
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** One of the selection bar's real text buttons: Edit, Export, Delete. */
@Composable
private fun DemoSelectionBarAction(@StringRes labelRes: Int) {
    TextButton(
        onClick = {},
        modifier = Modifier.padding(horizontal = 1.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A dialog-like stand-in for the real move/copy picker. It uses the real Move,
 * Copy, paper and cancel strings, the real cross-paper disclosure warnings, and
 * the real move/copy title plural. The destination list is demo content.
 *
 * The dialog body is a bounded scrolling column (title and Cancel stay
 * fixed), so the warnings and destinations are reachable at every stage
 * height. The paper choice is an overlay menu anchored under its field —
 * measured from the field's laid-out bounds, at the fixed stage's scale of
 * 1 — never an inline block that grows the dialog and shifts its content,
 * exactly as the real DropdownMenu overlays instead of reflowing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MoveDialogFrame(
    targets: DemoTargets,
    dialogScroll: DemoScroll,
    selectedCount: Int,
    moveIsCopy: Boolean,
    paperPicked: Boolean,
    showPaperMenu: Boolean,
    modifier: Modifier = Modifier
) {
    val paperName = when (paperPicked) {
        true -> stringResource(R.string.demo_bulk_move_copy_other_paper)
        false -> stringResource(R.string.demo_bulk_move_copy_source_paper)
    }
    var boxBounds by remember { mutableStateOf(Rect.Zero) }
    var fieldBounds by remember { mutableStateOf(Rect.Zero) }
    Card(
        modifier = modifier.fillMaxWidth().fillMaxHeight(0.88f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Text(
                pluralStringResource(
                    if (moveIsCopy) R.plurals.copy_n_questions_to else R.plurals.move_n_questions_to,
                    selectedCount,
                    selectedCount
                ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { boxBounds = it.boundsInRoot() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .viewport(dialogScroll)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !moveIsCopy,
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_MOVE_CHIP),
                            label = { Text(stringResource(R.string.move)) }
                        )
                        FilterChip(
                            selected = moveIsCopy,
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_COPY_CHIP),
                            label = { Text(stringResource(R.string.copy)) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    ExposedDropdownMenuBox(
                        expanded = showPaperMenu,
                        onExpandedChange = {},
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = paperName,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            label = { Text(stringResource(R.string.paper)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = showPaperMenu)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_PAPER_FIELD)
                                .onGloballyPositioned { fieldBounds = it.boundsInRoot() }
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        )
                        // The menu itself is drawn by the scene as an overlay
                        // below, so it stays inside the stage instead of
                        // opening in its own window.
                        ExposedDropdownMenu(expanded = false, onDismissRequest = {}) { }
                    }
                    if (!moveIsCopy && paperPicked) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.move_cross_paper_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            stringResource(R.string.r2_browse_move_collision_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_DESTINATION)
                    ) {
                        Text(stringResource(R.string.demo_bulk_move_copy_destination_algebra))
                    }
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.demo_bulk_move_copy_destination_geometry))
                    }
                }

                if (showPaperMenu && boxBounds != Rect.Zero && fieldBounds != Rect.Zero) {
                    val topPx = fieldBounds.bottom - boxBounds.top
                    val startPx = fieldBounds.left - boxBounds.left
                    val endPx = boxBounds.right - fieldBounds.right
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = with(LocalDensity.current) { startPx.toDp() },
                                top = with(LocalDensity.current) { topPx.toDp() },
                                end = with(LocalDensity.current) { endPx.toDp() }
                            ),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.demo_bulk_move_copy_source_paper),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            HorizontalDivider()
                            Text(
                                text = stringResource(R.string.demo_bulk_move_copy_other_paper),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .demoTarget(targets, TARGET_DEST_PAPER)
                            )
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

/** The confirmation shown after the move. Mirrors the real cross-paper toast. */
@Composable
private fun MovedConfirmation(modifier: Modifier = Modifier) {
    val moved = pluralStringResource(R.plurals.questions_moved_count, 2, 2)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = MaterialTheme.shapes.small,
        shadowElevation = 4.dp
    ) {
        Text(
            text = "$moved ${stringResource(R.string.r2_browse_move_collision_toast)}",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}
