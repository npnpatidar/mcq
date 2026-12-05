package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchInFilterChips
import kotlinx.coroutines.delay

/** The category scope control in the Browse filter area. */
private const val TARGET_SCOPE_CONTROL = "browse-scope-control"

/** The Chemistry option inside the scope menu. */
private const val TARGET_CHEMISTRY = "browse-scope-chemistry"

/**
 * Category/scope filtering in Browse, played as a scene a script loops through.
 *
 * Browse can be narrowed to one category. The learner opens the category scope
 * control, picks a category from the scope menu, and the list updates right
 * away. This pass shows that real flow on the main Browse screen with the
 * sample "Chemistry" category: the full Browse screen is visible first, then
 * the scope control opens, Chemistry is picked, and the list filters to it.
 *
 * The final frame leaves Chemistry selected with the filtered results visible,
 * so a parked stage still shows the end state of the feature.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun CategoryScopeDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // Whether the scope menu is open.
    var menuOpen by remember { mutableStateOf(false) }
    // The selected category; null means "All categories".
    var selectedCategoryRes by remember { mutableStateOf<Int?>(null) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Chemistry is selected and the filtered list
            // is visible on the main Browse screen, so a parked stage shows the
            // result of the choice.
            menuOpen = false
            selectedCategoryRes = R.string.demo_category_scope_category_chemistry
            finger.hide()
        },
        script = {
            // Reset so every loop starts from the unfiltered main Browse screen.
            menuOpen = false
            selectedCategoryRes = null
            finger.hide()
            delay(900)
            // 1. Move to the category scope control on the Browse screen.
            finger.show(targets.center(TARGET_SCOPE_CONTROL) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SCOPE_CONTROL))
            delay(350)
            // 2. Open the scope menu.
            finger.tap()
            menuOpen = true
            delay(1000)
            // 3. Move to Chemistry and pick it. The list filters immediately.
            finger.moveTo(targets.center(TARGET_CHEMISTRY))
            delay(300)
            finger.tap()
            selectedCategoryRes = R.string.demo_category_scope_category_chemistry
            menuOpen = false
            delay(1800)
            // Hold the filtered result so the viewer can read it.
            finger.hide()
            delay(900)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            BrowseTopBar()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                BrowseFilterHeader(
                    selectedCategoryRes = selectedCategoryRes,
                    menuOpen = menuOpen,
                    targets = targets,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                // The question list: filtered to Chemistry once a category is chosen.
                val items = if (selectedCategoryRes == null) {
                    listOf(
                        R.string.demo_category_scope_q1 to R.string.demo_category_scope_category_physics,
                        R.string.demo_category_scope_q2 to R.string.demo_category_scope_category_chemistry,
                        R.string.demo_category_scope_q4 to R.string.demo_category_scope_category_biology,
                        R.string.demo_category_scope_q3 to R.string.demo_category_scope_category_chemistry
                    )
                } else {
                    listOf(
                        R.string.demo_category_scope_q2 to R.string.demo_category_scope_category_chemistry,
                        R.string.demo_category_scope_q3 to R.string.demo_category_scope_category_chemistry
                    )
                }
                items.forEach { (questionRes, categoryRes) ->
                    QuestionRow(
                        question = stringResource(questionRes),
                        category = stringResource(categoryRes),
                        index = items.indexOf(questionRes to categoryRes) + 1,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        if (menuOpen) {
            ScopeMenu(
                selectedCategoryRes = selectedCategoryRes,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 8.dp, end = 8.dp, top = 292.dp)
                    .fillMaxWidth()
            )
        }

        finger.Draw()
    }
}

/** A compact stand-in for Browse's top app bar. */
@Composable
private fun BrowseTopBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.demo_category_scope_paper_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = stringResource(R.string.add_question),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        // Icon-only, like the real Browse top bar: the stack-of-documents icon
        // names Duplicates and the checklist names Select, for TalkBack only —
        // no visible label, so the paper title keeps its room at 320 dp.
        Icon(
            imageVector = Icons.Default.CopyAll,
            contentDescription = stringResource(R.string.duplicates_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = Icons.Default.Checklist,
            contentDescription = stringResource(R.string.select),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * The Browse filter area with search, the collapsible filter panel (match-in
 * chips, card filters, the tag strip) and, below the tag strip, the category
 * scope control.
 */
@Composable
private fun BrowseFilterHeader(
    selectedCategoryRes: Int?,
    menuOpen: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        // Search field row with the filter toggle, like the real Browse screen.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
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
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = stringResource(R.string.r2_browse_hide_filters),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        // The collapsible filter area, in the real Browse order. Match-in chips
        // first: the shared control with no leading "Match in" label (the chips
        // name their own fields), ticked at the fresh-search default.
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
        Spacer(Modifier.height(8.dp))
        // Card filter chips (All / No answer key / No explanation /
        // Uncategorized). In real Browse these are multi-select OR: each chip
        // toggles its own filter, and "All" clears them all, so the unticked
        // set below is the real unfiltered starting state.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FakeChip(label = stringResource(R.string.r2_browse_filter_all), selected = true)
            FakeChip(label = stringResource(R.string.r2_browse_filter_no_answer), selected = false)
            FakeChip(label = stringResource(R.string.r2_browse_filter_no_explanation), selected = false)
            FakeChip(label = stringResource(R.string.uncategorized), selected = false)
        }
        Spacer(Modifier.height(8.dp))
        // The tag strip sits above the category scope: "All tags" clears the
        // tag filter, then one sample tag with its count, unticked as Browse
        // starts. The label is the real "%1$s (%2$d)" tag-chip format.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FakeChip(label = stringResource(R.string.r2_browse_tag_all), selected = false)
            FakeChip(
                label = stringResource(
                    R.string.r2_browse_tag_chip,
                    stringResource(R.string.demo_category_scope_tag_important),
                    2
                ),
                selected = false
            )
        }
        Spacer(Modifier.height(8.dp))
        // The real Browse category filter is a dropdown field labelled "Category".
        // Tapping it opens the scope menu where a category can be chosen.
        OutlinedTextField(
            value = if (selectedCategoryRes == null) {
                stringResource(R.string.all_categories)
            } else {
                stringResource(selectedCategoryRes)
            },
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.category)) },
            trailingIcon = {
                Icon(
                    if (menuOpen) Icons.Default.KeyboardArrowUp
                    else Icons.Default.KeyboardArrowDown,
                    contentDescription = null
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, TARGET_SCOPE_CONTROL)
        )
    }
}

/** A small chip stand-in for the Browse filter strip. */
@Composable
private fun FakeChip(label: String, selected: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val container = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.outline
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A small scope menu listing categories to filter by. */
@Composable
private fun ScopeMenu(
    selectedCategoryRes: Int?,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val chemistryRes = R.string.demo_category_scope_category_chemistry
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .padding(vertical = 6.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                stringResource(R.string.demo_category_scope_sheet_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
            HorizontalDivider()
            ScopeOption(
                label = stringResource(R.string.all_categories),
                selected = selectedCategoryRes == null,
                modifier = Modifier.fillMaxWidth()
            )
            ScopeOption(
                label = stringResource(R.string.demo_category_scope_category_physics),
                selected = false,
                modifier = Modifier.fillMaxWidth()
            )
            ScopeOption(
                label = stringResource(chemistryRes),
                selected = selectedCategoryRes == chemistryRes,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_CHEMISTRY)
            )
            ScopeOption(
                label = stringResource(R.string.demo_category_scope_category_biology),
                selected = false,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** One selectable category row inside the scope menu. */
@Composable
private fun ScopeOption(label: String, selected: Boolean, modifier: Modifier = Modifier) {
    val container = if (selected) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(color = container, modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = content,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A compact question row standing in for a Browse result card. */
@Composable
private fun QuestionRow(
    question: String,
    category: String,
    index: Int,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 8.dp, top = 2.dp)
                )
                Text(
                    text = question,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
