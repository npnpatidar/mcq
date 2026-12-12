package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import com.mcqapp.ui.search.backSnippetLabelRes
import kotlinx.coroutines.delay

/** The Tags chip the script taps to leave tags out of the search. */
private const val TARGET_TAGS = "tags"

/** The "All six" chip the script taps to turn every field on. */
private const val TARGET_ALL = "all"

/**
 * The "Match in" field ticks of Browse/Search, played as a small scene.
 *
 * A search can be limited to chosen fields. The scene shows the real Search
 * screen: the search box, the field chips, the scope, the result count and the
 * result rows, each labelled with the field it was found in. A fresh search
 * defaults to question text + correct option only ([MatchField.Default]), so
 * neither sample hit is found yet and the screen says there is no match.
 * Tapping "All six" ticks every field and both hits appear: one matched only in
 * a tag, the other only in a flashcard's answer, which is why its row carries
 * the answer snippet and the flashcard label. Unticking Tags makes the tag hit
 * disappear again, because the search no longer looks in tags, and one result
 * remains; tapping "All six" from that partial state brings every field — and
 * the tag hit — back. The chip labels, the match pill, the count plural and
 * the snippet label come from the real search strings and composables.
 *
 * A tick is not applied at once: real Search debounces the whole request
 * (query, ticks and scope) by 300 ms and shows "Searching…" meanwhile, so the
 * scene holds the previous result set for that wait after each tap and shows
 * the real searching line in its place.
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
    // The selection the results have committed to, lagging the chips by the
    // real 300 ms request debounce, and whether that wait is running.
    var committed by remember { mutableStateOf(MatchField.Default) }
    var searching by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: all fields ticked, the match visible, and
            // the finger gone — a clear picture of the "All six" state the
            // script reaches by tapping the chip, not the fresh default.
            selected = MatchField.All
            committed = MatchField.All
            searching = false
            finger.hide()
        },
        script = {
            // One pass, reset at the top so a restart is identical to the first run.
            selected = MatchField.Default
            committed = MatchField.Default
            searching = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(1100)
            // Default ticks (question text, correct option) do not include
            // Tags, so the tag-only result is not found yet. Tap "All six"
            // to tick every field — from a partial selection it turns all on.
            // The results follow only after the 300 ms debounce, with the
            // real "Searching…" line shown during the wait.
            finger.show(targets.center(TARGET_ALL) + Offset(0f, 140f))
            delay(250)
            finger.moveTo(targets.center(TARGET_ALL))
            delay(120)
            finger.tap()
            selected = MatchField.All
            searching = true
            delay(300)
            committed = MatchField.All
            searching = false
            delay(1800)
            // The learner unticks Tags so the search no longer looks in tags.
            finger.moveTo(targets.center(TARGET_TAGS))
            delay(120)
            finger.tap()
            selected = MatchField.All - MatchField.TAGS
            searching = true
            delay(300)
            committed = MatchField.All - MatchField.TAGS
            searching = false
            delay(1800)
            // With Tags off, the result is gone. Tap "All six" again (still a
            // partial selection, so it turns every field back on).
            finger.moveTo(targets.center(TARGET_ALL))
            delay(120)
            finger.tap()
            selected = MatchField.All
            searching = true
            delay(300)
            committed = MatchField.All
            searching = false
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
            committed = committed,
            searching = searching,
            scroll = scroll,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/**
 * One sample search hit: the field the term matched in, whether the card is a
 * flashcard, its question text and — for a hit found only in the back — the
 * back text the real row turns into a snippet.
 */
private data class MatchInHit(
    val kind: MatchField,
    val isFlashcard: Boolean,
    @StringRes val questionRes: Int,
    /** Set only when the term was found in the back and nowhere else. */
    @StringRes val backRes: Int?
)

/**
 * The two sample hits the scene's query finds: one that matched only in a tag
 * (an MCQ), and one that matched only in the answer (a flashcard, which is why
 * its row carries the flashcard label and the answer snippet). Both use the
 * real screen's own rule for showing the snippet: the term is in the back and
 * in no other field (`QuestionSearch.backSnippet`).
 */
private val DEMO_HITS = listOf(
    MatchInHit(
        kind = MatchField.TAGS,
        isFlashcard = false,
        questionRes = R.string.demo_match_in_fields_card_question,
        backRes = null
    ),
    MatchInHit(
        kind = MatchField.BACK,
        isFlashcard = true,
        questionRes = R.string.demo_match_in_fields_flashcard_question,
        backRes = R.string.demo_match_in_fields_flashcard_answer
    )
)

/** The search screen: bar, query, Match-in chips, scope, and the results that change. */
@Composable
private fun MatchInFieldsScene(
    selected: Set<MatchField>,
    committed: Set<MatchField>,
    searching: Boolean,
    scroll: DemoScroll,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    // A hit is found only when its own field is ticked — the same rule the
    // real screen applies to the SQL's labelled match — and only once the
    // debounced request has committed that tick set.
    val hits = DEMO_HITS.filter { it.kind in committed }
    // The field's own text: null is the scene's sample query, and the clear
    // button empties the field, so no control in the scene does nothing.
    var typed by remember { mutableStateOf<String?>(null) }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface
    ) {
        // The real Search screen keeps its list as the only vertical
        // scrollable: the field, chips, bulk action and scope trigger above
        // it stay fixed, and the results below scroll in this viewport.
        Column(modifier = Modifier.fillMaxSize()) {
            SearchTopBar()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // The search query this scene is matching against (a tag name).
                val hasText = !typed.isNullOrEmpty()
                OutlinedTextField(
                    value = typed ?: stringResource(R.string.demo_match_in_fields_query),
                    onValueChange = { typed = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.search_text_or_tags)) },
                    trailingIcon = {
                        if (hasText) {
                            IconButton(onClick = { typed = "" }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = stringResource(R.string.clear_search)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                MatchInChipsRow(selected = selected, targets = targets)

                // The bulk action covers the whole result set, like the real
                // screen: it is not composed at all when that set is empty.
                MatchInBulkBookmarkActions(
                    total = hits.size,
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

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .viewport(scroll)
                ) {
                    if (searching) {
                        // The real screen's debouncing line: the previous
                        // result set is held, not replaced, until the wait ends.
                        Text(
                            text = stringResource(R.string.searching),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else if (hits.isEmpty()) {
                        // The real screen's own no-matches line: the query is not
                        // blank, and no ticked field matched anything.
                        Text(
                            text = stringResource(R.string.no_matches),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        // The live count, in the real screen's plural form.
                        Text(
                            text = pluralStringResource(
                                R.plurals.search_result_count,
                                hits.size,
                                hits.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        hits.forEach { hit ->
                            MatchResultCard(hit = hit)
                        }
                    }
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

/**
 * One matching question, drawn the way the real Search row draws it: the
 * match-kind pill, the preview capped at two lines, the answer snippet when
 * the term was found only in the back, the flashcard label for a flashcard,
 * the paper title and the bookmark action.
 */
@Composable
private fun MatchResultCard(hit: MatchInHit) {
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
                // Where the term matched, computed by SQL and stamped on the row.
                MatchKindPill(kind = hit.kind, isFlashcard = hit.isFlashcard)
                Text(
                    text = stringResource(hit.questionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    // Two lines, exactly as the real row caps its preview.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // A hit whose only match is in the back says so, with the
                // window backSnippet returns (at most 60 characters around
                // the match, ellipsised at the cut ends — the demo string
                // stores that window, never the whole back), so the row
                // cannot read as a false positive. The label names the
                // card's own kind.
                hit.backRes?.let { backRes ->
                    Text(
                        text = stringResource(
                            backSnippetLabelRes(hit.isFlashcard),
                            stringResource(backRes)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hit.isFlashcard) {
                        Text(
                            stringResource(R.string.r2_flashcard_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.demo_match_in_fields_paper),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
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
