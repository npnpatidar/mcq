package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Take a break action the script taps. */
private const val TARGET_TAKE_BREAK = "take-break"

/** Reviewed-card count used to stage the "after a study stretch" moment. */
private const val REVIEWED_COUNT = 10

/**
 * The break reminder of Study, played as a scene. After a stretch of reviewed
 * cards Study shows a break suggestion; the learner can take a break (both
 * clocks pause until they resume) or dismiss it and keep going.
 *
 * The script follows that path: the suggestion appears, the finger taps Take a
 * break, and the sitting moves to the paused break state with Resume. The end
 * frame holds that break state, so the scene still explains the feature when it
 * is not running. The finger is theatre and never dispatches a touch; the
 * script drives the scene's own state.
 */
@Composable
internal fun BreakReminderDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var onBreak by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            onBreak = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts at the suggestion, before the break.
            onBreak = false
            finger.hide()
            delay(700)
            // 1. Take the suggested break.
            finger.show(targets.center(TARGET_TAKE_BREAK) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_TAKE_BREAK))
            finger.tap()
            onBreak = true
            delay(1800)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Text(
                    text = stringResource(R.string.demo_break_reminder_card_question),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }

            // The break reminder, drawn the same way Study shows it: a suggestion
            // with Dismiss and Take a break, or the paused break state with Resume.
            if (onBreak) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.study_polish_on_break),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.study_polish_resume))
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.break_suggestion,
                            REVIEWED_COUNT,
                            REVIEWED_COUNT
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.dismiss))
                    }
                    TextButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_TAKE_BREAK)
                    ) {
                        Text(stringResource(R.string.study_polish_take_break))
                    }
                }
            }
        }
        finger.Draw()
    }
}
