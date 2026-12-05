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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Restore defaults" action in the FSRS area. */
private const val TARGET_RESTORE_DEFAULTS = "restore-defaults"

/**
 * The FSRS reset guardrail, played as a scene a script loops through.
 *
 * Restoring the default FSRS weights discards the weights fitted to the learner's
 * own review history, so the real Settings screen asks for confirmation before
 * doing it. This scene shows the FSRS settings area, taps Restore defaults, and
 * brings up the confirmation dialog with the warning visible. No reset is
 * performed; the final frame holds the guardrail dialog so the warning stays
 * readable at rest.
 *
 * The scene uses the same strings the real Settings screen uses. The stage it
 * sits in clears the semantics and carries the written description instead,
 * because an animation cannot be read. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun FsrsResetGuardDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the confirmation is open with the guardrail visible.
            dialogOpen = true
            finger.hide()
        },
        script = {
            dialogOpen = false
            finger.hide()
            delay(700)
            // 1. The FSRS area is visible; tap Restore defaults.
            finger.show(targets.center(TARGET_RESTORE_DEFAULTS) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_RESTORE_DEFAULTS))
            finger.tap()
            // 2. The confirmation opens, warning that fitted weights are discarded.
            dialogOpen = true
            delay(2200)
            // Final frame holds the guardrail dialog. No destructive action is performed.
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The Study / FSRS settings area (a compact stand-in for the real section).
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Text(
                text = stringResource(R.string.settings_section_study),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.optimize_fsrs_parameters),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(
                    R.string.optimize_fsrs_done,
                    120,
                    45,
                    "0.3200",
                    "0.2800"
                ),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_RESTORE_DEFAULTS)
                ) {
                    Text(stringResource(R.string.restore_defaults))
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.ok))
                }
            }
        }

        if (dialogOpen) {
            // Scrim behind the confirmation, so it reads as a dialog like the real one.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            )
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.restore_defaults),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.restore_fsrs_defaults_confirm),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.restore_defaults))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}
