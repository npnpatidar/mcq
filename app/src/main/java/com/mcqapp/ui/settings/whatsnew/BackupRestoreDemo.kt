package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.StorageInfo
import com.mcqapp.ui.settings.SwitchSettingRow
import kotlinx.coroutines.delay

/** The Backup & data section header (where Backup/Restore lives). */
private const val TARGET_BACKUP_SECTION = "backup-section"

/** The automatic snapshot restore action in the Backup & data section. */
private const val TARGET_SNAPSHOT_RESTORE = "snapshot-restore"

/** The newest row in the snapshot restore picker. */
private const val TARGET_SNAPSHOT_ROW = "snapshot-row"

/** The Backup (full zip) action in the Manual backup file group. */
private const val TARGET_BACKUP = "backup"

/** The Restore backup action in the Manual backup file group. */
private const val TARGET_RESTORE = "restore"

/**
 * The backup-and-restore feature, played as a scene a script loops through.
 *
 * Settings → Backup & data is drawn in its real three groups (BackupDataSection.kt):
 * Automatic backup (chosen folder, last snapshot, Back up now, Change/Remove
 * folder, Restore from snapshot), Manual backup file (Backup (zip), Share
 * backup, Restore backup), and Export and share (Export all data, Share all
 * data, Export Logs), followed by the storage report and the PDF export
 * switches.
 *
 * Restoring a snapshot replaces the whole library and settings, so the real
 * app lists the folder's snapshots newest first, disables any row whose library
 * file is missing, and opens a confirmation showing the snapshot's contents
 * and the current library's counts before anything is replaced. The finger
 * scrolls to Restore from snapshot and taps it; the restore picker opens with
 * two sample rows (one restorable, one missing its library file); the finger
 * picks the newest row and the confirmation opens with the counts. The system
 * folder and file pickers the real actions open are not shown. No backup or
 * restore is performed.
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
    // The Settings page body scrolls on the real screen
    // (SettingsScreen.kt:239-245); the top bar stays fixed outside it.
    val pageScroll = remember { DemoScroll() }
    var pickerOpen by remember { mutableStateOf(false) }
    var confirmOpen by remember { mutableStateOf(false) }
    // The snapshot's counts preview, read when the confirmation opens. Until it
    // is read the real dialog shows "Measuring…" and Replace everything stays
    // disabled.
    var previewReady by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the Backup & data section is open and the
            // snapshot restore confirmation is showing the counts and the
            // settings note, with the confirm action enabled.
            pickerOpen = false
            confirmOpen = true
            previewReady = true
            finger.hide()
        },
        script = {
            // Reset so every pass starts on the main Settings screen, with
            // the Backup & data section already expanded, as it opens in
            // real life.
            pickerOpen = false
            confirmOpen = false
            previewReady = false
            finger.hide()
            pageScroll.state.scrollTo(0)
            delay(700)
            // 1. On Settings: point to where Backup/Restore lives. The
            // section is already open, so the finger only points.
            finger.show(targets.center(TARGET_BACKUP_SECTION) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BACKUP_SECTION))
            delay(900)
            // 2. Scroll the Settings page to Restore from snapshot and tap it.
            // Backup (zip) and Restore backup open system file pickers, which
            // this scene never shows, so the finger does not tap them.
            finger.hide()
            pageScroll.scrollToTarget(targets, TARGET_SNAPSHOT_RESTORE)
            finger.show(targets.center(TARGET_SNAPSHOT_RESTORE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SNAPSHOT_RESTORE))
            finger.tap()
            // 3. The picker opens and lists the folder's snapshots newest first.
            finger.hide()
            delay(800)
            pickerOpen = true
            delay(800)
            // 4. Pick the newest snapshot; its library file is present.
            finger.show(targets.center(TARGET_SNAPSHOT_ROW) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_SNAPSHOT_ROW))
            finger.tap()
            finger.hide()
            delay(700)
            // 5. The confirmation opens while the snapshot is still being
            // inspected, so the confirm action stays disabled.
            pickerOpen = false
            confirmOpen = true
            delay(900)
            // 6. The snapshot is read: the counts appear, and Replace
            // everything becomes available.
            previewReady = true
            delay(2400)
            // Final frame holds the confirmation dialog. No backup or restore is performed.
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

            // The scrolling Settings page body (16dp padding, as the real
            // screen lays it out).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(pageScroll)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Excerpt of the real Settings screen in its real order: the
                // Appearance header (expanded, as it opens in real life; its
                // body is omitted), then Backup & data in full, then What's
                // new. The Tests, Study scheduler, AI schemas and About
                // sections between them are omitted to fit the stage.
                SettingsSectionHeader(
                    titleRes = R.string.settings_section_appearance,
                    expanded = true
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
                                // Open, as the section starts in real life.
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.settings_section_backup_data),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        // The real section in its real grouped order
                        // (BackupDataSection.kt:82-421).
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.automatic_backup_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.automatic_backup_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        // A configured folder: the real section shows its name,
                        // last snapshot status, then Back up now, Change folder,
                        // Remove folder and Restore from snapshot.
                        Text(
                            text = stringResource(
                                R.string.snapshot_folder_name,
                                stringResource(R.string.demo_backup_restore_sample_folder)
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.snapshot_status_last,
                                stringResource(R.string.demo_backup_restore_sample_date),
                                StorageInfo.formatBytes(1_240_000L)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.snapshot_backup_now),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.snapshot_change_folder),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.snapshot_remove_folder),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.snapshot_restore_open),
                            modifier = Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_SNAPSHOT_RESTORE)
                        )
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.manual_backup_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.manual_backup_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.backup_full),
                            modifier = Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_BACKUP)
                        )
                        // Unbounded, as the real help text is: truncating
                        // it to two lines would cut the description off.
                        Text(
                            text = stringResource(R.string.backup_full_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        Text(
                            text = stringResource(R.string.restore_backup_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.export_share_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(R.string.export_share_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.export_all_data_json),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.export_all_help),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = stringResource(R.string.r2_backup_paper_export_content_only),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.share_all_data),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        BackupActionButton(
                            label = stringResource(R.string.export_logs),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = stringResource(R.string.r2_backup_export_logs_warning),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.storage),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {}) {
                                Text(stringResource(R.string.refresh))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        // The storage report in its initial state: still
                        // being measured, as the real section first shows.
                        Text(
                            text = stringResource(R.string.measuring),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.pdf_export),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(8.dp))
                        SwitchSettingRow(
                            label = stringResource(R.string.two_column_layout),
                            help = stringResource(R.string.flow_questions_down_the_left_column_then_the_right),
                            checked = false,
                            onChange = {}
                        )
                        Spacer(Modifier.height(8.dp))
                        SwitchSettingRow(
                            label = stringResource(R.string.refresh_answers_on_re_import),
                            help = stringResource(R.string.update_answers_help),
                            checked = false,
                            onChange = {}
                        )
                    }
                }

                // The What's new section follows the Backup & data card in
                // the excerpt, collapsed as it opens in real life.
                SettingsSectionHeader(
                    titleRes = R.string.whats_new_settings_label,
                    expanded = false
                )
            }
        }

        if (pickerOpen) {
            // The real snapshot restore picker (SnapshotBackupDialogs.kt):
            // Restore from snapshot title, newest-first rows with counts and
            // size, a disabled row with its missing-library note, and Close.
            AlertDialog(
                onDismissRequest = {},
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                title = { Text(stringResource(R.string.snapshot_restore_title)) },
                text = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        DemoSnapshotRow(
                            dateRes = R.string.demo_backup_restore_sample_date,
                            papers = 12,
                            questions = 240,
                            reviews = 180,
                            attempts = 40,
                            sizeBytes = 1_240_000L,
                            enabled = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .demoTarget(targets, TARGET_SNAPSHOT_ROW)
                        )
                        HorizontalDivider()
                        DemoSnapshotRow(
                            dateRes = R.string.demo_backup_restore_sample_date_older,
                            papers = 12,
                            questions = 240,
                            reviews = 178,
                            attempts = 40,
                            sizeBytes = 1_180_000L,
                            enabled = false,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.close))
                    }
                }
            )
        }

        if (confirmOpen) {
            // The real snapshot restore confirmation is an AlertDialog
            // (SnapshotBackupDialogs.kt): Replace everything alone as confirm,
            // Cancel as dismiss, the shared wipe/settings copy, the snapshot's
            // counts and the current library's counts.
            AlertDialog(
                onDismissRequest = {},
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                title = { Text(stringResource(R.string.snapshot_restore_confirm_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.restore_backup_confirm))
                        Spacer(Modifier.height(8.dp))
                        if (!previewReady) {
                            // What the real dialog shows while the snapshot's
                            // counts are still being read.
                            Text(
                                text = stringResource(R.string.measuring),
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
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
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {},
                        enabled = previewReady
                    ) {
                        Text(stringResource(R.string.restore_replace_everything))
                    }
                },
                dismissButton = {
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }

        finger.Draw()
    }
}

/** One snapshot row, drawn like the real picker's row (SnapshotBackupDialogs.kt). */
@Composable
private fun DemoSnapshotRow(
    @StringRes dateRes: Int,
    papers: Int,
    questions: Int,
    reviews: Int,
    attempts: Int,
    sizeBytes: Long,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clickable(enabled = enabled, onClick = {})
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = stringResource(dateRes),
            style = MaterialTheme.typography.bodyMedium
        )
        val counts = listOf(
            pluralStringResource(R.plurals.snapshot_count_papers, papers, papers),
            pluralStringResource(R.plurals.snapshot_count_questions, questions, questions),
            pluralStringResource(R.plurals.snapshot_count_reviews, reviews, reviews),
            pluralStringResource(R.plurals.snapshot_count_attempts, attempts, attempts)
        ).joinToString(" · ")
        Text(
            text = "$counts · ${StorageInfo.formatBytes(sizeBytes)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!enabled) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.snapshot_list_missing_blob),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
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
