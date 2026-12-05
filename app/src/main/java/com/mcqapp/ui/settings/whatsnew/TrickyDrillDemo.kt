package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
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
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The Check / Next button: the same place, like the real footer. */
private const val TARGET_ACTION = "action"

/** The option the script taps to answer this question. */
private const val TARGET_OPTION_B = "option-b"

private data class TrickyDrillOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

/**
 * The four options of the sample question (q-math-3, average speed). B is the
 * correct answer; the script taps it.
 */
private val DEMO_OPTIONS = listOf(
    TrickyDrillOption("A", R.string.demo_tricky_drill_option_a),
    TrickyDrillOption("B", R.string.demo_tricky_drill_option_b, TARGET_OPTION_B),
    TrickyDrillOption("C", R.string.demo_tricky_drill_option_c),
    TrickyDrillOption("D", R.string.demo_tricky_drill_option_d)
)

/**
 * The tricky-cards drill (leeches only) of Study, played as a small scene.
 *
 * A leeches-only drill shows only the tricky cards for one pass, then a
 * summary. The scene opens on the main Study screen in that drill context: a
 * full top bar, the session stats and question clock, and a tricky card marked
 * with the real leech indicators. The learner answers the card, sees the
 * verdict and the "Now flagged as tricky" notice, moves on with Next, and the
 * one-pass drill ends on the session summary with the real one-pass note.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light
 * and dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun TrickyDrillDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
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
            finger.hide()
        },
        script = {
            // One pass through the drill. The state resets at the top so a
            // restart is identical to the first run.
            selectedKey = null
            checked = false
            showSummary = false
            finger.hide()
            // Hold on the main Study screen so the tricky-drill context reads.
            delay(1100)
            // 1. Pick the answer on this tricky card.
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
            // Hold so the verdict and the "Now flagged as tricky" notice can be read.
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
            TrickyDrillSummary(Modifier.fillMaxSize())
        } else {
            TrickyDrillStudyScreen(
                selectedKey = selectedKey,
                checked = checked,
                targets = targets,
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
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        TrickyDrillTopBar()
        SessionStatsRow()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (checked) {
                LeechNoticeBlock()
            }
            QuestionCard(
                selectedKey = selectedKey,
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
                hasSelection = selectedKey != null,
                targets = targets
            )
        }
    }
}

/** The study top bar: back, paper title + tricky scope, card actions, bookmark, Done. */
@Composable
private fun TrickyDrillTopBar() {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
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
                // The drill scope: this sitting is the tricky-cards drill.
                Text(
                    text = stringResource(R.string.test_setup_type_tricky),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
    }
}

/** Session tally on the left and the question clock on the right, like Study. */
@Composable
private fun SessionStatsRow() {
    val clockColors = clockBandColors()
    val clockColor = clockColors.easy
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
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Timer,
                    contentDescription = stringResource(R.string.question_clock),
                    modifier = Modifier.size(18.dp),
                    tint = clockColor
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "18s",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = clockColor
                )
            }
            Text(
                text = stringResource(
                    R.string.r2_study_clock_state,
                    stringResource(R.string.r2_study_pause),
                    stringResource(R.string.r2_study_band_easy)
                ),
                style = MaterialTheme.typography.labelSmall,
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
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DEMO_OPTIONS.forEach { option ->
                    OptionRow(
                        key = option.key,
                        text = stringResource(option.textRes),
                        selected = option.key == selectedKey,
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

/** The one-shot "Now flagged as tricky" notice shown above the card. */
@Composable
private fun LeechNoticeBlock() {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.study_polish_leech_notice),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

/** One option row. A selected option is highlighted; the row itself is not clickable. */
@Composable
private fun OptionRow(
    key: String,
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val border = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = container,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "$key.",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

/** The footer action: Check before grading, Next after. Same place, like Study. */
@Composable
private fun ActionArea(
    checked: Boolean,
    hasSelection: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    if (!checked) {
        Button(
            onClick = {},
            enabled = hasSelection,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .demoTarget(targets, TARGET_ACTION)
        ) {
            Text(stringResource(R.string.check))
        }
    } else {
        Button(
            onClick = {},
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .demoTarget(targets, TARGET_ACTION)
        ) {
            Text(stringResource(R.string.next))
        }
    }
}

/** The verdict and "Next in ..." line the learner sees after tapping Check. */
@Composable
private fun ResultCard(modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "\u2713 " + stringResource(R.string.r2_study_verdict_correct),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    R.string.study_next_in,
                    stringResource(R.string.demo_tricky_drill_interval)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The end of the one-pass drill: a short summary with the one-pass note. */
@Composable
private fun TrickyDrillSummary(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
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
    }
}
