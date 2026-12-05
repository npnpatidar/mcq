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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Restore backup action in the Backup & restore area. */
private const val TARGET_RESTORE = "restore"

/**
 * The backup-and-restore feature, played as a scene a script loops through.
 *
 * Restoring a backup replaces the whole library and settings, so the real app
 * opens a confirmation before doing anything destructive. The confirmation shows
 * what is in the chosen backup and what is in the current library, warns that
 * settings are applied only after the library replacement commits, and offers a
 * "Back up current library first" action. This scene shows that guardrail: the
 * learner taps Restore backup and the confirmation dialog appears with the
 * counts and the back-up-first option. No restore is performed.
 *
 * The scene uses the same strings the real backup/restore UI uses, drawn with
 * the app's theme tokens so it reads in light and dark, at every text size and
 * in both languages. The stage it sits in clears the semantics and carries the
 * written description instead, because an animation cannot be read.
 */
@Composable
internal fun BackupRestoreDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var dialogOpen by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the confirmation is open with the guardrails visible.
            dialogOpen = true
            finger.hide()
        },
        script = {
            dialogOpen = false
            finger.hide()
            delay(700)
            // 1. The Backup & restore area is visible; tap Restore backup.
            finger.show(targets.center(TARGET_RESTORE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_RESTORE))
            finger.tap()
            // 2. The confirmation opens, showing counts and the back-up-first guardrail.
            dialogOpen = true
            delay(2200)
            // Final frame holds the guardrail dialog. No destructive action is performed.
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The Backup & restore area (a compact stand-in for the real section).
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Text(
                text = stringResource(R.string.data),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = stringResource(R.string.backup_full),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_RESTORE),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = stringResource(R.string.restore_backup),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.restore_backup_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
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
                        text = stringResource(R.string.restore_backup),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.restore_backup_confirm),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.data_honesty_restore_file,
                            stringResource(R.string.demo_backup_restore_sample_file)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = stringResource(
                            R.string.data_honesty_restore_manifest,
                            stringResource(R.string.demo_backup_restore_sample_date),
                            12,
                            240,
                            180
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = stringResource(
                            R.string.data_honesty_restore_current,
                            8,
                            150,
                            96
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.data_honesty_restore_settings_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    // Guardrail: back up the current library before replacing it.
                    TextButton(
                        onClick = {},
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Text(stringResource(R.string.data_honesty_restore_backup_first))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = {}) {
                            Text(stringResource(R.string.restore_replace_everything))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}
