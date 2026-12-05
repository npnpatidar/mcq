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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The warning dismiss action the script points to. */
private const val TARGET_DISMISS_WARNING = "dismiss-warning"

/** Seconds left before the one-minute warning (not urgent). */
private const val SECONDS_BEFORE_WARNING = 72

/** Seconds left when the one-minute warning is shown (urgent). */
private const val SECONDS_AT_WARNING = 58

/**
 * The timed-test warning, played as a scene. During a timed test the countdown
 * turns urgent near the end and a one-minute warning appears before the test
 * submits on its own; the learner can dismiss the warning and keep working.
 *
 * The script follows that moment: the timer is running, it crosses the
 * one-minute mark, the warning card appears, and the finger points to Dismiss.
 * The end frame holds the warning visible, so the scene still explains the
 * feature when it is not running. The finger is theatre and never dispatches a
 * touch; the script drives the scene's own state.
 */
@Composable
internal fun TimedWarningDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var secondsLeft by remember { mutableIntStateOf(SECONDS_BEFORE_WARNING) }
    var warningVisible by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            secondsLeft = SECONDS_AT_WARNING
            warningVisible = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts before the warning threshold.
            secondsLeft = SECONDS_BEFORE_WARNING
            warningVisible = false
            finger.hide()
            delay(900)
            // 1. Cross the one-minute mark: the timer turns urgent and the
            // warning appears.
            secondsLeft = SECONDS_AT_WARNING
            warningVisible = true
            delay(700)
            // 2. Point to the dismiss action on the real warning card.
            finger.show(targets.center(TARGET_DISMISS_WARNING) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_DISMISS_WARNING))
            finger.tap()
            // The finger is theatre; keep the warning visible for the end frame.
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
            TimerRow(secondsLeft = secondsLeft)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Text(
                    text = stringResource(R.string.demo_timed_warning_question),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(12.dp)
                )
            }

            // The warning card, drawn the same way the test session shows it:
            // error container, the real one-minute warning text, and Dismiss.
            if (warningVisible) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.r2_test_warning_one_minute, 1, 1),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {},
                            modifier = Modifier.demoTarget(targets, TARGET_DISMISS_WARNING)
                        ) {
                            Text(stringResource(R.string.dismiss))
                        }
                    }
                }
            }
        }
        finger.Draw()
    }
}

/**
 * The top-bar countdown, drawn like the real test timer: an icon and a mm:ss
 * readout that turn urgent (error colour) at 60 seconds or less.
 */
@Composable
private fun TimerRow(secondsLeft: Int) {
    val minutes = secondsLeft / 60
    val remainder = secondsLeft % 60
    val urgent = secondsLeft <= 60
    val timerLabel = stringResource(R.string.r2_test_time_remaining, minutes, remainder)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clearAndSetSemantics { contentDescription = timerLabel }
    ) {
        Icon(
            Icons.Default.Timer,
            contentDescription = null,
            tint = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.l_02d_02d).format(minutes, remainder),
            color = if (urgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelLarge
        )

    }
}
