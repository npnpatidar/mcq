package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.Study
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The dwell clock the script taps to pause and resume. */
private const val TARGET_CLOCK = "dwell-clock"

private data class DwellOption(
    val key: String,
    val textRes: Int
)

private val DEMO_OPTIONS = listOf(
    DwellOption("A", R.string.demo_dwell_pause_option_a),
    DwellOption("B", R.string.demo_dwell_pause_option_b),
    DwellOption("C", R.string.demo_dwell_pause_option_c),
    DwellOption("D", R.string.demo_dwell_pause_option_d)
)

/**
 * The dwell-clock pause/resume affordance of Study, played as a scene. In
 * Study the clock on the current card shows how long you have been on it;
 * tapping the running clock pauses it, and tapping it again resumes. The band
 * is not a score, and pausing only applies to a card you are still answering.
 *
 * The script follows that path on a full Study screen: it lingers on the main
 * screen with the clock running, taps the running clock to pause, taps to
 * resume, pauses again, resumes once more, then pauses. The end frame holds
 * the paused state with the finger gone, so the scene still explains the
 * feature when it is not running. The finger is theatre and never dispatches
 * a touch; the script drives the scene's own state.
 *
 * The reading ticks once a second while it runs and freezes on pause, exactly
 * as the real dwell clock advances continuously and banks on pause; no tap
 * ever moves it. The band is read at the default cuts (6 s / 60 s,
 * [Study.FAST_SECONDS] / [Study.SLOW_SECONDS]): a sitting whose cuts were
 * retuned would colour the same reading differently, as the real header
 * reads the sitting's configured cuts.
 */
@Composable
internal fun DwellPauseDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bodyScroll = remember { DemoScroll() }
    var running by remember { mutableStateOf(true) }
    // The reading in seconds; the display is formatted by the real clock
    // formatter, so the scene can never show a spelling Study does not produce.
    var clockSeconds by remember { mutableStateOf(8L) }

    // The ticker: while running the reading advances one second at a time,
    // and pausing freezes it at whatever it reached — never a jump on the tap.
    LaunchedEffect(running) {
        if (running) {
            while (true) {
                delay(1000)
                clockSeconds += 1
            }
        }
    }

    DemoLoop(
        active = active,
        finalFrame = {
            running = false
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Study screen with the clock running.
            running = true
            clockSeconds = 8L
            bodyScroll.state.scrollTo(0)
            finger.hide()
            delay(1400)
            // 1. Pause the running clock.
            finger.show(targets.center(TARGET_CLOCK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = false
            delay(1600)
            // 2. Resume it.
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = true
            delay(1200)
            // 3. Pause again; the reading freezes at whatever the ticker reached.
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = false
            delay(1500)
            // 4. Resume once more to make the toggle clear.
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = true
            delay(1100)
            // 5. Pause for the final held state.
            finger.moveTo(targets.center(TARGET_CLOCK))
            finger.tap()
            running = false
            delay(1800)
            finger.hide()
            delay(700)
        }
    )

    // The band comes from the real rule on the reading the scene is showing:
    // the readings this scene reaches (starting at 8 s and ticking while it
    // runs) stay past the 6 s Easy cut and under the 60 s Hard cut, so they
    // are the Good band (SpacedRepetition.kt:455-464).
    val clockColors = clockBandColors()
    val dwellBand = Study.dwellBand(clockSeconds, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))
    val clockVerb = stringResource(
        if (running) R.string.r2_study_pause else R.string.r2_study_resume
    )
    val clockPausedLabel = stringResource(R.string.clock_paused)
    // The clock column's semantics mirror the real header: the question-clock
    // description on the column, and the running/paused state + band as its
    // state description (StudyScreen.kt:1042-1046, 1305-1308).
    val clockContentDescription = stringResource(R.string.question_clock)
    val clockStateDescription = stringResource(
        if (running) R.string.clock_running else R.string.clock_paused
    ) + ", $bandLabel"

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: mimics the main Study screen header.
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.demo_dwell_pause_paper_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.suspend_card_actions)
                            )
                        }
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.BookmarkBorder,
                                contentDescription = stringResource(R.string.bookmark_question),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.done_for_now))
                        }
                    }

                    // Stats row: sitting tally on the left, dwell clock on the right.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.reviewed_this_session, 0),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 20.dp)
                            )
                            Text(
                                androidx.compose.ui.res.pluralStringResource(
                                    R.plurals.session_elapsed_minutes, 0, 0
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .demoTarget(targets, TARGET_CLOCK)
                                .semantics {
                                    contentDescription = clockContentDescription
                                    stateDescription = clockStateDescription
                                }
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
                                    text = Dwell.format(clockSeconds),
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
                }
            }

            // Question area: the main Study card, then the footer Study
            // always keeps below it (StudyScreen.kt:905-923).
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .viewport(bodyScroll)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.new_question),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.demo_dwell_pause_card_question),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    // No "select all that apply" line: that copy belongs to the
                    // Test session screen and Study never draws it.
                    Spacer(Modifier.height(4.dp))
                    DEMO_OPTIONS.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .heightIn(min = 48.dp)
                                .background(
                                    MaterialTheme.colorScheme.surface,
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OptionMark(
                                mark = "▢",
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(option.textRes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
            // The fixed simplified footer: the inert Guess row above Check,
            // exactly as the real pre-reveal footer draws them
            // (StudyScreen.kt:876-931).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Casino,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.guessing))
                        Text(
                            stringResource(R.string.guessing_this_is_a_guess),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = false, onCheckedChange = {})
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.check))
                }
            }
        }
        finger.Draw()
    }
}
