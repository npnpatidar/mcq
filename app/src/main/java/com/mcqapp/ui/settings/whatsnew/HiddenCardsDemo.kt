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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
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

/** One option row shown on the question card. */
private data class HiddenCardsOption(val key: String, @StringRes val textRes: Int)

/** The question on screen: its stem and the options the Study card shows. */
private data class HiddenCardsQuestion(
    @StringRes val textRes: Int,
    val options: List<HiddenCardsOption>
)

private val QUESTION_OPTIONS = listOf(
    HiddenCardsOption("A", R.string.demo_hidden_cards_option_a),
    HiddenCardsOption("B", R.string.demo_hidden_cards_option_b),
    HiddenCardsOption("C", R.string.demo_hidden_cards_option_c),
    HiddenCardsOption("D", R.string.demo_hidden_cards_option_d)
)

private val VESSELS_OPTIONS = listOf(
    HiddenCardsOption("A", R.string.demo_hidden_cards_vessels_a),
    HiddenCardsOption("B", R.string.demo_hidden_cards_vessels_b),
    HiddenCardsOption("C", R.string.demo_hidden_cards_vessels_c),
    HiddenCardsOption("D", R.string.demo_hidden_cards_vessels_d)
)

private val DEMO_QUESTION = HiddenCardsQuestion(R.string.demo_hidden_cards_card_question, QUESTION_OPTIONS)
private val DEMO_VESSELS = HiddenCardsQuestion(R.string.demo_hidden_cards_card_vessels, VESSELS_OPTIONS)

/**
 * The hidden-cards feature, played as a scene that follows the real Study
 * flow. It starts on the main Study screen (paper title, stats, question
 * card, actions), opens the header overflow, suspends the card on screen so
 * the session moves to the next card, then opens Hidden cards to show the
 * list where a hidden card can be restored or deleted (delete asks first).
 *
 * Everything is drawn from the app's own composables and theme tokens. The
 * finger is theatre and never dispatches a touch; the script drives state.
 */
@Composable
internal fun HiddenCardsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }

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
            finger.hide()
        },
        script = {
            resetToStart()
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
            // count drops, just like the real Unsuspend action.
            finger.moveTo(targets.center(TARGET_RESTORE_QUESTION))
            finger.tap()
            questionRowVisible = false
            hiddenCount = 1
            delay(1500)

            // 6. Tap delete on the buried flashcard. The real app asks first,
            // so the confirmation dialog appears.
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
                            Text(
                                text = stringResource(R.string.demo_hidden_cards_scope_whole_paper),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                        Column(horizontalAlignment = Alignment.End) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "0:00",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = stringResource(R.string.r2_study_pause),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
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
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(onScreen.textRes),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(12.dp))
                    onScreen.options.forEach { option ->
                        DemoOptionRow(option)
                        Spacer(Modifier.height(8.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {},
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.check))
                    }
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
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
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
                        val shortName = if (name.length > 60) name.take(60) + "…" else name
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

/** One answer option row, drawn like the Study screen's option rows. */
@Composable
private fun DemoOptionRow(option: HiddenCardsOption, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = option.key + ".",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(option.textRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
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
            maxLines = 2,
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
