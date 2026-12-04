package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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

/** The Move action in the selection bar. */
private const val TARGET_MOVE_ACTION = "move-action"

/** A destination category the script confirms. */
private const val TARGET_DESTINATION = "destination-algebra"

/**
 * Bulk Move/Copy in Browse, played as a scene a script loops through.
 *
 * In Browse the learner can select questions, tap Move, pick a destination
 * category, and move them there. The same dialog can copy instead of move.
 * When moving to another paper the dialog warns that the schedule and review
 * history move with the cards, and it discloses that a destination card that
 * already exists keeps its own history while the source history for that
 * question is discarded. The confirmation names how many questions moved.
 *
 * The scene shows that real flow: two questions are selected, the learner taps
 * Move, the destination picker opens with the cross-paper disclosure visible,
 * a destination category is tapped, and a moved confirmation appears. The final
 * frame leaves the confirmation visible so a parked stage still explains the
 * feature.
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
    var showDialog by remember { mutableStateOf(false) }
    var showConfirmation by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the moved confirmation is visible, so a
            // parked stage shows the end of the flow.
            showDialog = false
            showConfirmation = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            showDialog = false
            showConfirmation = false
            finger.hide()
            delay(700)
            // 1. Two questions are selected; the learner taps Move.
            finger.show(targets.center(TARGET_MOVE_ACTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MOVE_ACTION))
            finger.tap()
            showDialog = true
            delay(1800)
            // 2. The destination picker is open with the cross-paper disclosure.
            // The learner picks a destination category.
            finger.moveTo(targets.center(TARGET_DESTINATION))
            delay(700)
            finger.tap()
            showDialog = false
            showConfirmation = true
            delay(2200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        SelectionFrame(
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (showDialog) {
            MoveDialogFrame(
                targets = targets,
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

/** A small stand-in for Browse in selection mode with two selected questions. */
@Composable
private fun SelectionFrame(targets: DemoTargets, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                pluralStringResource(R.plurals.demo_bulk_move_copy_selected_count, 2, 2),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_MOVE_ACTION)
            ) {
                Text(stringResource(R.string.move))
            }
        }
        HorizontalDivider()
        Spacer(Modifier.height(6.dp))
        SelectedQuestionRow(textRes = R.string.demo_bulk_move_copy_question_one)
        SelectedQuestionRow(textRes = R.string.demo_bulk_move_copy_question_two)
    }
}

@Composable
private fun SelectedQuestionRow(@androidx.annotation.StringRes textRes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = true, onCheckedChange = null)
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A dialog-like stand-in for the real move/copy picker. It uses the real Move,
 * Copy, paper and cancel strings, the real cross-paper disclosure warnings, and
 * the real move/copy title plural. The destination list is demo content.
 */
@Composable
private fun MoveDialogFrame(targets: DemoTargets, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                pluralStringResource(R.plurals.move_n_questions_to, 2, 2),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text(stringResource(R.string.move)) }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.copy)) }
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = stringResource(R.string.demo_bulk_move_copy_other_paper),
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text(stringResource(R.string.paper)) },
                modifier = Modifier.fillMaxWidth()
            )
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
