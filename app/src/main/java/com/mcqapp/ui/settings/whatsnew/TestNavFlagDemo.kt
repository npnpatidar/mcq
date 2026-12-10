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
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.SubmitSummary
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The option the script taps to answer question 1. */
private const val TARGET_OPTION_Q1 = "option-q1-c"

/** The flag toggle in the top bar. */
private const val TARGET_FLAG = "flag"

/** The bookmark toggle in the top bar. */
private const val TARGET_BOOKMARK = "bookmark"

/** The answered-count button that opens the question palette. */
private const val TARGET_PALETTE = "palette-toggle"

/** Question 2's cell inside the palette (the jump target). */
private const val TARGET_JUMP_Q2 = "jump-q2"

/** The option the script taps to answer question 2. */
private const val TARGET_OPTION_Q2 = "option-q2-a"

/** The Submit button on the last question. */
private const val TARGET_SUBMIT = "submit"

/** The Submit button in the confirmation dialog. */
private const val TARGET_CONFIRM_SUBMIT = "confirm-submit"

/**
 * Dwell staged for question 1 (1:35) and question 2 (0:12). Question 1's value
 * is the slowest in the submit dialog, so the header and the dialog agree.
 */
private const val DWELL_Q1_SECONDS = 95L
private const val DWELL_Q2_SECONDS = 12L

private data class TestNavOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

/** Options for question 1 (a single-correct sample). */
private val Q1_OPTIONS = listOf(
    TestNavOption("A", R.string.demo_test_nav_flag_q1_option_a),
    TestNavOption("B", R.string.demo_test_nav_flag_q1_option_b),
    TestNavOption("C", R.string.demo_test_nav_flag_q1_option_c, TARGET_OPTION_Q1)
)

/** Options for question 2 (shown after jumping). */
private val Q2_OPTIONS = listOf(
    TestNavOption("A", R.string.demo_test_nav_flag_q2_option_a, TARGET_OPTION_Q2),
    TestNavOption("B", R.string.demo_test_nav_flag_q2_option_b),
    TestNavOption("C", R.string.demo_test_nav_flag_q2_option_c)
)

/**
 * The test navigation, flag and submit flow, played as a scene a script loops through.
 *
 * During a test the learner answers a question, can flag it for review, open the
 * question palette to jump to another question, and then submit to see a summary.
 * The flag and palette are hidden in strict exam mode, so this demo shows the
 * normal mode where they are available.
 *
 * The scene shows that real flow on a small two-question test: the learner answers
 * question 1, flags it, opens the palette and jumps to question 2, answers it, then
 * submits and confirms in the dialog. The final frame leaves the score summary
 * visible — a stand-in for the result screen the real screen opens — so a parked
 * stage still explains the feature.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun TestNavFlagDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scroll = remember { DemoScroll() }
    // Which question is on screen (0-based), selections, flags, and overlays.
    var currentIndex by remember { mutableStateOf(0) }
    var q1Selected by remember { mutableStateOf<String?>(null) }
    var q2Selected by remember { mutableStateOf<String?>(null) }
    var q1Flagged by remember { mutableStateOf(false) }
    var bookmarked by remember { mutableStateOf(false) }
    var paletteOpen by remember { mutableStateOf(false) }
    var confirmSubmit by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the test was submitted, so the summary is shown.
            currentIndex = 1
            q1Selected = "C"
            q2Selected = "A"
            q1Flagged = true
            bookmarked = true
            paletteOpen = false
            confirmSubmit = false
            submitted = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            currentIndex = 0
            q1Selected = null
            q2Selected = null
            q1Flagged = false
            bookmarked = false
            paletteOpen = false
            confirmSubmit = false
            submitted = false
            finger.hide()
            delay(700)
            // 1. Answer question 1 (scroll it into view first).
            scroll.scrollToTarget(targets, TARGET_OPTION_Q1)
            finger.show(targets.center(TARGET_OPTION_Q1) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_OPTION_Q1))
            finger.tap()
            q1Selected = "C"
            delay(700)
            // 2. Flag it for review.
            finger.moveTo(targets.center(TARGET_FLAG))
            finger.tap()
            q1Flagged = true
            delay(700)
            // 3. Bookmark it.
            finger.moveTo(targets.center(TARGET_BOOKMARK))
            finger.tap()
            bookmarked = true
            delay(700)
            // 4. Open the question palette.
            finger.moveTo(targets.center(TARGET_PALETTE))
            finger.tap()
            paletteOpen = true
            delay(900)
            // 5. Jump to question 2 from the palette.
            finger.moveTo(targets.center(TARGET_JUMP_Q2))
            finger.tap()
            currentIndex = 1
            paletteOpen = false
            delay(800)
            // 6. Answer question 2 (scroll it into view first).
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_OPTION_Q2)
            finger.show(targets.center(TARGET_OPTION_Q2))
            finger.moveTo(targets.center(TARGET_OPTION_Q2))
            finger.tap()
            q2Selected = "A"
            delay(700)
            // 7. Submit the test.
            finger.moveTo(targets.center(TARGET_SUBMIT))
            finger.tap()
            confirmSubmit = true
            delay(900)
            // 8. Confirm submit.
            finger.moveTo(targets.center(TARGET_CONFIRM_SUBMIT))
            finger.tap()
            confirmSubmit = false
            submitted = true
            delay(2200)
            finger.hide()
            delay(400)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (!submitted) {
            TestInProgress(
                currentIndex = currentIndex,
                q1Selected = q1Selected,
                q2Selected = q2Selected,
                q1Flagged = q1Flagged,
                bookmarked = bookmarked,
                paletteOpen = paletteOpen,
                confirmSubmit = confirmSubmit,
                scroll = scroll,
                targets = targets,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val answeredCount = listOf(q1Selected, q2Selected).count { it != null }
            // Same staged answers as TestInProgress: the script selects the
            // correct option for each question (Q1 "C", Q2 "A").
            val correctCount = listOf(q1Selected == "C", q2Selected == "A").count { it }
            SummaryFrame(
                answeredCount = answeredCount,
                correctCount = correctCount,
                wrongCount = answeredCount - correctCount,
                skippedCount = 2 - answeredCount,
                scroll = scroll,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/**
 * The in-progress test view: top bar, the palette card above a scrolling
 * question body, and the two pinned bottom rows — the real screen's order, so
 * opening the palette never moves the bottom bar.
 */
@Composable
private fun TestInProgress(
    currentIndex: Int,
    q1Selected: String?,
    q2Selected: String?,
    q1Flagged: Boolean,
    bookmarked: Boolean,
    paletteOpen: Boolean,
    confirmSubmit: Boolean,
    scroll: DemoScroll,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val questionCount = 2
    val answeredCount = listOf(q1Selected, q2Selected).count { it != null }
    // The script selects the correct option for each question (Q1 "C" is 11
    // players, Q2 "A" is Mercury-first), so a selection counts as correct here.
    val correctCount = listOf(q1Selected == "C", q2Selected == "A").count { it }
    val wrongCount = answeredCount - correctCount
    val skippedCount = questionCount - answeredCount
    val isLast = currentIndex == questionCount - 1
    val currentFlagged = if (currentIndex == 0) q1Flagged else false
    val currentSelected = if (currentIndex == 0) q1Selected else q2Selected
    val options = if (currentIndex == 0) Q1_OPTIONS else Q2_OPTIONS
    val questionRes = if (currentIndex == 0) {
        R.string.demo_test_nav_flag_q1
    } else {
        R.string.demo_test_nav_flag_q2
    }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            // Top bar: back, title, save & exit, timer, flag + bookmark icons,
            // exactly the actions a live sitting shows.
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
                    stringResource(R.string.demo_test_nav_flag_paper_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {}) {
                    Text(
                        text = stringResource(R.string.test_ux_save_and_exit),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TimerReadout(minutes = 9, seconds = 42)
                Spacer(Modifier.width(4.dp))
                // Flag toggle (normal mode only; hidden in strict mode).
                val flagState = stringResource(
                    if (currentFlagged) R.string.r2_test_flagged else R.string.r2_test_unflagged
                )
                IconToggleButton(
                    checked = currentFlagged,
                    onCheckedChange = {},
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { stateDescription = flagState }
                        .demoTarget(targets, TARGET_FLAG)
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = stringResource(R.string.flag_question),
                        tint = if (currentFlagged) verdictColors().tricky
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
                // Bookmark toggle (static for this scene but shown for fidelity).
                IconToggleButton(
                    checked = bookmarked && currentIndex == 0,
                    onCheckedChange = {},
                    modifier = Modifier
                        .size(48.dp)
                        .demoTarget(targets, TARGET_BOOKMARK)
                ) {
                    Icon(
                        imageVector = if (bookmarked && currentIndex == 0) {
                            Icons.Default.Bookmark
                        } else {
                            Icons.Filled.BookmarkBorder
                        },
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = if (bookmarked && currentIndex == 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            // The palette is an inline card at the top of the body, above the
            // scrolling question area, exactly as on the real screen — opening
            // it never moves the pinned bottom rows.
            if (paletteOpen) {
                PaletteCard(
                    currentIndex = currentIndex,
                    q1Answered = q1Selected != null,
                    q1Flagged = q1Flagged,
                    q2Answered = q2Selected != null,
                    targets = targets
                )
                Spacer(Modifier.height(6.dp))
            }

            // The question body scrolls (the real screen's weight(1f) scroll
            // region); the clock header and card live inside it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(scroll)
            ) {
                QuestionClockHeader(
                    currentIndex = currentIndex,
                    questionCount = questionCount
                )
                Spacer(Modifier.height(6.dp))
                QuestionCard(
                    questionRes = questionRes,
                    options = options,
                    selectedKey = currentSelected,
                    targets = targets
                )
            }

            Spacer(Modifier.height(6.dp))

            // Bottom bar: Previous | answered-count (opens palette) | Next/Submit.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {},
                    enabled = currentIndex > 0,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.previous), style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_PALETTE)
                ) {
                    Text(
                        stringResource(R.string.answered_progress_text, answeredCount, questionCount),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                if (isLast) {
                    Button(
                        onClick = {},
                        modifier = Modifier
                            .height(48.dp)
                            .demoTarget(targets, TARGET_SUBMIT)
                    ) {
                        Text(stringResource(R.string.submit), style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Button(onClick = {}, modifier = Modifier.height(48.dp)) {
                        Text(stringResource(R.string.next), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // The real screen's second bottom row: Show answer (normal mode can
            // reveal) and Submit test.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.show_answer))
                }
                Button(onClick = {}, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.submit_test_2))
                }
            }
        }

        if (confirmSubmit) {
            SubmitConfirmCard(
                answeredCount = answeredCount,
                questionCount = questionCount,
                correctCount = correctCount,
                wrongCount = wrongCount,
                skippedCount = skippedCount,
                flaggedCount = if (q1Flagged) 1 else 0,
                targets = targets,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp)
            )
        }
    }
}

/**
 * The real question clock header: a 48 dp control whose visible text is the
 * progress, marks and dwell pieces, speaking `question_clock` with its
 * running state. The dwell staged here is the slowest the submit dialog
 * names, so the two frames agree.
 */
@Composable
private fun QuestionClockHeader(currentIndex: Int, questionCount: Int) {
    val dwellSeconds = if (currentIndex == 0) DWELL_Q1_SECONDS else DWELL_Q2_SECONDS
    val progress = stringResource(R.string.question_progress_text, currentIndex + 1, questionCount)
    val marks = stringResource(R.string.marks_one, "1")
    val here = stringResource(R.string.dwell_here, Dwell.format(dwellSeconds))
    val clockLabel = stringResource(R.string.question_clock)
    val clockState = stringResource(R.string.clock_running)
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
}

/** The countdown readout, drawn like the real test timer: icon plus mm:ss. */
@Composable
private fun TimerReadout(minutes: Int, seconds: Int) {
    val timerLabel = stringResource(R.string.r2_test_time_remaining, minutes, seconds)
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
            text = stringResource(R.string.l_02d_02d).format(minutes, seconds),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** The current question and its options. No letter prefixes: the real test row draws a radio button and the option text only. */
@Composable
private fun QuestionCard(
    @StringRes questionRes: Int,
    options: List<TestNavOption>,
    selectedKey: String?,
    targets: DemoTargets
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(questionRes),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option ->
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

/** One option row, drawn like the real test option row: radio button and text. */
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
            RadioButton(
                selected = selected,
                onClick = null
            )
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
 * The question palette, drawn as the real one is: an inline card holding the
 * "Questions" label over an adaptive 44 dp grid in a fixed 180 dp box, with
 * 48 dp rounded-8 cells and no cell border.
 */
@Composable
private fun PaletteCard(
    currentIndex: Int,
    q1Answered: Boolean,
    q1Flagged: Boolean,
    q2Answered: Boolean,
    targets: DemoTargets
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.questions),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(8.dp))
            LazyVerticalGrid(
                columns = GridCells.Adaptive(44.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = 1) {
                    PaletteCell(
                        number = 1,
                        answered = q1Answered,
                        flagged = q1Flagged,
                        current = currentIndex == 0,
                        modifier = Modifier
                    )
                }
                // Question 2 cell: the jump target.
                item(key = 2) {
                    PaletteCell(
                        number = 2,
                        answered = q2Answered,
                        flagged = false,
                        current = currentIndex == 1,
                        modifier = Modifier.demoTarget(targets, TARGET_JUMP_Q2)
                    )
                }
            }
        }
    }
}

/** One numbered palette cell, coloured by its state (mirrors the real palette). */
@Composable
private fun PaletteCell(
    number: Int,
    answered: Boolean,
    flagged: Boolean,
    current: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = verdictColors()
    val bg = when {
        current -> MaterialTheme.colorScheme.primary
        answered -> colors.correctContainer
        flagged -> colors.trickyContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        current -> MaterialTheme.colorScheme.onPrimary
        answered -> colors.correctOnContainer
        flagged -> colors.trickyOnContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .size(48.dp)
            .background(bg, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = fg
        )
    }
}

/**
 * A compact submit confirmation, drawn from the test dialog's own summary lines.
 * The real dialog lists Answered / Unanswered / Flagged / Slowest through
 * [SubmitSummary.parts], offers "Review answers" inside the body, and dismisses
 * with "Review flagged" whenever a question is flagged.
 */
@Composable
private fun SubmitConfirmCard(
    answeredCount: Int,
    questionCount: Int,
    correctCount: Int,
    wrongCount: Int,
    skippedCount: Int,
    flaggedCount: Int,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val summary = SubmitSummary.Summary(
        answered = answeredCount,
        total = questionCount,
        flagged = flaggedCount,
        ungraded = 0,
        slowestQuestion = 1,
        slowestSeconds = DWELL_Q1_SECONDS
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.submit_test),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            SubmitSummary.parts(summary).forEach { line ->
                val text = when (line) {
                    is SubmitSummary.Line.Answered -> stringResource(
                        R.string.submit_answered_line,
                        line.answered,
                        line.total
                    )
                    is SubmitSummary.Line.Unanswered -> stringResource(
                        R.string.submit_unanswered_line,
                        line.unanswered
                    )
                    is SubmitSummary.Line.Flagged -> stringResource(
                        R.string.submit_flagged_line,
                        line.count
                    )
                    is SubmitSummary.Line.Ungraded -> stringResource(
                        R.string.submit_ungraded_line,
                        line.count
                    )
                    is SubmitSummary.Line.Slowest -> stringResource(
                        R.string.submit_slowest_line,
                        line.question,
                        Dwell.format(line.seconds)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (line is SubmitSummary.Line.Flagged) {
                        verdictColors().tricky
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
            TextButton(onClick = {}) {
                Text(stringResource(R.string.review_answers))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The real dialog sends a flagged learner back to the first
                // flagged question, so that is the dismiss action here. Confirm
                // and dismiss are both TextButtons, as on the real dialog.
                TextButton(onClick = {}) {
                    Text(
                        stringResource(
                            if (flaggedCount > 0) R.string.review_flagged else R.string.cancel
                        )
                    )
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM_SUBMIT)
                ) {
                    Text(stringResource(R.string.submit))
                }
            }
        }
    }
}

/**
 * The result summary shown after submit — the final, parked frame. The real
 * screen navigates away to the result screen, so this frame stands in for its
 * header card: the raw score, the score line, the progress bar, the
 * correct/wrong/skipped stats, the time taken and the study-unchanged line.
 * The card sits in the demo's scroll viewport, so it scrolls inside the fixed
 * stage instead of shrinking. The flagged count is a Test line — the submit
 * dialog reads `submit_flagged_line` — so it stays on [SubmitConfirmCard], the
 * frame that owns it, and never migrates here.
 */
@Composable
private fun SummaryFrame(
    answeredCount: Int,
    correctCount: Int,
    wrongCount: Int,
    skippedCount: Int,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    val questionCount = 2
    val scorePercent = if (questionCount > 0) correctCount * 100 / questionCount else 0
    Column(
        modifier = modifier
            .viewport(scroll)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            stringResource(R.string.results),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.demo_test_nav_flag_paper_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.l_1f_0f)
                        .format(correctCount.toDouble(), questionCount.toDouble()),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.report_score_line, scorePercent),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (questionCount > 0) correctCount.toFloat() / questionCount else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    SummaryStat(
                        label = stringResource(R.string.correct),
                        value = correctCount.toString(),
                        color = MaterialTheme.colorScheme.primary
                    )
                    SummaryStat(
                        label = stringResource(R.string.wrong),
                        value = wrongCount.toString(),
                        color = MaterialTheme.colorScheme.error
                    )
                    SummaryStat(
                        label = stringResource(R.string.skipped),
                        value = skippedCount.toString(),
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.time_taken_02d_02d, 4, 32),
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.report_study_unchanged),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.report_answered_line,
                        answeredCount,
                        questionCount,
                        correctCount,
                        wrongCount,
                        skippedCount
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/** One count in the summary header, mirroring the real result screen's stat. */
@Composable
private fun SummaryStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}