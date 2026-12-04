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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Show questions" control on the passage card. */
private const val TARGET_SHOW_QUESTIONS = "show-questions"

/** The first member row, which opens the question in Browse. */
private const val TARGET_MEMBER = "member-row"

/**
 * Passages manager, played as a small scene a script loops through.
 *
 * A passage keeps a group of questions together. In Passages the learner can
 * scope the list, expand a passage to see its member questions, and tap a
 * member to open it in Browse. The scene shows that real path: the Passages
 * list shows the sample passage, the learner expands its members, then taps a
 * member and Browse opens on that question.
 *
 * The final frame leaves the question opened in Browse, so a parked stage
 * still shows the end of the flow.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun PassagesManagerDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var expanded by remember { mutableStateOf(false) }
    var openedInBrowse by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the member was opened in Browse.
            expanded = true
            openedInBrowse = true
            finger.hide()
        },
        script = {
            expanded = false
            openedInBrowse = false
            finger.hide()
            delay(700)
            // 1. Expand the passage to see its member questions.
            finger.show(targets.center(TARGET_SHOW_QUESTIONS) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_SHOW_QUESTIONS))
            finger.tap()
            expanded = true
            delay(1200)
            // 2. Tap a member to open it in Browse.
            finger.moveTo(targets.center(TARGET_MEMBER))
            finger.tap()
            openedInBrowse = true
            delay(2200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (openedInBrowse) {
            OpenedMemberInBrowse(modifier = Modifier.fillMaxSize())
        } else {
            PassagesListFrame(
                expanded = expanded,
                targets = targets,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/** The Passages screen with the scope control and the sample passage card. */
@Composable
private fun PassagesListFrame(
    expanded: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        Text(
            text = stringResource(R.string.passages),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        // The scope trigger, like the real Passages screen: one control that
        // shows the current paper/category scope.
        Surface(
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.search_filter_all_papers),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        PassageCard(
            expanded = expanded,
            targets = targets,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** One passage card, mirroring the real Passages screen row. */
@Composable
private fun PassageCard(
    expanded: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val memberCount = 2
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_passages_manager_passage_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.passage_member_count, memberCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                // The reorder controls shown on the real row (display only).
                Icon(
                    imageVector = Icons.Default.KeyboardArrowUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_SHOW_QUESTIONS)
            ) {
                Text(
                    text = stringResource(
                        if (expanded) R.string.hide_passage_questions
                        else R.string.show_passage_questions,
                        memberCount
                    ),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (expanded) {
                HorizontalDivider()
                MemberRow(
                    index = 1,
                    text = stringResource(R.string.demo_passages_manager_member_one),
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_MEMBER)
                )
                MemberRow(
                    index = 2,
                    text = stringResource(R.string.demo_passages_manager_member_two),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** A member question row, like the real Passages screen member list. */
@Composable
private fun MemberRow(index: Int, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.editor_index, index),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // The real row has an unassign action; shown as context only.
        Icon(
            imageVector = Icons.Default.LinkOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 8.dp)
                .size(18.dp)
        )
    }
}

/** The Browse view after tapping a member: the question opened in context. */
@Composable
private fun OpenedMemberInBrowse(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.browse),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_passages_manager_member_one),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.in_passage_label,
                        stringResource(R.string.demo_passages_manager_passage_title)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}
