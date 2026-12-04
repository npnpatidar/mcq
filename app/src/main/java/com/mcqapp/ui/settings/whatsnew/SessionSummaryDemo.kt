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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import kotlinx.coroutines.delay

/** The "Done for now" button in the study session header. */
private const val TARGET_DONE_FOR_NOW = "done-for-now"

/** The "Study again" button on the session summary. */
private const val TARGET_STUDY_AGAIN = "study-again"

/**
 * The session summary shown when the learner stops a study sitting early,
 * played as a scene a script loops through.
 *
 * In Study the learner can tap "Done for now" to end the sitting before it
 * finishes on its own. Study then shows a summary: how many cards were
 * reviewed, how the time was spent, and a "Study again" button to go back to
 * the same sitting. When any self-graded card was in the sitting there is no
 * honest correctness score, so the summary does not show a recall percentage.
 *
 * The scene shows that real flow: the learner taps "Done for now" during a
 * sitting, and the summary screen appears. The final frame leaves the summary
 * visible so a parked stage still explains the feature.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun SessionSummaryDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // Whether the learner has stopped the sitting and the summary is showing.
    var summaryShown by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the summary is visible, so a parked stage
            // shows what the learner sees after stopping early.
            summaryShown = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            summaryShown = false
            finger.hide()
            delay(700)
            // 1. The learner decides to stop this sitting for now.
            finger.show(targets.center(TARGET_DONE_FOR_NOW) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_DONE_FOR_NOW))
            finger.tap()
            summaryShown = true
            delay(2600)
            // 2. Pause on the summary, then point to "Study again" so the way
            // back into the same sitting is visible.
            finger.moveTo(targets.center(TARGET_STUDY_AGAIN))
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (!summaryShown) {
            StudyInProgress(
                targets = targets,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SummaryFrame(
                targets = targets,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/** A small stand-in for a study sitting in progress, with "Done for now". */
@Composable
private fun StudyInProgress(targets: DemoTargets, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_DONE_FOR_NOW)
            ) {
                Text(stringResource(R.string.done_for_now))
            }
        }
        Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    stringResource(R.string.demo_session_summary_question),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.demo_session_summary_tap_to_reveal),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * The summary shown after stopping early. It uses the real summary strings for
 * the title, counts, time split and actions. No recall percentage is shown:
 * when a self-graded card was in the sitting there is no honest correctness
 * score to report.
 */
@Composable
private fun SummaryFrame(targets: DemoTargets, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(R.string.session_complete),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.study_session_summary, 8, 2, 6),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(
                R.string.session_time_split,
                stringResource(R.string.demo_session_summary_time_questions),
                stringResource(R.string.demo_session_summary_time_answers),
                stringResource(R.string.demo_session_summary_time_total)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, TARGET_STUDY_AGAIN)
        ) {
            Text(stringResource(R.string.study_again))
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.done))
        }
    }
}
