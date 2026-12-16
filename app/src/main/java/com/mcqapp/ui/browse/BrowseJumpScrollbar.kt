package com.mcqapp.ui.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Cap for the go-to-question field. Ten characters holds "1000000" (a
 * million-question paper) with headroom, and parsing goes through
 * [browseGoToQuestionNumber]'s Long path, so even a full ten digits can
 * never overflow.
 */
internal const val BROWSE_GO_TO_INPUT_MAX_LENGTH = 10

/**
 * Horizontal hit/drag width of the draggable scrollbar thumb.
 *
 * 48 dp, the standard touch-target size. The list reserves this much space at
 * its end edge as a gutter so the strip never sits over card content; the
 * action buttons are left-aligned and do not reach the strip, but the gutter
 * keeps card text and the strip apart. The visible thumb stays
 * [BROWSE_SCROLLBAR_VISIBLE_WIDTH_DP] wide and is drawn at the screen edge;
 * only this hit strip is the touch affordance.
 */
internal const val BROWSE_SCROLLBAR_HIT_WIDTH_DP = 48

/** Visible thumb width, smaller than the hit strip so the thumb reads as a handle. */
internal const val BROWSE_SCROLLBAR_VISIBLE_WIDTH_DP = 8

/**
 * The 1-based question number in [input] when it names a row of the current
 * results (`1..questionCount`), else null. Blank, non-numeric, zero,
 * negative and over-range input are all null — never an exception: the raw
 * text is parsed as a Long first, so a long digit string that would
 * overflow an Int simply fails the range check.
 */
internal fun browseGoToQuestionNumber(input: String, questionCount: Int): Int? {
    if (questionCount <= 0) return null
    val parsed = input.trim().toLongOrNull() ?: return null
    return if (parsed in 1L..questionCount.toLong()) parsed.toInt() else null
}

/**
 * The largest offset the first visible *question* can take, in lazy items, for
 * a list of [totalLazyItems] (the sticky controls header plus every question)
 * whose viewport holds [visibleItemCount] items (the pinned header counts as
 * one of them).
 *
 * At the bottom the header is still pinned, so the viewport holds
 * `visibleItemCount - 1` questions: the last first-visible question is
 * `totalLazyItems - visibleItemCount + 1`, and its offset from question 1 is
 * `totalLazyItems - visibleItemCount` — this denominator. Fraction 1.0 is
 * therefore that bottom-most *first-visible* question, not the paper's last
 * row: scrolling to it aligns the final screenful, last question included.
 * Questions past it all clamp to the same fraction, which is why question
 * `totalLazyItems - 1` maps back to the last reachable first-visible row.
 *
 * Long subtraction: nothing here multiplies, and the coerce keeps a list that
 * fits the viewport (or a not-yet-laid-out one) at a denominator of 1 instead
 * of 0 or negative.
 */
internal fun browseScrollMaxOffset(totalLazyItems: Int, visibleItemCount: Int): Long =
    (totalLazyItems.toLong() - visibleItemCount.toLong()).coerceAtLeast(1L)

/**
 * Where the scrollbar thumb sits, as a fraction of its travel, from the
 * lazy index of the first visible *question*. Question 1 is lazy index 1
 * (the header owns 0), so the offset from the top is `lazyIndex - 1` and
 * the fraction is that offset over [browseScrollMaxOffset] — the same
 * header adjustment the drag inverse applies. A question below the last
 * reachable first-visible row clamps to 1.0, so the thumb reaches the visual
 * bottom whenever the list is at its end. All scaling is Double for headroom
 * in the fraction→index multiply and an exact round-trip of the integer
 * offsets (Float32 still round-trips these offsets at a million rows, but
 * Double keeps the mapping margin-free).
 */
internal fun browseThumbFraction(
    firstVisibleQuestionLazyIndex: Int,
    totalLazyItems: Int,
    visibleItemCount: Int
): Double {
    if (totalLazyItems <= 1) return 0.0
    val offset = (firstVisibleQuestionLazyIndex.toLong() - 1L).coerceAtLeast(0L)
    val maxOffset = browseScrollMaxOffset(totalLazyItems, visibleItemCount)
    return (offset.toDouble() / maxOffset.toDouble()).coerceIn(0.0, 1.0)
}

/**
 * The inverse of [browseThumbFraction]: the 1-based first-visible question
 * nearest to drag fraction [fraction]. Offset 0 is question 1 (lazy index 1),
 * so the question number is `round(fraction * maxOffset) + 1`. When there is
 * at least one question row (`questionCount = totalLazyItems - 1 > 0`) the
 * result is clamped to `1..questionCount`; when there is none it returns 1.
 * Because the offset is bounded by [browseScrollMaxOffset], fraction 1.0
 * lands on the last reachable first-visible question (`maxOffset + 1`), not
 * the paper's last row; a jump there aligns the final screenful and shows the
 * last question. The multiplication is Double-then-round-to-Long, which stays
 * exact at a million rows where an Int product would overflow.
 */
internal fun browseQuestionForFraction(
    fraction: Double,
    totalLazyItems: Int,
    visibleItemCount: Int
): Int {
    val questionCount = (totalLazyItems.toLong() - 1L).coerceAtLeast(0L)
    if (questionCount <= 0L) return 1
    val maxOffset = browseScrollMaxOffset(totalLazyItems, visibleItemCount)
    val offset = (fraction.coerceIn(0.0, 1.0) * maxOffset.toDouble()).roundToLong()
    return (offset + 1L).coerceIn(1L, questionCount).toInt()
}

/** One snapshot of the list's scroll position, for the thumb and its label. */
private data class BrowseScrollbarPosition(
    val fraction: Double,
    val firstQuestion: Int,
    val totalLazyItems: Int,
    val visibleItemCount: Int
)

/**
 * "Go to question" dialog: a number field scoped to the current results.
 * Confirm stays disabled until the input names a real row, and the field
 * carries the error (with the valid range repeated) while it does not. The
 * range is the live paging count, so a filtered list jumps within its own
 * numbering — the same numbering the row cards display.
 */
@Composable
internal fun BrowseGoToQuestionDialog(
    questionCount: Int,
    input: String,
    onInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val target = browseGoToQuestionNumber(input, questionCount)
    // A transient count of 0 (rotation / in-flight refresh) is not a real
    // empty result: keep the typed number and suppress the "1 to 0" copy.
    val showError = questionCount > 0 && input.isNotBlank() && target == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.browse_go_to_question_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { onInputChange(it.take(BROWSE_GO_TO_INPUT_MAX_LENGTH)) },
                    label = { Text(stringResource(R.string.browse_go_to_question_number)) },
                    singleLine = true,
                    isError = showError,
                    supportingText = {
                        if (questionCount > 0) {
                            Text(
                                if (showError) {
                                    stringResource(
                                        R.string.browse_go_to_question_invalid, questionCount
                                    )
                                } else {
                                    stringResource(
                                        R.string.browse_go_to_question_range, questionCount
                                    )
                                }
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = { target?.let(onConfirm) }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("browse-go-to-input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { target?.let(onConfirm) },
                enabled = target != null,
                modifier = Modifier.testTag("browse-go-to-confirm")
            ) {
                Text(stringResource(R.string.browse_go_to_question_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

/**
 * Draggable scrollbar overlaid on the end edge of the Browse list.
 *
 * Position is index-based, never pixel-based: rows have variable heights,
 * so the thumb fraction comes from the first visible question's lazy index
 * over the scrollable offset ([browseThumbFraction]), read from
 * `listState.layoutInfo` alone — O(visible items), no paging reads. The
 * sticky header (lazy index 0) is skipped when finding that first question,
 * because pinned at the top it would otherwise report index 0 forever.
 *
 * Dragging never scrolls the list: the thumb follows the finger and shows
 * the nearest question in a bubble, and exactly one jump is requested when
 * the finger lifts ([onJumpToQuestion]). On a million-row paper a jump per
 * drag event would fire a paging reload per event; one jump on release
 * reloads only the page around the target. The drag strip is the thumb
 * itself (48 dp wide, at least 48 dp tall in the drag dimension), so taps
 * elsewhere on a card's own actions are untouched; [detectVerticalDragGestures]
 * only takes the gesture past touch slop.
 *
 * Accessibility: the thumb is a drag-only affordance with no TalkBack
 * adjustment action, so it is deliberately not the accessible path — the
 * "Go to question" dialog is. Its content description still reports the
 * position if a reader lands on it, and the rows themselves are already
 * reachable with the list's own scroll actions.
 */
@Composable
internal fun BrowseListScrollbar(
    listState: LazyListState,
    onJumpToQuestion: (Int) -> Unit
) {
    val density = LocalDensity.current
    val positionState: State<BrowseScrollbarPosition> = remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val visible = info.visibleItemsInfo
            val firstQuestionLazy = visible.firstOrNull { it.index >= 1 }?.index ?: 1
            BrowseScrollbarPosition(
                fraction = browseThumbFraction(firstQuestionLazy, total, visible.size),
                firstQuestion = firstQuestionLazy.coerceIn(1, (total - 1).coerceAtLeast(1)),
                totalLazyItems = total,
                visibleItemCount = visible.size
            )
        }
    }
    val position by positionState
    var dragFraction by remember { mutableStateOf<Double?>(null) }
    var dragStartFraction by remember { mutableDoubleStateOf(0.0) }
    var dragDistancePx by remember { mutableFloatStateOf(0f) }

    // Nothing to scroll (everything fits, or the list has not laid out yet):
    // no thumb at all, rather than a full-track one that invites a drag.
    // Clear any in-flight drag state too: if the list became non-scrollable
    // mid-drag the pointerInput below is removed and its coroutine is cancelled
    // without onDragCancel, which would otherwise leave a stale bubble/fraction.
    val hidden = position.totalLazyItems <= position.visibleItemCount
    LaunchedEffect(hidden) {
        if (hidden) {
            dragFraction = null
            dragDistancePx = 0f
        }
    }
    if (hidden) return

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val trackHeightPx = with(density) { maxHeight.toPx() }.toDouble()
        val minThumbPx = with(density) { 48.dp.toPx() }.toDouble()
        val thumbHeightPx = (
            position.visibleItemCount.toDouble() /
                position.totalLazyItems.toDouble() * trackHeightPx
            ).coerceIn(minOf(minThumbPx, trackHeightPx), trackHeightPx)
        val travelPx = (trackHeightPx - thumbHeightPx).coerceAtLeast(1.0)
        // Rebase the drag on a geometry change so the thumb stays at its
        // current fraction instead of mixing an old base with a new travel.
        LaunchedEffect(travelPx) {
            val current = dragFraction
            if (current != null) {
                dragStartFraction = current
                dragDistancePx = 0f
            }
        }
        val effectiveFraction = dragFraction ?: position.fraction
        val thumbTopPx = effectiveFraction * travelPx
        val shownQuestion = if (dragFraction != null) {
            browseQuestionForFraction(
                effectiveFraction, position.totalLazyItems, position.visibleItemCount
            )
        } else {
            position.firstQuestion
        }
        val thumbDescription = stringResource(
            R.string.question_progress_text,
            shownQuestion,
            (position.totalLazyItems - 1).coerceAtLeast(0)
        )
        // Keep the gesture coroutine alive across layout/paging changes: keying
        // pointerInput on the changing counts or track size would restart
        // detectVerticalDragGestures mid-drag and drop the jump. The detector
        // reads the latest geometry through these states instead.
        val latestTrackHeightPx by rememberUpdatedState(trackHeightPx)
        val latestThumbHeightPx by rememberUpdatedState(thumbHeightPx)

        if (dragFraction != null) {
            val bubbleQuestion = shownQuestion
            val bubbleHalfPx = with(density) { 18.dp.toPx() }.toDouble()
            val bubbleTopPx = (thumbTopPx + thumbHeightPx / 2.0 - bubbleHalfPx)
                .coerceIn(0.0, (trackHeightPx - bubbleHalfPx * 2.0).coerceAtLeast(0.0))
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    // Inset from the end edge with padding, not a negative x
                    // offset: in RTL TopEnd is the left edge, and a fixed
                    // negative shift would push the bubble off screen.
                    .padding(end = 12.dp)
                    .offset { IntOffset(0, bubbleTopPx.roundToInt()) }
                    // The bubble repeats what the thumb already describes, and
                    // it changes on every drag event. Clearing the surface drops
                    // it (and its Text) out of the merged semantics tree, so
                    // TalkBack never sees a transient duplicate to announce;
                    // the tag sits on the Text, which the UI test reads from the
                    // unmerged tree.
                    .clearAndSetSemantics { }
            ) {
                Text(
                    stringResource(R.string.browse_scrollbar_bubble, bubbleQuestion),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("browse-scrollbar-bubble")
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(0, thumbTopPx.roundToInt()) }
                .width(BROWSE_SCROLLBAR_HIT_WIDTH_DP.dp)
                .height(with(density) { thumbHeightPx.toFloat().toDp() })
                .pointerInput(listState) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragStartFraction = positionState.value.fraction
                            dragDistancePx = 0f
                            dragFraction = dragStartFraction
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            dragDistancePx += dragAmount
                            val travel = (latestTrackHeightPx - latestThumbHeightPx).coerceAtLeast(1.0)
                            dragFraction = (
                                dragStartFraction + dragDistancePx.toDouble() / travel
                                ).coerceIn(0.0, 1.0)
                        },
                        onDragEnd = {
                            val settled = dragFraction ?: positionState.value.fraction
                            val target = browseQuestionForFraction(
                                settled,
                                positionState.value.totalLazyItems,
                                positionState.value.visibleItemCount
                            )
                            dragFraction = null
                            dragDistancePx = 0f
                            onJumpToQuestion(target)
                        },
                        onDragCancel = {
                            dragFraction = null
                            dragDistancePx = 0f
                        }
                    )
                }
                .semantics { contentDescription = thumbDescription }
                .testTag("browse-scrollbar-thumb")
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(BROWSE_SCROLLBAR_VISIBLE_WIDTH_DP.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (dragFraction != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        }
                    )
            )
        }
    }
}
