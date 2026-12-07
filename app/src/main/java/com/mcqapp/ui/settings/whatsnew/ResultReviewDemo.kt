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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.ReviewFilters
import com.mcqapp.domain.labelRes
import com.mcqapp.domain.TestType
import com.mcqapp.ui.common.testTypeLabel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date

/** The Wrong review filter chip on the result screen: the entry into the review list. */
private const val TARGET_REVIEW_ANSWERS = "review-answers"

/** The "Wrong" review filter chip on the review screen. */
private const val TARGET_WRONG_FILTER = "wrong-filter"

/** The question ids the demo's attempt has bookmarked (the real row shows one). */
private val DEMO_BOOKMARKED = setOf("q2")

/** Whether the demo attempt carries dwell data, like a real timed attempt. */
private const val DEMO_SHOW_DWELL = true

/** Ungraded questions in the demo attempt (none: every question has a key). */
private const val DEMO_UNGRADED = 0

/** The finished-at stamp the scene formats the way the real header does. */
private const val DEMO_FINISHED_AT = 1_765_000_000_000L

private enum class DemoScreen { SUMMARY, REVIEW }

/**
 * The test result review flow, played as a scene a script loops through.
 *
 * The real flow stays on one screen: the result summary (score, next step,
 * what it means) sits above the question list, and the review filter chips —
 * the real entry into the answers — narrow that list to correct, wrong,
 * skipped or saved questions with their markers and explanations.
 *
 * The scene shows that: it opens on the result summary, the learner taps the
 * Wrong filter chip, and the wrong answers appear with their options and
 * explanations. The final frame parks on the filtered review list, so a parked
 * stage still explains the feature.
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
    var selectedFilter by remember { mutableStateOf(ReviewFilters.ALL) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the review list is open with the Wrong
            // filter applied, so a parked stage shows the review the flow
            // leads to.
            screen = DemoScreen.REVIEW
            selectedFilter = ReviewFilters.WRONG
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            screen = DemoScreen.SUMMARY
            selectedFilter = ReviewFilters.ALL
            finger.hide()
            delay(900)
            // 1. The learner reads the result summary, then taps the Wrong
            // filter chip — the real way into the answer review.
            finger.show(targets.center(TARGET_REVIEW_ANSWERS) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_REVIEW_ANSWERS))
            finger.tap()
            screen = DemoScreen.REVIEW
            selectedFilter = ReviewFilters.WRONG
            delay(1400)
            // 2. Point at the filtered review list, then rest.
            finger.moveTo(targets.center(TARGET_WRONG_FILTER))
            delay(900)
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

/** The main result summary screen: header card, next step, meaning, then the filters. */
@Composable
private fun SummaryScreen(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        DemoTopBar(
            titleRes = R.string.results
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryScoreCard()
            NextStepHeroCard()
            MeaningCard()
            FilterChipsRow(
                selectedFilter = ReviewFilters.ALL,
                targets = targets
            )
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
                contentDescription = stringResource(R.string.report_export),
                modifier = Modifier.padding(8.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The result header card: the paper, the attempt's finish time through the
 * device locale, the real header line, the marks and the score block.
 */
@Composable
private fun SummaryScoreCard() {
    val locale = LocalConfiguration.current.locales[0]
    val finishedAt = SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
        .format(Date(DEMO_FINISHED_AT))
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.demo_result_review_paper_name),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = finishedAt,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.report_mock) + " · " +
                    testTypeLabel(TestType.RANDOM) + " · " +
                    pluralStringResource(R.plurals.report_header_questions, 10, 10) + " · " +
                    stringResource(R.string.report_comparable),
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
            if (DEMO_SHOW_DWELL) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.time_taken_02d_02d, 4, 32),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.report_study_unchanged),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/** The recommendation the real screen puts directly under the header card. */
@Composable
private fun NextStepHeroCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.test_ux_next_step),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.report_action_review_wrong, 2),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.report_action_review_wrong_evidence_plain, 2),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = {}) {
                Text(stringResource(R.string.test_ux_next_step_go))
            }
        }
    }
}

/** The "what this result means" card the real screen puts under the next step. */
@Composable
private fun MeaningCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.report_meaning_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.report_answered_line,
                    10,
                    10,
                    7,
                    2,
                    1
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.report_score_line, 70) +
                    " · " + stringResource(R.string.report_no_marking_note),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/**
 * The review filter chips, in the order the real screen builds them: All,
 * Correct, Wrong, Skipped, then Ungraded / Slow / Saved only when the attempt
 * has data for them.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChipsRow(
    selectedFilter: String,
    targets: DemoTargets
) {
    val chips = buildList {
        add(ReviewFilters.ALL)
        add(ReviewFilters.CORRECT)
        add(ReviewFilters.WRONG)
        add(ReviewFilters.SKIPPED)
        if (DEMO_UNGRADED > 0) add(ReviewFilters.UNGRADED)
        if (DEMO_SHOW_DWELL) add(ReviewFilters.SLOW)
        if (DEMO_BOOKMARKED.isNotEmpty()) add(ReviewFilters.SAVED)
    }
    Column {
        Text(
            text = stringResource(R.string.questions),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEach { key ->
                val selected = key == selectedFilter
                FilterChip(
                    selected = selected,
                    onClick = {},
                    modifier = when (key) {
                        ReviewFilters.WRONG -> if (selectedFilter == ReviewFilters.ALL) {
                            // On the summary screen this chip is the way in.
                            Modifier.demoTarget(targets, TARGET_REVIEW_ANSWERS)
                        } else {
                            // On the review screen it shows the applied filter.
                            Modifier.demoTarget(targets, TARGET_WRONG_FILTER)
                        }
                        else -> Modifier
                    },
                    label = { Text(stringResource(key.labelRes)) }
                )
            }
        }
    }
}

/**
 * The review state: the same result screen, with the Wrong filter applied.
 *
 * The real screen is one screen — the report cards, the filter chips and the
 * paged list sit in one LazyColumn and the chips filter that list in place
 * (ResultsScreen.kt:360-420) — so this frame keeps the summary cards and adds
 * the first wrong answer below them, in the real screen's own order. Its title
 * is `R.string.results`, the title the real bar shows for the route the app
 * opens: `R.string.attempt_review` is the real bar's reviewMode title
 * (ResultsScreen.kt:177), and no code opens that route
 * (McqNavHost.kt:279,291), so the scene must not draw a second screen that
 * ships nowhere.
 */
@Composable
private fun ReviewScreen(selectedFilter: String, targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        DemoTopBar(titleRes = R.string.results)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The summary stays, exactly as the real screen keeps it: the
            // chips filter the list under it, they do not replace the screen.
            SummaryScoreCard()
            NextStepHeroCard()
            MeaningCard()
            FilterChipsRow(
                selectedFilter = selectedFilter,
                targets = targets
            )
            // One wrong answer in the parked frame: the fit measures the whole
            // frame and scales it to the stage, so nothing is cut.
            WrongDetailCard(
                index = 2,
                questionRes = R.string.demo_result_review_q2,
                options = listOf(
                    OptionRow(R.string.demo_result_review_q2_opt_a, OptionMark.NEUTRAL),
                    OptionRow(R.string.demo_result_review_q2_opt_b, OptionMark.WRONG_CHOSEN),
                    OptionRow(R.string.demo_result_review_q2_opt_c, OptionMark.CORRECT),
                    OptionRow(R.string.demo_result_review_q2_opt_d, OptionMark.NEUTRAL)
                ),
                explanationRes = R.string.demo_result_review_q2_explanation,
                timeSpent = "0:48",
                bookmarked = true
            )
        }
    }
}

private enum class OptionMark { CORRECT, WRONG_CHOSEN, NEUTRAL }

private data class OptionRow(@StringRes val textRes: Int, val mark: OptionMark)

/** A detailed wrong-answer card, mirroring the real result review card. */
@Composable
private fun WrongDetailCard(
    index: Int,
    @StringRes questionRes: Int,
    options: List<OptionRow>,
    @StringRes explanationRes: Int,
    timeSpent: String?,
    bookmarked: Boolean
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
                    text = stringResource(questionRes),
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
                    imageVector = if (bookmarked) Icons.Default.Bookmark
                    else Icons.Default.BookmarkBorder,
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
                        text = stringResource(option.textRes),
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
                    text = stringResource(explanationRes),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
            }

            // The real card shows the dwell only when the attempt has dwell data.
            if (timeSpent != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.report_time_spent, timeSpent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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