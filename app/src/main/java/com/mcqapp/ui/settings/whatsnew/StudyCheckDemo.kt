package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.CardState
import com.mcqapp.domain.DayBoundary
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.FsrsScheduler
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.domain.Study
import com.mcqapp.util.IntervalFormat
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.studyGradeLabelRes
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The Check / Next button: the same place, like the real footer. */
private const val TARGET_ACTION = "action"

/** The two options the script taps to answer this multi-correct question. */
private const val TARGET_OPTION_B = "option-b"
private const val TARGET_OPTION_C = "option-c"

private data class StudyCheckOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

/**
 * The four options of the sample multi-correct question (q-sci-1,
 * states-of-matter). B and C are the correct pair; the script taps them.
 */
private val DEMO_OPTIONS = listOf(
    StudyCheckOption("A", R.string.demo_study_check_option_a),
    StudyCheckOption("B", R.string.demo_study_check_option_b, TARGET_OPTION_B),
    StudyCheckOption("C", R.string.demo_study_check_option_c, TARGET_OPTION_C),
    StudyCheckOption("D", R.string.demo_study_check_option_d)
)

/**
 * The named demo card state the result's "Next in ..." interval is computed
 * from: q-sci-1, never studied, previewed at the shared fixed study-day
 * boundary (FlashcardRevealDemo). The real result interval is
 * `Study.previewDelays(...)[grade]` for the card on screen
 * (StudyViewModel.kt:1344-1352), so the scene computes the Good delay the
 * same way instead of inventing a day count.
 */
private val DEMO_CARD_STATE = CardState(questionId = "q-sci-1")

private val demoGoodDelayMs: Long =
    Study.previewDelays(
        FsrsScheduler(zone = DayBoundary.utc()),
        DEMO_CARD_STATE,
        DEMO_GRADE_PREVIEW_NOW_MS
    )[ReviewGrade.GOOD] ?: 0L

/**
 * The simplified Answer + Check flow, played as a scene a script loops through.
 *
 * This is drawn as the main Study screen (top bar, session stats, question
 * card, action) so the learner sees where they are. In simplified study mode the
 * learner picks an option, taps Check, sees a verdict with when the card comes
 * back, then taps Next. There is no 4-grade row and no "Show answer" step. The
 * script selects the two correct options on a multi-correct question, taps
 * Check, reads the "Correct" verdict and the "Next in ..." line, then moves on
 * with Next.
 *
 * The scene is drawn with the app's own composables and theme tokens, so it
 * reads in light and dark, at every text size and in both languages. The stage
 * it sits in clears the semantics and carries the written description instead,
 * because an animation cannot be read.
 */
@Composable
internal fun StudyCheckDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The question/result body scrolls like the real Study body; the footer
    // (Guess row + Check, then Change grade + Next) stays fixed below it.
    val bodyScroll = remember { DemoScroll() }
    // The options the learner has picked, whether Check has been tapped, and
    // how many cards this sitting has reviewed so far.
    var selected by remember { mutableStateOf(setOf<String>()) }
    var checked by remember { mutableStateOf(false) }
    var reviewed by remember { mutableIntStateOf(0) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the answer checked on the real study screen,
            // so a parked stage shows the verdict and the "Next in ..." line the
            // learner sees after Check. Next has not been tapped yet, so the
            // tally still reads 0, exactly as the real header does here.
            selected = setOf("B", "C")
            checked = true
            reviewed = 0
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run. The opening pause lets the full study screen
            // read before anything moves.
            selected = emptySet()
            checked = false
            reviewed = 0
            bodyScroll.state.scrollTo(0)
            finger.hide()
            delay(1100)
            // 1. Pick option B. The row can sit below the body's fold at a
            // short stage height, so scroll it into view before tapping.
            bodyScroll.scrollToTarget(targets, TARGET_OPTION_B)
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 180f))
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selected = setOf("B")
            delay(900)
            // 2. Pick option C as well (this question needs both).
            bodyScroll.scrollToTarget(targets, TARGET_OPTION_C)
            finger.moveTo(targets.center(TARGET_OPTION_C))
            finger.tap()
            selected = setOf("B", "C")
            delay(900)
            // 3. Move to Check and confirm the answer.
            finger.moveTo(targets.center(TARGET_ACTION))
            delay(250)
            finger.tap()
            checked = true
            // Hold on the result so the verdict and "Next in ..." line can be read.
            delay(2400)
            // 4. Move on to the next card. The real Next writes the review
            // and pulls the next card (StudyViewModel.next()), so the scene
            // answers the tap with the same state change: the result card
            // clears, the footer returns to Guess + Check on a fresh
            // unanswered card, and the reviewed tally grows by one.
            finger.moveTo(targets.center(TARGET_ACTION))
            delay(200)
            finger.tap()
            selected = emptySet()
            checked = false
            reviewed = 1
            delay(1600)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudyTopBar(reviewed = reviewed)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(bodyScroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                QuestionCard(selected = selected, checked = checked, targets = targets)
                if (checked) {
                    Spacer(Modifier.height(10.dp))
                    ResultCard()
                }
            }
            ActionArea(
                checked = checked,
                targets = targets,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
        finger.Draw()
    }
}

/** The study top bar: back, paper title + scope, card actions, bookmark, Done. */
@Composable
private fun StudyTopBar(reviewed: Int, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.padding(10.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_study_check_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // No scope line: this is a whole-paper sitting, and the
                    // real header draws no second line for one
                    // (StudyScreen.kt:1125-1140, ScopeLabel.WholePaper -> "").
                }
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.suspend_card_actions),
                    modifier = Modifier.padding(10.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = Icons.Default.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_question),
                    modifier = Modifier.padding(10.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.done_for_now))
                }
            }
            SessionStatsRow(reviewed = reviewed)
        }
    }
}

/**
 * Session tally on the left and the question clock on the right, like Study.
 *
 * The clock follows the real header: the description sits on the clock
 * column's semantics (StudyScreen.kt:1303-1336), not on the icon; the second
 * line carries the verb and the dwell band together; and the colour comes from
 * the band the real rule gives the shown reading. At 0 s the clock is neutral,
 * so it wears onSurface.
 */
@Composable
private fun SessionStatsRow(reviewed: Int, modifier: Modifier = Modifier) {
    val sessionMinutes = 0
    val clockColors = clockBandColors()
    val dwellBand = Study.dwellBand(0L, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))
    val clockStateDescription = stringResource(R.string.clock_running) + ", $bandLabel"
    Row(
        modifier = modifier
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
                text = pluralStringResource(R.plurals.session_elapsed_minutes, sessionMinutes, sessionMinutes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.semantics {
                contentDescription = clockStateDescription
            }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = clockColor
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    // The real clock formats its seconds as m:ss (Dwell.format).
                    text = Dwell.format(0L),
                    style = MaterialTheme.typography.labelMedium,
                    color = clockColor,
                    maxLines = 1
                )
            }
            Text(
                text = stringResource(
                    R.string.r2_study_clock_state,
                    stringResource(R.string.r2_study_pause),
                    bandLabel
                ),
                style = MaterialTheme.typography.labelMedium,
                color = clockColor
            )
        }
    }
}

/** The question card with the multi-correct prompt and the four options. */
@Composable
private fun QuestionCard(
    selected: Set<String>,
    checked: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = stringResource(R.string.demo_study_check_question),
                style = MaterialTheme.typography.bodyLarge
            )
            // No "select all that apply" line: the Study card never draws one
            // (that copy belongs to the Test session screen).
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DEMO_OPTIONS.forEach { option ->
                    OptionRow(
                        key = option.key,
                        text = stringResource(option.textRes),
                        selected = option.key in selected,
                        checked = checked,
                        modifier = if (option.target != null) {
                            Modifier.demoTarget(targets, option.target)
                        } else {
                            Modifier
                        }
                    )
                }
            }
        }
    }
}

/**
 * The footer, drawn like the real simplified footer (StudyScreen.kt:885-925
 * and 795-812): before the reveal the Guess row sits above Check, and after
 * Check the last-chance Change grade sits beside Next. Check stays enabled
 * with no selection, exactly as the real button is.
 */
@Composable
private fun ActionArea(
    checked: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (!checked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    onCheckedChange = {}
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .demoTarget(targets, TARGET_ACTION)
            ) {
                Text(stringResource(R.string.check))
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.change_grade))
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {},
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .demoTarget(targets, TARGET_ACTION)
                ) {
                    Text(stringResource(R.string.next))
                }
            }
        }
    }
}

/**
 * One option row, drawn like Study's (StudyScreen.kt:1479-1516): the mark
 * glyph in its 32 dp slot and the option text in bodyLarge. A picked option
 * changes the mark only — the row keeps the plain surface colour until the
 * reveal, and only then does the verdict colour the container. No letters.
 */
@Composable
private fun OptionRow(
    key: String,
    text: String,
    selected: Boolean,
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    // This question is multi-correct, so its marks are squares.
    val isCorrect = key == "B" || key == "C"
    val container = when {
        checked && isCorrect -> MaterialTheme.colorScheme.primaryContainer
        checked && selected -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val mark = when {
        checked && isCorrect -> "✓"
        checked && selected -> "✗"
        selected -> "▣"
        else -> "▢"
    }
    val markColor = when {
        checked && isCorrect -> MaterialTheme.colorScheme.primary
        checked && selected -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(container, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(mark = mark, color = markColor)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * The result the learner sees after Check, like the real simplified result
 * card (StudyScreen.kt:986-994): the verdict, the "Answered in Xs — grade"
 * line, and the real "Next in ..." line built from the real string resource.
 */
@Composable
private fun ResultCard(modifier: Modifier = Modifier) {
    val gradeLabel = stringResource(studyGradeLabelRes(ReviewGrade.GOOD))
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "\u2713 " + stringResource(R.string.correct),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.answered_in_xs, 12) + " — " + gradeLabel,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                stringResource(
                    R.string.study_next_in,
                    IntervalFormat.format(demoGoodDelayMs)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
