package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.Study
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The guessing toggle the script turns on before answering. */
private const val TARGET_TOGGLE = "guess-toggle"

/** The two correct options the script picks (q-sci-1: B and C). */
private const val TARGET_OPT_B = "opt-b"
private const val TARGET_OPT_C = "opt-c"

/** The Check button that reveals the answer. */
private const val TARGET_CHECK = "check"

/** The Next button shown after the answer is checked. */
private const val TARGET_NEXT = "next"

private data class GuessOption(
    val id: String,
    val label: String,
    val textRes: Int,
    val target: String?
)

/**
 * The "I'm guessing" feature, played as a scene. In simplified MCQ study a
 * learner can turn on Guessing before revealing the answer; if they then pick
 * the right answer and Check, the app counts it as a right guess but marks it
 * Again so it comes back sooner — not as a clean correct. The toggle is
 * pre-reveal only, which is why it disappears once the answer is shown.
 *
 * The scene uses the real q-sci-1 sample (states of matter, correct = B and C)
 * and the real study strings for the toggle, Check and the guessed-right
 * result. Drawn with the app's own theme tokens so it reads in light and dark,
 * at every text size and in both languages. The stage carries the written
 * description instead, because an animation cannot be read.
 */
@Composable
internal fun GuessingDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var guessOn by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var revealed by remember { mutableStateOf(false) }
    // How many cards the sitting has reviewed so far; Next writes the review
    // and pulls the next card, so the tally grows on that tap.
    var reviewed by remember { mutableIntStateOf(0) }

    val options = listOf(
        GuessOption("a", "A", R.string.demo_guessing_opt_a, null),
        GuessOption("b", "B", R.string.demo_guessing_opt_b, TARGET_OPT_B),
        GuessOption("c", "C", R.string.demo_guessing_opt_c, TARGET_OPT_C),
        GuessOption("d", "D", R.string.demo_guessing_opt_d, null)
    )
    val correct = setOf("b", "c")

    DemoLoop(
        active = active,
        finalFrame = {
            guessOn = true
            selected = correct
            revealed = true
            reviewed = 0
            finger.hide()
        },
        script = {
            // Reset to the unanswered main Study screen, guessing off.
            guessOn = false
            selected = emptySet()
            revealed = false
            reviewed = 0
            finger.hide()
            delay(900)
            // 1. Turn Guessing on before answering.
            finger.show(targets.center(TARGET_TOGGLE) + Offset(-120f, 100f))
            finger.moveTo(targets.center(TARGET_TOGGLE))
            finger.tap()
            guessOn = true
            delay(900)
            // 2. Pick the first correct option.
            finger.moveTo(targets.center(TARGET_OPT_B))
            finger.tap()
            selected = setOf("b")
            delay(650)
            // 3. Pick the second correct option (this question needs both).
            finger.moveTo(targets.center(TARGET_OPT_C))
            finger.tap()
            selected = setOf("b", "c")
            delay(900)
            // 4. Check: right answer, but marked Again because it was a guess.
            finger.moveTo(targets.center(TARGET_CHECK))
            finger.tap()
            revealed = true
            delay(1800)
            // 5. Move on to the next card. The real Next writes the review
            // and pulls the next card (StudyViewModel.next()), so the scene
            // answers the tap with the same state change: the result card
            // clears, the guess flag resets, the footer returns to the
            // pre-reveal Guess + Check state, and the reviewed tally grows
            // by one.
            finger.moveTo(targets.center(TARGET_NEXT))
            finger.tap()
            selected = emptySet()
            guessOn = false
            revealed = false
            reviewed = 1
            delay(1600)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudyHeaderChrome(reviewed = reviewed)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuestionCardDemo(
                    options = options,
                    correct = correct,
                    selected = selected,
                    revealed = revealed,
                    targets = targets
                )

                if (revealed) {
                    // The result: a right guess is marked Again so it comes back sooner.
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "✓ " + stringResource(R.string.correct),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.guessed_right_marked_again),
                                style = MaterialTheme.typography.bodySmall
                            )
                            // Again brings the card back in minutes, so the next-in
                            // line uses the real resource with a minutes-scale
                            // interval, exactly like StudyScreen.kt:983-994.
                            Text(
                                text = stringResource(
                                    R.string.study_next_in,
                                    stringResource(R.string.demo_guessing_next_in_sample)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    if (!revealed) {
                        // Pre-reveal toggle, same shape as Study: icon + label + sublabel + switch.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // The real footer icon draws at the default 24 dp
                            // (StudyScreen.kt:885-890).
                            Icon(
                                Icons.Filled.Casino,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.guessing),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.guessing_this_is_a_guess),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = guessOn,
                                onCheckedChange = {},
                                modifier = Modifier.demoTarget(targets, TARGET_TOGGLE)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_CHECK)
                        ) {
                            Text(stringResource(R.string.check))
                        }
                    } else {
                        // Post-check actions, same shape as the real simplified footer.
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
                                    .demoTarget(targets, TARGET_NEXT)
                            ) {
                                Text(stringResource(R.string.next))
                            }
                        }
                    }
                }
            }
        }
        finger.Draw()
    }
}

/** The main Study top bar + stats row, drawn to match the real screen. */
@Composable
private fun StudyHeaderChrome(reviewed: Int, modifier: Modifier = Modifier) {
    // The band comes from the real rule on the shown reading: 8 s is past the
    // 6 s Easy cut and under the 60 s Hard cut, so it is the Good band — never
    // the Easy band this scene used to claim.
    val clockColors = clockBandColors()
    val dwellBand = Study.dwellBand(8L, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = stringResource(R.string.demo_guessing_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = null,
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
                    Text(stringResource(R.string.done_for_now))
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .padding(bottom = 4.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, reviewed),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 20.dp)
                            .wrapContentHeight(Alignment.CenterVertically)
                    )
                    Text(
                        text = pluralStringResource(R.plurals.session_elapsed_minutes, 0, 0),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
                            tint = clockColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = Dwell.format(8L),
                            color = clockColor,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.r2_study_clock_state,
                            stringResource(R.string.r2_study_pause),
                            bandLabel
                        ),
                        color = clockColor,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** The question card with selectable option rows, drawn like the real Study card. */
@Composable
private fun QuestionCardDemo(
    options: List<GuessOption>,
    correct: Set<String>,
    selected: Set<String>,
    revealed: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.demo_guessing_question),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))

            options.forEach { option ->
                val isSelected = option.id in selected
                val isCorrect = option.id in correct
                val container = when {
                    revealed && isCorrect -> MaterialTheme.colorScheme.primaryContainer
                    revealed && isSelected -> MaterialTheme.colorScheme.errorContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val mark = when {
                    revealed && isCorrect -> "✓"
                    revealed && isSelected -> "✗"
                    isSelected -> "▣"
                    else -> "▢"
                }
                val markColor = when {
                    revealed && isCorrect -> MaterialTheme.colorScheme.primary
                    revealed && isSelected -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val rowModifier = if (option.target != null) {
                    Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, option.target)
                } else {
                    Modifier.fillMaxWidth()
                }
                Row(
                    modifier = rowModifier
                        .padding(top = 6.dp)
                        .heightIn(min = 44.dp)
                        .background(container, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = mark,
                        style = MaterialTheme.typography.bodyLarge,
                        color = markColor,
                        modifier = Modifier.width(28.dp)
                    )
                    Text(
                        text = stringResource(option.textRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
