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
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Take a break action the script taps. */
private const val TARGET_TAKE_BREAK = "take-break"

/** Reviewed-card count used to stage the "after a study stretch" moment. */
private const val REVIEWED_COUNT = 10

/** Minutes shown in the session clock row, to make the sitting feel in progress. */
private const val SESSION_MINUTES = 4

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
 */
@Composable
internal fun BreakReminderDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showBreak by remember { mutableStateOf(false) }
    var onBreak by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the break was taken, so the paused sitting
            // and its Resume action are visible.
            showBreak = true
            onBreak = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main study screen mid-sitting,
            // before the break reminder appears.
            showBreak = false
            onBreak = false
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
                targets = targets
            )
            StudyQuestionCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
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
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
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
            // Top bar: back, paper title, bookmark, and Done for now.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.study),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.demo_break_reminder_paper_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_question),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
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
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.demo_break_reminder_clock_time),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = if (onBreak) {
                            stringResource(
                                R.string.r2_study_clock_state_paused,
                                stringResource(R.string.r2_study_resume),
                                stringResource(R.string.r2_study_band_good),
                                stringResource(R.string.clock_paused)
                            )
                        } else {
                            stringResource(
                                R.string.r2_study_clock_state,
                                stringResource(R.string.r2_study_pause),
                                stringResource(R.string.r2_study_band_good)
                            )
                        },
                        color = MaterialTheme.colorScheme.primary,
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

/** A stand-in for the study question card visible behind the break reminder. */
@Composable
private fun StudyQuestionCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.demo_break_reminder_card_question),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            DemoOption(R.string.demo_break_reminder_option_a)
            DemoOption(R.string.demo_break_reminder_option_b)
            DemoOption(R.string.demo_break_reminder_option_c)
            DemoOption(R.string.demo_break_reminder_option_d)
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.demo_break_reminder_check_hint),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** One quiet answer-option row, to make the study card read like a real one. */
@Composable
private fun DemoOption(textRes: Int, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.size(18.dp)
        ) {}
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
