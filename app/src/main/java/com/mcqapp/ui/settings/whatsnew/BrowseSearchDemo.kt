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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
 * One result row in the scene: the question text it shows, and whether it is
 * the card the search narrows to.
 */
private data class DemoResult(@StringRes val textRes: Int, val matchesWater: Boolean)

private val DEMO_RESULTS = listOf(
    DemoResult(R.string.demo_browse_search_card_other, matchesWater = false),
    DemoResult(R.string.demo_browse_search_card_match, matchesWater = true)
)

/**
 * The Browse search-and-filters feature, played as a scene a script loops
 * through. It follows what a learner does in Browse: open the filters, type a
 * word to narrow the list, and clear the search to see everything again. The
 * search field stays where it is the whole time, the same way Browse keeps it
 * sticky above the list.
 *
 * The scene shows the idea, not a live Browse screen: the field, the toggle and
 * the result cards are drawn here, and the script changes their state. The
 * finger never dispatches a touch. A real search in Browse waits a moment
 * before it filters; the scene shows the typed word and the narrowed result
 * right away so the change is easy to follow.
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
            // is identical to its first run.
            filtersExpanded = false
            query = ""
            finger.hide()
            delay(700)
            // 1. Open the filters beside the search field.
            finger.show(targets.center(TARGET_FILTER) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_FILTER))
            finger.tap()
            filtersExpanded = true
            delay(900)
            // 2. Tap the search field and type a word. The list narrows to the
            // question that contains it.
            finger.moveTo(targets.center(TARGET_SEARCH))
            finger.tap()
            query = DEMO_QUERY
            delay(1800)
            // 3. Clear the search. The full list comes back.
            finger.moveTo(targets.center(TARGET_CLEAR))
            finger.tap()
            query = ""
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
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

            if (filtersExpanded) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FakeFilterChip(label = stringResource(R.string.r2_browse_filter_all), selected = true)
                    FakeFilterChip(label = stringResource(R.string.r2_browse_filter_no_answer), selected = false)
                }
            }

            Spacer(Modifier.height(10.dp))

            visible.forEach { result ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        text = stringResource(result.textRes),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        finger.Draw()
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
            .height(48.dp)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .background(MaterialTheme.colorScheme.surface)
            .demoTarget(targets, TARGET_SEARCH)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val label = stringResource(R.string.search_text_tags_options)
        val showingQuery = query.isNotBlank()
        Text(
            text = if (showingQuery) query else label,
            style = MaterialTheme.typography.bodySmall,
            color = if (showingQuery) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showingQuery) {
            Box(
                modifier = Modifier.size(24.dp).demoTarget(targets, TARGET_CLEAR),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = stringResource(R.string.clear_search),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A small, touchless stand-in for a Browse filter chip. */
@Composable
private fun FakeFilterChip(label: String, selected: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val container = if (selected) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surface
    val content = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(shape)
            .background(container)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = content, maxLines = 1)
    }
}
