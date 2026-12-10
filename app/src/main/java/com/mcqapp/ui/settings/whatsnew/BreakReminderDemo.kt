package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.Study
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The Take a break action the script taps. */
private const val TARGET_TAKE_BREAK = "take-break"

/** Reviewed-card count used to stage the "after a study stretch" moment. */
private const val REVIEWED_COUNT = 10

/** Minutes shown in the session clock row, to make the sitting feel in progress. */
private const val SESSION_MINUTES = 4

/** The per-card clock reading the scene draws, in seconds. */
private const val CLOCK_SECONDS = 34L

/**
 * The break reminder of Study, played as a scene. After a stretch of reviewed
 * cards Study shows a break suggestion in the study header; the learner can
 * take a break (both clocks pause until they resume) or dismiss it and keep
 * going.
 *
 * The script follows that path on a faithful slice of the main Study screen:
 * the sitting is in progress with 10 cards reviewed, the break reminder
 * appears, the finger taps Take a break, and the sitting moves to the paused
 * break state with Resume. The end frame holds that break state, so the scene
 * still explains the feature when it is not running. The finger is theatre and
 * never dispatches a touch; the script drives the scene's own state.
 *
 * On a break the real controls stand down: Check and the Guess switch are
 * disabled (`enabled = !onBreak`), the option rows ignore taps, and the
 * clock tap is disabled. The scene draws that disabled Check and switch in
 * its fixed Simplified footer (inert Guess row above Check); the options
 * stay pictures of themselves, as everywhere in these scenes. The card body
 * is a [DemoScroll] viewport; header and footer stay fixed.
 */
@Composable
internal fun BreakReminderDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bodyScroll = remember { DemoScroll() }
    var showBreak by remember { mutableStateOf(false) }
    var onBreak by remember { mutableStateOf(false) }
    // The reading the clock shows; the display is formatted by the real clock
    // formatter, so the scene cannot drift into a spelling Study does not write.

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the break was taken, so the paused sitting
            // and its Resume action are visible.
            showBreak = true
            onBreak = true
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main study screen mid-sitting,
            // before the break reminder appears.
            showBreak = false
            onBreak = false
            bodyScroll.state.scrollTo(0)
            finger.hide()
            delay(900)
            // 1. After 10 reviewed cards the break reminder appears in the header.
            showBreak = true
            delay(1400)
            // 2. Take the suggested break.
            finger.show(targets.center(TARGET_TAKE_BREAK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_TAKE_BREAK))
            delay(350)
            finger.tap()
            onBreak = true
            delay(2200)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudyHeader(
                showBreak = showBreak,
                onBreak = onBreak,
                clockSeconds = CLOCK_SECONDS,
                targets = targets
            )
            StudyQuestionCard(
                scroll = bodyScroll,
                onBreak = onBreak,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
        finger.Draw()
    }
}

/**
 * A faithful slice of the Study screen header: the top bar, the session
 * tally/clock row, and the break reminder strip (or the paused break state)
 * exactly where Study shows them.
 */
@Composable
private fun StudyHeader(
    showBreak: Boolean,
    onBreak: Boolean,
    clockSeconds: Long,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    // The clock wears the band its own reading earns under the real rule:
    // 34 s is past the 6 s Easy cut and under the 60 s Hard cut, so it is the
    // Good band — never a blanket primary tint (StudyScreen.kt:1068-1080).
    val clockColors = clockBandColors()
    val dwellBand = Study.dwellBand(clockSeconds, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Top bar, in Study's order: back, paper title, overflow, bookmark,
            // Done for now (StudyScreen.kt:1090-1241).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_break_reminder_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // No second line: the real header shows the scope label here,
                    // and a whole-paper sitting has none.
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.suspend_card_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.done_for_now))
                }
            }

            // Stats row: reviewed count + minutes on the left, question clock on
            // the right (icon, time, and the verb · band state line).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, REVIEWED_COUNT),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.session_elapsed_minutes,
                            SESSION_MINUTES,
                            SESSION_MINUTES
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // The clock column stays inert on purpose: the real clock is a
                // 48 dp tap target that pauses the time, and this scene's
                // subject is the break strip, so it draws the tap target and
                // says here that it does not fire.
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            // The same filled Timer the Study clock draws
                            // (StudyScreen.kt:1312).
                            imageVector = Icons.Default.Timer,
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
                        text = if (onBreak) {
                            stringResource(
                                R.string.r2_study_clock_state_paused,
                                stringResource(R.string.r2_study_resume),
                                bandLabel,
                                stringResource(R.string.clock_paused)
                            )
                        } else {
                            stringResource(
                                R.string.r2_study_clock_state,
                                stringResource(R.string.r2_study_pause),
                                bandLabel
                            )
                        },
                        color = clockColor,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // The break reminder, drawn the same way Study shows it: a suggestion
            // with Dismiss and Take a break, or the paused break state with Resume.
            if (onBreak) {
                Spacer(Modifier.height(8.dp))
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
            } else if (showBreak) {
                Spacer(Modifier.height(8.dp))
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
    }
}

/**
 * The question card behind the break reminder, drawn like the real Study card:
 * the reason chip Study draws above a new question and Study's option rows in
 * the scrolling card body, then the fixed Simplified footer below it — the
 * inert Guess row above Check (StudyScreen.kt:1437-1536 and 876-931). On a
 * break both footer controls are disabled, exactly as the real ones are.
 * No divider and no stand-in label.
 */
@Composable
private fun StudyQuestionCard(
    scroll: DemoScroll,
    onBreak: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .viewport(scroll)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.new_question),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.demo_break_reminder_card_question),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    DemoOption(R.string.demo_break_reminder_option_a)
                    DemoOption(R.string.demo_break_reminder_option_b)
                    DemoOption(R.string.demo_break_reminder_option_c)
                    DemoOption(R.string.demo_break_reminder_option_d)
                }
            }
        }
        // The fixed footer Study keeps below the card.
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
                Switch(
                    checked = false,
                    onCheckedChange = {},
                    enabled = !onBreak
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {},
                enabled = !onBreak,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.check))
            }
        }
    }
}

/** One option row, drawn like Study's: the shared mark in its 32 dp slot and
    bodyLarge text over a 48 dp minimum height. */
@Composable
private fun DemoOption(textRes: Int, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        OptionMark(mark = "○", color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
