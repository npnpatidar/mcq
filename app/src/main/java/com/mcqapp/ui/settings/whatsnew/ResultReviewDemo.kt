package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Do it" button on the next-step card. */
private const val TARGET_DO_IT = "do-it"

/** The "Wrong" review filter chip. */
private const val TARGET_WRONG_FILTER = "wrong-filter"

/**
 * The result screen's next move, played as a scene a script loops through.
 *
 * After a test the result screen shows a score card, then a "Next step" with a
 * "Do it" button that acts on it, and filter chips that narrow the question
 * list to Wrong or Saved questions. In the real screen tapping "Do it" on a
 * review action selects the matching filter.
 *
 * The scene shows that real flow: the score and next step are visible, the
 * learner taps "Do it", and the Wrong filter is selected so only the wrong
 * questions remain. The final frame leaves the Wrong filter applied, so a
 * parked stage still explains the feature.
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
    // Which filter is selected; "all" at first, "wrong" after the next step.
    var selectedFilter by remember { mutableStateOf("all") }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the Wrong filter is applied, so a parked
            // stage shows the review view the next step leads to.
            selectedFilter = "wrong"
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            selectedFilter = "all"
            finger.hide()
            delay(700)
            // 1. The learner follows the suggested next step.
            finger.show(targets.center(TARGET_DO_IT) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_DO_IT))
            finger.tap()
            selectedFilter = "wrong"
            delay(2200)
            // 2. Pause on the filtered view, then point to the Wrong chip so
            // the filter that was applied is visible.
            finger.moveTo(targets.center(TARGET_WRONG_FILTER))
            delay(1200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        ResultReviewFrame(
            selectedFilter = selectedFilter,
            targets = targets,
            modifier = Modifier.fillMaxSize()
        )
        finger.Draw()
    }
}

/** A compact stand-in for the result screen: score, next step, filters, list. */
@Composable
private fun ResultReviewFrame(
    selectedFilter: String,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val wrongSelected = selectedFilter == "wrong"
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScoreCard()
        NextStepCard(targets = targets)
        FilterRow(
            wrongSelected = wrongSelected,
            targets = targets
        )
        if (wrongSelected) {
            QuestionRow(
                label = stringResource(R.string.wrong),
                labelColor = MaterialTheme.colorScheme.error,
                value = stringResource(R.string.demo_result_review_q1)
            )
            QuestionRow(
                label = stringResource(R.string.wrong),
                labelColor = MaterialTheme.colorScheme.error,
                value = stringResource(R.string.demo_result_review_q2)
            )
        } else {
            QuestionRow(
                label = stringResource(R.string.correct),
                labelColor = MaterialTheme.colorScheme.primary,
                value = stringResource(R.string.demo_result_review_q3)
            )
            QuestionRow(
                label = stringResource(R.string.wrong),
                labelColor = MaterialTheme.colorScheme.error,
                value = stringResource(R.string.demo_result_review_q1)
            )
            QuestionRow(
                label = stringResource(R.string.wrong),
                labelColor = MaterialTheme.colorScheme.error,
                value = stringResource(R.string.demo_result_review_q2)
            )
        }
    }
}

/** A small score card: the marks, the percentage bar and the count row. */
@Composable
private fun ScoreCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.demo_result_review_paper_name),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "7/10",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.report_score_line, 70),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { 0.7f },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Stat(label = stringResource(R.string.correct), value = "6", color = MaterialTheme.colorScheme.primary)
                Stat(label = stringResource(R.string.wrong), value = "4", color = MaterialTheme.colorScheme.error)
                Stat(label = stringResource(R.string.skipped), value = "0", color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

/** The next-step card with the suggested action and its "Do it" button. */
@Composable
private fun NextStepCard(targets: DemoTargets) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.test_ux_next_step),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.report_action_review_wrong, 4),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = stringResource(R.string.report_action_review_wrong_evidence_plain, 4),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_DO_IT)
            ) {
                Text(stringResource(R.string.test_ux_next_step_go))
            }
        }
    }
}

/** The filter chips row, showing Wrong selected and Saved available. */
@Composable
private fun FilterRow(wrongSelected: Boolean, targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.questions),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !wrongSelected,
                onClick = {},
                label = { Text(stringResource(R.string.r2_res_filter_all)) }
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
                label = { Text(stringResource(R.string.r2_res_filter_saved)) }
            )
        }
    }
}

/** One small question row in the filtered list. */
@Composable
private fun QuestionRow(
    label: String,
    labelColor: androidx.compose.ui.graphics.Color,
    value: String
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** One count in the score card, mirroring the real result screen's stat. */
@Composable
private fun Stat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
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
