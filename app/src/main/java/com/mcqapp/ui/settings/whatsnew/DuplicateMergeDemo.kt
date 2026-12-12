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
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import kotlinx.coroutines.delay

/** The icon-only button that opens the duplicate finder (the real top-bar action in Browse). */
private const val TARGET_FIND_DUPLICATES = "find-duplicates"

/** The keeper chip for the second copy; the script selects it. */
private const val TARGET_KEEPER_TWO = "keeper-two"

/** The merge action the script points to (no merge is performed). */
private const val TARGET_MERGE = "merge-action"

/**
 * The duplicate finder in Browse, played as a scene a script loops through.
 *
 * It starts on the main Browse screen so the learner sees where the feature
 * lives: the icon-only Duplicates button (CopyAll icon, content description
 * duplicates_title, no visible label) in the Browse top bar. Tapping that icon
 * opens the duplicate finder, which checks the whole library for exact
 * duplicate questions (findDuplicateGroups reads every question hash in the
 * library, called with no paper argument, so a group can span papers). When
 * duplicates are found, each group shows the copies side by side and the
 * learner chooses which copy to keep. The kept card keeps its study
 * schedule and review history; review history from copies in the same paper
 * is merged into it, while copies in other papers are deleted without their
 * history being folded in. Nothing is removed until an action is chosen.
 *
 * The scene shows that real flow: Browse -> tap the Duplicates icon (the
 * filter panel is never opened for this; Duplicates always sits in the top
 * bar) -> the group appears -> the learner picks the second copy as keeper
 * -> the merge-history action is pointed out. No merge or delete is
 * performed. The
 * final frame leaves the dialog open with the guardrail visible so a parked
 * stage explains the feature clearly.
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
    var loading by remember { mutableStateOf(false) }
    var keeper by remember { mutableIntStateOf(1) }
    val scroll = remember { DemoScroll() }
    val dialogScroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the finder result is open with a keeper
            // chosen and the schedule guardrail visible. No destructive action.
            showDialog = true
            loading = false
            keeper = 2
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Browse screen, panel
            // collapsed and both scroll regions back at their tops.
            showDialog = false
            loading = false
            keeper = 1
            scroll.state.animateScrollTo(0)
            dialogScroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)
            // 1. Point at the icon-only Duplicates button in the Browse top
            // bar — always there, no filter panel needs opening for it.
            finger.show(targets.center(TARGET_FIND_DUPLICATES) + Offset(0f, 140f))
            delay(300)
            // 2. Move to it and tap to open the duplicate finder.
            finger.moveTo(targets.center(TARGET_FIND_DUPLICATES))
            finger.tap()
            showDialog = true
            loading = true
            delay(900)
            // 3. The finder finishes checking and shows the duplicate group.
            loading = false
            delay(1200)
            // 4. Scroll the keeper chips into view and pick the second copy.
            dialogScroll.scrollToTarget(targets, TARGET_KEEPER_TWO)
            delay(200)
            finger.moveTo(targets.center(TARGET_KEEPER_TWO))
            finger.tap()
            keeper = 2
            delay(1200)
            // 5. Scroll to the merge action and point at it (history will go
            // into the kept copy). The action is highlighted by the finger
            // but never performed.
            dialogScroll.scrollToTarget(targets, TARGET_MERGE)
            delay(200)
            finger.moveTo(targets.center(TARGET_MERGE))
            delay(1800)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        BrowseFrame(
            targets = targets,
            scroll = scroll,
            modifier = Modifier.fillMaxSize()
        )

        if (showDialog) {
            // Scrim behind the dialog, like a real AlertDialog.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            DuplicateDialogFrame(
                targets = targets,
                dialogScroll = dialogScroll,
                loading = loading,
                keeper = keeper,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 12.dp, vertical = 16.dp)
            )
        }

        finger.Draw()
    }
}

/**
 * A faithful stand-in for the main Browse screen: top bar with the paper title
 * and the real actions (Add, Duplicates, Select — all icon-only, as in Browse:
 * Add icon, CopyAll icon with duplicates_title as its content description, and
 * Checklist icon with select as its content description; no visible labels),
 * the search field, and a short list of question rows. Only the Duplicates icon
 * is wired as a demo target, and the finger target sits on that icon.
 */
@Composable
private fun BrowseFrame(
    targets: DemoTargets,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top app bar, like the real Browse screen (back, title, actions).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = stringResource(R.string.demo_duplicate_merge_paper_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // Add question icon action (shown in real Browse when a category exists).
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                // Icon-only Duplicates action, as in Browse: the CopyAll icon
                // carries duplicates_title as its content description and there
                // is no visible label. The finger target sits on this icon.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .demoTarget(targets, TARGET_FIND_DUPLICATES),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CopyAll,
                        contentDescription = stringResource(R.string.duplicates_title),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                // Icon-only Select action, as in Browse: the Checklist icon
                // carries select as its content description, with no visible label.
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Checklist,
                        contentDescription = stringResource(R.string.select),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            HorizontalDivider()

            // The bulk action above the sticky search row, as real Browse
            // keeps it: it covers the whole result set, here the three rows.
            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                MatchInBulkBookmarkActions(
                    total = 3,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )
            }

            Spacer(Modifier.height(8.dp))

            // Search field + filter toggle, like Browse's sticky controls.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Browse's own field, with no leading icon: the real search
                // field carries no icon before its label.
                OutlinedTextField(
                    value = "",
                    onValueChange = {},
                    readOnly = true,
                    label = {
                        Text(
                            text = stringResource(R.string.search_text_tags_options),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    enabled = false
                )
                Spacer(Modifier.width(8.dp))
                // The filter toggle: it opens the panel the chips live in.
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.r2_browse_show_filters),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Question rows scroll in the list viewport under the fixed
            // top bar, bulk action and search row. Two share the same text
            // to make the duplicate situation visible in the list before
            // the finder is opened.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
                    .padding(top = 8.dp)
            ) {
            BrowseQuestionRow(
                index = 1,
                questionRes = R.string.demo_duplicate_merge_question_preview
            )
            BrowseQuestionRow(
                index = 2,
                questionRes = R.string.demo_duplicate_merge_other_question
            )
            BrowseQuestionRow(
                index = 3,
                questionRes = R.string.demo_duplicate_merge_question_preview
            )
            }
        }
    }
}

/** A compact question row stand-in, faithful to Browse's card layout. */
@Composable
private fun BrowseQuestionRow(index: Int, @StringRes questionRes: Int) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = stringResource(R.string.editor_index, index),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                text = stringResource(questionRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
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
    dialogScroll: DemoScroll,
    loading: Boolean,
    keeper: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth().fillMaxHeight(0.88f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        // The dialog body scrolls inside its bounded height (the real
        // duplicates dialog is a verticalScroll column): at the smallest
        // stage a two-copy group is taller than the dialog, and the keeper
        // chips and merge action must stay reachable by scrolling to them.
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The real finder's dialog has no close control of its own:
                // the learner dismisses it with the system back action.
                Text(
                    text = stringResource(R.string.duplicates_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(dialogScroll)
            ) {
            if (loading) {
                // The finder shows its spinner and nothing else: no "Loading"
                // word is drawn beside it.
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            } else {
                Text(
                    text = pluralStringResource(R.plurals.duplicates_group_size, 2, 2),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                // The guardrail: the kept card keeps its schedule and review history.
                Text(
                    text = stringResource(R.string.duplicates_kept_schedule),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                // Side-by-side labels, mirroring the real compare columns:
                // each column is labelled Original exactly when it holds the
                // keeper, so picking copy 2 swaps the headers.
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(
                            if (keeper == 1) R.string.duplicates_column_original
                            else R.string.duplicates_column_copy
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (keeper == 2) R.string.duplicates_column_original
                            else R.string.duplicates_column_copy
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
                // Two copies shown side by side (same question text).
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.demo_duplicate_merge_question_preview),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.demo_duplicate_merge_question_preview),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))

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
                Spacer(Modifier.height(6.dp))

                // The actions are visible but never performed in this demo.
                // The merge label carries the keeper's own preview, cut to the
                // 24 characters the real finder shows, with no "#n" of the
                // scene's own.
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_MERGE)
                ) {
                    Text(
                        text = stringResource(
                            R.string.duplicates_merge_history_into,
                            stringResource(R.string.demo_duplicate_merge_keeper_preview)
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.duplicates_delete_others))
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {}) { Text(stringResource(R.string.duplicates_done)) }
                }
            }
            }
        }
    }
}
