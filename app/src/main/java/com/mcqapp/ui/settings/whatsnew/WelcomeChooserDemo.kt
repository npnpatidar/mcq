package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Try the sample" option the script highlights. */
private const val TARGET_SAMPLE = "welcome-sample"

/**
 * The first-run welcome chooser, played as a scene a script loops through.
 *
 * On a genuine first run the library shows a chooser with three ways to begin:
 * try the bundled sample, create a paper, or import a bank. This pass shows that
 * chooser and moves the finger to "Try the sample", the option that loads the
 * sample and opens its first Study card.
 *
 * The final frame leaves the chooser on screen with the sample option
 * highlighted, so a parked stage still shows the three choices and where to tap
 * to start with the sample.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun WelcomeChooserDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // Which option is highlighted; only "Try the sample" is highlighted by the
    // script, matching the single option the finger points at.
    var sampleHighlighted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the chooser stays visible with the sample
            // option highlighted, so a parked stage shows the three choices.
            sampleHighlighted = true
            finger.hide()
        },
        script = {
            // Reset so every loop starts before the highlight.
            sampleHighlighted = false
            finger.hide()
            delay(700)
            // 1. Move to "Try the sample" and tap it to highlight the choice.
            finger.show(targets.center(TARGET_SAMPLE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SAMPLE))
            finger.tap()
            sampleHighlighted = true
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(
        modifier = modifier.fillMaxSize().demoRoot(targets),
        contentAlignment = Alignment.Center
    ) {
        WelcomeChooserCard(
            sampleHighlighted = sampleHighlighted,
            targets = targets,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )

        finger.Draw()
    }
}

/** The chooser dialog, modelled on the real first-run AlertDialog. */
@Composable
private fun WelcomeChooserCard(
    sampleHighlighted: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                stringResource(R.string.of_welcome_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.of_welcome_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // The three options, in the same order as the real chooser: the
            // sample is the primary action, then create, then import.
            val sampleBorder = if (sampleHighlighted) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                null
            }
            TextButton(
                onClick = {},
                border = sampleBorder,
                colors = if (sampleHighlighted) {
                    ButtonDefaults.textButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    ButtonDefaults.textButtonColors()
                },
                modifier = Modifier
                    .align(Alignment.End)
                    .demoTarget(targets, TARGET_SAMPLE)
            ) {
                Text(stringResource(R.string.of_welcome_sample))
            }

            TextButton(
                onClick = {},
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.of_welcome_create))
            }

            TextButton(
                onClick = {},
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.of_welcome_import))
            }
        }
    }
}
