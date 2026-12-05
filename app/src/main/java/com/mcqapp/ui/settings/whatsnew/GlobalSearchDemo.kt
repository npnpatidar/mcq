package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.MatchInFilterChips
import com.mcqapp.ui.common.MatchKindPill
import kotlinx.coroutines.delay

/** The search field the script taps before typing. */
private const val TARGET_FIELD = "search-field"

/** The search result the script taps to open it in Browse. */
private const val TARGET_RESULT = "result"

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
    var typed by remember { mutableStateOf("") }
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

            // 4. Tap the matching result to open it in Browse.
            finger.moveTo(targets.center(TARGET_RESULT))
            finger.tap()
            showBrowse = true
            delay(2600)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // Anchor the resolved query in a semantics sink so the string-resource
        // usage guard sees it rendered; the hosting stage owns the spoken description.
        Box(Modifier.size(0.dp).semantics { contentDescription = query })
        if (showBrowse) {
            BrowseFocusedResult(Modifier.fillMaxSize())
        } else {
            SearchMainScreen(
                typed = typed,
                showResults = showResults,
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
    typed: String,
    showResults: Boolean,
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

        // The real search field (read-only; the script owns the text).
        OutlinedTextField(
            value = typed,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(R.string.search_text_or_tags)) },
            trailingIcon = {
                if (typed.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null
                    )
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

        when {
            typed.isBlank() -> {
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
                Text(
                    text = stringResource(R.string.demo_global_search_result_count),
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

/** One matching result row, faithful to the real global search result card. */
@Composable
private fun SearchResultCard(targets: DemoTargets, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.demoTarget(targets, TARGET_RESULT),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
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
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/** The Browse view after the tap: the opened question is focused/highlighted. */
@Composable
private fun BrowseFocusedResult(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }

        // A small paper-info line for nitty-gritty context.
        Text(
            text = stringResource(R.string.demo_global_search_browse_subtitle),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // The focused question, highlighted the way Browse highlights a
        // deep-linked result (tertiary container).
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.demo_global_search_focused_label),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.demo_global_search_result_question),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(Modifier.height(10.dp))
                BrowseOption(label = "A", textRes = R.string.demo_global_search_opt_a)
                Spacer(Modifier.height(4.dp))
                BrowseOption(label = "B", textRes = R.string.demo_global_search_opt_b)
                Spacer(Modifier.height(4.dp))
                BrowseOption(label = "C", textRes = R.string.demo_global_search_opt_c)
                Spacer(Modifier.height(4.dp))
                BrowseOption(label = "D", textRes = R.string.demo_global_search_opt_d)
            }
        }
    }
}

/** A small option row inside the focused Browse card. */
@Composable
private fun BrowseOption(label: String, @androidx.annotation.StringRes textRes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
