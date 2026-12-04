package com.mcqapp.ui.settings.whatsnew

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Start button on the test setup sheet. */
private const val TARGET_START = "test-setup-start"

/**
 * The test setup sheet, played as a scene a script loops through.
 *
 * From the Library the learner taps Test and a setup sheet opens: it shows the
 * test type, the question count, and options such as the time limit. The
 * learner reviews the setup and taps Start to begin. This pass shows that real
 * flow with a sample paper: the sheet is visible with type, count, and options,
 * then the finger taps Start.
 *
 * The final frame leaves the setup sheet visible, so a parked stage still shows
 * the feature's end state.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun TestSetupDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the setup sheet stays visible, so a parked
            // stage shows the end state of the feature.
            finger.hide()
        },
        script = {
            // Reset so every loop starts with the sheet ready and the finger away.
            finger.hide()
            delay(700)
            // 1. Move to Start and tap it. The final frame keeps the sheet visible.
            finger.show(targets.center(TARGET_START) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_START))
            finger.tap()
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        SetupSheetCard(
            targets = targets,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(10.dp)
        )
        finger.Draw()
    }
}

/** A compact stand-in for the real test setup bottom sheet. */
@Composable
private fun SetupSheetCard(targets: DemoTargets, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                stringResource(R.string.test_setup_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                stringResource(R.string.demo_test_setup_paper_name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            // --- type ---
            Text(
                stringResource(R.string.test_setup_type),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = true,
                    onClick = {},
                    label = { Text(stringResource(R.string.test_setup_type_random)) }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.test_setup_type_mistakes)) }
                )
                FilterChip(
                    selected = false,
                    onClick = {},
                    label = { Text(stringResource(R.string.test_setup_type_weakest)) }
                )
            }
            Text(
                stringResource(R.string.test_setup_type_random_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))

            // --- count / length ---
            Text(
                stringResource(R.string.test_setup_length),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                pluralStringResource(R.plurals.test_setup_count_label, 20, 20),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = true, onClick = {}, label = { Text("20") })
                FilterChip(selected = false, onClick = {}, label = { Text("50") })
            }

            Spacer(Modifier.height(12.dp))

            // --- options (time) ---
            Text(
                stringResource(R.string.test_setup_time),
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = "20",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.test_setup_minutes)) },
                singleLine = true,
                modifier = Modifier.width(140.dp)
            )
            Text(
                stringResource(R.string.test_setup_suggested, 20),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_START)
            ) {
                Text(stringResource(R.string.test_setup_start, 20, 20))
            }
        }
    }
}
