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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.common.MatchInFilterChips
import com.mcqapp.ui.common.MatchKindPill
import com.mcqapp.ui.common.toggledAllSix
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The filter-toggle button beside the search field. */
private const val TARGET_FILTER = "filter-toggle"

/** The search field, where the learner types. */
private const val TARGET_SEARCH = "search"

/** The clear button inside the search field. */
private const val TARGET_CLEAR = "clear"

/** The first result row, scrolled into view before the script points at it. */
private const val TARGET_FIRST_ROW = "first-row"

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
    @StringRes val explanationRes: Int,
    val matchesWater: Boolean,
    val options: List<BrowseSearchOption>
)

private val DEMO_RESULTS = listOf(
    DemoResult(
        index = 1,
        textRes = R.string.demo_browse_search_card_other,
        explanationRes = R.string.demo_browse_search_explanation_q1,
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
        explanationRes = R.string.demo_browse_search_explanation_q2,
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
 * The sample tags of the two rows above (sample_paper.json: q-sci-1 carries
 * states-of-matter and multi-correct, q-sci-2 carries atoms and
 * image-question), each once in this two-row list. The tag strip in real
 * Browse lists the tags of the current category scope this way, with a count.
 */
private val DEMO_TAGS = listOf(
    R.string.demo_browse_search_tag_states_of_matter to 1,
    R.string.demo_browse_search_tag_multi_correct to 1,
    R.string.demo_browse_search_tag_atoms to 1,
    R.string.demo_browse_search_tag_image_question to 1
)

/**
 * The Browse search-and-filters feature, played as a scene a script loops
 * through. It follows what a learner does in Browse: start on the normal
 * Browse screen, open the filters, type a word to narrow the list, and clear
 * the search to see everything again. The search field stays where it is the
 * whole time, the same way Browse keeps it sticky above the list.
 *
 * The scene shows the idea, not a live Browse screen: the top bar, the field,
 * the filter panel and the result cards are drawn here, and the script changes
 * their state. The finger never dispatches a touch. Browse commits typed
 * text to the list query only after a 300 ms debounce (BrowseScreen), so the
 * scene holds the previous result set for that wait after the last
 * keystroke — and after clearing — before the narrowed list replaces it.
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
    // The query the list has committed to, lagging the field text by the real
    // 300 ms debounce: the field shows each keystroke at once, the list only
    // follows once typing pauses.
    var committedQuery by remember { mutableStateOf("") }
    val scroll = remember { DemoScroll() }
    // The filter panel's own starting state, as BrowseViewModel seeds it: the
    // search looks in the question text and the correct option only, no card
    // filter is applied (the empty set is "All") and no tag is ticked, so the
    // full list shows. The script never taps these chips; they are drawn at
    // their real defaults, inside the collapsible panel.
    var matchFields by remember { mutableStateOf(MatchField.Default) }
    var cardFilters by remember { mutableStateOf(emptySet<BrowseListFilter>()) }
    var selectedTags by remember { mutableStateOf(emptySet<Int>()) }
    // Tag match mode: false is the fresh default, "match any tag" (OR).
    var tagMatchAll by remember { mutableStateOf(false) }

    val visible = if (committedQuery.isBlank()) DEMO_RESULTS else DEMO_RESULTS.filter { it.matchesWater }

    DemoLoop(
        active = active,
        finalFrame = {
            // The narrowed result is the point of the scene, so the resting
            // frame holds it: "water" typed, only the matching question
            // showing. The filter panel stays tucked away — it is the tallest
            // part of the scene, and the script shows it open at its first
            // step, so the parked frame reads at the app's own text size
            // instead of scaled down by the whole filter strip.
            filtersExpanded = false
            query = DEMO_QUERY
            committedQuery = DEMO_QUERY
            matchFields = MatchField.Default
            cardFilters = emptySet()
            selectedTags = emptySet()
            tagMatchAll = false
            finger.hide()
        },
        script = {
            // One pass. The state is reset at the top so a restart of the loop
            // is identical to its first run: the normal Browse screen, full list
            // visible, filters tucked away, and the list scrolled back to its top.
            filtersExpanded = false
            query = ""
            committedQuery = ""
            matchFields = MatchField.Default
            cardFilters = emptySet()
            selectedTags = emptySet()
            tagMatchAll = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(1200)
            // 1. Open the filters beside the search field.
            finger.show(targets.center(TARGET_FILTER) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_FILTER))
            finger.tap()
            filtersExpanded = true
            delay(1200)
            // 2. Tap the search field and type a word. The field shows each
            // keystroke at once; the list keeps the old result set until the
            // 300 ms debounce after the last keystroke commits the query.
            finger.moveTo(targets.center(TARGET_SEARCH))
            finger.tap()
            delay(350)
            for (i in 1..DEMO_QUERY.length) {
                query = DEMO_QUERY.substring(0, i)
                delay(180)
            }
            delay(300)
            committedQuery = query
            delay(300)
            // Point at the narrowed result, scrolling the list to it first so
            // it sits in the viewport at every stage height.
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_FIRST_ROW)
            delay(200)
            finger.show(targets.center(TARGET_FIRST_ROW))
            delay(1400)
            finger.hide()
            scroll.state.animateScrollTo(0)
            delay(200)
            // 3. Clear the search. The full list comes back, again only after
            // the debounce commits the empty query.
            finger.show(targets.center(TARGET_CLEAR))
            delay(250)
            finger.tap()
            query = ""
            delay(300)
            committedQuery = ""
            delay(1400)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // The top bar, like the real Browse screen: back, title, actions.
            DrawnBrowseTopBar()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // The bulk action sits above the sticky search controls, as
                // real Browse keeps it (between the top bar and the list,
                // above the search field): it covers the whole result set,
                // here the rows the current query shows, and hides itself
                // when that set is empty.
                MatchInBulkBookmarkActions(
                    total = visible.size,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )

                Spacer(Modifier.height(8.dp))

                // The search row, kept above the results the way Browse keeps it
                // sticky: the field takes the space, the filter toggle sits beside it.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DrawnSearchField(
                        query = query,
                        onType = { query = it },
                        onClear = { query = "" },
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

                // The collapsible panel and the result list share the one
                // scrolling region below the sticky search row, as the real
                // list scrolls under the sticky header: at the smallest
                // stage height the expanded panel alone is taller than the
                // stage, so it must be reachable by scrolling, not clipped.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .viewport(scroll)
                ) {
                    // The collapsible filter panel, shown only when expanded, in the
                    // real Browse order: the field-scope chips first, then the card
                    // filters, then the tag strip above the category scope. The
                    // search field above it stays visible either way.
                    if (filtersExpanded) {
                        Spacer(Modifier.height(8.dp))
                        // The field-scope chips, inside the panel like Browse. The
                        // shared control carries no leading heading (the chips name
                        // their own fields), starts at the fresh-search default, and
                        // its All-six chip selects every field from any partial set.
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        ) {
                            MatchInFilterChips(
                                selected = matchFields,
                                onToggle = { field ->
                                    matchFields = if (field in matchFields) {
                                        matchFields - field
                                    } else {
                                        matchFields + field
                                    }
                                },
                                onSelectAll = { matchFields = toggledAllSix(matchFields) }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        // Card filters: multi-select OR, like Browse. Each ticked
                        // chip adds its restriction and unticking removes it, so
                        // chips can combine; the All chip is the reset, shown ticked
                        // only while no restrictive filter is applied.
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DrawnFilterChip(
                                label = stringResource(R.string.r2_browse_filter_all),
                                selected = cardFilters.isEmpty()
                            )
                            DrawnFilterChip(
                                label = stringResource(R.string.r2_browse_filter_no_answer),
                                selected = BrowseListFilter.NO_ANSWER in cardFilters
                            )
                            DrawnFilterChip(
                                label = stringResource(R.string.r2_browse_filter_no_explanation),
                                selected = BrowseListFilter.NO_EXPLANATION in cardFilters
                            )
                            DrawnFilterChip(
                                label = stringResource(R.string.uncategorized),
                                selected = BrowseListFilter.UNCATEGORIZED in cardFilters
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        // The tag strip, above the category scope like Browse: the
                        // clear chip first, then (once at least two tags are ticked)
                        // the any/all mode chip, then one chip per sample tag. No
                        // tag is ticked here, so the strip starts unticked at the
                        // fresh OR default and the mode chip stays hidden.
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val allTagsOn = DEMO_TAGS.isNotEmpty() &&
                                selectedTags.containsAll(DEMO_TAGS.map { it.first }) &&
                                selectedTags.size == DEMO_TAGS.size
                            DrawnFilterChip(
                                label = stringResource(R.string.r2_browse_tag_all),
                                selected = allTagsOn
                            )
                            if (selectedTags.size >= 2) {
                                DrawnFilterChip(
                                    label = stringResource(
                                        if (tagMatchAll) R.string.r2_browse_tag_mode_and
                                        else R.string.r2_browse_tag_mode_or
                                    ),
                                    selected = tagMatchAll
                                )
                            }
                            DEMO_TAGS.forEach { (tagRes, count) ->
                                DrawnFilterChip(
                                    label = stringResource(
                                        R.string.r2_browse_tag_chip,
                                        stringResource(tagRes),
                                        count
                                    ),
                                    selected = tagRes in selectedTags
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // The category scope, below the tag strip: Browse's own
                        // menu-anchored dropdown field, at its fresh "all" value.
                        // The menu it opens lists "All categories" first, the way
                        // Browse's does, and carries no title row of its own.
                        DrawnCategoryScopeField()
                    }

                    Spacer(Modifier.height(10.dp))

                    // The first row draws Browse's full question card: the
                    // category and match-pill header row, the stem, the option
                    // lines with their text, the explanation, and the row's
                    // actions (its move arrows hidden while a query is
                    // committed, exactly as real Browse draws none then). The
                    // second is the compact row below it in the scroll.
                    visible.forEachIndexed { position, result ->
                        DrawnQuestionRow(
                            result = result,
                            compact = position > 0,
                            targets = targets,
                            targetName = if (position == 0) TARGET_FIRST_ROW else null,
                            showMoveArrows = committedQuery.isBlank()
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }

        finger.Draw()
    }
}

/**
 * A drawn stand-in for Browse's top app bar: back arrow, the screen title, and
 * the icon-only actions on the right (Add, Duplicates, Select). The three
 * actions carry no visible wording, exactly as Browse draws them; their
 * content descriptions are what name them.
 */
@Composable
private fun DrawnBrowseTopBar() {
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
                text = stringResource(R.string.demo_browse_search_paper_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = stringResource(R.string.add_question),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.CopyAll,
                    contentDescription = stringResource(R.string.duplicates_title),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Checklist,
                    contentDescription = stringResource(R.string.select),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * A drawn stand-in for Browse's search field. It is not editable: the script
 * owns the text, and the finger is theatre.
 *
 * It is Browse's own OutlinedTextField rather than a drawn box, so the label is
 * the field's own floating label and never text sitting in an empty field, and
 * the clear action is the real trailing IconButton that clears the query and
 * appears only when there is something to clear.
 */
@Composable
private fun DrawnSearchField(
    query: String,
    onType: (String) -> Unit,
    onClear: () -> Unit,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onType,
        label = {
            // singleLine holds the field's text to one line, but the label is
            // a separate Text: Browse's long label (and its Hindi counterpart)
            // must ellipsize rather than wrap the sticky header taller.
            Text(
                stringResource(R.string.search_text_tags_options),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        singleLine = true,
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.demoTarget(targets, TARGET_CLEAR)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(R.string.clear_search)
                    )
                }
            }
        },
        modifier = modifier.demoTarget(targets, TARGET_SEARCH)
    )
}

/**
 * Browse's own category-scope control: a read-only field menu-anchored to an
 * exposed dropdown, trailing icon included. The menu it opens starts at
 * "All categories" the way Browse's does and carries no title row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawnCategoryScopeField() {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = stringResource(R.string.all_categories),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.category)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.all_categories)) },
                onClick = { expanded = false }
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.demo_browse_search_category_science)) },
                onClick = { expanded = false }
            )
        }
    }
}

/** A small stand-in for a filter chip: selected chips are tinted, others outlined. */
@Composable
private fun DrawnFilterChip(label: String, selected: Boolean) {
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
 * A drawn stand-in for one Browse question row. The full card draws what the
 * real row draws: the category and match-pill header row, the index and the
 * stem, the option lines with their text, the explanation under its
 * lightbulb, and the row's actions. The compact row keeps the stem and the
 * options only; it sits below the full card in the scrolling list.
 *
 * [showMoveArrows] is false while a query is committed: real Browse disables
 * question moves for any non-blank query, so the move arrows are not drawn
 * at all on the narrowed row.
 */
@Composable
private fun DrawnQuestionRow(
    result: DemoResult,
    compact: Boolean = false,
    targets: DemoTargets,
    targetName: String? = null,
    showMoveArrows: Boolean = true
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (targetName != null) Modifier.demoTarget(targets, targetName) else Modifier),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (!compact) {
                // The header row: the match pill first when this row is a search
                // hit, then the category title in tertiary, as Browse draws it.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (result.matchesWater) {
                        MatchKindPill(
                            kind = MatchField.QUESTION_TEXT,
                            isFlashcard = false
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = stringResource(R.string.demo_browse_search_category_science),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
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
                        color = if (option.correct) verdictColors().correctBorder
                        else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (option.correct) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.width(20.dp)
                    )
                    Text(
                        text = stringResource(option.textRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (!compact) {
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
                        text = stringResource(result.explanationRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                DrawnRowActions(includeMoveArrows = showMoveArrows)
            }
        }
    }
}

/**
 * One row action icon from a list row — a Browse question row, a passage row
 * or a category row — named for TalkBack with the app's own string for that
 * action. It is a drawing, not a live control: the finger is theatre, so a
 * focusable button that does nothing would only read as broken.
 *
 * Shared by the other list scenes (global search's opened view, the passage
 * and category rows), so every scene draws a row action the same way.
 */
@Composable
internal fun DrawnRowAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    @StringRes labelRes: Int,
    enabled: Boolean = true
) {
    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(labelRes),
            tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        )
    }
}

/**
 * The row actions Browse draws under the card: move up, move down, edit, move
 * to position, bookmark and delete, in Browse's own order.
 */
@Composable
internal fun DrawnRowActions(includeMoveArrows: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (includeMoveArrows) {
            DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
            DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
        }
        DrawnRowAction(Icons.Default.Edit, R.string.edit_question)
        DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.browse_move_to_position)
        DrawnRowAction(Icons.Default.BookmarkBorder, R.string.browse_add_bookmark)
        DrawnRowAction(Icons.Default.Delete, R.string.delete_question)
    }
}
