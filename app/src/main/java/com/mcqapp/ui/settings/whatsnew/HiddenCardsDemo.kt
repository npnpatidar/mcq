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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The overflow icon, the Study header's own: the card actions live in it. */
private const val TARGET_MENU = "card-actions"

/** The two card-actions menu rows the script taps. */
private const val TARGET_SUSPEND = "menu-suspend"
private const val TARGET_HIDDEN = "menu-hidden"

/** One card in the scene's hidden list: its text, and the state it is in. */
private data class DemoCard(@StringRes val textRes: Int, val suspended: Boolean)

/**
 * Both rows of the scene's hidden list, in the order Study's dialog lists
 * them: the question the pass opens with, which the script suspends, and the
 * flashcard that is already buried when the pass starts.
 */
private val DEMO_CARDS = listOf(
    DemoCard(R.string.demo_hidden_cards_card_question, suspended = true),
    DemoCard(R.string.demo_hidden_cards_card_flashcard, suspended = false)
)

/**
 * The scene's own list bound, the idea the real dialog's `LIST_MAX_HEIGHT`
 * carries: a list taller than the popup scrolls instead of growing it. The
 * stage is 240 dp, the scrim's padding takes 48 dp of that and the dialog
 * card's own padding 24 dp, which leaves 168 dp for the title and the list
 * together; the title takes about 40 dp, so the list caps at 120 dp — enough
 * for both rows at the default text size, and a large system font scrolls
 * rather than pushing the buried row's delete glyph out of the band.
 */
private val DEMO_LIST_MAX_HEIGHT = 120.dp

/**
 * The hidden-cards feature of release 0.0.82, played as a scene a script loops
 * through. The scene follows what a learner really does in Study: the card
 * actions sit in the session's overflow menu, not behind a gesture on the card,
 * so the finger opens that menu, chooses Suspend and then opens the hidden-
 * cards dialog. The real overflow also carries Study scope, which this scene
 * does not touch: it is a session-level choice, not part of the hiding story.
 *
 * What the scene shows is what Study does. A card action hides the card and the
 * session pulls the next one, so suspending the question the pass opens with
 * swaps it for the next card rather than greying the card where it lies; the
 * question never disappears on screen. The count under the paper name is the
 * size of the hidden list, so it is always as many as the dialog shows: the
 * buried flashcard makes it one while the question is still on screen, and it
 * becomes two once the question joins the buried card in the list. The card the
 * session pulled stays on screen and is never a row.
 *
 * The two list rows carry the same status marks, the same copy and the same
 * action gaps as [com.mcqapp.ui.study.SuspendedCardsDialog] draws them, but
 * drawn tighter for a 240 dp band — smaller paddings, `bodySmall` text capped at
 * two lines, plain touchless boxes for the actions and no Close button. The
 * delete action beside a buried row is what ships today; when the owner's
 * buried-row decision lands, this scene follows it.
 *
 * Everything is drawn from the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun HiddenCardsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The count is the size of the hidden list, exactly as Study's indicator
    // counts it: the buried card the scene opens with is already hidden, and
    // both rows of the list below are in that count. The reset starts from that
    // buried card, so the count and the rows can never disagree.
    var hiddenCount by remember { mutableIntStateOf(2) }
    var menuOpen by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(true) }
    // The card the session is showing: the question while nothing has been
    // hidden, the next card once the question is. Study pulls the next card
    // after a card action (`StudyViewModel.actOnCurrent` calls `pullCard()`),
    // so the card on screen changes instead of the card going dim.
    var onScreenRes by remember {
        mutableIntStateOf(R.string.demo_hidden_cards_card_question)
    }
    val cards = remember { DEMO_CARDS }

    DemoLoop(
        active = active,
        finalFrame = {
            hiddenCount = 2
            menuOpen = false
            dialogOpen = true
            onScreenRes = R.string.demo_hidden_cards_card_vessels
            finger.hide()
        },
        script = {
            // One pass. The state is reset at the top so a restart of the loop
            // is identical to its first run.
            //
            // The count is the hidden list's size, so the reset starts from the
            // card the scene opens with already buried — not from zero — and
            // the dialog the script ends on always has as many rows as the
            // count it shows.
            hiddenCount = 1
            menuOpen = false
            dialogOpen = false
            onScreenRes = R.string.demo_hidden_cards_card_question
            finger.hide()
            delay(700)
            // 1. The overflow in the Study header holds the card actions.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(900)
            // 2. Suspend the card on screen: the question joins the hidden
            // list, the count under the paper name rises to the two rows the
            // list will show, and the session pulls the next card — the one
            // that appears on screen.
            finger.moveTo(targets.center(TARGET_SUSPEND))
            finger.tap()
            menuOpen = false
            onScreenRes = R.string.demo_hidden_cards_card_vessels
            hiddenCount = 2
            delay(1600)
            // 3. The same menu opens the hidden-cards dialog.
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(800)
            finger.moveTo(targets.center(TARGET_HIDDEN))
            finger.tap()
            menuOpen = false
            dialogOpen = true
            delay(3600)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The session: its header strip first, the card on screen under it.
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The hidden-cards count sits under the paper title in Study, and it
                // counts the hidden list — so the already-buried card the scene
                // opens with shows up in it before this scene hides anything.
                if (hiddenCount > 0) {
                    Text(
                        stringResource(R.string.suspend_indicator_count, hiddenCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                // The overflow itself: a scene draws it rather than making it
                // clickable, because the finger is theatre and a tap here would
                // fight the script for the same state.
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .demoTarget(targets, TARGET_MENU),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.suspend_card_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    // The card fills the rest of the stage the way the real one
                    // fills the screen, so the scene reads as a session.
                    .weight(1f)
            ) {
                Text(
                    stringResource(onScreenRes),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        // The card-actions menu, drawn where the overflow opens it. A scene
        // draws it instead of opening a real popup: a popup is not clipped by
        // the stage and would spill over the page's own text.
        if (menuOpen) {
            Card(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 8.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    // Study scope leads the real menu, the way Study's own
                    // overflow orders it; the scene never opens it.
                    DemoMenuItem(targets, R.string.of_study_scope)
                    DemoMenuItem(targets, R.string.suspend_action_bury)
                    DemoMenuItem(targets, R.string.suspend_action_suspend, TARGET_SUSPEND)
                    DemoMenuItem(targets, R.string.suspend_action_open_list, TARGET_HIDDEN)
                }
            }
        }
        // The hidden-cards dialog, over the scrim it opens with.
        if (dialogOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                Card(modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    // Bounded and scrollable, the way the real dialog bounds
                    // its list: a large system font must not clip a row.
                    Column(
                        modifier = Modifier
                            .heightIn(max = DEMO_LIST_MAX_HEIGHT)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            stringResource(R.string.suspend_dialog_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        cards.forEach { card -> DemoHiddenRow(card) }
                    }
                }
            }
        }
        finger.Draw()
    }
}

/** One row of the card-actions menu, the same copy Study uses. */
@Composable
private fun DemoMenuItem(
    targets: DemoTargets,
    @StringRes textRes: Int,
    /** The scene target the finger taps; null for a row the script does not touch. */
    target: String? = null
) {
    val text = stringResource(textRes)
    // Only the rows the finger taps need a target, so a row the script never
    // touches cannot park the finger in the corner with a missing one.
    val rowModifier = if (target == null) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.fillMaxWidth().demoTarget(targets, target)
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        modifier = rowModifier.padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

/** One row of the hidden-cards list: the card, its status mark, and its actions. */
@Composable
private fun DemoHiddenRow(card: DemoCard) {
    val text = stringResource(card.textRes)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        // The status mark: suspended is an eye with a slash, buried keeps the
        // clock, exactly as the dialog draws them.
        Icon(
            imageVector = if (card.suspended) Icons.Filled.VisibilityOff else Icons.Filled.Schedule,
            contentDescription = stringResource(
                if (card.suspended) R.string.suspend_status_suspended
                else R.string.suspend_status_buried,
                text
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 2.dp, end = 8.dp)
                .size(18.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = stringResource(R.string.suspend_dialog_unsuspend, text),
                    modifier = Modifier.size(24.dp)
                )
            }
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.suspend_row_delete, text),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}