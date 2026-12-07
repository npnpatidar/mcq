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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Backup & data section header (where Backup/Restore lives). */
private const val TARGET_BACKUP_SECTION = "backup-section"

/** The Backup (full zip) action in the Backup & data section. */
private const val TARGET_BACKUP = "backup"

/** The Restore backup action in the Backup & data section. */
private const val TARGET_RESTORE = "restore"

/**
 * The backup-and-restore feature, played as a scene a script loops through.
 *
 * Restoring a backup replaces the whole library and settings, so the real app
 * opens a confirmation before doing anything destructive. The confirmation shows
 * what is in the chosen backup and what is in the current library, warns that
 * settings are applied only after the library replacement commits, and offers a
 * "Back up current library first" action.
 *
 * The scene starts on the main Settings screen so the learner sees where
 * Backup/Restore lives (the Backup & data section), opens that section to show
 * the backup/restore options, then taps Restore backup and the confirmation
 * dialog appears with the counts and the back-up-first guardrail. Backup (zip)
 * itself opens the system file picker, which no scene shows, so the finger
 * does not tap it. No backup or restore is performed.
 *
 * The scene uses the same strings the real settings and backup/restore UI uses,
 * drawn with the app's theme tokens so it reads in light and dark, at every
 * text size and in both languages. The stage it sits in clears the semantics and
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun BackupRestoreDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var sectionExpanded by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    // The backup's manifest preview, read when the confirmation opens. Until it
    // is read the real dialog shows "Measuring…" and Replace everything stays
    // disabled.
    var previewReady by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the Backup & data section is open and the
            // restore confirmation is showing the guardrails, with the
            // manifest read and the confirm action enabled.
            sectionExpanded = true
            dialogOpen = true
            previewReady = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Settings screen.
            sectionExpanded = false
            dialogOpen = false
            previewReady = false
            finger.hide()
            delay(700)
            // 1. On Settings: point to where Backup/Restore lives, then open it.
            finger.show(targets.center(TARGET_BACKUP_SECTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BACKUP_SECTION))
            finger.tap()
            sectionExpanded = true
            delay(900)
            // 2. The Backup & data options are visible. Backup (zip) opens the
            // system file picker, which this scene never shows, so the finger
            // does not tap it.
            delay(600)
            // 3. Tap Restore backup to open the confirmation.
            finger.moveTo(targets.center(TARGET_RESTORE))
            finger.tap()
            // 4. The confirmation opens while the manifest is still being
            // read, so the confirm action stays disabled.
            dialogOpen = true
            delay(900)
            // 5. The manifest is read: the counts appear, and Replace
            // everything becomes available beside the back-up-first guardrail.
            previewReady = true
            delay(2400)
            // Final frame holds the guardrail dialog. No backup or restore is performed.
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The main Settings screen (a compact stand-in for the real screen).
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
        ) {
            // Top app bar: back + "Settings", like the real Settings screen.
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // A collapsed section above, for genuine Settings context.
                SettingsSectionHeader(
                    titleRes = R.string.settings_section_appearance,
                    expanded = false
                )

                // The Backup & data section: where Backup/Restore lives.
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    // The real collapsible section: a 16dp card with a 4dp
                    // header row.
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_BACKUP_SECTION)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (sectionExpanded) {
                                    Icons.Default.KeyboardArrowDown
                                } else {
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_section_backup_data),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        if (sectionExpanded) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.data),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            BackupActionButton(
                                label = stringResource(R.string.backup_full),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .demoTarget(targets, TARGET_BACKUP)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.backup_full_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(8.dp))
                            BackupActionButton(
                                label = stringResource(R.string.share_backup),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            BackupActionButton(
                                label = stringResource(R.string.restore_backup),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .demoTarget(targets, TARGET_RESTORE)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.restore_backup_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Every section stays on screen, exactly as the real Settings
                // screen lists them, including the section that is open.
                SettingsSectionHeader(
                    titleRes = R.string.whats_new_settings_label,
                    expanded = false
                )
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
                        text = stringResource(R.string.restore_backup),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.restore_backup_confirm),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    if (!previewReady) {
                        // What the real dialog shows while the backup's
                        // manifest is still being read.
                        Text(
                            text = stringResource(R.string.measuring),
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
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
                    }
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
                        TextButton(
                            onClick = {},
                            enabled = previewReady
                        ) {
                            Text(stringResource(R.string.restore_replace_everything))
                        }
                    }
                }
            }
        }

        finger.Draw()
    }
}

/** A collapsed/expanded Settings section header, drawn like the real one. */
@Composable
private fun SettingsSectionHeader(
    @StringRes titleRes: Int,
    expanded: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
            Icon(
                imageVector = if (expanded) {
                    Icons.Default.KeyboardArrowDown
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall
            )
            }
        }
    }
}

/** A filled action button, drawn like the real Backup & data buttons. */
@Composable
private fun BackupActionButton(label: String, modifier: Modifier = Modifier) {
    Button(
        onClick = {},
        modifier = modifier
    ) {
        Text(label)
    }
}
