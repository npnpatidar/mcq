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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The category scope control in the Browse filter area. */
private const val TARGET_SCOPE_CONTROL = "browse-scope-control"

/** The Chemistry option inside the scope sheet. */
private const val TARGET_CHEMISTRY = "browse-scope-chemistry"

/**
 * Category/scope filtering in Browse, played as a scene a script loops through.
 *
 * Browse can be narrowed to one category. The learner opens the category scope
 * control, picks a category from the scope sheet, and the list updates right
 * away. This pass shows that real flow with the sample "Chemistry" category:
 * open the scope control, pick Chemistry, and see the list filtered to it.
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
    // Whether the scope sheet is open.
    var sheetOpen by remember { mutableStateOf(false) }
    // The selected category; null means "All categories".
    var selectedCategoryRes by remember { mutableStateOf<Int?>(null) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Chemistry is selected and the filtered list
            // is visible, so a parked stage shows the result of the choice.
            sheetOpen = false
            selectedCategoryRes = R.string.demo_category_scope_category_chemistry
            finger.hide()
        },
        script = {
            // Reset so every loop starts from the unfiltered Browse view.
            sheetOpen = false
            selectedCategoryRes = null
            finger.hide()
            delay(700)
            // 1. Move to the category scope control and open the scope sheet.
            finger.show(targets.center(TARGET_SCOPE_CONTROL) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SCOPE_CONTROL))
            finger.tap()
            sheetOpen = true
            delay(900)
            // 2. Pick Chemistry. The sheet applies the choice immediately.
            finger.moveTo(targets.center(TARGET_CHEMISTRY))
            finger.tap()
            selectedCategoryRes = R.string.demo_category_scope_category_chemistry
            sheetOpen = false
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp)) {
            BrowseFilterHeader(
                selectedCategoryRes = selectedCategoryRes,
                sheetOpen = sheetOpen,
                targets = targets,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            // The question list: filtered to Chemistry once a category is chosen.
            val items = if (selectedCategoryRes == null) {
                listOf(
                    R.string.demo_category_scope_q1 to R.string.demo_category_scope_category_physics,
                    R.string.demo_category_scope_q2 to R.string.demo_category_scope_category_chemistry,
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
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        if (sheetOpen) {
            ScopeSheet(
                selectedCategoryRes = selectedCategoryRes,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(10.dp)
            )
        }

        finger.Draw()
    }
}

/** The Browse filter area with the category scope control. */
@Composable
private fun BrowseFilterHeader(
    selectedCategoryRes: Int?,
    sheetOpen: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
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
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        // The real Browse category filter is a dropdown field labelled "Category".
        // Tapping it opens the scope picker where a category can be chosen.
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
                    if (sheetOpen) Icons.Default.KeyboardArrowUp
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

/** A small scope sheet listing categories to filter by. */
@Composable
private fun ScopeSheet(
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
                .padding(vertical = 8.dp)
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
        }
    }
}

/** One selectable category row inside the scope sheet. */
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
private fun QuestionRow(question: String, category: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = question,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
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
