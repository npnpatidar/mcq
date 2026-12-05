package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The filter-toggle button beside the search field. */
private const val TARGET_FILTER = "filter-toggle"

/** The search field, where the learner types. */
private const val TARGET_SEARCH = "search"

/** The clear button inside the search field. */
private const val TARGET_CLEAR = "clear"

/** The query the script types: it matches the water question and nothing else here. */
private const val DEMO_QUERY = "water"

/**
 * One result row in the scene: the real question text, its option lines, and
 * which option ids are correct. The data mirrors the bundled sample paper
 * (q-sci-1, q-sci-2) so the scene reads like the real Browse list.
 */
private data class BrowseSearchOption(val label: String, @StringRes val textRes: Int, val correct: Boolean)

private data class DemoResult(
    val index: Int,
    @StringRes val textRes: Int,
    val matchesWater: Boolean,
    val options: List<BrowseSearchOption>
)

private val DEMO_RESULTS = listOf(
    DemoResult(
        index = 1,
        textRes = R.string.demo_browse_search_card_other,
        matchesWater = false,
        options = listOf(
            BrowseSearchOption("A", R.string.demo_browse_search_q1_a, correct = false),
            BrowseSearchOption("B", R.string.demo_browse_search_q1_b, correct = true),
            BrowseSearchOption("C", R.string.demo_browse_search_q1_c, correct = true),
            BrowseSearchOption("D", R.string.demo_browse_search_q1_d, correct = false)
        )
    ),
    DemoResult(
        index = 2,
        textRes = R.string.demo_browse_search_card_match,
        matchesWater = true,
        options = listOf(
            BrowseSearchOption("A", R.string.demo_browse_search_q2_a, correct = false),
            BrowseSearchOption("B", R.string.demo_browse_search_q2_b, correct = false),
            BrowseSearchOption("C", R.string.demo_browse_search_q2_c, correct = true),
            BrowseSearchOption("D", R.string.demo_browse_search_q2_d, correct = false)
        )
    )
)

/**
 * The Browse search-and-filters feature, played as a scene a script loops
 * through. It follows what a learner does in Browse: start on the normal
 * Browse screen, open the filters, type a word to narrow the list, and clear
 * the search to see everything again. The search field stays where it is the
 * whole time, the same way Browse keeps it sticky above the list.
 *
 * The scene shows the idea, not a live Browse screen: the top bar, the field,
 * the filter row and the result cards are drawn here, and the script changes
 * their state. The finger never dispatches a touch. A real search in Browse
 * waits a moment before it filters; the scene shows the typed word and the
 * narrowed result so the change is easy to follow.
 *
 * Everything is drawn from the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun BrowseSearchDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var filtersExpanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val visible = if (query.isBlank()) DEMO_RESULTS else DEMO_RESULTS.filter { it.matchesWater }

    DemoLoop(
        active = active,
        finalFrame = {
            // The narrowed result is the point of the scene, so the resting
            // frame holds it: filters open, "water" typed, only the matching
            // question showing.
            filtersExpanded = true
            query = DEMO_QUERY
            finger.hide()
        },
        script = {
            // One pass. The state is reset at the top so a restart of the loop
            // is identical to its first run: the normal Browse screen, full list
            // visible, filters tucked away.
            filtersExpanded = false
            query = ""
            finger.hide()
            delay(1200)
            // 1. Open the filters beside the search field.
            finger.show(targets.center(TARGET_FILTER) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_FILTER))
            finger.tap()
            filtersExpanded = true
            delay(1200)
            // 2. Tap the search field and type a word. The list narrows to the
            // question that contains it.
            finger.moveTo(targets.center(TARGET_SEARCH))
            finger.tap()
            delay(350)
            for (i in 1..DEMO_QUERY.length) {
                query = DEMO_QUERY.substring(0, i)
                delay(180)
            }
            delay(1600)
            // 3. Clear the search. The full list comes back.
            finger.moveTo(targets.center(TARGET_CLEAR))
            finger.tap()
            query = ""
            delay(1400)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // The top bar, like the real Browse screen: back, then the title.
            FakeBrowseTopBar()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // The search row, kept above the results the way Browse keeps it
                // sticky: the field takes the space, the filter toggle sits beside it.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FakeSearchField(
                        query = query,
                        targets = targets,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .demoTarget(targets, TARGET_FILTER),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (filtersExpanded) Icons.Default.KeyboardArrowUp
                            else Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(
                                if (filtersExpanded) R.string.r2_browse_hide_filters
                                else R.string.r2_browse_show_filters
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // The filter chips row, shown when expanded, like Browse.
                if (filtersExpanded) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FakeFilterChip(
                            label = stringResource(R.string.r2_browse_filter_all),
                            selected = true
                        )
                        FakeFilterChip(
                            label = stringResource(R.string.r2_browse_filter_no_answer),
                            selected = false
                        )
                        FakeFilterChip(
                            label = stringResource(R.string.r2_browse_filter_no_explanation),
                            selected = false
                        )
                        FakeFilterChip(
                            label = stringResource(R.string.uncategorized),
                            selected = false
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                visible.forEach { result ->
                    FakeQuestionRow(result = result)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        finger.Draw()
    }
}

/** A drawn stand-in for Browse's top app bar: back arrow and the screen title. */
@Composable
private fun FakeBrowseTopBar() {
    Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.browse_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A drawn stand-in for Browse's search field. It is not editable: the script
 * owns the text, and the finger is theatre. The clear icon is only shown when
 * there is text to clear, the same as the real field.
 */
@Composable
private fun FakeSearchField(
    query: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .background(MaterialTheme.colorScheme.surface)
            .demoTarget(targets, TARGET_SEARCH)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = stringResource(R.string.search_text_tags_options)
        val showingQuery = query.isNotBlank()
        Text(
            text = if (showingQuery) query else label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (showingQuery) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showingQuery) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .demoTarget(targets, TARGET_CLEAR),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.clear_search),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Spacer(Modifier.width(8.dp))
        }
    }
}

/** A small stand-in for a filter chip: selected chips are tinted, others outlined. */
@Composable
private fun FakeFilterChip(label: String, selected: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val container = if (selected) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surface
    val content = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .clip(shape)
            .background(container)
            .border(1.dp, border, shape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            maxLines = 1
        )
    }
}

/**
 * A drawn stand-in for one Browse question row: index, question text and its
 * options with a correct/other marker, like the real list shows.
 */
@Composable
private fun FakeQuestionRow(result: DemoResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.editor_index, result.index),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = stringResource(result.textRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            result.options.forEach { option ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = if (option.correct) "✓" else "○",
                        color = if (option.correct) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (option.correct) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.width(20.dp)
                    )
                    Text(
                        text = stringResource(option.textRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
