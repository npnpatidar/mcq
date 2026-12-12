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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.CardState
import com.mcqapp.domain.DayBoundary
import com.mcqapp.domain.FsrsScheduler
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.domain.Study
import com.mcqapp.util.IntervalFormat
import com.mcqapp.ui.theme.gradePaletteFor
import kotlinx.coroutines.delay

/** The Show answer button the script taps to reveal the flashcard. */
private const val TARGET_SHOW_ANSWER = "show-answer"

/** The Good grade button the script taps after the answer is revealed. */
private const val TARGET_GRADE_GOOD = "grade-good"

/**
 * The one preview set both grade-row demos draw: `Study.previewDelays` for a
 * named new-card state at a fixed study-day boundary (2024-01-01 04:00 UTC,
 * the default day-start hour), exactly as the real row reads its previews
 * (StudyViewModel.kt:2141-2148). Fixing the instant and the zone makes the
 * day-snapped delays the same in every locale and on every device, and the
 * two demos (this one and GradeIntervalsDemo) can never disagree about what
 * the same card on screen would come back as.
 */
internal val DEMO_GRADE_PREVIEW_NOW_MS: Long = 1_704_081_600_000L

/** The demo card state both grade-row demos preview: q-fc-table, never studied. */
internal val DEMO_GRADE_PREVIEW_CARD_STATE = CardState(questionId = "q-fc-table")

/** The shared computed delays, keyed by grade, for that one named state. */
internal val demoGradePreviewDelays: Map<ReviewGrade, Long> =
    Study.previewDelays(
        FsrsScheduler(zone = DayBoundary.utc()),
        DEMO_GRADE_PREVIEW_CARD_STATE,
        DEMO_GRADE_PREVIEW_NOW_MS
    )

/**
 * The flashcard / self-graded reveal of Study, played as a scene. A learner
 * sees the question, taps Show answer to reveal the answer, then grades how
 * well they recalled it with Again, Hard, Good or Easy — one tap, no Correct
 * or Incorrect result and no Guess or Check.
 *
 * The script follows that path. The end frame holds the revealed state with
 * the grade row visible, so the scene still explains the feature when it is
 * not running. Grading is a real write in the app (StudyViewModel.grade), so
 * the Good tap is answered with the same effect the real row produces: the
 * next card arrives unrevealed, the footer offers Show answer again, and the
 * reviewed tally grows by one. The finger is theatre and never dispatches a
 * touch; the script drives the scene's own state.
 */
@Composable
internal fun FlashcardRevealDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The card body scrolls like the real Study body (a weight-bounded
    // verticalScroll column); the footer below it stays fixed.
    val bodyScroll = remember { DemoScroll() }
    var revealed by remember { mutableStateOf(false) }
    // How many cards the sitting has reviewed so far; grading writes the
    // review and pulls the next card, so the tally grows on that tap.
    var reviewed by remember { mutableIntStateOf(0) }

    DemoLoop(
        active = active,
        finalFrame = {
            revealed = true
            reviewed = 0
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the unanswered card, on the main
            // Study screen.
            revealed = false
            reviewed = 0
            bodyScroll.state.scrollTo(0)
            finger.hide()
            delay(1100)
            // 1. Read the question, then reveal the answer.
            finger.show(targets.center(TARGET_SHOW_ANSWER) + Offset(0f, 120f))
            delay(300)
            finger.moveTo(targets.center(TARGET_SHOW_ANSWER))
            finger.tap()
            revealed = true
            delay(1600)
            // 2. Grade the recall as Good. The real tap writes the review
            // and pulls the next card (StudyViewModel.grade), so the scene
            // answers it with the same visible effect: the card comes back
            // unrevealed, the footer offers Show answer again, and the
            // reviewed tally grows by one. There is no result card here — a
            // self-graded card earns no verdict.
            finger.moveTo(targets.center(TARGET_GRADE_GOOD))
            finger.tap()
            revealed = false
            reviewed = 1
            delay(1800)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            DemoStudyHeader(reviewed = reviewed)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .viewport(bodyScroll)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = stringResource(R.string.new_question),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.demo_flashcard_reveal_card_question),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (revealed) {
                            // No divider and no extra label: the revealed card
                            // shows the answer heading alone, like
                            // StudyScreen.kt:1544-1560.
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.r2_study_answer_heading),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.demo_flashcard_reveal_card_answer),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                if (!revealed) {
                    Button(
                        onClick = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_SHOW_ANSWER)
                    ) {
                        Text(stringResource(R.string.show_answer))
                    }
                } else {
                    Text(
                        text = stringResource(R.string.how_well_did_you_recall_it),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    // The previews are the shared computed set for the named
                    // demo card state (see demoGradePreviewDelays above),
                    // formatted by the same IntervalFormat the real grade row
                    // uses (StudyScreen.kt:1742-1750): both grade-row demos
                    // read that one set, so they agree by construction.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoGradeButton(
                            grade = ReviewGrade.AGAIN,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.AGAIN)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        DemoGradeButton(
                            grade = ReviewGrade.HARD,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.HARD)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoGradeButton(
                            grade = ReviewGrade.GOOD,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.GOOD)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .demoTarget(targets, TARGET_GRADE_GOOD)
                        )
                        DemoGradeButton(
                            grade = ReviewGrade.EASY,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.EASY)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        finger.Draw()
    }
}

/**
 * A faithful, static slice of the Study top bar: back, paper title, overflow
 * actions, bookmark and "Done for now", plus the session/clock stats row. It is
 * visual only; the real screen owns the behaviour.
 */
@Composable
private fun DemoStudyHeader(reviewed: Int, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_flashcard_reveal_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // No scope line: a whole-paper sitting shows the paper title
                    // alone (StudyScreen.kt:1126).
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        // The real header names the overflow with the
                        // card-actions string (StudyScreen.kt:1150-1165).
                        contentDescription = stringResource(R.string.suspend_card_actions)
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, reviewed),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(R.plurals.session_elapsed_minutes, 0, 0),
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
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "0:00",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.r2_study_clock_state,
                            stringResource(R.string.r2_study_pause),
                            stringResource(R.string.r2_study_band_neutral)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * One grade button, drawn with the same role pair the real Study grade buttons
 * use: the palette's own container and text, solid, because the real row has
 * no selected state (StudyScreen.kt, GradeButton). The scene never dispatches
 * a click; the script drives the session's advance instead.
 */
@Composable
private fun DemoGradeButton(
    grade: ReviewGrade,
    preview: String,
    modifier: Modifier = Modifier
) {
    val palette = gradePaletteFor(grade, MaterialTheme.colorScheme)
    Button(
        onClick = {},
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.container,
            contentColor = palette.onContainer
        ),
        contentPadding = ButtonDefaults.ContentPadding
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(studyGradeLabelRes(grade)),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = preview,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Grade label from the real Study strings, never a literal. */
private fun studyGradeLabelRes(grade: ReviewGrade): Int = when (grade) {
    ReviewGrade.AGAIN -> R.string.grade_again
    ReviewGrade.HARD -> R.string.grade_hard
    ReviewGrade.GOOD -> R.string.grade_good
    ReviewGrade.EASY -> R.string.grade_easy
}
