package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.common.MatchKindPill
import com.mcqapp.ui.common.matchFieldLabelRes
import com.mcqapp.ui.common.orderedMatchFields
import kotlinx.coroutines.delay

/** The Tags chip the script taps to leave tags out of the search. */
private const val TARGET_TAGS = "tags"

/** The "All six" chip the script taps to turn every field on. */
private const val TARGET_ALL = "all"

/**
 * The "Match in" field ticks of Browse/Search, played as a small scene.
 *
 * A search can be limited to chosen fields. The scene shows the real Search
 * screen: the search box, the field chips, the scope and result count, and
 * a matching result labelled with the field it was found in. A fresh search
 * defaults to question text + correct option only ([MatchField.Default]), so
 * a tag-only match is not found at first; tapping "All six" ticks every field
 * and the result appears, labelled "In a tag". Unticking Tags makes it
 * disappear again, because the search no longer looks in tags, and tapping
 * "All six" from that partial state brings every field — and the match —
 * back. The chip labels and the match pill come from the real search strings
 * and composables.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light
 * and dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun MatchInFieldsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The fields the search is allowed to match, starting from the real
    // fresh-search default (question text + correct option). "All six"
    // ticks every field; it is not the starting state any more.
    var selected by remember { mutableStateOf(MatchField.Default) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: all fields ticked, the match visible, and
            // the finger gone — a clear picture of the "All six" state the
            // script reaches by tapping the chip, not the fresh default.
            selected = MatchField.All
            finger.hide()
        },
        script = {
            // One pass, reset at the top so a restart is identical to the first run.
            selected = MatchField.Default
            finger.hide()
            delay(1100)
            // Default ticks (question text, correct option) do not include
            // Tags, so the tag-only result is not found yet. Tap "All six"
            // to tick every field — from a partial selection it turns all on.
            finger.show(targets.center(TARGET_ALL) + Offset(0f, 140f))
            delay(250)
            finger.moveTo(targets.center(TARGET_ALL))
            delay(120)
            finger.tap()
            selected = MatchField.All
            delay(1800)
            // The learner unticks Tags so the search no longer looks in tags.
            finger.moveTo(targets.center(TARGET_TAGS))
            delay(120)
            finger.tap()
            selected = MatchField.All - MatchField.TAGS
            delay(1800)
            // With Tags off, the result is gone. Tap "All six" again (still a
            // partial selection, so it turns every field back on).
            finger.moveTo(targets.center(TARGET_ALL))
            delay(120)
            finger.tap()
            selected = MatchField.All
            delay(1600)
            // Linger on the restored match so the "found in a tag" label reads.
            finger.moveTo(targets.center(TARGET_TAGS) + Offset(80f, 220f), durationMillis = 450)
            delay(900)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        MatchInFieldsScene(
            selected = selected,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/** The search screen: bar, query, Match-in chips, scope, and the result that changes. */
@Composable
private fun MatchInFieldsScene(
    selected: Set<MatchField>,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val tagsSelected = MatchField.TAGS in selected
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SearchTopBar()
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // The search query this scene is matching against (a tag name).
                OutlinedTextField(
                    value = stringResource(R.string.demo_match_in_fields_query),
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text(stringResource(R.string.search_text_or_tags)) },
                    trailingIcon = {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                MatchInChipsRow(selected = selected, targets = targets)

                // The bulk action covers the whole result set, like the real screen.
                MatchInBulkBookmarkActions(
                    total = if (tagsSelected) 1 else 0,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )

                // Scope trigger: which cards are searched (kept broad for this scene).
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.search_filter_all_papers),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (tagsSelected) {
                    Text(
                        text = pluralStringResource(R.plurals.search_result_count, 1, 1),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    MatchResultCard()
                } else {
                    Text(
                        text = stringResource(R.string.no_matches),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }
    }
}

/** The top app bar of the real Search screen: back arrow and the screen title. */
@Composable
private fun SearchTopBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back)
            )
        }
        Text(
            text = stringResource(R.string.search_all_papers),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The field chips, mirroring the real search controls (which have no leading label). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchInChipsRow(
    selected: Set<MatchField>,
    targets: DemoTargets
) {
    // Horizontal like the real screen's match-in strip, so the row sits in
    // context instead of wrapping into a tall block.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // No leading "Match in" label: the real control dropped it because
            // the chips name their own fields (see MatchInControls).
            // "All six" selects every field (from the default or any partial
            // selection). Selected only when every field is ticked.
            FilterChip(
                selected = selected == MatchField.All,
                onClick = {},
                label = {
                    Text(
                        stringResource(R.string.search_match_all_six),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier.demoTarget(targets, TARGET_ALL)
            )
            orderedMatchFields.forEach { field ->
                val label = stringResource(matchFieldLabelRes(field))
                val isOn = field in selected
                val chipModifier = if (field == MatchField.TAGS) {
                    Modifier.demoTarget(targets, TARGET_TAGS)
                } else {
                    Modifier
                }
                FilterChip(
                    selected = isOn,
                    onClick = {},
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = chipModifier
                )
            }
        }
    }
}

/** The matching question, labelled with the field it was found in. */
@Composable
private fun MatchResultCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MatchKindPill(kind = MatchField.TAGS, isFlashcard = false)
                Text(
                    text = stringResource(R.string.demo_match_in_fields_card_question),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_match_in_fields_paper),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.browse_add_bookmark)
                )
            }
        }
    }
}
