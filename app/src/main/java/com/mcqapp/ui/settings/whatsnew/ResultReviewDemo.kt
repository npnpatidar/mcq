package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Review answers" button on the result summary screen. */
private const val TARGET_REVIEW_ANSWERS = "review-answers"

/** The "Wrong" review filter chip on the review screen. */
private const val TARGET_WRONG_FILTER = "wrong-filter"

private enum class DemoScreen { SUMMARY, REVIEW }

/**
 * The test result review flow, played as a scene a script loops through.
 *
 * The real flow starts on the result screen (score, stats, next move) and lets
 * the learner review the answers with correct/wrong markers. This scene shows
 * that: it opens on the full result summary screen, the learner taps "Review
 * answers", the review list appears with verdict markers and question detail,
 * then the Wrong filter is applied so only the wrong answers remain.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun ResultReviewDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var screen by remember { mutableStateOf(DemoScreen.SUMMARY) }
    var selectedFilter by remember { mutableStateOf("all") }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the review screen is open with the Wrong
            // filter applied, so a parked stage shows the review the learner
            // lands on.
            screen = DemoScreen.REVIEW
            selectedFilter = "wrong"
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            screen = DemoScreen.SUMMARY
            selectedFilter = "all"
            finger.hide()
            delay(900)
            // 1. The learner reads the result summary, then goes to review.
            finger.show(targets.center(TARGET_REVIEW_ANSWERS) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_REVIEW_ANSWERS))
            finger.tap()
            screen = DemoScreen.REVIEW
            selectedFilter = "all"
            delay(1400)
            // 2. The full review is visible; narrow it to the wrong answers.
            finger.moveTo(targets.center(TARGET_WRONG_FILTER))
            finger.tap()
            selectedFilter = "wrong"
            delay(2200)
            // 3. Pause on the filtered review detail, then rest.
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (screen) {
            DemoScreen.SUMMARY -> SummaryScreen(targets = targets)
            DemoScreen.REVIEW -> ReviewScreen(
                selectedFilter = selectedFilter,
                targets = targets
            )
        }
        finger.Draw()
    }
}

/** The main result summary screen: score card, then the review entry point. */
@Composable
private fun SummaryScreen(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        DemoTopBar(
            titleRes = R.string.results
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryScoreCard()
            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_REVIEW_ANSWERS)
            ) {
                Text(stringResource(R.string.review_answers))
            }
        }
    }
}

/** A compact top app bar, mirroring the real result/review screen bar. */
@Composable
private fun DemoTopBar(@StringRes titleRes: Int) {
    Surface(tonalElevation = 2.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                modifier = Modifier.padding(8.dp).size(20.dp)
            )
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                Icons.Default.MoreVert,
                contentDescription = null,
                modifier = Modifier.padding(8.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The score summary card, mirroring the real result header. */
@Composable
private fun SummaryScoreCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.demo_result_review_paper_name),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.demo_result_review_date),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.demo_result_review_meta),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.l_1f_0f).format(7.0, 10.0),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.report_score_line, 70),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { 0.7f },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Stat(label = stringResource(R.string.correct), value = "7", color = MaterialTheme.colorScheme.primary)
                Stat(label = stringResource(R.string.wrong), value = "2", color = MaterialTheme.colorScheme.error)
                Stat(label = stringResource(R.string.skipped), value = "1", color = MaterialTheme.colorScheme.outline)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.time_taken_02d_02d, 4, 32),
                style = MaterialTheme.typography.labelMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.report_study_unchanged),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** The review screen: filters and the answer list with correct/wrong markers. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewScreen(selectedFilter: String, targets: DemoTargets) {
    val wrongSelected = selectedFilter == "wrong"
    Column(modifier = Modifier.fillMaxSize()) {
        DemoTopBar(titleRes = R.string.attempt_review)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.questions),
                style = MaterialTheme.typography.titleSmall
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !wrongSelected,
                    onClick = {},
                    label = { Text(stringResource(R.string.r2_res_filter_all)) }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.correct)) }
                )
                FilterChip(
                    selected = wrongSelected,
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_WRONG_FILTER),
                    label = { Text(stringResource(R.string.r2_res_filter_wrong)) }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.skipped)) }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.r2_res_filter_saved)) }
                )
            }

            if (wrongSelected) {
                WrongDetailCard(
                    index = 2,
                    question = stringResource(R.string.demo_result_review_q2),
                    options = listOf(
                        OptionRow("120", OptionMark.NEUTRAL),
                        OptionRow(stringResource(R.string.demo_result_review_q2_opt_b), OptionMark.WRONG_CHOSEN),
                        OptionRow(stringResource(R.string.demo_result_review_q2_opt_c), OptionMark.CORRECT),
                        OptionRow("24", OptionMark.NEUTRAL)
                    ),
                    explanation = stringResource(R.string.demo_result_review_q2_explanation),
                    timeSpent = "0:48"
                )
                WrongDetailCard(
                    index = 5,
                    question = stringResource(R.string.demo_result_review_q1),
                    options = listOf(
                        OptionRow(stringResource(R.string.demo_result_review_q1_opt_a), OptionMark.CORRECT),
                        OptionRow(stringResource(R.string.demo_result_review_q1_opt_b), OptionMark.WRONG_CHOSEN),
                        OptionRow(stringResource(R.string.demo_result_review_q1_opt_c), OptionMark.NEUTRAL),
                        OptionRow(stringResource(R.string.demo_result_review_q1_opt_d), OptionMark.NEUTRAL)
                    ),
                    explanation = stringResource(R.string.demo_result_review_q1_explanation),
                    timeSpent = "1:12"
                )
            } else {
                CompactResultCard(
                    index = 1,
                    questionRes = R.string.demo_result_review_q3,
                    verdictGlyph = "✓",
                    verdictLabelRes = R.string.correct,
                    verdictColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                )
                CompactResultCard(
                    index = 2,
                    questionRes = R.string.demo_result_review_q2,
                    verdictGlyph = "✗",
                    verdictLabelRes = R.string.wrong,
                    verdictColor = MaterialTheme.colorScheme.error,
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                )
                CompactResultCard(
                    index = 3,
                    questionRes = R.string.demo_result_review_q4,
                    verdictGlyph = "✓",
                    verdictLabelRes = R.string.correct,
                    verdictColor = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                )
            }
        }
    }
}

private enum class OptionMark { CORRECT, WRONG_CHOSEN, NEUTRAL }

private data class OptionRow(val text: String, val mark: OptionMark)

/** A compact question row for the mixed "All" list. */
@Composable
private fun CompactResultCard(
    index: Int,
    @StringRes questionRes: Int,
    verdictGlyph: String,
    @StringRes verdictLabelRes: Int,
    verdictColor: Color,
    containerColor: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = stringResource(R.string.editor_index, index),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                text = stringResource(questionRes),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = verdictGlyph,
                style = MaterialTheme.typography.labelMedium,
                color = verdictColor
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(verdictLabelRes),
                style = MaterialTheme.typography.labelMedium,
                color = verdictColor
            )
        }
    }
}

/** A detailed wrong-answer card, mirroring the real result review card. */
@Composable
private fun WrongDetailCard(
    index: Int,
    question: String,
    options: List<OptionRow>,
    explanation: String,
    timeSpent: String
) {
    val verdictColor = MaterialTheme.colorScheme.error
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = question,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "✗",
                    style = MaterialTheme.typography.labelMedium,
                    color = verdictColor
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.wrong),
                    style = MaterialTheme.typography.labelMedium,
                    color = verdictColor
                )
                Icon(
                    Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_question),
                    modifier = Modifier.padding(start = 4.dp).size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            options.forEach { option ->
                val (glyph, color) = when (option.mark) {
                    OptionMark.CORRECT -> "✓" to MaterialTheme.colorScheme.primary
                    OptionMark.WRONG_CHOSEN -> "✗" to MaterialTheme.colorScheme.error
                    OptionMark.NEUTRAL -> "○" to MaterialTheme.colorScheme.onSurface
                }
                Row(modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        text = glyph,
                        color = color,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.width(20.dp)
                    )
                    Text(
                        text = option.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (option.mark == OptionMark.NEUTRAL) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            color
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.Default.Lightbulb,
                    contentDescription = stringResource(R.string.explanation),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp).size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = explanation,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.report_time_spent, timeSpent),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** One count in the score card, mirroring the real result screen's stat. */
@Composable
private fun Stat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall
        )
    }
}
