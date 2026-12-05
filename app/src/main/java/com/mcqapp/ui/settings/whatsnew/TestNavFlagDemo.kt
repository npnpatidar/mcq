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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The option the script taps to answer question 1. */
private const val TARGET_OPTION = "option-c"

/** The flag toggle in the top bar. */
private const val TARGET_FLAG = "flag"

/** The answered-count button that opens the question palette. */
private const val TARGET_PALETTE = "palette-toggle"

/** Question 2's cell inside the palette (the jump target). */
private const val TARGET_JUMP_Q2 = "jump-q2"

/** The Submit button on the last question. */
private const val TARGET_SUBMIT = "submit"

private data class TestNavOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

/** Options for question 1 (a single-correct sample). */
private val Q1_OPTIONS = listOf(
    TestNavOption("A", R.string.demo_test_nav_flag_q1_option_a),
    TestNavOption("B", R.string.demo_test_nav_flag_q1_option_b),
    TestNavOption("C", R.string.demo_test_nav_flag_q1_option_c, TARGET_OPTION),
    TestNavOption("D", R.string.demo_test_nav_flag_q1_option_d)
)

/** Options for question 2 (shown after jumping). */
private val Q2_OPTIONS = listOf(
    TestNavOption("A", R.string.demo_test_nav_flag_q2_option_a),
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
 * question 1, flags it, opens the palette and jumps to question 2, then submits and
 * sees the summary. The final frame leaves the summary visible, so a parked stage
 * still explains the feature.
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
    // Which question is on screen (0-based), its selected option key, and flags.
    var currentIndex by remember { mutableStateOf(0) }
    var q1Selected by remember { mutableStateOf<String?>(null) }
    var flagged by remember { mutableStateOf(false) }
    var paletteOpen by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the test was submitted, so the summary is shown.
            currentIndex = 1
            q1Selected = "C"
            flagged = true
            paletteOpen = false
            submitted = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            currentIndex = 0
            q1Selected = null
            flagged = false
            paletteOpen = false
            submitted = false
            finger.hide()
            delay(700)
            // 1. Answer question 1.
            finger.show(targets.center(TARGET_OPTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_OPTION))
            finger.tap()
            q1Selected = "C"
            delay(700)
            // 2. Flag it for review.
            finger.moveTo(targets.center(TARGET_FLAG))
            finger.tap()
            flagged = true
            delay(800)
            // 3. Open the question palette.
            finger.moveTo(targets.center(TARGET_PALETTE))
            finger.tap()
            paletteOpen = true
            delay(1000)
            // 4. Jump to question 2 from the palette.
            finger.moveTo(targets.center(TARGET_JUMP_Q2))
            finger.tap()
            currentIndex = 1
            paletteOpen = false
            delay(900)
            // 5. Submit the test.
            finger.moveTo(targets.center(TARGET_SUBMIT))
            finger.tap()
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
                flagged = flagged,
                paletteOpen = paletteOpen,
                targets = targets,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SummaryFrame(modifier = Modifier.fillMaxSize())
        }
        finger.Draw()
    }
}

/** The in-progress test view: top bar, question card, palette, and bottom bar. */
@Composable
private fun TestInProgress(
    currentIndex: Int,
    q1Selected: String?,
    flagged: Boolean,
    paletteOpen: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val questionCount = 2
    val answeredCount = if (q1Selected != null) 1 else 0
    val isLast = currentIndex == questionCount - 1

    Column(modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        // Top bar: title on the left, flag + bookmark icons on the right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.demo_test_nav_flag_paper_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Flag toggle (normal mode only; hidden in strict mode).
            Surface(
                modifier = Modifier.demoTarget(targets, TARGET_FLAG),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface
            ) {
                Icon(
                    imageVector = Icons.Default.Flag,
                    contentDescription = stringResource(R.string.flag_question),
                    tint = if (flagged) verdictColors().tricky
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(6.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            // Bookmark icon (static, shown to match the real test top bar).
            Icon(
                imageVector = Icons.Filled.BookmarkBorder,
                contentDescription = stringResource(R.string.bookmark_question),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(6.dp)
            )
        }

        Spacer(Modifier.height(8.dp))

        QuestionCard(
            questionNumber = currentIndex + 1,
            questionCount = questionCount,
            questionRes = if (currentIndex == 0) {
                R.string.demo_test_nav_flag_q1
            } else {
                R.string.demo_test_nav_flag_q2
            },
            options = if (currentIndex == 0) Q1_OPTIONS else Q2_OPTIONS,
            selectedKey = if (currentIndex == 0) q1Selected else null,
            targets = targets
        )

        if (paletteOpen) {
            Spacer(Modifier.height(8.dp))
            PaletteCard(
                currentIndex = currentIndex,
                q1Answered = q1Selected != null,
                q1Flagged = flagged,
                targets = targets
            )
        }

        Spacer(Modifier.weight(1f))

        // Bottom bar: Previous | answered-count (opens palette) | Next/Submit.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = {}, enabled = currentIndex > 0) {
                Text(stringResource(R.string.previous))
            }
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_PALETTE)
            ) {
                Text(stringResource(R.string.answered_progress_text, answeredCount, questionCount))
            }
            if (isLast) {
                Button(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_SUBMIT)
                ) {
                    Text(stringResource(R.string.submit))
                }
            } else {
                Button(onClick = {}) {
                    Text(stringResource(R.string.next))
                }
            }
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
    targets: DemoTargets
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.question_progress_text, questionNumber, questionCount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(questionRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = container,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "$key.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A compact stand-in for the real question palette. Cells follow the same
 * colour priority as the real palette in normal mode: current, then answered,
 * then flagged, then unanswered.
 */
@Composable
private fun PaletteCard(
    currentIndex: Int,
    q1Answered: Boolean,
    q1Flagged: Boolean,
    targets: DemoTargets
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(stringResource(R.string.questions), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaletteCell(
                    index = 0,
                    current = currentIndex == 0,
                    answered = q1Answered,
                    flagged = q1Flagged,
                    modifier = Modifier
                )
                PaletteCell(
                    index = 1,
                    current = currentIndex == 1,
                    answered = false,
                    flagged = false,
                    modifier = Modifier.demoTarget(targets, TARGET_JUMP_Q2)
                )
            }
        }
    }
}

/** One palette cell, coloured by the same priority as the real test palette. */
@Composable
private fun PaletteCell(
    index: Int,
    current: Boolean,
    answered: Boolean,
    flagged: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = verdictColors()
    val bg = when {
        current -> MaterialTheme.colorScheme.primary
        answered -> palette.correctContainer
        flagged -> palette.trickyContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        current -> MaterialTheme.colorScheme.onPrimary
        answered -> palette.correctOnContainer
        flagged -> palette.trickyOnContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .background(bg, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = (index + 1).toString(),
            color = fg,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/** The summary shown after submitting the test. */
@Composable
private fun SummaryFrame(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.report_score_line, 50),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.report_answered_line, 1, 2, 1, 0, 1),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            SummaryStat(label = stringResource(R.string.correct), value = "1")
            SummaryStat(label = stringResource(R.string.wrong), value = "0")
            SummaryStat(label = stringResource(R.string.skipped), value = "1")
        }
    }
}

/** A small label/value pair used in the summary. */
@Composable
private fun SummaryStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
