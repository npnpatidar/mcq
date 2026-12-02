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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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

/**
 * The "All six" chip's next state, which is a TOGGLE: with every field ticked
 * it clears them all, and with any partial or empty selection it ticks all six
 * again. Tapping the chip while it reads as "all" must not be a no-op — it is
 * the fastest way back to an unscoped search from an all-ticked one, and the
 * owner asked for it to deselect in that state.
 *
 * One pure transition, shared by both surfaces' ViewModels, so the chip cannot
 * mean one thing on Search and another on Browse. Comparing against
 * [MatchField.All] (not `size == entries.size`) keeps an all-ticked set and the
 * same set assembled field-by-field identical.
 */
internal fun toggledAllSix(selected: Set<MatchField>): Set<MatchField> =
    if (selected == MatchField.All) emptySet() else MatchField.All

/** One chip's own label. The chips' order is [orderedMatchFields], not this `when`. */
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
 * The display order of the six chips, shared by Search and Browse: Question,
 * All options, Correct option, Explanation, Tags, Passage — the order the
 * owner specified, with the "All six" reset chip ahead of them.
 *
 * This is deliberately NOT [MatchField.entries]: the enum's declaration order
 * follows its codes, and those codes are SQL match PRIORITY (a correct option
 * outranks any option), which puts Correct option before All options. The
 * priority is needed by the `CASE` that labels results; it is not a display
 * order. Keeping the two orders separate lets either change without breaking
 * the other.
 */
internal val orderedMatchFields: List<MatchField> = listOf(
    MatchField.QUESTION_TEXT,
    MatchField.OPTIONS,
    MatchField.CORRECT_OPTION,
    MatchField.BACK,
    MatchField.TAGS,
    MatchField.PASSAGE
)

/**
 * The row of ticks. [selected] holds the fields the learner allowed; an empty
 * set is a real choice (it matches nothing), never "all".
 *
 * The six field chips come from [orderedMatchFields], the owner's display
 * order, with "All six" first; [MatchField]'s codes are SQL priority and must
 * not be used to order what the learner sees.
 *
 * A plain WRAPPING `FlowRow`: whether it wraps or runs on one line is decided
 * by the width constraint the caller passes, not by this composable.
 *
 * BOTH surfaces therefore put it inside a horizontally scrolling strip —
 * Browse's is tagged `browse-match-chips`, Search's `search-match-chips` —
 * which measures it with an infinite max width: it lays out on one line
 * (~48 dp) and scrolls sideways instead of wrapping to three lines on a 320 dp
 * phone. Each strip is a SIBLING of its screen's list, not a row inside it, so
 * its `ScrollBy` node sits outside the list's scroll region — the list stays
 * the only vertical scrollable and the window mapping is unaffected.
 *
 * Consequence for tests: a selector matching "the scrollable" by scroll action
 * now finds two nodes on either surface (the strip and the list). Name the
 * list by its `browse-list` / `search-list` tag instead of matching any scroll
 * action, and scroll the strip to a chip before tapping it — an off-screen
 * chip has no hit-testable bounds and the click would be lost.
 *
 * Each chip carries the field's name and its ticked state as its content
 * description, so TalkBack says which field it is and whether it is on — a bare
 * FilterChip announces only the selected state otherwise.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MatchInFilterChips(
    selected: Set<MatchField>,
    onToggle: (MatchField) -> Unit,
    onSelectAll: () -> Unit,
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
        // One tap back to every field on. Without it, a learner who unticked all
        // six has to tick each one back to undo the experiment.
        FilterChip(
            selected = selected.size == MatchField.entries.size,
            onClick = onSelectAll,
            label = {
                Text(
                    stringResource(R.string.search_match_all_six),
                    style = MaterialTheme.typography.labelSmall
                )
            },
            modifier = Modifier.padding(end = 6.dp)
        )
        orderedMatchFields.forEachIndexed { index, field ->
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
                modifier = Modifier
                    .padding(end = if (index == orderedMatchFields.lastIndex) 0.dp else 6.dp)
                    .semantics { contentDescription = description }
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
        modifier = modifier.height(20.dp)
    ) {
        // The label is the pill's TEXT, not a description bolted onto a coloured
        // surface: TalkBack reads it, and the semantics tree keeps the string
        // the learner can see. `clearAndSetSemantics` here would replace that
        // with an identical description and drop the text, so the label was
        // invisible to anything reading semantics (and to assertions on it).
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            // Hindi labels run longer than the English ones, and a pill that
            // clips them without an ellipsis reads as a truncated word rather
            // than a shortened line.
            overflow = TextOverflow.Ellipsis,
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
 *
 * The row is bounded on the narrowest supported width (320 dp), where the
 * Hindi label plus the busy progress line do not both fit. The action takes a
 * `weight(1f, fill = false)` — it keeps its wrapped width and may shrink —
 * while the progress text is capped to a single ellipsised line, so neither
 * child is ever measured past the row's constraint and drawn outside it. The
 * action text also ellipsises: without it, a wide label widens the button
 * past the space the progress line needs.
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
    // Nothing in the result set means nothing to bookmark, so the row is not
    // composed at all rather than shown disabled with a "(0)" in it — Browse's
    // sticky header is short enough as it is.
    if (total <= 0) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (allBookmarked) {
            MatchInAction(
                text = stringResource(R.string.search_clear_bookmarks_all, total),
                enabled = !busy,
                onClick = onClearAll,
                testTag = "match-in-clear-bookmarks",
                modifier = Modifier.weight(1f, fill = false)
            )
        } else {
            MatchInAction(
                text = stringResource(R.string.search_bookmark_all, total),
                enabled = !busy,
                onClick = onBookmarkAll,
                testTag = "match-in-bookmark-all",
                modifier = Modifier.weight(1f, fill = false)
            )
        }
        if (busy) {
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.search_bookmark_all_progress, total),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("match-in-bulk-progress")
            )
        }
    }
}

@Composable
private fun MatchInAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .testTag(testTag)
            .semantics { contentDescription = text }
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            // Hindi labels run longer than the English ones, so a wide one
            // ellipsises instead of pushing the busy progress line off the
            // narrow row.
            overflow = TextOverflow.Ellipsis
        )
    }
}
