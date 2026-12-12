package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The Checklist icon (labelled "Select") that enters selection mode. */
private const val TARGET_SELECT = "select"

/** The checkbox row for the first question. */
private const val TARGET_ROW_ONE = "row-1"

/** The checkbox row for the second question. */
private const val TARGET_ROW_TWO = "row-2"

/** The overflow button that opens the bulk-actions menu. */
private const val TARGET_OVERFLOW = "overflow"

/** The option lines of the first row, drawn with their text. */
private val ROW_ONE_OPTIONS = listOf(
    R.string.demo_selection_bulk_q1_a,
    R.string.demo_selection_bulk_q1_b,
    R.string.demo_selection_bulk_q1_c,
    R.string.demo_selection_bulk_q1_d
)

/** A liquid and a solid are the correct statements of the first row. */
private val ROW_ONE_CORRECT = listOf(false, true, true, false)

/** The explanation of the first row (q-sci-1), drawn under its lightbulb. */
private val EXPLANATION_ONE = R.string.demo_selection_bulk_explanation_q1

/** The explanation of the second row (q-sci-2), drawn under its lightbulb. */
private val EXPLANATION_TWO = R.string.demo_selection_bulk_explanation_q2

/** The option lines of the second row, drawn with their text. */
private val ROW_TWO_OPTIONS = listOf(
    R.string.demo_selection_bulk_q2_a,
    R.string.demo_selection_bulk_q2_b,
    R.string.demo_selection_bulk_q2_c,
    R.string.demo_selection_bulk_q2_d
)

/** A molecule of water holds three atoms, so the third line is correct. */
private val ROW_TWO_CORRECT = listOf(false, false, true, false)

/**
 * The selection-and-bulk-action feature in Browse, played as a scene a script
 * loops through.
 *
 * Selection mode is entered through the top bar's Checklist icon, whose
 * content description is Select (never a long-press). Once in selection
 * mode, the learner ticks questions, then uses
 * the overflow menu for bulk actions such as bookmarking, adding a tag,
 * duplicating, or assigning to a passage. The top bar also offers direct
 * actions like Edit, Move, Export and Delete for the selected set. Changing the
 * filter or category clears the selection so an action never applies to hidden
 * questions.
 *
 * The scene shows the real entry affordance and the real bulk-action menu, drawn
 * with the app's theme tokens so it reads in light and dark, at every text size
 * and in both languages. The stage clears semantics and carries the written
 * description instead, because an animation cannot be read.
 */
@Composable
internal fun SelectionBulkDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedOne by remember { mutableStateOf(false) }
    var selectedTwo by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }
    val menuScroll = remember { DemoScroll() }

    val selectedCount = listOf(selectedOne, selectedTwo).count { it }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: selection mode with two questions picked and
            // the bulk-action menu open, so a parked stage shows the outcome.
            selectionMode = true
            selectedOne = true
            selectedTwo = true
            menuOpen = true
            finger.hide()
        },
        script = {
            // One pass. Reset at the top so a restart is identical to the first run.
            selectionMode = false
            selectedOne = false
            selectedTwo = false
            menuOpen = false
            scroll.state.animateScrollTo(0)
            menuScroll.state.animateScrollTo(0)
            finger.hide()
            // Hold the normal Browse screen so the starting point is clear.
            delay(1100)
            // 1. Enter selection mode through the Checklist icon (the real affordance).
            finger.show(targets.center(TARGET_SELECT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SELECT))
            finger.tap()
            selectionMode = true
            delay(1000)
            // 2. Scroll the first row's checkbox into view and pick it. Only
            // the Checkbox toggles a selection on the real screen, so the
            // finger target is the checkbox itself, never the row or stem.
            scroll.scrollToTarget(targets, TARGET_ROW_ONE)
            finger.moveTo(targets.center(TARGET_ROW_ONE))
            finger.tap()
            selectedOne = true
            delay(800)
            // 3. Scroll the second row's checkbox into view and pick it.
            scroll.scrollToTarget(targets, TARGET_ROW_TWO)
            finger.moveTo(targets.center(TARGET_ROW_TWO))
            finger.tap()
            selectedTwo = true
            delay(900)
            // 4. Open the overflow menu to act on the selected questions.
            finger.moveTo(targets.center(TARGET_OVERFLOW))
            finger.tap()
            menuOpen = true
            delay(2800)
            finger.hide()
            delay(900)
        }
    )

    // Where the scene root and the overflow button sit in root coordinates,
    // so the bulk menu hangs under the button that opened it instead of being
    // pinned by a guessed offset.
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var overflowBounds by remember { mutableStateOf(Rect.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .demoRoot(targets)
            .onGloballyPositioned {
                rootBounds = it.boundsInRoot()
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoBrowseTopBar(
                selectionMode = selectionMode,
                selectedCount = selectedCount,
                targets = targets,
                onOverflowPlaced = { overflowBounds = it }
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
            // The question list scrolls under the fixed top bar, bulk action
            // and search row, as the real Browse LazyColumn does.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
            ) {
                DemoBrowseQuestionCard(
                    targets = targets,
                    targetName = TARGET_ROW_ONE,
                    index = 1,
                    selectionMode = selectionMode,
                    selected = selectedOne,
                    textRes = R.string.demo_selection_bulk_question_one,
                    explanationRes = EXPLANATION_ONE,
                    optionTexts = ROW_ONE_OPTIONS,
                    optionCorrect = ROW_ONE_CORRECT
                )
                DemoBrowseQuestionCard(
                    targets = targets,
                    targetName = TARGET_ROW_TWO,
                    index = 2,
                    selectionMode = selectionMode,
                    selected = selectedTwo,
                    textRes = R.string.demo_selection_bulk_question_two,
                    explanationRes = EXPLANATION_TWO,
                    optionTexts = ROW_TWO_OPTIONS,
                    optionCorrect = ROW_TWO_CORRECT
                )
            }
        }

        // The bulk-action overflow menu, drawn where Browse opens it: under
        // the overflow button, end-aligned to the stage's right edge and
        // width-bounded, so the longest Hindi label can never run past the
        // stage clip the way a content-sized card anchored at the button's
        // left edge could. Its height is bounded to the space below the
        // button and its rows scroll inside that bound, as the real popup
        // menu does.
        if (menuOpen && overflowBounds != Rect.Zero) {
            val topPx = overflowBounds.bottom - rootBounds.top
            val maxMenuHeightPx = (rootBounds.bottom - overflowBounds.bottom).coerceAtLeast(0f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = with(LocalDensity.current) { topPx.toDp() },
                        end = 8.dp
                    )
            ) {
                Card(
                    modifier = Modifier.widthIn(max = 272.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = with(LocalDensity.current) { maxMenuHeightPx.toDp() })
                            .viewport(menuScroll)
                            .padding(vertical = 4.dp)
                    ) {
                        DemoBulkMenuItem(R.string.browse_select_range)
                        DemoBulkMenuItem(R.string.browse_invert_selection)
                        DemoBulkMenuItem(R.string.browse_bulk_bookmark)
                        DemoBulkMenuItem(R.string.r2_browse_add_tag)
                        DemoBulkMenuItem(R.string.browse_bulk_duplicate)
                        DemoBulkMenuItem(R.string.browse_bulk_assign_passage)
                        DemoBulkMenuItem(R.string.browse_bulk_unassign_passage)
                    }
                }
            }
        }

        finger.Draw()
    }
}

/** Top bar: mirrors Browse's real normal and selection-mode affordances. */
@Composable
private fun DemoBrowseTopBar(
    selectionMode: Boolean,
    selectedCount: Int,
    targets: DemoTargets,
    onOverflowPlaced: (Rect) -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 0.dp),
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
                stringResource(R.string.demo_selection_bulk_paper_title)
            },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selectionMode) {
            // Browse's selection bar: the overflow and Select all actions are
            // icons, while Edit, Move, Export and Delete are the real text
            // buttons. Their labels ellipsize on one line, as the real bar's
            // do, so a narrow phone clips instead of wrapping the row taller.
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .demoTarget(targets, TARGET_OVERFLOW)
                    .onGloballyPositioned { onOverflowPlaced(it.boundsInRoot()) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.of_more_actions),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.Default.SelectAll,
                contentDescription = stringResource(R.string.select_all),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 2.dp).size(20.dp)
            )
            DemoSelectionBarAction(R.string.edit)
            DemoSelectionBarAction(R.string.move)
            DemoSelectionBarAction(R.string.export)
            DemoSelectionBarAction(R.string.delete)
        } else {
            // Browse's normal bar is icon-only here: Add, Duplicates (CopyAll)
            // and Select (Checklist) carry no visible text labels; the strings
            // remain their content descriptions. The finger taps the Checklist.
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
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .demoTarget(targets, TARGET_SELECT),
                contentAlignment = Alignment.Center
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

/** One of the selection bar's real text buttons: Edit, Move, Export, Delete. */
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
 * Browse's own search row: the read-only field with its floating label and its
 * trailing clear button, and the filter toggle beside it. A drawn 44 dp box
 * read as the label sitting inside an empty field, which Browse never draws.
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

/** A Browse-style question card with enough detail to read as a real list row. */
@Composable
private fun DemoBrowseQuestionCard(
    targets: DemoTargets,
    targetName: String,
    index: Int,
    selectionMode: Boolean,
    selected: Boolean,
    @StringRes textRes: Int,
    @StringRes explanationRes: Int,
    optionTexts: List<Int>,
    optionCorrect: List<Boolean>
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 5.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            // The category/match header row the real card starts with.
            Text(
                text = stringResource(R.string.demo_selection_bulk_category),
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
                    // card itself has no click), so only the checkbox is the
                    // finger's target — never the stem row around it.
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
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(8.dp))
            optionTexts.forEachIndexed { position, textRes ->
                DemoOptionRow(
                    label = stringResource(textRes),
                    correct = optionCorrect[position]
                )
            }

            // The explanation the real card draws under its lightbulb, in
            // normal and selection mode alike.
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
                    text = stringResource(explanationRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            // The row's action row is hidden while selecting, exactly as Browse
            // hides it: a checkbox row is not the place to act on one question.
            // In normal mode it draws the real six actions, start-aligned in
            // Browse's own order, through the shared row-actions drawing.
            if (!selectionMode) {
                Spacer(Modifier.height(8.dp))
                DrawnRowActions()
            }
        }
    }
}

/** One option line: the real option text with its correct/other marker. */
@Composable
private fun DemoOptionRow(label: String, correct: Boolean) {
    // Real Browse colours only the correct glyph; the option text itself
    // stays onSurface at every correctness.
    val glyphColor = if (correct) verdictColors().correctBorder else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier.padding(start = 28.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (correct) "✓" else "○",
            color = glyphColor,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (correct) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.width(20.dp)
        )
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** One line of the bulk-action overflow menu, drawn with the real string. */
@Composable
private fun DemoBulkMenuItem(@StringRes label: Int) {
    Text(
        text = stringResource(label),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
