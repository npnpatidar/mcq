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
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.Study
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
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
 * the same sitting. The recall share is shown only when the sitting has a
 * correctness score to report — this scene's sitting holds no self-graded
 * card, so it shows one (six remembered of eight reviewed).
 *
 * The scene starts on the main Study screen during a sitting, then the learner
 * taps "Done for now" and the summary screen appears. The final frame leaves
 * the summary visible so a parked stage still explains the feature.
 *
 * The in-progress frame is drawn in Classic mode, stated here rather than
 * implied: its footer is Classic's Show answer, not the default Simplified
 * mode's Guess + Check. The finished frame carries the real summary's
 * back-only top bar (the sitting header is replaced when finished,
 * StudyScreen.kt:241-242) above a scrolling summary body, each a
 * [DemoScroll] viewport bounded as the real screens bound theirs.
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
    val progressScroll = remember { DemoScroll() }
    val summaryScroll = remember { DemoScroll() }
    // Whether the learner has stopped the sitting and the summary is showing.
    var summaryShown by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the summary is visible, so a parked stage
            // shows what the learner sees after stopping early.
            summaryShown = true
            summaryScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            summaryShown = false
            progressScroll.state.scrollTo(0)
            summaryScroll.state.scrollTo(0)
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
            // back into the same sitting is visible. The button can sit below
            // the summary's fold, so scroll it into view before pointing.
            summaryScroll.scrollToTarget(targets, TARGET_STUDY_AGAIN)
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
                scroll = progressScroll,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SummaryFrame(
                targets = targets,
                scroll = summaryScroll,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/**
 * A faithful stand-in for the main Study screen during a sitting. It shows the
 * real header (Surface top bar, paper title, the real 48 dp actions named by
 * their own content descriptions), the session stats and clock with the real
 * clock-state line, and a Study question card with a reason chip and the real
 * option rows, so the scene reads as the actual in-session screen the learner
 * stops from.
 */
@Composable
private fun StudyInProgress(
    targets: DemoTargets,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    val clockColors = clockBandColors()
    // The reading on screen is 24 s: past the 6 s Easy cut and under the 60 s
    // Hard cut, so the band is Good and the clock wears that band's colour.
    val dwellBand = Study.dwellBand(24L, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))
    Column(modifier = modifier.fillMaxSize()) {
        // The real Study header is a Surface, not a plain icon row.
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                // Top bar: paper title on the left, the real actions on the right.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            // The real header's first line is the paper title.
                            text = stringResource(R.string.demo_session_summary_deck_name),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        // No second line: this sitting is the whole paper.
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
                        .padding(horizontal = 8.dp, vertical = 2.dp),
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
                                tint = clockColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                // The reading is formatted by the real clock formatter.
                                text = Dwell.format(24L),
                                style = MaterialTheme.typography.labelMedium,
                                color = clockColor
                            )
                        }
                        Text(
                            // The real clock-state line, not invented copy.
                            text = stringResource(
                                R.string.r2_study_clock_state,
                                stringResource(R.string.r2_study_pause),
                                bandLabel
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = clockColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // The question card in the middle of the sitting, with the reason chip
        // Study draws above the question.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        ) {
            Column(
                modifier = Modifier
                    .viewport(scroll)
                    .padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.new_question),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.demo_session_summary_question),
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(14.dp))
                DemoStudyOptionRow(textRes = R.string.demo_session_summary_option_a)
                Spacer(Modifier.height(8.dp))
                DemoStudyOptionRow(textRes = R.string.demo_session_summary_option_b)
                Spacer(Modifier.height(8.dp))
                DemoStudyOptionRow(textRes = R.string.demo_session_summary_option_c)
                Spacer(Modifier.height(8.dp))
                DemoStudyOptionRow(textRes = R.string.demo_session_summary_option_d)
            }
        }

        Spacer(Modifier.height(10.dp))

        // The main action for a card before reveal, as in the real Study screen.
        Button(
            onClick = {},
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) {
            Text(stringResource(R.string.show_answer))
        }
    }
}

/**
 * One option row, drawn like Study's: the shared mark in its 32 dp slot, the
 * option text in bodyLarge, and the same 48 dp minimum height with an 8 dp
 * rounded background (StudyScreen.kt:1505-1536).
 */
@Composable
private fun DemoStudyOptionRow(textRes: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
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

/**
 * The back-only bar the real Scaffold swaps in once finished
 * (`showStudyHeader = false`, StudyScreen.kt:241-242, 1001-1015): a lone back
 * arrow, no title. Drawn as a plain 48 dp box, a picture of the real
 * IconButton.
 */
@Composable
private fun BackOnlyBar(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * The summary shown after stopping early. It uses the real summary strings for
 * the title, counts, recall share, time split and actions, with the real
 * summary's paddings and spacers (StudyScreen.kt:1795-1919). The recall share
 * is honest here: this sitting holds no self-graded card, so there is a
 * correctness score to report. The body scrolls like the real summary,
 * under the fixed back-only bar.
 */
@Composable
private fun SummaryFrame(
    targets: DemoTargets,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        BackOnlyBar()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .viewport(scroll)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.session_complete),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.study_session_summary, 8, 2, 6),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            // The recall line: this sitting holds no self-graded card, so the
            // summary reports the recall share exactly as
            // StudyScreen.kt:1900-1907 does — six remembered of eight reviewed.
            Text(
                text = stringResource(R.string.session_accuracy, 6 * 100 / 8),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            // The time split is formatted by the same clock formatter the real
            // summary uses (StudyScreen.kt:1932-1939).
            Text(
                text = stringResource(
                    R.string.session_time_split,
                    Dwell.format(80L),
                    Dwell.format(40L),
                    Dwell.format(120L)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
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
}
