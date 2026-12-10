package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.common.MatchInFilterChips
import com.mcqapp.ui.common.MatchKindPill
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The search field the script taps before typing. */
private const val TARGET_FIELD = "search-field"

/** The search result the script taps to open it in Browse. */
private const val TARGET_RESULT = "result"

/** The row position the focused question holds in its paper. */
private const val FOCUSED_INDEX = 7

/** One option line of the focused question, with the correct one marked. */
private data class FocusedOption(
    @androidx.annotation.StringRes val textRes: Int,
    val correct: Boolean
)

/**
 * The options of the focused question (sample_paper.json: q-sci-2, three atoms
 * in a molecule of water), the third one correct.
 */
private val FOCUSED_OPTIONS = listOf(
    FocusedOption(R.string.demo_global_search_opt_a, correct = false),
    FocusedOption(R.string.demo_global_search_opt_b, correct = false),
    FocusedOption(R.string.demo_global_search_opt_c, correct = true),
    FocusedOption(R.string.demo_global_search_opt_d, correct = false)
)

/**
 * Global search opening a result in Browse, played as a small scene.
 *
 * A learner opens global search, types a word, sees the matching question from
 * across all papers, and taps the result to open it in Browse — focused and
 * highlighted on that question. The scene starts on the real Search screen, types
 * "molecule" character by character, shows the one matching result, then opens it
 * in Browse on that question.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light and
 * dark, at every text size and in both languages. The stage that hosts it carries
 * the written description instead, because an animation cannot be read.
 */
@Composable
internal fun GlobalSearchDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val query = stringResource(R.string.demo_global_search_query)
    // Real Search opens empty, with its type-to-search hint; the script types
    // the sample query from empty, character by character.
    var typed by remember { mutableStateOf("") }
    val searchScroll = remember { DemoScroll() }
    var showResults by remember { mutableStateOf(false) }
    var showBrowse by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the result has been opened in Browse and the
            // focused question is highlighted.
            typed = query
            showResults = true
            showBrowse = true
            finger.hide()
        },
        script = {
            // Reset to the main Search screen so every pass starts the same way.
            typed = ""
            showResults = false
            showBrowse = false
            finger.hide()
            delay(900)

            // 1. Move to the search field on the main Search screen and tap it.
            finger.show(targets.center(TARGET_FIELD) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_FIELD))
            finger.tap()
            delay(350)

            // 2. Type the query character by character, like a real search.
            for (i in 1..query.length) {
                typed = query.substring(0, i)
                delay(140)
            }
            delay(500)

            // 3. The matching result appears across all papers.
            showResults = true
            delay(1400)

            // 4. Scroll the result into the centre of the results viewport,
            // then tap it to open it in Browse.
            searchScroll.scrollToTarget(targets, TARGET_RESULT)
            finger.moveTo(targets.center(TARGET_RESULT))
            finger.tap()
            showBrowse = true
            delay(2600)
            finger.hide()
            delay(700)
        }
    )

    // The script types `typed` as a growing prefix of the sample query and
    // Clear resets it to empty, so the field shows the query's prefix of
    // that length (a manual edit is overwritten on the next loop pass).
    val fieldText = query.substring(0, typed.length.coerceAtMost(query.length))

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (showBrowse) {
            BrowseFocusedResult(Modifier.fillMaxSize())
        } else {
            SearchMainScreen(
                value = fieldText,
                onType = { typed = it },
                onClear = { typed = "" },
                showResults = showResults,
                scroll = searchScroll,
                targets = targets,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/** The main global Search screen: top bar, field, match-in chips, scope, and results. */
@Composable
private fun SearchMainScreen(
    value: String,
    onType: (String) -> Unit,
    onClear: () -> Unit,
    showResults: Boolean,
    scroll: DemoScroll,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
        // Top bar, like the real Search screen.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.search_all_papers),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // The real search field. It is editable, so its clear button really
        // clears the text the scene typed.
        val hasText = value.isNotEmpty()
        OutlinedTextField(
            value = value,
            onValueChange = onType,
            singleLine = true,
            label = { Text(stringResource(R.string.search_text_or_tags)) },
            trailingIcon = {
                if (hasText) {
                    IconButton(onClick = onClear) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.clear_search)
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, TARGET_FIELD)
        )

        Spacer(Modifier.height(8.dp))

        // Match-in chips, like the real search screen: directly under the
        // field and before the scope trigger, with no leading "Match in"
        // label (the shared control dropped it — the chips name their own
        // fields). Fresh default is question text + correct option only
        // (MatchField.Default, as in SearchUiState); "All six" still resets
        // to every field on the real screen.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            MatchInFilterChips(
                selected = MatchField.Default,
                onToggle = {},
                onSelectAll = {}
            )
        }

        Spacer(Modifier.height(2.dp))

        // The bulk bookmark action the real search screen keeps between the
        // chips and the scope trigger: it covers the whole result set, here the
        // one matching question.
        MatchInBulkBookmarkActions(
            total = if (showResults) 1 else 0,
            allBookmarked = false,
            busy = false,
            onBookmarkAll = {},
            onClearAll = {}
        )

        Spacer(Modifier.height(8.dp))

        Spacer(Modifier.height(6.dp))

        // Scope trigger: "All papers", like the real search screen.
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

        Spacer(Modifier.height(8.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .viewport(scroll)
        ) {
            when {
                value.isBlank() -> {
                    Text(
                        text = stringResource(R.string.followup_search_type_to_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                !showResults -> {
                    Text(
                        text = stringResource(R.string.searching),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    // The live count, in the real screen's own plural form.
                    Text(
                        text = pluralStringResource(R.plurals.search_result_count, 1, 1),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    SearchResultCard(
                        targets = targets,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

        }
        }
    }
}

/** One matching result row, faithful to the real global search result card. */
@Composable
private fun SearchResultCard(targets: DemoTargets, modifier: Modifier = Modifier) {
    // No container colour: the real result card is a plain Card, the same
    // surface as the list behind it.
    Card(
        modifier = modifier.demoTarget(targets, TARGET_RESULT)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                MatchKindPill(
                    kind = MatchField.QUESTION_TEXT,
                    isFlashcard = false,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
                Text(
                    text = stringResource(R.string.demo_global_search_result_question),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.demo_global_search_paper_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.BookmarkBorder,
                contentDescription = stringResource(R.string.browse_add_bookmark),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** The Browse view after the tap: the opened question is focused/highlighted. */
@Composable
private fun BrowseFocusedResult(modifier: Modifier = Modifier) {
    val scroll = remember { DemoScroll() }
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        // Browse top bar with back arrow and paper title.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.demo_global_search_paper_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Browse's normal-mode actions: Add, Duplicates and Select, icon
            // only, exactly as the real bar draws them. There is no search
            // action on Browse — the search lives inside the screen.
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_question),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.CopyAll,
                    contentDescription = stringResource(R.string.duplicates_title),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Checklist,
                    contentDescription = stringResource(R.string.select),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Arrival in Browse keeps its sticky chrome: the bulk action above
        // the search row (with the filter toggle beside the field), exactly
        // as the real screen draws them over the list.
        MatchInBulkBookmarkActions(
            total = 1,
            allBookmarked = false,
            busy = false,
            onBookmarkAll = {},
            onClearAll = {}
        )

        Spacer(Modifier.height(6.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                enabled = false,
                label = {
                    Text(
                        stringResource(R.string.search_text_tags_options),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.r2_browse_show_filters),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // The focused card sits in the scrolling list under the sticky
        // search row, as on the real screen.
        Column(
            modifier = Modifier
                .weight(1f)
                .viewport(scroll)
        ) {
        // The focused question, highlighted the way Browse highlights a
        // deep-linked result (tertiary container). Nothing else is added:
        // the real card draws no subtitle and no pill of its own, so the
        // highlight is the only thing that marks the focused row.
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // The card's own header row: its category in tertiary, the way
                // the real question card starts.
                Text(
                    text = stringResource(R.string.demo_global_search_category),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.editor_index, FOCUSED_INDEX),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = stringResource(R.string.demo_global_search_result_question),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                FOCUSED_OPTIONS.forEach { option ->
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (option.correct) "✓" else "○",
                            color = if (option.correct) verdictColors().correctBorder
                            else MaterialTheme.colorScheme.onTertiaryContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (option.correct) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(20.dp)
                        )
                        Text(
                            text = stringResource(option.textRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Default.Lightbulb,
                        contentDescription = stringResource(R.string.explanation),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp).size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.demo_global_search_explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                BrowseRowActions()
            }
        }
        }
    }
}

/**
 * The row actions Browse draws under the question card: move up, move down,
 * edit, move to position, bookmark and delete, in Browse's own order.
 */
@Composable
private fun BrowseRowActions() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
        DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
        DrawnRowAction(Icons.Default.Edit, R.string.edit_question)
        DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.browse_move_to_position)
        DrawnRowAction(Icons.Default.BookmarkBorder, R.string.browse_add_bookmark)
        DrawnRowAction(Icons.Default.Delete, R.string.delete_question)
    }
}
