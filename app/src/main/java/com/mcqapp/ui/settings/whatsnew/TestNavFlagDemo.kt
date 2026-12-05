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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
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

private data class TestNavOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

/** Options for question 1 (a single-correct sample). */
private val Q1_OPTIONS = listOf(
    TestNavOption("A", R.string.demo_test_nav_flag_q1_option_a),
    TestNavOption("B", R.string.demo_test_nav_flag_q1_option_b),
    TestNavOption("C", R.string.demo_test_nav_flag_q1_option_c, TARGET_OPTION_Q1),
    TestNavOption("D", R.string.demo_test_nav_flag_q1_option_d)
)

/** Options for question 2 (shown after jumping). */
private val Q2_OPTIONS = listOf(
    TestNavOption("A", R.string.demo_test_nav_flag_q2_option_a, TARGET_OPTION_Q2),
    TestNavOption("B", R.string.demo_test_nav_flag_q2_option_b),
    TestNavOption("C", R.string.demo_test_nav_flag_q2_option_c),
    TestNavOption("D", R.string.demo_test_nav_flag_q2_option_d)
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
 * submits and sees the summary. The final frame leaves the summary visible, so a
 * parked stage still explains the feature.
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
            // 1. Answer question 1.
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
            // 6. Answer question 2.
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
                flaggedCount = if (q1Flagged) 1 else 0,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/** The in-progress test view: top bar, question card, palette, and bottom bar. */
@Composable
private fun TestInProgress(
    currentIndex: Int,
    q1Selected: String?,
    q2Selected: String?,
    q1Flagged: Boolean,
    bookmarked: Boolean,
    paletteOpen: Boolean,
    confirmSubmit: Boolean,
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
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            // Top bar: back, title, timer, flag + bookmark icons.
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
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "09:42",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                // Flag toggle (normal mode only; hidden in strict mode).
                IconToggleButton(
                    checked = currentFlagged,
                    onCheckedChange = {},
                    modifier = Modifier
                        .size(48.dp)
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

            // Question progress and marks, like the real test header.
            Text(
                text = stringResource(R.string.question_progress_text, currentIndex + 1, questionCount) +
                    " · " + stringResource(R.string.marks_one, "1") +
                    " · " + stringResource(R.string.dwell_here, "0:12"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(6.dp))

            QuestionCard(
                questionNumber = currentIndex + 1,
                questionCount = questionCount,
                questionRes = questionRes,
                options = options,
                selectedKey = currentSelected,
                targets = targets,
                modifier = Modifier.weight(1f)
            )

            if (paletteOpen) {
                Spacer(Modifier.height(6.dp))
                PaletteCard(
                    currentIndex = currentIndex,
                    q1Answered = q1Selected != null,
                    q1Flagged = q1Flagged,
                    q2Answered = q2Selected != null,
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

/** The current question and its options. */
@Composable
private fun QuestionCard(
    questionNumber: Int,
    questionCount: Int,
    @StringRes questionRes: Int,
    options: List<TestNavOption>,
    selectedKey: String?,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(
            modifier = Modifier
                .padding(10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                stringResource(R.string.question_progress_text, questionNumber, questionCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(questionRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { option ->
                    OptionRow(
                        key = option.key,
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

/** One option row. Selected options are highlighted; the row itself is not clickable. */
@Composable
private fun OptionRow(
    key: String,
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = container,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = null
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "$key.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** The question palette: a small grid showing answered, flagged and current state. */
@Composable
private fun PaletteCard(
    currentIndex: Int,
    q1Answered: Boolean,
    q1Flagged: Boolean,
    q2Answered: Boolean,
    targets: DemoTargets
) {
    val colors = verdictColors()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                stringResource(R.string.questions),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Question 1 cell: answered/flagged/current.
                PaletteCell(
                    number = 1,
                    answered = q1Answered,
                    flagged = q1Flagged,
                    current = currentIndex == 0,
                    answeredColor = colors.correctContainer,
                    answeredOnColor = colors.correctOnContainer,
                    flaggedColor = colors.trickyContainer,
                    flaggedOnColor = colors.trickyOnContainer,
                    modifier = Modifier
                )
                // Question 2 cell: the jump target.
                PaletteCell(
                    number = 2,
                    answered = q2Answered,
                    flagged = false,
                    current = currentIndex == 1,
                    answeredColor = colors.correctContainer,
                    answeredOnColor = colors.correctOnContainer,
                    flaggedColor = colors.trickyContainer,
                    flaggedOnColor = colors.trickyOnContainer,
                    modifier = Modifier.demoTarget(targets, TARGET_JUMP_Q2)
                )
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
    answeredColor: androidx.compose.ui.graphics.Color,
    answeredOnColor: androidx.compose.ui.graphics.Color,
    flaggedColor: androidx.compose.ui.graphics.Color,
    flaggedOnColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    val bg = when {
        current -> MaterialTheme.colorScheme.primary
        answered -> answeredColor
        flagged -> flaggedColor
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        current -> MaterialTheme.colorScheme.onPrimary
        answered -> answeredOnColor
        flagged -> flaggedOnColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (flagged && !current) {
        BorderStroke(1.dp, verdictColors().tricky)
    } else {
        null
    }
    Box(modifier = modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = RoundedCornerShape(8.dp),
            color = bg,
            border = border
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = fg
                )
            }
        }
    }
}

/** A compact submit confirmation shown before the final summary. */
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
            Text(
                text = stringResource(
                    R.string.report_answered_line,
                    answeredCount,
                    questionCount,
                    correctCount,
                    wrongCount,
                    skippedCount
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.report_score_line, 100),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (flaggedCount > 0) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.submit_flagged_line, flaggedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = verdictColors().tricky
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cancel),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM_SUBMIT)
                ) {
                    Text(stringResource(R.string.submit))
                }
            }
        }
    }
}

/** The result summary shown after submit — the final, parked frame. */
@Composable
private fun SummaryFrame(
    answeredCount: Int,
    correctCount: Int,
    wrongCount: Int,
    skippedCount: Int,
    flaggedCount: Int,
    modifier: Modifier = Modifier
) {
    val questionCount = 2
    val scorePercent = 100
    Column(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            stringResource(R.string.results),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = stringResource(R.string.report_score_line, scorePercent),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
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
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.correct) + ": $correctCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (flaggedCount > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.submit_flagged_line, flaggedCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = verdictColors().tricky
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.review_answers),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
