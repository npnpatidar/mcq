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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.ui.res.pluralStringResource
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
 * The scene starts on the main Study screen during a sitting, then the learner
 * taps "Done for now" and the summary screen appears. The final frame leaves
 * the summary visible so a parked stage still explains the feature.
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
            // Hold on the main Study screen so the in-session context is clear.
            delay(1100)
            // 1. The learner decides to stop this sitting for now.
            finger.show(targets.center(TARGET_DONE_FOR_NOW) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_DONE_FOR_NOW))
            delay(200)
            finger.tap()
            summaryShown = true
            // Let the summary be read: counts, time split, and actions.
            delay(3200)
            // 2. Pause on the summary, then point to "Study again" so the way
            // back into the same sitting is visible.
            finger.moveTo(targets.center(TARGET_STUDY_AGAIN))
            delay(1700)
            finger.hide()
            delay(900)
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

/**
 * A faithful stand-in for the main Study screen during a sitting. It shows the
 * real header actions (back, menu, bookmark, "Done for now"), the session stats
 * and clock, and a question card with a "Show answer" action so the scene reads
 * as the actual in-session screen the learner stops from.
 */
@Composable
private fun StudyInProgress(targets: DemoTargets, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Top bar: deck context on the left, actions on the right.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.study),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_session_summary_deck_name),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Default.BookmarkBorder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_DONE_FOR_NOW)
            ) {
                Text(stringResource(R.string.done_for_now))
            }
        }

        // Session stats and the question clock, as on the real Study header.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.reviewed_this_session, 8),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = pluralStringResource(R.plurals.session_elapsed_minutes, 2, 2),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Timer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.demo_session_summary_clock_time),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Text(
                    text = stringResource(R.string.demo_session_summary_clock_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // The question card in the middle of the sitting.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.demo_session_summary_question_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.demo_session_summary_question),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(14.dp))
                DemoAnswerOption(textRes = R.string.demo_session_summary_option_a)
                Spacer(Modifier.height(8.dp))
                DemoAnswerOption(textRes = R.string.demo_session_summary_option_b)
                Spacer(Modifier.height(8.dp))
                DemoAnswerOption(textRes = R.string.demo_session_summary_option_c)
                Spacer(Modifier.height(8.dp))
                DemoAnswerOption(textRes = R.string.demo_session_summary_option_d)
            }
        }

        Spacer(Modifier.height(10.dp))

        // The main action for a card before reveal, as in the real Study screen.
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.show_answer))
        }
    }
}

/** A quiet option row so the in-progress card reads like a real question. */
@Composable
private fun DemoAnswerOption(textRes: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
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
            text = stringResource(R.string.session_complete),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.study_session_summary, 8, 2, 6),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = stringResource(
                R.string.session_time_split,
                stringResource(R.string.demo_session_summary_time_questions),
                stringResource(R.string.demo_session_summary_time_answers),
                stringResource(R.string.demo_session_summary_time_total)
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        OutlinedButton(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .demoTarget(targets, TARGET_STUDY_AGAIN)
        ) {
            Text(stringResource(R.string.study_again))
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.done))
        }
    }
}
