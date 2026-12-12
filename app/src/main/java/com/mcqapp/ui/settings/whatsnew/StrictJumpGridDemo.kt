package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.ExamMode
import kotlinx.coroutines.delay

/** The toggle that opens the jump grid in strict mode. */
private const val TARGET_TOGGLE = "jump-toggle"

/** A neutral cell the finger points to before jumping. */
private const val TARGET_CELL_9 = "jump-cell-9"

/** A neutral cell used when jumping back. */
private const val TARGET_CELL_5 = "jump-cell-5"

/** The option the finger selects after jumping to question 9. */
private const val TARGET_Q9_OPTION = "q9-option-a"

/** The bookmark toggle in the top bar. */
private const val TARGET_BOOKMARK = "bookmark"

/** Number of questions shown in the demo grid. */
private const val QUESTION_COUNT = 12

private data class StrictJumpGridOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

private data class StrictJumpGridQuestion(
    val number: Int,
    @StringRes val stemRes: Int,
    val options: List<StrictJumpGridOption>
)

private val Q5_OPTIONS = listOf(
    StrictJumpGridOption("A", R.string.demo_strict_jump_grid_q5_a),
    StrictJumpGridOption("B", R.string.demo_strict_jump_grid_q5_b),
    StrictJumpGridOption("C", R.string.demo_strict_jump_grid_q5_c)
)

private val Q9_OPTIONS = listOf(
    StrictJumpGridOption("A", R.string.demo_strict_jump_grid_q9_a, TARGET_Q9_OPTION),
    StrictJumpGridOption("B", R.string.demo_strict_jump_grid_q9_b),
    StrictJumpGridOption("C", R.string.demo_strict_jump_grid_q9_c)
)

private val QUESTIONS = listOf(
    StrictJumpGridQuestion(5, R.string.demo_strict_jump_grid_question, Q5_OPTIONS),
    StrictJumpGridQuestion(9, R.string.demo_strict_jump_grid_q9, Q9_OPTIONS)
)

/**
 * The strict-mode jump grid, played as a scene. In a strict exam the normal
 * palette would reveal which questions were answered or flagged, so it stays
 * hidden. A learner can still move around: the "Jump to question" toggle opens
 * a numbered grid where every cell is the same neutral colour. Only the
 * position is shown, never answered or flagged status.
 *
 * The scene starts on the real strict test screen, opens the neutral grid,
 * jumps to another question, answers it, then opens the grid again and jumps
 * back. The final frame leaves the neutral grid open on the jumped-to question
 * so a parked stage shows the whole point of the feature. Drawn with the app's
 * own theme tokens and real strings so it reads in light and dark, at every
 * text size and in both languages. The stage carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun StrictJumpGridDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scroll = remember { DemoScroll() }
    var showGrid by remember { mutableStateOf(false) }
    var currentNumber by remember { mutableIntStateOf(5) }
    var q9Selected by remember { mutableStateOf<String?>(null) }
    var bookmarked by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: jumped to Q9 and the neutral grid is open.
            currentNumber = 9
            q9Selected = "A"
            bookmarked = true
            showGrid = true
            finger.hide()
        },
        script = {
            showGrid = false
            currentNumber = 5
            q9Selected = null
            bookmarked = false
            finger.hide()
            delay(900)
            // 1. Open the jump grid from the strict-mode toggle.
            finger.show(targets.center(TARGET_TOGGLE) + Offset(-120f, 90f))
            finger.moveTo(targets.center(TARGET_TOGGLE))
            finger.tap()
            showGrid = true
            delay(1000)
            // 2. Point to a neutral cell — no answered/flagged colours.
            finger.moveTo(targets.center(TARGET_CELL_9))
            delay(900)
            // 3. Jump to question 9.
            finger.tap()
            currentNumber = 9
            showGrid = false
            delay(1000)
            // 4. Answer question 9 after jumping there (scroll it into view).
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_Q9_OPTION)
            finger.show(targets.center(TARGET_Q9_OPTION))
            finger.moveTo(targets.center(TARGET_Q9_OPTION))
            finger.tap()
            q9Selected = "A"
            delay(900)
            // 5. Bookmark it, so the top-bar toggle is seen in its set state.
            finger.moveTo(targets.center(TARGET_BOOKMARK))
            finger.tap()
            bookmarked = true
            delay(900)
            // 6. Open the grid again to move to another question.
            finger.moveTo(targets.center(TARGET_TOGGLE))
            finger.tap()
            showGrid = true
            delay(900)
            // 7. Jump back to question 5; the grid stays neutral.
            finger.moveTo(targets.center(TARGET_CELL_5))
            delay(500)
            finger.tap()
            currentNumber = 5
            showGrid = false
            delay(900)
            // 8. Open the grid one last time — the final resting state.
            finger.moveTo(targets.center(TARGET_TOGGLE))
            finger.tap()
            showGrid = true
            delay(1600)
            finger.hide()
            delay(400)
        }
    )

    val question = QUESTIONS.first { it.number == currentNumber }
    val selectedKey = if (currentNumber == 9) q9Selected else null

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            StrictTopBar(bookmarked = bookmarked, targets = targets)
            Spacer(Modifier.height(4.dp))

            // The grid card sits above the scrolling question body, as the
            // real palette does; the question and its options stay composed
            // (and scrollable) underneath it while it is open.
            if (showGrid) {
                StrictJumpGridCard(targets = targets)
                Spacer(Modifier.height(6.dp))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(scroll)
            ) {
                StrictQuestionBody(
                    question = question,
                    selectedKey = selectedKey,
                    targets = targets
                )
            }

            Spacer(Modifier.height(6.dp))

            StrictBottomBar(
                currentNumber = currentNumber,
                showGrid = showGrid,
                targets = targets
            )
        }
        finger.Draw()
    }
}

/** Top bar like the real strict test screen: back, title, save & exit, timer, bookmark. */
@Composable
private fun StrictTopBar(bookmarked: Boolean, targets: DemoTargets) {
    val timerLabel = stringResource(R.string.r2_test_time_remaining, 9, 42)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.demo_strict_jump_grid_paper_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = {}) {
            Text(
                text = stringResource(R.string.test_ux_save_and_exit),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clearAndSetSemantics { contentDescription = timerLabel }
        ) {
            Icon(
                imageVector = Icons.Default.Timer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.l_02d_02d).format(9, 42),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.width(4.dp))
        // The real toggle swaps to the filled bookmark with the primary tint.
        IconToggleButton(
            checked = bookmarked,
            onCheckedChange = {},
            modifier = Modifier
                .size(48.dp)
                .demoTarget(targets, TARGET_BOOKMARK)
        ) {
            Icon(
                imageVector = if (bookmarked) Icons.Default.Bookmark
                else Icons.Filled.BookmarkBorder,
                contentDescription = stringResource(R.string.bookmark_question),
                tint = if (bookmarked) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/**
 * The question body: the dwell-clock header, the strict label, the stem, and
 * the options. The options stay drawn while the grid is open, below it in the
 * scrolling body — the real screen never hides the question under the grid.
 */
@Composable
private fun StrictQuestionBody(
    question: StrictJumpGridQuestion,
    selectedKey: String?,
    targets: DemoTargets
) {
    val progress = stringResource(R.string.question_progress_text, question.number, QUESTION_COUNT)
    val marks = stringResource(R.string.marks_one, "1")
    val here = stringResource(R.string.dwell_here, "0:42")
    // The clock control's spoken label, hoisted out of the semantics lambda
    // (that lambda is not composable).
    val clockLabel = stringResource(R.string.question_clock)
    val clockState = stringResource(R.string.clock_running)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // The real header is a 48 dp control that pauses the dwell clock.
            TextButton(
                onClick = {},
                modifier = Modifier
                    .height(48.dp)
                    .semantics {
                        contentDescription = clockLabel
                        stateDescription = clockState
                    }
            ) {
                Text(
                    text = "$progress · $marks · $here",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = stringResource(R.string.strict_exam_aids_hidden_until_submit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(question.stemRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.options.forEach { option ->
                    OptionRow(
                        text = stringResource(option.textRes),
                        selected = option.key == selectedKey,
                        modifier = if (option.target != null) {
                            Modifier.demoTarget(targets, option.target)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

/** One option row, drawn like the real test option row (radio + text, no letters). */
@Composable
private fun OptionRow(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = container),
        border = BorderStroke(if (selected) 2.dp else 1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * The strict-mode jump grid, built with the real palette's own rule: an
 * adaptive 44 dp column grid in a fixed 180 dp box, so the visible rows follow
 * the device width exactly as they do on the test screen. Every cell uses the
 * same neutral surface, like strict mode: only the position is shown, never
 * answered or flagged status.
 */
@Composable
private fun StrictJumpGridCard(targets: DemoTargets) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.questions),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))
            val cellBg = MaterialTheme.colorScheme.surfaceVariant
            val cellFg = MaterialTheme.colorScheme.onSurfaceVariant
            LazyVerticalGrid(
                columns = GridCells.Adaptive(44.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(
                    count = QUESTION_COUNT,
                    key = { index -> index + 1 }
                ) { index ->
                    val number = index + 1
                    val cellModifier = when (number) {
                        9 -> Modifier.size(48.dp).demoTarget(targets, TARGET_CELL_9)
                        5 -> Modifier.size(48.dp).demoTarget(targets, TARGET_CELL_5)
                        else -> Modifier.size(48.dp)
                    }
                    Box(
                        modifier = cellModifier.background(cellBg, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = number.toString(),
                            color = cellFg,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Bottom bar like the real strict test screen: Previous, jump toggle +
 * position, Next or Submit — and always the second row beneath it, which in
 * strict mode holds Submit test alone (Show answer is gated off).
 */
@Composable
private fun StrictBottomBar(
    currentNumber: Int,
    showGrid: Boolean,
    targets: DemoTargets
) {
    val isLast = currentNumber == QUESTION_COUNT
    val canReveal = ExamMode.canReveal(practiceMode = false, strictMode = true)
    Column {
        Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(onClick = {}, enabled = currentNumber > 1) {
            Text(
                text = stringResource(R.string.previous),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        TextButton(
            onClick = {},
            modifier = Modifier.demoTarget(targets, TARGET_TOGGLE)
        ) {
            Text(
                text = stringResource(
                    if (showGrid) R.string.test_ux_jump_grid_hide
                    else R.string.test_ux_jump_grid
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = stringResource(R.string.position_progress_text, currentNumber, QUESTION_COUNT),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // The real bottom bar offers Submit on the last question.
        if (isLast) {
            Button(onClick = {}) {
                Text(
                    text = stringResource(R.string.submit),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Button(onClick = {}) {
                Text(
                    text = stringResource(R.string.next),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        }
        // The always-present second row: strict mode gates Show answer off,
        // so Submit test stands alone at full weight.
        if (!canReveal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.submit_test_2))
                }
            }
        }
    }
}