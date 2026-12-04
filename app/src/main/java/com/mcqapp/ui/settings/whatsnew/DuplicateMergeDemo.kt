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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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

/** The button that opens the duplicate finder. */
private const val TARGET_FIND_DUPLICATES = "find-duplicates"

/** The keeper chip for the second copy; the script selects it. */
private const val TARGET_KEEPER_TWO = "keeper-two"

/**
 * The duplicate finder in Browse, played as a scene a script loops through.
 *
 * Browse can check a paper for exact duplicate questions. When duplicates are
 * found, each group shows the copies side by side and the learner chooses which
 * copy to keep. The kept card keeps its study schedule and review history; the
 * learner can then merge the other copies' history into it or delete the other
 * copies. Nothing is removed until an action is chosen.
 *
 * The scene shows that guardrail: the learner opens the duplicate finder, a
 * group of two identical questions appears, the learner picks the second copy
 * as the keeper, and the schedule-and-history guardrail stays visible. No merge
 * or delete is performed. The final frame leaves the dialog open with the
 * guardrail visible so a parked stage explains the feature clearly.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun DuplicateMergeDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showDialog by remember { mutableStateOf(false) }
    var keeper by remember { mutableIntStateOf(1) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the finder result is open with a keeper
            // chosen and the schedule guardrail visible. No destructive action.
            showDialog = true
            keeper = 2
            finger.hide()
        },
        script = {
            // Reset so every pass starts before the finder is opened.
            showDialog = false
            keeper = 1
            finger.hide()
            delay(700)
            // 1. Tap Duplicate questions to open the finder.
            finger.show(targets.center(TARGET_FIND_DUPLICATES) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_FIND_DUPLICATES))
            finger.tap()
            showDialog = true
            delay(1400)
            // 2. Pick the second copy as the keeper. The guardrail stays visible.
            finger.moveTo(targets.center(TARGET_KEEPER_TWO))
            finger.tap()
            keeper = 2
            delay(2200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        BrowseFrame(
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )

        if (showDialog) {
            DuplicateDialogFrame(
                targets = targets,
                keeper = keeper,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        finger.Draw()
    }
}

/** A small stand-in for Browse with a Duplicate questions action. */
@Composable
private fun BrowseFrame(targets: DemoTargets, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.demo_duplicate_merge_paper_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_FIND_DUPLICATES)
            ) {
                Text(stringResource(R.string.duplicates_title))
            }
        }
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.demo_duplicate_merge_question_preview),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A dialog-like stand-in for the real duplicate finder result. It uses the real
 * duplicate strings: title, group size, keeper chips, schedule guardrail, merge
 * and delete actions, and Done. No merge or delete is ever performed.
 */
@Composable
private fun DuplicateDialogFrame(
    targets: DemoTargets,
    keeper: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.duplicates_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = pluralStringResource(R.plurals.duplicates_group_size, 2, 2),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            // The guardrail: the kept card keeps its schedule and review history.
            Text(
                text = stringResource(R.string.duplicates_kept_schedule),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            // Side-by-side labels, mirroring the real compare columns.
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.duplicates_column_original),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.duplicates_column_copy),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.demo_duplicate_merge_question_preview),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))

            // Keeper choice. Tapping a chip only selects which copy to keep.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = keeper == 1,
                    onClick = {},
                    label = { Text(stringResource(R.string.duplicates_keep_numbered, 1)) }
                )
                FilterChip(
                    selected = keeper == 2,
                    onClick = {},
                    label = { Text(stringResource(R.string.duplicates_keep_numbered, 2)) },
                    modifier = Modifier.demoTarget(targets, TARGET_KEEPER_TWO)
                )
            }
            Spacer(Modifier.height(4.dp))

            // The actions are visible but never performed in this demo.
            TextButton(onClick = {}) {
                Text(
                    text = stringResource(
                        R.string.duplicates_merge_history_into,
                        "#$keeper " + stringResource(R.string.demo_duplicate_merge_question_preview)
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = {}) {
                Text(stringResource(R.string.duplicates_delete_others))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) { Text(stringResource(R.string.duplicates_done)) }
            }
        }
    }
}
