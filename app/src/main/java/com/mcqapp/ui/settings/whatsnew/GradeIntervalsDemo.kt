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
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.domain.Study
import com.mcqapp.util.IntervalFormat
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
import com.mcqapp.ui.theme.gradePaletteFor
import kotlinx.coroutines.delay

/** The Show answer button the script taps to reveal the flashcard. */
private const val TARGET_SHOW_ANSWER = "show-answer"

/** The grade buttons the finger can land on. */
private const val TARGET_GRADE_AGAIN = "grade-again"
private const val TARGET_GRADE_HARD = "grade-hard"
private const val TARGET_GRADE_GOOD = "grade-good"
private const val TARGET_GRADE_EASY = "grade-easy"

/**
 * The 4-button grading row with interval previews, played as a scene on the
 * main Study screen. A learner sees the flashcard question, taps Show answer to
 * reveal the answer, then grades how well they recalled it. Each grade button
 * shows a small preview of when that choice would bring the card back. The real
 * previews change with your history; this demo computes them once from a
 * named new-card state via `Study.previewDelays` (the shared set in
 * FlashcardRevealDemo) so both grade-row demos agree.
 *
 * The script starts on the unrevealed study screen, reveals the answer, then
 * moves to Good and taps it. Grading is a real write in the app
 * (StudyViewModel.grade writes the review and pulls the next card), so the Good
 * tap is answered with the same effect the real row produces: the next card
 * arrives unrevealed, the footer offers Show answer again, and the header's
 * reviewed tally grows by one. The real grade buttons carry no selected state
 * — each wears its own solid role pair (GradeColors.kt) — so the scene drops
 * the invented tint instead of drawing one.
 *
 * The end frame holds the revealed card and the grade row with the intervals
 * visible, so the feature is still clear when the scene is not running. The
 * finger is theatre and never dispatches a touch; the script drives the scene's
 * own state.
 */
@Composable
internal fun GradeIntervalsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The card body scrolls like the real Study body; the grade footer below
    // it stays fixed (StudyScreen.kt:639-683).
    val bodyScroll = remember { DemoScroll() }
    var revealed by remember { mutableStateOf(false) }
    // How many cards the sitting has reviewed so far; grading writes the review
    // and pulls the next card, so the tally grows on the grade tap.
    var reviewed by remember { mutableIntStateOf(0) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: answer revealed, so the grade row and its
            // interval previews are all visible at rest. No card has been
            // graded in a parked frame, so the tally still reads 0, exactly as
            // the real header does here.
            revealed = true
            reviewed = 0
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main study screen before reveal.
            revealed = false
            reviewed = 0
            bodyScroll.state.scrollTo(0)
            finger.hide()
            delay(800)
            // 1. Reveal the answer.
            finger.show(targets.center(TARGET_SHOW_ANSWER) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SHOW_ANSWER))
            finger.tap()
            revealed = true
            delay(1600)
            // 2. Grade the recall as Good — the preview under it shows when the
            // card comes back. The real tap writes the review and pulls the
            // next card (StudyViewModel.grade), so the scene answers it with
            // the same visible effect: the next card comes back unrevealed, the
            // footer offers Show answer again, and the reviewed tally grows by
            // one. There is no result card here — a self-graded card earns no
            // verdict.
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
            DemoStudyTopBar(reviewed = reviewed)
            // The scrolling card body (weight-bounded, like the real Study
            // body); the Show answer / grade block is the fixed footer below
            // it, exactly where Study keeps it.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(bodyScroll)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.demo_grade_intervals_card_question),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (revealed) {
                            // No divider, no invented label: the revealed card
                            // shows the real answer heading alone
                            // (StudyScreen.kt:1544-1560).
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.r2_study_answer_heading),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.demo_grade_intervals_card_answer),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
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
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // The previews are the shared computed set for the named
                        // demo card state (see demoGradePreviewDelays in
                        // FlashcardRevealDemo), formatted by the app's own
                        // interval formatter (IntervalFormat.kt:32-46).
                        DemoGradeIntervalButton(
                            grade = ReviewGrade.AGAIN,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.AGAIN)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .demoTarget(targets, TARGET_GRADE_AGAIN)
                        )
                        DemoGradeIntervalButton(
                            grade = ReviewGrade.HARD,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.HARD)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .demoTarget(targets, TARGET_GRADE_HARD)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DemoGradeIntervalButton(
                            grade = ReviewGrade.GOOD,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.GOOD)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .demoTarget(targets, TARGET_GRADE_GOOD)
                        )
                        DemoGradeIntervalButton(
                            grade = ReviewGrade.EASY,
                            preview = IntervalFormat.format(
                                demoGradePreviewDelays.getValue(ReviewGrade.EASY)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .demoTarget(targets, TARGET_GRADE_EASY)
                        )
                    }
                }
            }
        }
        finger.Draw()
    }
}

/**
 * The Study top bar and its session stats row, drawn to match the real study
 * screen: back, title, card actions, bookmark and Done for now, then the
 * reviewed tally on the left and the question clock on the right
 * (StudyScreen.kt:1244-1340). The tally follows the script, because grading
 * writes the review and pulls the next card. Decorative only — the script
 * drives the scene.
 */
@Composable
private fun DemoStudyTopBar(reviewed: Int, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        // The real header shows the sitting's paper title, never
                        // the generic mode name and never a card counter
                        // (StudyScreen.kt:1116-1132).
                        text = stringResource(R.string.demo_grade_intervals_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // No second line: this is a whole-paper sitting, and Study
                    // renders no scope line for one.
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        // Named exactly as the real Study bar names its overflow
                        // (StudyScreen.kt:1170), so a screen reader hears the
                        // action instead of nothing.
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

            // The session stats row Study always renders: the reviewed tally over
            // the sitting's minutes on the left, the clock on the right with its
            // verb and dwell band on the second line. At 0 s the clock is neutral,
            // so it wears onSurface, and the reading comes from the real clock
            // formatter rather than a literal.
            val clockColors = clockBandColors()
            val dwellBand = Study.dwellBand(0L, Study.FAST_SECONDS, Study.SLOW_SECONDS)
            val clockColor = when (dwellBand) {
                Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
                Study.DwellBand.EASY -> clockColors.easy
                Study.DwellBand.GOOD -> clockColors.good
                Study.DwellBand.HARD -> clockColors.hard
            }
            val bandLabel = stringResource(studyDwellBandRes(dwellBand))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, reviewed),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pluralStringResource(
                            R.plurals.session_elapsed_minutes, 0, 0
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
                            imageVector = Icons.Default.Timer,
                            contentDescription = null,
                            tint = clockColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = Dwell.format(0L),
                            style = MaterialTheme.typography.labelMedium,
                            color = clockColor
                        )
                    }
                    Text(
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
}

/**
 * One grade button with its interval preview, drawn with the same role pair and
 * 2x2 layout the real Study grade buttons use. The preview sits under the label,
 * like the real grade row. The real row has no selected state: every button
 * wears its own solid palette container (GradeColors.kt, StudyScreen.kt's
 * GradeButton), so the scene draws no tint of its own. The scene never
 * dispatches a click; the script drives the session's advance instead.
 */
@Composable
private fun DemoGradeIntervalButton(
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
                text = stringResource(studyGradeIntervalLabelRes(grade)),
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
private fun studyGradeIntervalLabelRes(grade: ReviewGrade): Int = when (grade) {
    ReviewGrade.AGAIN -> R.string.grade_again
    ReviewGrade.HARD -> R.string.grade_hard
    ReviewGrade.GOOD -> R.string.grade_good
    ReviewGrade.EASY -> R.string.grade_easy
}
