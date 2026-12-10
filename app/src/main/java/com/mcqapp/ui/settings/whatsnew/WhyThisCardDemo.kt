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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.mcqapp.ui.study.OptionMark
import kotlinx.coroutines.delay

/** The reason label/chip on the card: the only target the finger points at. */
private const val TARGET_REASON = "reason-chip"

/**
 * Which reason the scene is showing, in the order the script visits them.
 * Study's pull reasons (StudyScreen.kt:1445-1461): a new card, a card at
 * recall risk, a card in a learning step, a card relearning after a lapse,
 * a card that is simply due (no label at all), and a leech. Each reason is
 * shown on a different card (see [WHY_CARDS]): one card cannot be new,
 * at risk, learning and a leech in turn, so the scene is a montage over
 * separate sample cards rather than one card changing its story.
 */
private const val REASON_NEW = 0
private const val REASON_AT_RISK = 1
private const val REASON_LEARNING = 2
private const val REASON_RELEARNING = 3
private const val REASON_DUE = 4
private const val REASON_TRICKY = 5

/** One sample card per reason: its stem, its options and its mark shape. */
private data class WhyCard(
    @StringRes val questionRes: Int,
    val optionRes: List<Int>,
    val multiCorrect: Boolean
)

private val WHY_CARDS = listOf(
    // NEW: the sample multi-correct question (q-sci-1, square marks).
    WhyCard(
        R.string.demo_why_this_card_card_question,
        listOf(
            R.string.demo_why_this_card_option_a,
            R.string.demo_why_this_card_option_b,
            R.string.demo_why_this_card_option_c,
            R.string.demo_why_this_card_option_d
        ),
        multiCorrect = true
    ),
    // At recall risk: a graduated single-correct card coming due.
    WhyCard(
        R.string.demo_why_this_card_risk_question,
        listOf(
            R.string.demo_why_this_card_risk_option_a,
            R.string.demo_why_this_card_risk_option_b,
            R.string.demo_why_this_card_risk_option_c,
            R.string.demo_why_this_card_risk_option_d
        ),
        multiCorrect = false
    ),
    // Learning step: a first-exposure card in its short-term step.
    WhyCard(
        R.string.demo_why_this_card_learning_question,
        listOf(
            R.string.demo_why_this_card_learning_option_a,
            R.string.demo_why_this_card_learning_option_b,
            R.string.demo_why_this_card_learning_option_c,
            R.string.demo_why_this_card_learning_option_d
        ),
        multiCorrect = false
    ),
    // Relearning after a lapse: a graduated card recovering from a failure.
    WhyCard(
        R.string.demo_why_this_card_relearning_question,
        listOf(
            R.string.demo_why_this_card_relearning_option_a,
            R.string.demo_why_this_card_relearning_option_b,
            R.string.demo_why_this_card_relearning_option_c,
            R.string.demo_why_this_card_relearning_option_d
        ),
        multiCorrect = false
    ),
    // Simply due: no label is drawn for this card at all.
    WhyCard(
        R.string.demo_why_this_card_due_question,
        listOf(
            R.string.demo_why_this_card_due_option_a,
            R.string.demo_why_this_card_due_option_b,
            R.string.demo_why_this_card_due_option_c,
            R.string.demo_why_this_card_due_option_d
        ),
        multiCorrect = false
    ),
    // Tricky (leech): the sample average-speed question (q-math-3).
    WhyCard(
        R.string.demo_why_this_card_tricky_question,
        listOf(
            R.string.demo_why_this_card_tricky_option_a,
            R.string.demo_why_this_card_tricky_option_b,
            R.string.demo_why_this_card_tricky_option_c,
            R.string.demo_why_this_card_tricky_option_d
        ),
        multiCorrect = false
    )
)
/**
 * The "why this card" labels of Study, played as a scene. Study shows a short
 * label above the question telling the learner why this card came up now: a new
 * card says "New question", a card the scheduler thinks you may forget soon says
 * "Likely to be forgotten soon", a card in a short-term step says "Learning
 * step" or, after a lapse, "Relearning after a lapse", a card that is simply
 * due shows no label, and a card you keep missing wears the tricky chip
 * ("You keep missing this one"). The labels come from the card's real state,
 * not a guess.
 *
 * The labels themselves are plain, non-clickable text: the finger never taps
 * one. It points at each label in turn while the scene cuts to a different
 * sample card for each reason, because no single card can wear mutually
 * exclusive reasons in turn. The final frame holds the tricky-chip card, so
 * a parked stage still shows a reason label. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state. The card body
 * is a [DemoScroll] viewport, the region that scrolls on the real screen;
 * header and footer stay fixed.
 */
@Composable
internal fun WhyThisCardDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bodyScroll = remember { DemoScroll() }
    var reason by remember { mutableIntStateOf(REASON_NEW) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the tricky chip is the most distinct label,
            // and it leaves a reason visible on the card.
            reason = REASON_TRICKY
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // One pass. Reset at the top so a restart is identical to the first run.
            reason = REASON_NEW
            bodyScroll.state.scrollTo(0)
            finger.hide()
            delay(900)
            // 1. Point at the "New question" label on the first card. The
            // label is not tappable in the real app, so the finger only
            // points and holds; the scene then cuts to the next card.
            finger.show(targets.center(TARGET_REASON) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_REASON))
            delay(1800)
            // 2. A different card, pulled because it is likely to be
            // forgotten soon: point at its label, still without tapping.
            reason = REASON_AT_RISK
            delay(250)
            finger.moveTo(targets.center(TARGET_REASON))
            delay(1800)
            // 3. Another card, in a short-term learning step.
            reason = REASON_LEARNING
            delay(250)
            finger.moveTo(targets.center(TARGET_REASON))
            delay(1800)
            // 4. Another card, relearning after a lapse.
            reason = REASON_RELEARNING
            delay(250)
            finger.moveTo(targets.center(TARGET_REASON))
            delay(1800)
            // 5. A card that is simply due: no label at all, so the finger
            // points at the empty place where one would sit.
            reason = REASON_DUE
            delay(250)
            finger.moveTo(targets.center(TARGET_REASON))
            delay(1800)
            // 6. And a tricky card you keep missing.
            reason = REASON_TRICKY
            delay(250)
            finger.moveTo(targets.center(TARGET_REASON))
            delay(2200)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudyTopBar()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .viewport(bodyScroll)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                QuestionReasonCard(
                    reason = reason,
                    targets = targets
                )
            }
            StudyFooter()
        }
        finger.Draw()
    }
}

/**
 * The Study screen top bar, drawn to match the real one: back, paper title,
 * card actions, bookmark and Done for now, plus the reviewed/minutes and the
 * question clock row.
 */
@Composable
private fun StudyTopBar() {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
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
                        // The sample paper's title, recognisable in both locales.
                        // The sample paper's title, from the app's own string
                        // resources so it follows the locale.
                        // This demo's own copy of the sample paper's title:
                        // the study_bookmark card owns its own.
                        text = stringResource(R.string.demo_why_this_card_paper_title),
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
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
                        pluralStringResource(R.plurals.session_elapsed_minutes, 0, 0),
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
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            // The real clock formats its seconds as m:ss, so an
                            // untouched card reads 0:00 (Dwell.format).
                            text = Dwell.format(0L),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Text(
                        stringResource(
                            R.string.r2_study_clock_state,
                            stringResource(R.string.r2_study_pause),
                            stringResource(R.string.r2_study_band_neutral)
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * One sample card with its reason label above the question, like Study. The
 * label box carries the finger target, so the finger lands on the label
 * itself; its fixed minimum height keeps the card steady while the label
 * (or, for a simply-due card, the blank) changes. Each reason shows its own
 * card from [WHY_CARDS], never the same card wearing a new story.
 */
@Composable
private fun QuestionReasonCard(reason: Int, targets: DemoTargets) {
    val card = WHY_CARDS[reason]
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .demoTarget(targets, TARGET_REASON)
                    .heightIn(min = 28.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                when (reason) {
                    REASON_NEW -> {
                        Text(
                            stringResource(R.string.new_question),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }

                    REASON_AT_RISK -> {
                        Text(
                            stringResource(R.string.likely_to_be_forgotten_soon),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    REASON_LEARNING -> {
                        Text(
                            // The short-term step label, exactly as Study resolves
                            // it from the card's own state (StudyScreen.kt:1449-1457).
                            stringResource(R.string.learning_step),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    REASON_RELEARNING -> {
                        Text(
                            // A lapsed card recovering: Study's step label for a
                            // RELEARNING card, in the same primary colour
                            // (StudyScreen.kt:1453-1457, 1983-1986).
                            stringResource(R.string.study_polish_relearning_step),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    REASON_DUE -> {
                        // No label: a simply-due card draws nothing above the
                        // question (StudyScreen.kt:1460). The box keeps its
                        // reserved height so the card does not jump.
                    }

                    REASON_TRICKY -> {
                        TrickyReasonChip()
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(card.questionRes),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(8.dp))
            // The four options of this reason's sample card, from this demo's
            // own strings so Hindi shows the Hindi text. Square marks for the
            // multi-correct card, circles for the single-correct ones.
            val mark = if (card.multiCorrect) "▢" else "○"
            card.optionRes.forEach { optionRes ->
                DemoOptionRow(mark = mark, textRes = optionRes)
            }
        }
    }
}
/**
 * One option row, drawn like Study's unanswered multi-correct option: the
 * shared mark in its 32 dp slot wearing onSurface, and bodyLarge option text
 * over the same 48 dp minimum height (StudyScreen.kt:1527-1536, 1618-1625).
 */
@Composable
private fun DemoOptionRow(mark: String, textRes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(mark = mark, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * The fixed Simplified footer: the inert Guess row above Check, exactly as
 * the real pre-reveal footer draws them (StudyScreen.kt:876-931).
 */
@Composable
private fun StudyFooter() {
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
/**
 * The tricky/leech chip as Study shows it: the same warning icon, copy and
 * error-container colours as [com.mcqapp.ui.study]'s LeeChip, drawn here so the
 * demo stays self-contained without reaching into Study's private UI.
 */
@Composable
private fun TrickyReasonChip() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.height(14.dp),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(4.dp))
            Text(
                stringResource(R.string.you_keep_missing_this_one),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}
