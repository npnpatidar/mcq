package com.mcqapp.ui.settings

import androidx.annotation.StringRes
import com.mcqapp.R
import com.mcqapp.data.snapshot.SnapshotFailure
import com.mcqapp.data.snapshot.SnapshotListEntry
import com.mcqapp.data.snapshot.SnapshotWriteResult
import com.mcqapp.domain.StorageInfo

/** What the last manual snapshot run reported, for the section's result line. */
enum class SnapshotActionFeedback {
    WRITTEN,
    UNCHANGED,
    FAILED,
    PERMISSION_LOST
}

/** Why the snapshot list could not be shown. */
enum class SnapshotListError {
    PERMISSION_LOST,
    READ_FAILED
}

/**
 * The Automatic backup group's state. Kept as plain data so the controls that
 * are shown/enabled and the error line can be pinned on the JVM.
 */
data class SnapshotBackupUiState(
    val loaded: Boolean = false,
    val folderConfigured: Boolean = false,
    val folderName: String? = null,
    val permissionLost: Boolean = false,
    val folderMissing: Boolean = false,
    val lastSnapshotAt: Long? = null,
    val lastSnapshotBytes: Long? = null,
    val persistedError: Boolean = false,
    val actionFeedback: SnapshotActionFeedback? = null
)

/** Which Automatic backup actions render and whether they accept a tap. */
data class SnapshotControls(
    val showChooseFolder: Boolean,
    val showConfiguredControls: Boolean,
    val chooseFolderEnabled: Boolean,
    val backupNowEnabled: Boolean,
    val changeFolderEnabled: Boolean,
    val removeFolderEnabled: Boolean,
    val restoreEnabled: Boolean
)

/** The restore picker's dialog state: loading, a list, empty or an error. */
data class SnapshotListUiState(
    val visible: Boolean = false,
    val loading: Boolean = false,
    val entries: List<SnapshotListEntry> = emptyList(),
    val error: SnapshotListError? = null
)

internal fun snapshotControls(ui: SnapshotBackupUiState, busy: Boolean): SnapshotControls {
    if (!ui.loaded) {
        return SnapshotControls(
            showChooseFolder = false,
            showConfiguredControls = false,
            chooseFolderEnabled = false,
            backupNowEnabled = false,
            changeFolderEnabled = false,
            removeFolderEnabled = false,
            restoreEnabled = false
        )
    }
    if (!ui.folderConfigured) {
        return SnapshotControls(
            showChooseFolder = true,
            showConfiguredControls = false,
            chooseFolderEnabled = !busy,
            backupNowEnabled = false,
            changeFolderEnabled = false,
            removeFolderEnabled = false,
            restoreEnabled = false
        )
    }
    return SnapshotControls(
        showChooseFolder = false,
        showConfiguredControls = true,
        chooseFolderEnabled = false,
        backupNowEnabled = !busy && !ui.permissionLost && !ui.folderMissing,
        changeFolderEnabled = !busy,
        removeFolderEnabled = !busy,
        restoreEnabled = !busy && !ui.permissionLost && !ui.folderMissing
    )
}

internal fun snapshotActionFeedback(result: SnapshotWriteResult): SnapshotActionFeedback =
    when (result) {
        is SnapshotWriteResult.Written -> SnapshotActionFeedback.WRITTEN
        is SnapshotWriteResult.Unchanged -> SnapshotActionFeedback.UNCHANGED
        is SnapshotWriteResult.Failed -> when (result.reason) {
            SnapshotFailure.NO_FOLDER, SnapshotFailure.PERMISSION_LOST ->
                SnapshotActionFeedback.PERMISSION_LOST
            SnapshotFailure.STORAGE, SnapshotFailure.SNAPSHOT_ERROR ->
                SnapshotActionFeedback.FAILED
        }
    }

@StringRes
internal fun snapshotActionMessageRes(feedback: SnapshotActionFeedback?): Int? =
    when (feedback) {
        SnapshotActionFeedback.WRITTEN -> R.string.snapshot_result_written
        SnapshotActionFeedback.UNCHANGED -> R.string.snapshot_result_unchanged
        SnapshotActionFeedback.FAILED,
        SnapshotActionFeedback.PERMISSION_LOST,
        null -> null
    }

@StringRes
internal fun snapshotErrorRes(ui: SnapshotBackupUiState): Int? = when {
    ui.permissionLost || ui.actionFeedback == SnapshotActionFeedback.PERMISSION_LOST ->
        R.string.snapshot_status_error_permission
    ui.folderMissing -> R.string.snapshot_status_error_folder_missing
    ui.actionFeedback == SnapshotActionFeedback.FAILED || ui.persistedError ->
        R.string.snapshot_status_error_write
    else -> null
}

@StringRes
internal fun snapshotListErrorRes(error: SnapshotListError): Int = when (error) {
    SnapshotListError.PERMISSION_LOST -> R.string.snapshot_list_error_permission
    SnapshotListError.READ_FAILED -> R.string.snapshot_list_error_read
}

internal fun snapshotCanRestore(entry: SnapshotListEntry): Boolean = entry.contentBlobPresent

internal fun snapshotPreviewInfo(
    entry: SnapshotListEntry,
    currentPapers: Int,
    currentQuestions: Int,
    currentReviews: Int
): RestorePreviewInfo = RestorePreviewInfo(
    fileName = entry.name,
    exportedAt = entry.exportedAt,
    papers = entry.papers,
    questions = entry.questions,
    reviews = entry.reviews,
    currentPapers = currentPapers,
    currentQuestions = currentQuestions,
    currentReviews = currentReviews
)

internal fun snapshotSizeLabel(bytes: Long): String = StorageInfo.formatBytes(bytes)

/** Local date and time shown in the status line, picker rows and confirmation. */
internal fun formatSnapshotDateTime(exportedAt: Long): String = formatBackupDate(exportedAt)

internal fun snapshotRowTag(name: String): String = "snapshot-row-$name"
