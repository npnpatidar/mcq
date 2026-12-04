package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchKindPill
import com.mcqapp.ui.common.matchFieldLabelRes
import com.mcqapp.ui.common.orderedMatchFields
import kotlinx.coroutines.delay

/** The Tags chip the script taps to leave tags out of the search. */
private const val TARGET_TAGS = "tags"

/**
 * The "Match in" field ticks of Browse/Search, played as a small scene.
 *
 * A search can be limited to chosen fields. The scene shows every field ticked
 * (the "All six" state) while a tag search finds a question and labels the
 * match "In a tag"; then the finger unticks Tags and the result disappears,
 * because the search no longer looks in tags. The chip labels and the match
 * pill come from the real search strings and composables.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light
 * and dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun MatchInFieldsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The fields the search is allowed to match. "All six" means every field.
    var selected by remember { mutableStateOf(MatchField.All) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: all fields ticked, the match visible, and
            // the finger gone — a clear picture of the "All six" state.
            selected = MatchField.All
            finger.hide()
        },
        script = {
            // One pass, reset at the top so a restart is identical to the first run.
            selected = MatchField.All
            finger.hide()
            delay(900)
            // The learner unticks Tags so the search no longer looks in tags.
            finger.show(targets.center(TARGET_TAGS) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_TAGS))
            finger.tap()
            selected = MatchField.All - MatchField.TAGS
            delay(2600)
            finger.hide()
            delay(600)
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

/** The search query, the Match-in chips, and the result that changes with them. */
@Composable
private fun MatchInFieldsScene(
    selected: Set<MatchField>,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val tagsSelected = MatchField.TAGS in selected
    Column(
        modifier = modifier
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // The search query this scene is matching against (a tag name).
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = stringResource(R.string.demo_match_in_fields_query),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }

        MatchInChipsRow(selected = selected, targets = targets)

        if (tagsSelected) {
            MatchResultCard()
        } else {
            Text(
                text = stringResource(R.string.no_matches),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
            )
        }
    }
}

/** The "Match in" label and field chips, mirroring the real search controls. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchInChipsRow(
    selected: Set<MatchField>,
    targets: DemoTargets
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            stringResource(R.string.search_match_in),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp, top = 8.dp)
        )
        // "All six" selects every field again. Selected when every field is ticked.
        FilterChip(
            selected = selected == MatchField.All,
            onClick = {},
            label = {
                Text(
                    stringResource(R.string.search_match_all_six),
                    style = MaterialTheme.typography.labelSmall
                )
            }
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

/** The matching question, labelled with the field it was found in. */
@Composable
private fun MatchResultCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.demo_match_in_fields_card_question),
                style = MaterialTheme.typography.bodyMedium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                MatchKindPill(kind = MatchField.TAGS, isFlashcard = false)
            }
        }
    }
}
