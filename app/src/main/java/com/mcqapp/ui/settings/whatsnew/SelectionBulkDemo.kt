package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Select button that enters selection mode, the real Browse affordance. */
private const val TARGET_SELECT = "select"

/** The checkbox row for the first question. */
private const val TARGET_ROW_ONE = "row-1"

/** The checkbox row for the second question. */
private const val TARGET_ROW_TWO = "row-2"

/** The overflow button that opens the bulk-actions menu. */
private const val TARGET_OVERFLOW = "overflow"

/**
 * The selection-and-bulk-action feature in Browse, played as a scene a script
 * loops through.
 *
 * Selection mode is entered through the Select action in the top bar (never a
 * long-press). Once in selection mode, the learner ticks questions, then uses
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
            finger.hide()
            delay(700)
            // 1. Enter selection mode through the Select action (the real affordance).
            finger.show(targets.center(TARGET_SELECT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SELECT))
            finger.tap()
            selectionMode = true
            delay(800)
            // 2. Pick the first question.
            finger.moveTo(targets.center(TARGET_ROW_ONE))
            finger.tap()
            selectedOne = true
            delay(600)
            // 3. Pick the second question.
            finger.moveTo(targets.center(TARGET_ROW_TWO))
            finger.tap()
            selectedTwo = true
            delay(700)
            // 4. Open the overflow menu to act on the selected questions.
            finger.moveTo(targets.center(TARGET_OVERFLOW))
            finger.tap()
            menuOpen = true
            delay(2200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: mirrors Browse's real selection affordances.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (selectionMode) Icons.Default.Close
                    else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(8.dp)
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
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .demoTarget(targets, TARGET_OVERFLOW),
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
                        modifier = Modifier.padding(8.dp)
                    )
                    TextButton(onClick = {}, modifier = Modifier.padding(end = 0.dp)) {
                        Text(stringResource(R.string.delete))
                    }
                } else {
                    TextButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_SELECT)
                    ) {
                        Text(stringResource(R.string.select))
                    }
                }
            }

            // Two question rows, the ones the script selects.
            DemoBrowseRow(
                targets = targets,
                targetName = TARGET_ROW_ONE,
                index = 1,
                selectionMode = selectionMode,
                selected = selectedOne,
                textRes = R.string.demo_selection_bulk_question_one
            )
            DemoBrowseRow(
                targets = targets,
                targetName = TARGET_ROW_TWO,
                index = 2,
                selectionMode = selectionMode,
                selected = selectedTwo,
                textRes = R.string.demo_selection_bulk_question_two
            )
        }

        // The bulk-action overflow menu, drawn where Browse opens it.
        if (menuOpen) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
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

        finger.Draw()
    }
}

/** A compact Browse-style question row: a checkbox in selection mode, else the index. */
@Composable
private fun DemoBrowseRow(
    targets: DemoTargets,
    targetName: String,
    index: Int,
    selectionMode: Boolean,
    selected: Boolean,
    @androidx.annotation.StringRes textRes: Int,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, targetName)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectionMode) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = null,
                    modifier = Modifier.size(36.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            } else {
                Text(
                    stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** One row of the bulk-action menu, using the real Browse action copy. */
@Composable
private fun DemoBulkMenuItem(textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    )
}
