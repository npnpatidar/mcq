package com.mcqapp.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mcqapp.R
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.theme.matchPillPalette

/**
 * The "match in" control and the per-result match label, shared verbatim by the
 * global Search surface and Browse's search so the two can never drift in
 * fields, copy, ticked state or colour.
 *
 * The global Search screen's old All / Questions / Options row was the same
 * choice in three preset shapes (see
 * [com.mcqapp.domain.QuestionSearch.scopeFor]), so it was REPLACED by this one
 * row rather than joined by it; Browse keeps its own No-answer / No-explanation
 * / Uncategorized chips, which are about the *card*, not about where the term
 * was found, so this row sits beside those, not instead of them.
 */

/** One chip's own label. Both surfaces render the same six, in this order. */
@StringRes
internal fun matchFieldLabelRes(field: MatchField): Int =
    when (field) {
        MatchField.QUESTION_TEXT -> R.string.search_match_question_text
        MatchField.OPTIONS -> R.string.search_match_options
        MatchField.CORRECT_OPTION -> R.string.search_match_correct_option
        MatchField.BACK -> R.string.search_match_explanation
        MatchField.TAGS -> R.string.search_match_tags
        MatchField.PASSAGE -> R.string.search_match_passage
    }

/**
 * The row of ticks. [selected] holds the fields the learner allowed; an empty
 * set is a real choice (it matches nothing), never "all".
 *
 * Each chip carries the field's name and its ticked state as its content
 * description, so TalkBack says which field it is and whether it is on — a
 * bare FilterChip announces only the selected state otherwise.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchInFilterChips(
    selected: Set<MatchField>,
    onToggle: (MatchField) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            stringResource(R.string.search_match_in),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp, top = 8.dp)
        )
        MatchField.entries.forEach { field ->
            val label = stringResource(matchFieldLabelRes(field))
            val isOn = field in selected
            val state = stringResource(
                if (isOn) R.string.search_match_chip_on else R.string.search_match_chip_off
            )
            val description = stringResource(R.string.search_match_chip_state, label, state)
            FilterChip(
                selected = isOn,
                onClick = { onToggle(field) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.semantics { contentDescription = description }
            )
        }
    }
}

/**
 * The compact rounded pill a result row carries: the kind's name, in the kind's
 * own scheme-derived tint.
 *
 * The text is always present, so the tint is a second signal and never the only
 * one (WCAG 1.4.1). [isFlashcard] decides the back's name — a card's back is its
 * Answer, an MCQ's is its Explanation, the distinction Study and Browse already
 * make.
 */
@Composable
fun MatchKindPill(
    kind: MatchField,
    isFlashcard: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = matchPillPalette(kind)
    val label = stringResource(matchKindLabelRes(kind, isFlashcard))
    Surface(
        color = palette.container,
        contentColor = palette.onContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .height(20.dp)
            .clearAndSetSemantics { contentDescription = label }
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** The pill's copy for one kind; a flashcard's back is its Answer. */
@StringRes
internal fun matchKindLabelRes(kind: MatchField, isFlashcard: Boolean): Int =
    when (kind) {
        MatchField.QUESTION_TEXT -> R.string.match_in_question_text
        MatchField.OPTIONS -> R.string.match_in_option
        MatchField.CORRECT_OPTION -> R.string.match_in_correct_option
        MatchField.BACK ->
            if (isFlashcard) R.string.match_in_answer else R.string.match_in_explanation
        MatchField.TAGS -> R.string.match_in_tag
        MatchField.PASSAGE -> R.string.match_in_passage
    }

/**
 * The bulk bookmark actions, shared by both surfaces: "Bookmark all (N)", and
 * its mirror "Clear all bookmarks (N)" once the whole result set is already
 * bookmarked. [busy] disables the action while the last write runs, so a
 * second tap cannot start an overlapping bulk over the same set.
 */
@Composable
fun MatchInBulkBookmarkActions(
    total: Int,
    allBookmarked: Boolean,
    busy: Boolean,
    onBookmarkAll: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (allBookmarked) {
            MatchInAction(
                text = stringResource(R.string.search_clear_bookmarks_all, total),
                enabled = !busy && total > 0,
                onClick = onClearAll,
                testTag = "match-in-clear-bookmarks"
            )
        } else {
            MatchInAction(
                text = stringResource(R.string.search_bookmark_all, total),
                enabled = !busy && total > 0,
                onClick = onBookmarkAll,
                testTag = "match-in-bookmark-all"
            )
        }
        if (busy) {
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.search_bookmark_all_progress, total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MatchInAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .testTag(testTag)
            .semantics { contentDescription = text }
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}
