package com.mcqapp.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.data.snapshot.SnapshotListEntry

/**
 * The snapshot restore picker: newest-first entries, each disabled with a
 * note when its shared content blob is missing. The list scrolls inside a
 * bounded height so a long retention history stays reachable on small screens.
 */
@Composable
internal fun SnapshotRestorePickerDialog(
    state: SnapshotListUiState,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snapshot_restore_title)) },
        text = {
            when {
                state.loading -> Text(stringResource(R.string.snapshot_list_loading))
                state.error != null -> Column {
                    Text(stringResource(snapshotListErrorRes(state.error)))
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("snapshot-list-retry")
                    ) {
                        Text(stringResource(R.string.retry))
                    }
                }
                state.entries.isEmpty() -> Text(stringResource(R.string.snapshot_list_empty))
                else -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("snapshot-list")
                ) {
                    state.entries.forEachIndexed { index, entry ->
                        SnapshotEntryRow(
                            entry = entry,
                            onSelect = { onSelect(entry.name) }
                        )
                        if (index < state.entries.lastIndex) {
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
private fun SnapshotEntryRow(
    entry: SnapshotListEntry,
    onSelect: () -> Unit
) {
    val canRestore = snapshotCanRestore(entry)
    val restoreLabel = stringResource(R.string.snapshot_restore_row_action)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(snapshotRowTag(entry.name))
            .semantics { if (!canRestore) disabled() }
            .clickable(
                enabled = canRestore,
                role = Role.Button,
                onClickLabel = restoreLabel,
                onClick = onSelect
            )
            .padding(vertical = 10.dp)
    ) {
        Text(
            formatSnapshotDateTime(entry.exportedAt),
            style = MaterialTheme.typography.bodyMedium
        )
        val counts = listOf(
            pluralStringResource(R.plurals.snapshot_count_papers, entry.papers, entry.papers),
            pluralStringResource(
                R.plurals.snapshot_count_questions,
                entry.questions,
                entry.questions
            ),
            pluralStringResource(R.plurals.snapshot_count_reviews, entry.reviews, entry.reviews),
            pluralStringResource(
                R.plurals.snapshot_count_attempts,
                entry.attempts,
                entry.attempts
            )
        ).joinToString(" · ")
        val summary = "$counts · ${snapshotSizeLabel(entry.sizeBytes)}"
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!canRestore) {
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.snapshot_list_missing_blob),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

/** The snapshot restore confirmation, modelled on the file restore dialog. */
@Composable
internal fun SnapshotRestoreConfirmDialog(
    preview: RestorePreviewInfo?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        modifier = Modifier.testTag("snapshot-confirm"),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snapshot_restore_confirm_title)) },
        text = {
            Column {
                Text(stringResource(R.string.restore_backup_confirm))
                Spacer(Modifier.height(8.dp))
                if (preview == null) {
                    Text(
                        stringResource(R.string.measuring),
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    Text(
                        stringResource(
                            R.string.data_honesty_restore_manifest,
                            formatSnapshotDateTime(preview.exportedAt),
                            preview.papers,
                            preview.questions,
                            preview.reviews
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        stringResource(
                            R.string.data_honesty_restore_current,
                            preview.currentPapers,
                            preview.currentQuestions,
                            preview.currentReviews
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.data_honesty_restore_settings_note),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = preview != null,
                onClick = onConfirm,
                modifier = Modifier.testTag("snapshot-restore-confirm")
            ) {
                Text(stringResource(R.string.restore_replace_everything))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
