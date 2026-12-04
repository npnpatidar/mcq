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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

private data class DemoOption(
    val key: String,
    @StringRes val textRes: Int,
    val target: String? = null
)

/**
 * The four options of the sample multi-correct question (q-sci-1,
 * states-of-matter). B and C are the correct pair; the script taps them.
 */
private val DEMO_OPTIONS = listOf(
    DemoOption("A", R.string.demo_study_check_option_a),
    DemoOption("B", R.string.demo_study_check_option_b, TARGET_OPTION_B),
    DemoOption("C", R.string.demo_study_check_option_c, TARGET_OPTION_C),
    DemoOption("D", R.string.demo_study_check_option_d)
)

/**
 * The simplified Answer + Check flow, played as a scene a script loops through.
 *
 * In simplified study mode the learner picks an option, taps Check, sees a
 * verdict with when the card comes back, then taps Next. There is no 4-grade
 * row and no "Show answer" step. This scene shows that real flow on a
 * multi-correct question: the learner selects the two correct options, taps
 * Check, sees "Correct" and the "Next in ..." line, then moves on with Next.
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
            // The explanatory frame: the answer checked, so a parked stage shows
            // the verdict and the "Next in ..." line the learner sees after Check.
            selected = setOf("B", "C")
            checked = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            selected = emptySet()
            checked = false
            finger.hide()
            delay(700)
            // 1. Pick option B.
            finger.show(targets.center(TARGET_OPTION_B) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_OPTION_B))
            finger.tap()
            selected = setOf("B")
            delay(700)
            // 2. Pick option C as well (this question needs both).
            finger.moveTo(targets.center(TARGET_OPTION_C))
            finger.tap()
            selected = setOf("B", "C")
            delay(800)
            // 3. Check the answer.
            finger.moveTo(targets.center(TARGET_ACTION))
            finger.tap()
            checked = true
            delay(2200)
            // 4. Move on to the next card.
            finger.moveTo(targets.center(TARGET_ACTION))
            finger.tap()
            // The loop resets at the top of the next pass; the tap shows the
            // intent to move on, just like Next does in Study.
            delay(400)
            finger.hide()
            delay(300)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        stringResource(R.string.demo_study_check_question),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.multiple_correct_select_all_that_apply),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

            Spacer(Modifier.height(10.dp))

            if (!checked) {
                Button(
                    onClick = {},
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_ACTION)
                ) {
                    Text(stringResource(R.string.check))
                }
            } else {
                ResultCard()
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {},
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_ACTION)
                ) {
                    Text(stringResource(R.string.next))
                }
            }
        }
        finger.Draw()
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = "$key.",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The verdict and "Next in ..." line the learner sees after tapping Check. */
@Composable
private fun ResultCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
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
