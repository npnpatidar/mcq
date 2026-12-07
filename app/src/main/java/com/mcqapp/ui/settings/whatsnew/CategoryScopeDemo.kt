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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import com.mcqapp.ui.common.MatchInFilterChips
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** One option line of the full question row, with the correct one marked. */
private data class ScopeOptionRow(
    @androidx.annotation.StringRes val textRes: Int,
    val correct: Boolean
)

/** The options of the full row (sample_paper.json: q-sci-2, three atoms). */
private val ROW_OPTIONS = listOf(
    ScopeOptionRow(R.string.demo_category_scope_opt_a, correct = false),
    ScopeOptionRow(R.string.demo_category_scope_opt_b, correct = false),
    ScopeOptionRow(R.string.demo_category_scope_opt_c, correct = true),
    ScopeOptionRow(R.string.demo_category_scope_opt_d, correct = false)
)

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

    // Where the scene root and the category scope control sit in root
    // coordinates, so the scope menu can be anchored to the control instead
    // of to a guessed offset: a longer Hindi label or a larger text size moves
    // the control, and a fixed offset would leave the menu floating away.
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var rootWidth by remember { mutableIntStateOf(0) }
    var controlBounds by remember { mutableStateOf(Rect.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .demoRoot(targets)
            .onGloballyPositioned {
                rootBounds = it.boundsInRoot()
                rootWidth = it.size.width
            }
    ) {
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
                    onControlPlaced = { controlBounds = it },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                // The question list: filtered to Chemistry once a category is
                // chosen. Three rows at most, so the scene still fits the stage.
                val items = if (selectedCategoryRes == null) {
                    listOf(
                        R.string.demo_category_scope_q2 to R.string.demo_category_scope_category_chemistry,
                        R.string.demo_category_scope_q1 to R.string.demo_category_scope_category_physics,
                        R.string.demo_category_scope_q4 to R.string.demo_category_scope_category_biology
                    )
                } else {
                    listOf(
                        R.string.demo_category_scope_q2 to R.string.demo_category_scope_category_chemistry,
                        R.string.demo_category_scope_q3 to R.string.demo_category_scope_category_chemistry
                    )
                }
                // The bulk action Browse keeps between the filter area and the
                // list: it covers the whole result set, here the rows below.
                MatchInBulkBookmarkActions(
                    total = items.size,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )
                Spacer(Modifier.height(8.dp))
                items.forEachIndexed { position, (questionRes, categoryRes) ->
                    QuestionRow(
                        question = stringResource(questionRes),
                        category = stringResource(categoryRes),
                        index = position + 1,
                        full = position == 0,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        if (menuOpen && controlBounds != Rect.Zero) {
            // The menu hangs under the control it opened from. The offset is
            // measured: the scene is drawn inside a scaled stage, so the root
            // coordinates are divided by the root's own scale to land on the
            // control in the scene's own space.
            val scale = if (rootWidth > 0 && rootBounds.width > 0f) {
                rootBounds.width / rootWidth
            } else {
                1f
            }
            val topPx = (controlBounds.bottom - rootBounds.top) / scale
            val startPx = (controlBounds.left - rootBounds.left) / scale
            // The menu cannot hang past the stage's bottom: its height is
            // bounded by the space the control leaves below it, so the last
            // rows stay on the stage instead of under its clip. A bound and
            // not a scroll, because the real exposed dropdown shows its rows
            // whole (BrowseScreen.kt:1194-1215).
            val maxMenuHeightPx = (rootBounds.bottom - controlBounds.bottom) / scale
            ScopeMenu(
                selectedCategoryRes = selectedCategoryRes,
                targets = targets,
                modifier = Modifier
                    .padding(
                        start = with(LocalDensity.current) { startPx.toDp() },
                        top = with(LocalDensity.current) { topPx.toDp() },
                        end = 8.dp
                    )
                    .fillMaxWidth()
                    .heightIn(
                        max = with(LocalDensity.current) { maxMenuHeightPx.toDp() }
                    )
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
    onControlPlaced: (Rect) -> Unit,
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
        // Browse's own category-scope control: a read-only field menu-anchored
        // to an exposed dropdown, with the real trailing icon. The menu it
        // opens lists "All categories" first and carries no title row.
        CategoryScopeField(
            selectedCategoryRes = selectedCategoryRes,
            menuOpen = menuOpen,
            targets = targets,
            onPlaced = onControlPlaced,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Browse's own category-scope field: read-only, menu-anchored, real trailing icon. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryScopeField(
    selectedCategoryRes: Int?,
    menuOpen: Boolean,
    targets: DemoTargets,
    onPlaced: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    ExposedDropdownMenuBox(
        expanded = menuOpen,
        onExpandedChange = {},
        modifier = modifier
    ) {
        OutlinedTextField(
            value = if (selectedCategoryRes == null) {
                stringResource(R.string.all_categories)
            } else {
                stringResource(selectedCategoryRes)
            },
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.category)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = menuOpen) },
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, TARGET_SCOPE_CONTROL)
                .onGloballyPositioned { onPlaced(it.boundsInRoot()) }
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        // The menu itself is drawn by the scene, anchored under the field, so
        // it stays inside the stage instead of opening in its own window.
        ExposedDropdownMenu(expanded = false, onDismissRequest = {}) { }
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

/**
 * The scope menu Browse's category filter opens: "All categories" first, then
 * the paper's categories. No title row, no inner scroll — the real exposed
 * dropdown menu has neither.
 */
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
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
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

/**
 * One Browse question row. The full card draws what the real question card
 * draws: its category title at the top in tertiary, the index and the stem, the
 * option lines with their text and the correct/other glyph, and the row's six
 * actions. The compact row keeps the category, the index and the stem, so three
 * rows still fit the stage.
 */
@Composable
private fun QuestionRow(
    question: String,
    category: String,
    index: Int,
    full: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The category title at the top left, in tertiary, as the real card
            // starts — not a label tucked under the stem.
            Text(
                text = category,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = question,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (full) {
                Spacer(Modifier.height(8.dp))
                ROW_OPTIONS.forEach { option ->
                    // The glyph alone is meaningless to a screen reader, so the
                    // mark speaks the real correct/other label. Resolved in
                    // composition, exactly as BrowseScreen.kt:2395-2405 does.
                    val correctnessLabel = stringResource(
                        if (option.correct) R.string.r2_browse_correct_option
                        else R.string.r2_browse_other_option
                    )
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
                            modifier = Modifier
                                .width(20.dp)
                                .clearAndSetSemantics {
                                    contentDescription = correctnessLabel
                                }
                        )
                        Text(
                            text = stringResource(option.textRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
                    DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
                    DrawnRowAction(Icons.Default.Edit, R.string.edit_question)
                    DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.browse_move_to_position)
                    DrawnRowAction(Icons.Default.BookmarkBorder, R.string.browse_add_bookmark)
                    DrawnRowAction(Icons.Default.Delete, R.string.delete_question)
                }
            }
        }
    }
}
