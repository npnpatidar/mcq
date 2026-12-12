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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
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

/** The overflow icon in the Study header: the card actions live in it. */
private const val TARGET_MENU = "card-actions"

/** The two card-actions menu rows the script taps. */
private const val TARGET_SUSPEND = "menu-suspend"
private const val TARGET_HIDDEN = "menu-hidden"

/** Restore/delete actions on the hidden-cards rows the script taps. */
private const val TARGET_RESTORE_QUESTION = "restore-question"
private const val TARGET_DELETE_FLASHCARD = "delete-flashcard"

/** One card in the scene's hidden list. */
private data class DemoHiddenCard(
    @StringRes val textRes: Int,
    val suspended: Boolean,
    val restoreTarget: String?,
    val deleteTarget: String?
)

/** One option row shown on the question card, like the Study card's rows. */
private data class HiddenCardsOption(@StringRes val textRes: Int)

/** The question on screen: its stem, its options and the Study card's shape. */
private data class HiddenCardsQuestion(
    @StringRes val textRes: Int,
    val options: List<HiddenCardsOption>,
    /** A multi-correct question draws square marks (▢), a single-correct one circles (○). */
    val multiCorrect: Boolean
)

private val QUESTION_OPTIONS = listOf(
    HiddenCardsOption(R.string.demo_hidden_cards_option_a),
    HiddenCardsOption(R.string.demo_hidden_cards_option_b),
    HiddenCardsOption(R.string.demo_hidden_cards_option_c),
    HiddenCardsOption(R.string.demo_hidden_cards_option_d)
)

private val VESSELS_OPTIONS = listOf(
    HiddenCardsOption(R.string.demo_hidden_cards_vessels_a),
    HiddenCardsOption(R.string.demo_hidden_cards_vessels_b),
    HiddenCardsOption(R.string.demo_hidden_cards_vessels_c),
    HiddenCardsOption(R.string.demo_hidden_cards_vessels_d)
)

// q-sci-1 is the sample bank's multi-correct question; q-math-3 is single-correct.
private val DEMO_QUESTION =
    HiddenCardsQuestion(R.string.demo_hidden_cards_card_question, QUESTION_OPTIONS, multiCorrect = true)
private val DEMO_VESSELS =
    HiddenCardsQuestion(R.string.demo_hidden_cards_card_vessels, VESSELS_OPTIONS, multiCorrect = false)

/**
 * The hidden-cards feature, played as a scene that follows the real Study
 * flow. It starts on the main Study screen (paper title, stats, question
 * card, actions), opens the header overflow, suspends the card on screen so
 * the session moves to the next card, then opens Hidden cards to show the
 * list where a hidden card can be restored or deleted (delete asks first).
 *
 * Everything is drawn from the app's own composables and theme tokens. The
 * finger is theatre and never dispatches a touch; the script drives state.
 *
 * The card on screen carries Study's fixed Simplified footer (an inert Guess
 * row above Check), exactly as the default study mode draws it below the
 * scrolling card (StudyScreen.kt:566-601, 876-931). The question body and
 * the hidden list are the scene's two scrolling regions, each a [DemoScroll]
 * viewport; the header, the footer and the dialog chrome stay fixed.
 */
@Composable
internal fun HiddenCardsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The question-card body (the region that scrolls on the real Study
    // screen) and the hidden-cards dialog's list (its own capped region).
    val cardScroll = remember { DemoScroll() }
    val dialogScroll = remember { DemoScroll() }

    // The buried flashcard is already hidden when the pass starts, so the
    // count starts at 1 and the list already contains it — just like a real
    // sitting that has one buried card.
    var hiddenCount by remember { mutableIntStateOf(1) }
    var menuOpen by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    var confirmDeleteOpen by remember { mutableStateOf(false) }
    var questionRowVisible by remember { mutableStateOf(false) }
    var flashcardRowVisible by remember { mutableStateOf(true) }
    var onScreen by remember { mutableStateOf(DEMO_QUESTION) }

    fun resetToStart() {
        hiddenCount = 1
        menuOpen = false
        dialogOpen = false
        confirmDeleteOpen = false
        questionRowVisible = false
        flashcardRowVisible = true
        onScreen = DEMO_QUESTION
    }

    DemoLoop(
        active = active,
        finalFrame = {
            // A meaningful end frame: the hidden-cards dialog is open and the
            // learner has tapped delete, so the "asks first" confirmation is
            // visible. This explains the feature even when not animating.
            hiddenCount = 1
            menuOpen = false
            dialogOpen = true
            confirmDeleteOpen = true
            questionRowVisible = false
            flashcardRowVisible = true
            onScreen = DEMO_VESSELS
            cardScroll.state.scrollTo(0)
            dialogScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            resetToStart()
            cardScroll.state.scrollTo(0)
            dialogScroll.state.scrollTo(0)
            finger.hide()
            delay(900)

            // 1. Main Study screen is visible. Open the card-actions overflow.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(900)

            // 2. Suspend the card on screen. Study hides it and pulls the next
            // card; the hidden count grows by one.
            finger.moveTo(targets.center(TARGET_SUSPEND))
            finger.tap()
            menuOpen = false
            questionRowVisible = true
            hiddenCount = 2
            onScreen = DEMO_VESSELS
            delay(1600)

            // 3. Open the overflow again to reach Hidden cards.
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(800)

            // 4. Open the Hidden cards dialog.
            finger.moveTo(targets.center(TARGET_HIDDEN))
            finger.tap()
            menuOpen = false
            dialogOpen = true
            delay(1800)

            // 5. Restore the suspended question: it leaves the list and the
            // count drops, just like the real Unsuspend action. The row may
            // sit below the dialog list's fold, so scroll it into view first
            // and only then re-read its centre.
            dialogScroll.scrollToTarget(targets, TARGET_RESTORE_QUESTION)
            finger.moveTo(targets.center(TARGET_RESTORE_QUESTION))
            finger.tap()
            questionRowVisible = false
            hiddenCount = 1
            delay(1500)

            // 6. Tap delete on the buried flashcard. The real app asks first,
            // so the confirmation dialog appears. Scroll the row into view
            // first, as above.
            dialogScroll.scrollToTarget(targets, TARGET_DELETE_FLASHCARD)
            finger.moveTo(targets.center(TARGET_DELETE_FLASHCARD))
            finger.tap()
            confirmDeleteOpen = true
            delay(1800)

            finger.hide()
            delay(900)
        }
    )
    val hiddenCards = buildList {
        if (questionRowVisible) {
            add(
                DemoHiddenCard(
                    textRes = R.string.demo_hidden_cards_card_question,
                    suspended = true,
                    restoreTarget = TARGET_RESTORE_QUESTION,
                    deleteTarget = null
                )
            )
        }
        if (flashcardRowVisible) {
            add(
                DemoHiddenCard(
                    textRes = R.string.demo_hidden_cards_card_flashcard,
                    suspended = false,
                    restoreTarget = null,
                    deleteTarget = TARGET_DELETE_FLASHCARD
                )
            )
        }
    }

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // --- Study top bar (matches the real StudyScreen header) ---
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                            Text(
                                text = stringResource(R.string.demo_hidden_cards_paper_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // No scope line: a whole-paper sitting shows the paper
                            // title alone, exactly as StudyScreen.kt:1126 does for
                            // ScopeLabel.WholePaper.
                            if (hiddenCount > 0) {
                                Text(
                                    text = stringResource(R.string.suspend_indicator_count, hiddenCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary,
                                    maxLines = 1
                                )
                            }
                        }
                        Box(
                            modifier = Modifier.size(40.dp).demoTarget(targets, TARGET_MENU),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.suspend_card_actions),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.BookmarkBorder,
                                contentDescription = stringResource(R.string.bookmark_question),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {}) {
                            Text(
                                text = stringResource(R.string.done_for_now),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Stats row: reviewed/minutes on the left, clock on the right.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 8.dp, top = 2.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.reviewed_this_session, 0),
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
                        // The clock claims the band the real rule gives the shown
                        // reading: at 0 s no time is banked, so NEUTRAL, onSurface.
                        val clockColors = clockBandColors()
                        val dwellBand = Study.dwellBand(
                            0L, Study.FAST_SECONDS, Study.SLOW_SECONDS
                        )
                        val clockColor = when (dwellBand) {
                            Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
                            Study.DwellBand.EASY -> clockColors.easy
                            Study.DwellBand.GOOD -> clockColors.good
                            Study.DwellBand.HARD -> clockColors.hard
                        }
                        val bandLabel = stringResource(studyDwellBandRes(dwellBand))
                        Column(horizontalAlignment = Alignment.End) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = clockColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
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
                                color = clockColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // --- Question card (the Study card on screen) ---
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .viewport(cardScroll)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(onScreen.textRes),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(8.dp))
                    onScreen.options.forEach { option ->
                        DemoOptionRow(option, multiCorrect = onScreen.multiCorrect)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            // The fixed Simplified footer below the card, as Study draws it:
            // the Guess row above Check (StudyScreen.kt:876-931). Inert here:
            // the scene's subject is the card actions, not answering.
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

        // The card-actions menu, drawn where the overflow opens it.
        if (menuOpen) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 52.dp, end = 8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    DemoMenuItem(targets, R.string.of_study_scope, target = null)
                    DemoMenuItem(targets, R.string.suspend_action_bury, target = null)
                    DemoMenuItem(targets, R.string.suspend_action_suspend, target = TARGET_SUSPEND)
                    DemoMenuItem(targets, R.string.suspend_action_open_list, target = TARGET_HIDDEN)
                }
            }
        }

        // The hidden-cards dialog over a scrim.
        if (dialogOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                Card(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.suspend_dialog_title),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .heightIn(max = 280.dp)
                                .viewport(dialogScroll)
                        ) {
                            hiddenCards.forEach { card ->
                                DemoHiddenRow(targets = targets, card = card)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {}) {
                                Text(stringResource(R.string.close))
                            }
                        }
                    }
                }
            }
        }

        // Delete asks first: the real app shows a confirmation before deleting.
        if (confirmDeleteOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.delete_question_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        val name = stringResource(R.string.demo_hidden_cards_card_flashcard)
                        // The real confirmation names the card with the same 80
                        // character cap the dialog uses (SuspendedCardsDialog.kt:49).
                        val shortName = if (name.length > 80) name.take(80) + "…" else name
                        Text(
                            text = stringResource(R.string.delete_question_confirm, shortName),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = {}) { Text(stringResource(R.string.cancel)) }
                            TextButton(onClick = {}) {
                                Text(
                                    text = stringResource(R.string.delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}

/**
 * One option row, drawn like the Study screen's option row: the shared mark
 * glyph in its 32 dp slot, the option text in bodyLarge, and the same 48 dp
 * minimum height with an 8 dp rounded background (StudyScreen.kt:1487-1516).
 * A Study row never prints a letter; the mark carries the state.
 */
@Composable
private fun DemoOptionRow(
    option: HiddenCardsOption,
    multiCorrect: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(
            mark = if (multiCorrect) "▢" else "○",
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

/** One row of the card-actions menu, the same copy Study uses. */
@Composable
private fun DemoMenuItem(
    targets: DemoTargets,
    @StringRes textRes: Int,
    target: String?,
    modifier: Modifier = Modifier
) {
    val rowModifier = if (target == null) {
        modifier.fillMaxWidth()
    } else {
        modifier.fillMaxWidth().demoTarget(targets, target)
    }
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodyMedium,
        modifier = rowModifier.padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

/** One row of the hidden-cards list: text, status mark, restore, delete. */
@Composable
private fun DemoHiddenRow(
    targets: DemoTargets,
    card: DemoHiddenCard,
    modifier: Modifier = Modifier
) {
    val text = stringResource(card.textRes)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            // The real row allows three lines (SuspendedCardsDialog.kt:199).
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = if (card.suspended) Icons.Filled.VisibilityOff else Icons.Filled.Schedule,
            contentDescription = stringResource(
                if (card.suspended) R.string.suspend_status_suspended else R.string.suspend_status_buried,
                text
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, end = 8.dp).size(18.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(
                        if (card.restoreTarget != null) Modifier.demoTarget(targets, card.restoreTarget)
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.suspend_dialog_unsuspend, text),
                    modifier = Modifier.size(24.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .then(
                        if (card.deleteTarget != null) Modifier.demoTarget(targets, card.deleteTarget)
                        else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.suspend_row_delete, text),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
