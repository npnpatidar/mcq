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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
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
    // The options the learner has picked, and whether Check has been tapped.
    var selected by remember { mutableStateOf(setOf<String>()) }
    var checked by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the answer checked on the real study screen,
            // so a parked stage shows the verdict and the "Next in ..." line the
            // learner sees after Check.
            selected = setOf("B", "C")
            checked = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run. The opening pause lets the full study screen
            // read before anything moves.
            selected = emptySet()
            checked = false
            finger.hide()
            delay(1100)
            // 1. Pick option B.
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 180f))
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selected = setOf("B")
            delay(900)
            // 2. Pick option C as well (this question needs both).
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
            // 4. Move on to the next card.
            finger.moveTo(targets.center(TARGET_ACTION))
            delay(200)
            finger.tap()
            // The loop resets at the top of the next pass; the tap shows the
            // intent to move on, just like Next does in Study.
            delay(500)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudyTopBar()
            SessionStatsRow()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                QuestionCard(selected = selected, targets = targets)
                Spacer(Modifier.height(10.dp))
                if (checked) {
                    ResultCard()
                }
                Spacer(Modifier.weight(1f))
                ActionArea(
                    checked = checked,
                    hasSelection = selected.isNotEmpty(),
                    targets = targets
                )
            }
        }
        finger.Draw()
    }
}

/** The study top bar: back, paper title + scope, card actions, bookmark, Done. */
@Composable
private fun StudyTopBar(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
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
                Text(
                    text = stringResource(R.string.demo_study_check_scope),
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
private fun SessionStatsRow(modifier: Modifier = Modifier) {
    val sessionMinutes = 0
    Row(
        modifier = modifier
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
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "0s",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.r2_study_pause),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** The question card with the multi-correct prompt and the four options. */
@Composable
private fun QuestionCard(
    selected: Set<String>,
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
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.multiple_correct_select_all_that_apply),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DEMO_OPTIONS.forEach { option ->
                    OptionRow(
                        key = option.key,
                        text = stringResource(option.textRes),
                        selected = option.key in selected,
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

/** One option row. Selected options are highlighted; the row itself is not clickable. */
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

/** The verdict and "Next in ..." line the learner sees after tapping Check. */
@Composable
private fun ResultCard(modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "\u2713 " + stringResource(R.string.correct),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.demo_study_check_next_in_sample),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
