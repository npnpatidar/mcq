package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The guessing toggle the script turns on before answering. */
private const val TARGET_TOGGLE = "guess-toggle"

/** The two correct options the script picks (q-sci-1: B and C). */
private const val TARGET_OPT_B = "opt-b"
private const val TARGET_OPT_C = "opt-c"

/** The Check button that reveals the answer. */
private const val TARGET_CHECK = "check"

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
            finger.hide()
        },
        script = {
            // Reset to the unanswered card, guessing off.
            guessOn = false
            selected = emptySet()
            revealed = false
            finger.hide()
            delay(700)
            // 1. Turn Guessing on before answering.
            finger.show(targets.center(TARGET_TOGGLE) + Offset(-120f, 80f))
            finger.moveTo(targets.center(TARGET_TOGGLE))
            finger.tap()
            guessOn = true
            delay(900)
            // 2. Pick the two correct options.
            finger.moveTo(targets.center(TARGET_OPT_B))
            finger.tap()
            selected = setOf("b")
            delay(500)
            finger.moveTo(targets.center(TARGET_OPT_C))
            finger.tap()
            selected = setOf("b", "c")
            delay(700)
            // 3. Check: right answer, but marked Again because it was a guess.
            finger.moveTo(targets.center(TARGET_CHECK))
            finger.tap()
            revealed = true
            delay(3200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.demo_guessing_question),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            options.forEach { option ->
                val isSelected = option.id in selected
                val isCorrect = option.id in correct
                val container = when {
                    revealed && isCorrect -> MaterialTheme.colorScheme.primaryContainer
                    revealed && isSelected -> MaterialTheme.colorScheme.errorContainer
                    isSelected -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val border = when {
                    revealed && isCorrect -> MaterialTheme.colorScheme.primary
                    revealed && isSelected -> MaterialTheme.colorScheme.error
                    isSelected -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                val optionModifier = if (option.target != null) {
                    Modifier.fillMaxWidth().demoTarget(targets, option.target)
                } else {
                    Modifier.fillMaxWidth()
                }
                Surface(
                    modifier = optionModifier,
                    shape = MaterialTheme.shapes.small,
                    color = container,
                    border = BorderStroke(1.dp, border)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(option.textRes),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!revealed) {
                // Pre-reveal toggle, same shape as Study: icon + label + sublabel + switch.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Casino,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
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
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = guessOn,
                        onCheckedChange = {},
                        modifier = Modifier.demoTarget(targets, TARGET_TOGGLE)
                    )
                }
                Button(
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_CHECK)
                ) {
                    Text(stringResource(R.string.check))
                }
            } else {
                // The result: a right guess is marked Again so it comes back sooner.
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "✓ " + stringResource(R.string.correct),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.guessed_right_marked_again),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.demo_guessing_next_in_sample),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
