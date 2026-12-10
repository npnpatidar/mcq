package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.CardState
import com.mcqapp.domain.CardStateKind
import com.mcqapp.domain.DayBoundary
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.FsrsScheduler
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.domain.Study
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.study.studyGradeLabelRes
import com.mcqapp.ui.theme.clockBandColors
import com.mcqapp.util.IntervalFormat
import kotlinx.coroutines.delay

/** The Check / Next button: the same place, like the real footer. */
private const val TARGET_ACTION = "action"

/** The option the script taps to answer this question. */
private const val TARGET_OPTION_B = "option-b"

private data class TrickyDrillOption(
    @StringRes val textRes: Int,
    val target: String? = null
)

/**
 * The four options of the sample question (q-math-3, average speed). B is the
 * correct answer; the script taps it.
 */
private val DEMO_OPTIONS = listOf(
    TrickyDrillOption(R.string.demo_tricky_drill_option_a),
    TrickyDrillOption(R.string.demo_tricky_drill_option_b, TARGET_OPTION_B),
    TrickyDrillOption(R.string.demo_tricky_drill_option_c),
    TrickyDrillOption(R.string.demo_tricky_drill_option_d)
)

/** The keys, kept beside the strings so a row can be told correct from wrong. */
private val DEMO_OPTION_KEYS = listOf("A", "B", "C", "D")

/** q-math-3 is single-correct and B is the key; the script taps it. */
private const val CORRECT_KEY = "B"

/**
 * The named demo card state the result's "Next in ..." interval is computed
 * from: q-math-3 as a graduated leech (eight lapses, flagged tricky),
 * previewed at the shared fixed study-day boundary (FlashcardRevealDemo).
 * The real interval is `Study.previewDelays(...)[GOOD]` for the card on
 * screen (StudyViewModel.kt:1344-1352).
 */
private val DEMO_CARD_STATE: CardState = CardState(
    questionId = "q-math-3",
    intervalDays = 6,
    dueAt = DEMO_GRADE_PREVIEW_NOW_MS,
    reps = 14,
    lapses = 8,
    leech = true,
    lastReviewedAt = DEMO_GRADE_PREVIEW_NOW_MS - 6 * 24 * 60 * 60 * 1000L,
    difficulty = 6.0,
    stability = 6.0,
    stabilityFast = 6.0,
    state = CardStateKind.REVIEW,
    reviewCount = 14
)

private val demoGoodDelayMs: Long =
    Study.previewDelays(
        FsrsScheduler(zone = DayBoundary.utc()),
        DEMO_CARD_STATE,
        DEMO_GRADE_PREVIEW_NOW_MS
    )[ReviewGrade.GOOD] ?: 0L

/**
 * The tricky-cards drill (leeches only) of Study, played as a small scene.
 *
 * A leeches-only drill shows only the tricky cards for one pass, then a
 * summary. The scene opens on the main Study screen in that drill context: a
 * full top bar, the session stats and question clock, and a tricky card marked
 * with the real leech chip. The learner answers the card, sees the verdict,
 * moves on with Next, and the one-pass drill ends on the session summary with
 * the real one-pass note. No "Now flagged as tricky" notice is drawn: that
 * one-shot belongs to the main flow's next card after an Again lapse first
 * crosses the leech threshold, and a correct Good on an already-flagged
 * drill card can never fire it. The card body and the summary body are
 * [DemoScroll] viewports, the regions that scroll on the real screens;
 * header and footer stay fixed.
 *
 * One stand-in is stated rather than hidden: the footer plays the simplified
 * Check/Next flow. Study runs in whichever mode the learner set, and classic
 * mode shows Show answer plus the four grade buttons
 * (StudyScreen.kt:643-700, StudyViewModel.kt:701).
 *
 * Drawn from the app's own composables and theme tokens so it reads in light
 * and dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun TrickyDrillDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bodyScroll = remember { DemoScroll() }
    val summaryScroll = remember { DemoScroll() }
    // The option the learner has picked, whether Check has been tapped, and
    // whether the one-pass drill has ended on the summary.
    var selectedKey by remember { mutableStateOf<String?>(null) }
    var checked by remember { mutableStateOf(false) }
    var showSummary by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the one-pass summary is the end of this
            // drill, so a parked stage shows the summary and its note.
            selectedKey = "B"
            checked = true
            showSummary = true
            summaryScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // One pass through the drill. The state resets at the top so a
            // restart is identical to the first run.
            selectedKey = null
            checked = false
            showSummary = false
            bodyScroll.state.scrollTo(0)
            summaryScroll.state.scrollTo(0)
            finger.hide()
            // Hold on the main Study screen so the tricky-drill context reads.
            delay(1100)
            // 1. Pick the answer on this tricky card. The row may sit below
            // the body's fold, so scroll it into view before tapping it.
            bodyScroll.scrollToTarget(targets, TARGET_OPTION_B)
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 180f))
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selectedKey = "B"
            delay(900)
            // 2. Check the answer.
            finger.moveTo(targets.center(TARGET_ACTION))
            delay(250)
            finger.tap()
            checked = true
            // Hold so the verdict and the computed next-in line can be read.
            delay(2200)
            // 3. Move on; this is the last card, so the one-pass drill ends.
            finger.moveTo(targets.center(TARGET_ACTION))
            delay(200)
            finger.tap()
            showSummary = true
            // Let the session summary and the one-pass note be read.
            delay(3000)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (showSummary) {
            TrickyDrillSummary(scroll = summaryScroll, modifier = Modifier.fillMaxSize())
        } else {
            TrickyDrillStudyScreen(
                selectedKey = selectedKey,
                checked = checked,
                targets = targets,
                scroll = bodyScroll,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/**
 * The main Study screen in tricky-cards drill context: top bar, session stats,
 * the tricky question card, and the footer action.
 */
@Composable
private fun TrickyDrillStudyScreen(
    selectedKey: String?,
    checked: Boolean,
    targets: DemoTargets,
    scroll: DemoScroll,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        TrickyDrillTopBar()
        // The scrolling body: the card and, after Check, its result, exactly
        // as the real Simplified body scrolls them (StudyScreen.kt:566-601).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .viewport(scroll)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            QuestionCard(
                selectedKey = selectedKey,
                checked = checked,
                targets = targets
            )
            if (checked) {
                Spacer(Modifier.height(10.dp))
                ResultCard()
            }
        }
        // Fixed footer, like the real Study screen.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            ActionArea(
                checked = checked,
                targets = targets
            )
        }
    }
}

/** The study top bar: back, paper title + tricky scope, card actions, bookmark, Done. */
@Composable
private fun TrickyDrillTopBar() {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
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
                        text = stringResource(R.string.demo_tricky_drill_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // No scope line: a leeches-only sitting on the whole paper is
                    // ScopeLabel.WholePaper, and Study renders nothing under the
                    // title for it (StudyViewModel.kt:661-669, StudyScreen.kt:1126).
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
            SessionStatsRow()
        }
    }
}

/**
 * Session tally on the left and the question clock on the right, like Study.
 *
 * The clock follows the real rule on its own reading: 18 s is past the 6 s Easy
 * cut and under the 60 s Hard cut, so it is the Good band.
 */
@Composable
private fun SessionStatsRow() {
    val clockColors = clockBandColors()
    val dwellBand = Study.dwellBand(18L, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))
    val clockContentDescription = stringResource(R.string.question_clock)
    val clockStateDescription = stringResource(R.string.clock_running) + ", $bandLabel"
    val sessionMinutes = 0
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.reviewed_this_session, 0),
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
                contentDescription = clockContentDescription
                stateDescription = clockStateDescription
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
                    // The real clock formats its seconds as m:ss.
                    text = Dwell.format(18L),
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
                color = clockColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * The tricky card: a leech chip marks it, then the question and its options.
 */
@Composable
private fun QuestionCard(
    selectedKey: String?,
    checked: Boolean,
    targets: DemoTargets
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            LeeChip()
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.demo_tricky_drill_card_question),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DEMO_OPTION_KEYS.forEachIndexed { index, key ->
                    val option = DEMO_OPTIONS[index]
                    OptionRow(
                        key = key,
                        text = stringResource(option.textRes),
                        selected = key == selectedKey,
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

/** The "You keep missing this one" chip, as on a leech card in Study. */
@Composable
private fun LeeChip() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.you_keep_missing_this_one),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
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
    // q-math-3 is single-correct, so its marks are circles.
    val isCorrect = key == CORRECT_KEY
    val container = when {
        checked && isCorrect -> MaterialTheme.colorScheme.primaryContainer
        checked && selected -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val mark = when {
        checked && isCorrect -> "✓"
        checked && selected -> "✗"
        selected -> "●"
        else -> "○"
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
 * The footer action: Check before grading, then the last-chance Change grade
 * beside Next, exactly as the real simplified footer offers them
 * (StudyScreen.kt:795-812, 885-925).
 */
@Composable
private fun ActionArea(
    checked: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    if (!checked) {
        Column(modifier = modifier.fillMaxWidth()) {
            // The inert Guess row above Check, as the real Simplified
            // pre-reveal footer draws it (StudyScreen.kt:876-931).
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
            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .demoTarget(targets, TARGET_ACTION)
            ) {
                Text(stringResource(R.string.check))
            }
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

/**
 * The verdict, the "Answered in Xs — grade" line and the "Next in ..." line the
 * learner sees after tapping Check, like the real simplified result card
 * (StudyScreen.kt:986-994).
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
                stringResource(R.string.answered_in_xs, 18) + " — " + gradeLabel,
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
 * The end of the one-pass drill: the real summary under the back-only bar,
 * with its counts, the one-pass note, the recall-accuracy line the real
 * summary shows for a one-card drill (reviewed = 1, no self-graded card),
 * the time split, and the two actions (StudyScreen.kt:1884-1939). The body
 * scrolls like the real summary; the bar stays fixed above it.
 */
@Composable
private fun TrickyDrillSummary(scroll: DemoScroll, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize()) {
        BackOnlyBar()
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .viewport(scroll)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.session_complete),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.study_session_summary, 1, 0, 1),
                style = MaterialTheme.typography.bodyMedium
            )
            // The drill walks the due tricky cards once and then stops.
            Text(
                text = stringResource(R.string.study_polish_drill_one_pass),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // The recall share, after the drill note, exactly as the real
            // summary orders it: one remembered of one reviewed.
            Text(
                text = stringResource(R.string.session_accuracy, 100),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // The time split, formatted by the same clock formatter the real
            // summary uses (StudyScreen.kt:1932-1939).
            Text(
                text = stringResource(
                    R.string.session_time_split,
                    Dwell.format(40L),
                    Dwell.format(12L),
                    Dwell.format(52L)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {},
                modifier = Modifier.fillMaxWidth()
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
