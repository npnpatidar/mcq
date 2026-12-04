package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The dwell clock the script taps to pause and resume. */
private const val TARGET_CLOCK = "dwell-clock"

/**
 * The dwell-clock pause/resume affordance of Study, played as a scene. In
 * Study the clock on the current card shows how long you have been on it;
 * tapping the running clock pauses it, and tapping it again resumes. The band
 * is not a score, and pausing only applies to a card you are still answering.
 *
 * The script follows that path: it taps the running clock to pause, taps to
 * resume, then pauses again. The end frame holds the paused state with the
 * finger gone, so the scene still explains the feature when it is not running.
 * The finger is theatre and never dispatches a touch; the script drives the
 * scene's own state.
 */
@Composable
internal fun DwellPauseDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var running by remember { mutableStateOf(true) }

    DemoLoop(
        active = active,
        finalFrame = {
            running = false
            finger.hide()
        },
        script = {
            // Reset so every pass starts with the clock running.
            running = true
            finger.hide()
            delay(700)
            // 1. Pause the running clock.
            finger.show(targets.center(TARGET_CLOCK) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = false
            delay(1200)
            // 2. Resume it.
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = true
            delay(1000)
            // 3. Pause again so the final moment shows the paused state clearly.
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = false
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    val clockColors = clockBandColors()
    val clockColor = clockColors.easy
    val bandLabel = stringResource(R.string.r2_study_band_easy)
    val clockVerb = stringResource(
        if (running) R.string.r2_study_pause else R.string.r2_study_resume
    )
    val clockPausedLabel = stringResource(R.string.clock_paused)

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.demo_dwell_pause_paper_title),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .demoTarget(targets, TARGET_CLOCK)
                        .semantics { stateDescription = bandLabel }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = clockColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (running) "0:08" else "0:08",
                            color = clockColor,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (running) {
                            stringResource(R.string.r2_study_clock_state, clockVerb, bandLabel)
                        } else {
                            stringResource(
                                R.string.r2_study_clock_state_paused,
                                clockVerb,
                                bandLabel,
                                clockPausedLabel
                            )
                        },
                        color = clockColor,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Text(
                    text = stringResource(R.string.demo_dwell_pause_card_question),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        finger.Draw()
    }
}
