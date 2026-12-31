package com.mcqapp.ui.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqapp.AppLocale
import com.mcqapp.McqApplication
import com.mcqapp.needsExplicitLanguageRecreate
import com.mcqapp.R
import com.mcqapp.data.backup.BackupRestorer
import com.mcqapp.data.backup.BackupSource
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.backup.McqBackupFormat.BackupTooLargeException
import com.mcqapp.data.backup.RestorePartialCopy
import com.mcqapp.data.backup.writeBackupOrDrop
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.repository.AppLanguage
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.snapshot.SnapshotFolderPermissions
import com.mcqapp.data.snapshot.SnapshotManager
import com.mcqapp.data.snapshot.SnapshotScheduler
import com.mcqapp.data.snapshot.SnapshotState
import com.mcqapp.data.snapshot.SnapshotWriteResult
import com.mcqapp.domain.DailyGoal
import com.mcqapp.domain.FsrsFitResult
import com.mcqapp.ui.theme.AppTheme
import com.mcqapp.ui.theme.CustomTheme
import com.mcqapp.ui.theme.CustomThemeCodec
import com.mcqapp.ui.theme.InvalidThemeException
import com.mcqapp.ui.theme.MAX_CUSTOM_THEMES
import com.mcqapp.ui.theme.MAX_THEME_FILE_BYTES
import com.mcqapp.util.AppStrings
import com.mcqapp.util.Logger
import com.mcqapp.util.boundedStream
import com.mcqapp.util.renderToTempThenCopy
import com.mcqapp.util.stampedFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

/**
 * The FSRS optimizer's progress on the settings screen: idle, mid-fit with a
 * step count, the finished fit, or a failure the learner should see.
 */
sealed interface FsrsOptimizeState {
    data object Idle : FsrsOptimizeState
    data class Running(val step: Int, val total: Int) : FsrsOptimizeState
    /**
     * [stored] is the tuner's own decision, carried through unchanged: the
     * screen must not re-derive it from the two losses, which disagrees for a
     * degenerate result whose defaults beat the fitted set.
     */
    data class Done(val result: FsrsFitResult, val stored: Boolean) : FsrsOptimizeState
    data class Failed(val message: String) : FsrsOptimizeState
}

/** A Backup & data failure: the title's string resource plus the friendly copy. */
data class SettingsOperationError(val titleRes: Int, val message: String)

/**
 * What a picked backup claims, read before the wipe so the confirmation can
 * name the file and show its counts next to the library they will replace.
 */
internal data class RestorePreviewInfo(
    val fileName: String,
    val exportedAt: Long,
    val papers: Int,
    val questions: Int,
    val reviews: Int,
    val currentPapers: Int,
    val currentQuestions: Int,
    val currentReviews: Int
)

/** A built share intent waiting for the (possibly recreated) Activity to show it. */
internal data class ShareRequest(val intent: Intent, val id: Long)

/**
 * The Backup & data operation state, owned by the ViewModel so it outlives the
 * Activity recreation a language change triggers (SE1). The screen renders from
 * these flows instead of `rememberSaveable` locals: a completion that lands
 * after recreation updates the live composition, not an orphan whose setters
 * the still-running coroutine holds.
 *
 * Pure JVM on purpose — [runRestore] drives the same [handleRestoreCompletion]
 * seam the ViewModel uses, so the recreation behaviour is testable without a
 * Robolectric application or a database.
 */
internal class SettingsOperationState {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _error = MutableStateFlow<SettingsOperationError?>(null)
    val error: StateFlow<SettingsOperationError?> = _error.asStateFlow()

    private val _restoreReport = MutableStateFlow<String?>(null)
    val restoreReport: StateFlow<String?> = _restoreReport.asStateFlow()

    fun begin() {
        _busy.value = true
    }

    /**
     * SE5: claim the slot for a one-shot action (share). Unlike [begin], this
     * refuses a second claim while one is already running, so two taps that
     * land in the same frame cannot both start a build. Called synchronously on
     * the tap, before a coroutine is launched.
     */
    fun tryBegin(): Boolean {
        if (_busy.value) return false
        _busy.value = true
        return true
    }

    /** H4: busy is cleared on every terminal path — success, failure, cancellation. */
    fun finish() {
        _busy.value = false
    }

    fun fail(titleRes: Int, message: String) {
        _error.value = SettingsOperationError(titleRes, message)
    }

    fun publishReport(report: String) {
        _restoreReport.value = report
    }

    fun dismissError() {
        _error.value = null
    }

    fun dismissReport() {
        _restoreReport.value = null
    }

    /**
     * Runs a restore through the shared completion handler, keeping busy and
     * the result here rather than in any composition's saved state. The handler
     * still reports the friendly error and still clears busy in its `finally`.
     */
    suspend fun runRestore(
        errorTitleRes: Int,
        tooLargeResId: Int,
        tooLargeArgs: List<Any>,
        genericResId: Int,
        renderError: (Int, List<Any>) -> String,
        onSuccess: suspend () -> Unit = {},
        restore: suspend () -> String
    ) {
        begin()
        handleRestoreCompletion(
            onError = { message -> fail(errorTitleRes, message) },
            onDone = { report -> publishReport(report) },
            onComplete = { finish() },
            onSuccess = onSuccess,
            restore = restore,
            tooLargeResId = tooLargeResId,
            tooLargeArgs = tooLargeArgs,
            genericResId = genericResId,
            renderError = renderError
        )
    }
}

/**
 * SE4: the palette key to store after a custom theme is removed. [storedPalette]
 * is the authoritative value read from DataStore at removal time — never the
 * async-cached `themePalette` StateFlow, which can still lag a just-imported
 * key and silently leave the palette pointing at a deleted theme. Pure JVM so
 * the stale-cache case is directly testable.
 */
internal object ThemePaletteOnRemoval {
    fun resolve(storedPalette: String, removedKey: String, materialKey: String): String =
        if (storedPalette == removedKey) materialKey else storedPalette
}

/**
 * Internal signal that [SettingsViewModel.exportAllOn] could not open the
 * picked document. Kept distinct from a real write failure so the null-stream
 * case still gets its own friendly copy, without opening the URI before the
 * render succeeds.
 */
private class CouldNotOpenForWrite : Exception()

class SettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: McqRepository = (application as McqApplication).repository

    /**
     * Friendly, user-facing copy. Raw exception detail is only ever written to
     * the log (through [Logger]); the learner sees these resources.
     *
     * Delegates to the shared resolver, passing the live in-memory choice so
     * behaviour is unchanged: on API < 33 the Application context still reads
     * the device language, so the selected language must be applied explicitly;
     * on 33+ the platform's app locales already cover every context.
     */
    private fun msg(resId: Int, vararg args: Any): String =
        AppStrings.getString(getApplication<Application>(), _appLanguage.value, resId, *args)

    /** Quantity-aware variant for copy that agrees with a count ("1 theme" / "N themes"). */
    private fun pluralMsg(resId: Int, quantity: Int, vararg args: Any): String =
        AppStrings.getQuantityString(
            getApplication<Application>(), _appLanguage.value, resId, quantity, *args
        )

    // --- Backup & data operation state (SE1) ---
    // All of it lives here, not in the composition, so a language-change
    // recreation cannot leave the new screen stuck on a stale busy flag.

    private val operations = SettingsOperationState()

    val busy: StateFlow<Boolean> get() = operations.busy
    val operationError: StateFlow<SettingsOperationError?> get() = operations.error
    val restoreReport: StateFlow<String?> get() = operations.restoreReport

    private val _restorePreview = MutableStateFlow<RestorePreviewInfo?>(null)
    internal val restorePreview: StateFlow<RestorePreviewInfo?> = _restorePreview.asStateFlow()

    fun clearRestorePreview() {
        _restorePreview.value = null
    }

    // --- Automatic snapshots into a local folder ---

    private val snapshotManager: SnapshotManager
        get() = getApplication<McqApplication>().snapshotManager

    private val _snapshotUi = MutableStateFlow(SnapshotBackupUiState())
    internal val snapshotUi: StateFlow<SnapshotBackupUiState> = _snapshotUi.asStateFlow()

    private val _snapshotList = MutableStateFlow(SnapshotListUiState())
    internal val snapshotList: StateFlow<SnapshotListUiState> = _snapshotList.asStateFlow()

    private var snapshotListRequest = 0L

    private val _snapshotRestoreTarget = MutableStateFlow<String?>(null)
    internal val snapshotRestoreTarget: StateFlow<String?> = _snapshotRestoreTarget.asStateFlow()

    private val _snapshotRestorePreview = MutableStateFlow<RestorePreviewInfo?>(null)
    internal val snapshotRestorePreview: StateFlow<RestorePreviewInfo?> =
        _snapshotRestorePreview.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotManager.stateFlow().collect { state -> applySnapshotState(state) }
        }
    }

    private var snapshotStateSeen = false
    private var lastSeenFolderUri: String? = null

    private suspend fun applySnapshotState(state: SnapshotState) {
        val configured = !state.folderUri.isNullOrBlank()
        val folderChanged = snapshotStateSeen && lastSeenFolderUri != state.folderUri
        snapshotStateSeen = true
        lastSeenFolderUri = state.folderUri
        // SnapshotPreferences keeps the last snapshot/error fields across a
        // folder change (Phase 1), so only show them while they belong to the
        // current folder and not in the gap before the first run writes one.
        val showStoredRun = configured && !folderChanged
        val permissionHeld = configured && snapshotManager.checkFolderPermission()
        val displayName = if (configured && permissionHeld) {
            snapshotManager.folderDisplayName()
        } else {
            null
        }
        val permissionLost = configured && !permissionHeld
        // A persisted permission is not a guarantee the tree still exists: a
        // moved or deleted folder answers no display name. Treat that as
        // unavailable instead of showing the raw content:// URI as its name.
        val folderMissing = configured && permissionHeld && displayName == null
        if (permissionLost || folderMissing) {
            SnapshotScheduler.cancel(getApplication())
        }
        _snapshotUi.update { current ->
            current.copy(
                loaded = true,
                folderConfigured = configured,
                folderName = displayName,
                permissionLost = permissionLost,
                folderMissing = folderMissing,
                lastSnapshotAt = if (showStoredRun) state.lastSnapshotAt else null,
                lastSnapshotBytes = if (showStoredRun) state.lastSnapshotBytes else null,
                persistedError = showStoredRun && state.lastError != null
            )
        }
    }

    private suspend fun refreshSnapshotFolderState() {
        applySnapshotState(snapshotManager.state())
    }

    /** Re-checks persisted permission and folder availability on resume. */
    fun refreshSnapshotState() {
        viewModelScope.launch {
            try {
                refreshSnapshotFolderState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w("SETTINGS", "Could not refresh snapshot state", e)
            }
        }
    }

    private fun applySnapshotWriteResult(result: SnapshotWriteResult) {
        val feedback = snapshotActionFeedback(result)
        if (feedback == SnapshotActionFeedback.PERMISSION_LOST) {
            SnapshotScheduler.cancel(getApplication())
        }
        _snapshotUi.update { current ->
            current.copy(
                actionFeedback = feedback,
                permissionLost = current.permissionLost ||
                    feedback == SnapshotActionFeedback.PERMISSION_LOST
            )
        }
    }

    /**
     * Persists the picked folder, takes its persistent permission, schedules
     * the hourly job and runs a first snapshot so the status line fills in.
     */
    fun setSnapshotFolder(uri: Uri) {
        if (!operations.tryBegin()) return
        viewModelScope.launch {
            try {
                val app = getApplication<McqApplication>()
                val requested = uri.toString()
                val oldUri = snapshotManager.state().folderUri
                val granted = runCatching {
                    app.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                }.onFailure {
                    Logger.w("SETTINGS", "Could not persist snapshot folder permission", it)
                }.isSuccess
                if (!granted || !SnapshotFolderPermissions.isHeld(app, requested)) {
                    operations.fail(
                        R.string.backup_failed,
                        msg(R.string.snapshot_folder_permission_failed)
                    )
                    return@launch
                }
                if (!oldUri.isNullOrBlank() && oldUri != requested) {
                    releaseSnapshotPermission(oldUri)
                }
                snapshotManager.setFolderUri(requested)
                _snapshotUi.update { it.copy(actionFeedback = null) }
                if (snapshotManager.checkFolderPermission()) {
                    SnapshotScheduler.schedule(app)
                } else {
                    SnapshotScheduler.cancel(app)
                }
                val result = snapshotManager.writeSnapshot()
                applySnapshotWriteResult(result)
                refreshSnapshotFolderState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not set the snapshot folder", e)
                _snapshotUi.update {
                    it.copy(
                        actionFeedback = SnapshotActionFeedback.FAILED,
                        persistedError = true
                    )
                }
            } finally {
                operations.finish()
            }
        }
    }

    private fun releaseSnapshotPermission(uriString: String) {
        runCatching {
            getApplication<Application>().contentResolver.releasePersistableUriPermission(
                uriString.toUri(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }.onFailure {
            Logger.w("SETTINGS", "Could not release snapshot folder permission", it)
        }
    }

    /** Manual run of the same snapshot the hourly job writes. */
    fun backupSnapshotNow() {
        if (!operations.tryBegin()) return
        viewModelScope.launch {
            try {
                val result = snapshotManager.writeSnapshot()
                applySnapshotWriteResult(result)
                refreshSnapshotFolderState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Snapshot backup failed", e)
                _snapshotUi.update {
                    it.copy(
                        actionFeedback = SnapshotActionFeedback.FAILED,
                        persistedError = true
                    )
                }
            } finally {
                operations.finish()
            }
        }
    }

    /** Stops automatic backups and forgets the folder; files stay in place. */
    fun removeSnapshotFolder() {
        if (!operations.tryBegin()) return
        viewModelScope.launch {
            try {
                val oldUri = snapshotManager.state().folderUri
                snapshotManager.setFolderUri(null)
                if (!oldUri.isNullOrBlank()) releaseSnapshotPermission(oldUri)
                SnapshotScheduler.cancel(getApplication())
                snapshotListRequest++
                _snapshotList.value = SnapshotListUiState()
                _snapshotRestoreTarget.value = null
                _snapshotRestorePreview.value = null
                _snapshotUi.update {
                    it.copy(
                        actionFeedback = null,
                        persistedError = false,
                        permissionLost = false,
                        lastSnapshotAt = null,
                        lastSnapshotBytes = null
                    )
                }
                refreshSnapshotFolderState()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not remove the snapshot folder", e)
                _snapshotUi.update {
                    it.copy(
                        actionFeedback = SnapshotActionFeedback.FAILED,
                        persistedError = true
                    )
                }
            } finally {
                operations.finish()
            }
        }
    }

    fun openSnapshotRestorePicker() {
        val request = ++snapshotListRequest
        _snapshotList.value = SnapshotListUiState(visible = true, loading = true)
        viewModelScope.launch {
            try {
                if (!snapshotManager.checkFolderPermission()) {
                    if (request == snapshotListRequest) {
                        _snapshotList.value = SnapshotListUiState(
                            visible = true,
                            error = SnapshotListError.PERMISSION_LOST
                        )
                    }
                    return@launch
                }
                val entries = withContext(Dispatchers.IO) { snapshotManager.listSnapshots() }
                // listSnapshots() collapses an unreadable/missing tree to an
                // empty list; a missing display name distinguishes that from a
                // genuinely empty folder for the picker's error state.
                val folderMissing = entries.isEmpty() &&
                    withContext(Dispatchers.IO) { snapshotManager.folderDisplayName() == null }
                if (request == snapshotListRequest) {
                    _snapshotList.value = if (folderMissing) {
                        SnapshotListUiState(
                            visible = true,
                            error = SnapshotListError.READ_FAILED
                        )
                    } else {
                        SnapshotListUiState(
                            visible = true,
                            entries = entries
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not list snapshots", e)
                if (request == snapshotListRequest) {
                    _snapshotList.value = SnapshotListUiState(
                        visible = true,
                        error = SnapshotListError.READ_FAILED
                    )
                }
            }
        }
    }

    fun retrySnapshotList() {
        openSnapshotRestorePicker()
    }

    fun dismissSnapshotRestorePicker() {
        snapshotListRequest++
        _snapshotList.value = SnapshotListUiState()
    }

    fun prepareSnapshotRestore(name: String) {
        _snapshotRestoreTarget.value = name
        _snapshotRestorePreview.value = null
        _snapshotList.value = SnapshotListUiState()
        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    val entry = snapshotManager.listSnapshots().firstOrNull { it.name == name }
                        ?: throw IllegalStateException("Snapshot not listed: $name")
                    if (!snapshotCanRestore(entry)) {
                        throw IllegalStateException("Snapshot content file is missing: $name")
                    }
                    val db = repository.db()
                    snapshotPreviewInfo(
                        entry = entry,
                        currentPapers = db.paperDao().getAll().size,
                        currentQuestions = db.questionDao().countQuestions(),
                        currentReviews = db.reviewLogDao().countAll()
                    )
                }
                if (_snapshotRestoreTarget.value == name) {
                    _snapshotRestorePreview.value = info
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not read snapshot preview", e)
                if (_snapshotRestoreTarget.value == name) {
                    _snapshotRestoreTarget.value = null
                    _snapshotRestorePreview.value = null
                    operations.fail(
                        R.string.restore_failed,
                        msg(R.string.snapshot_restore_failed)
                    )
                }
            }
        }
    }

    fun cancelSnapshotRestore() {
        _snapshotRestoreTarget.value = null
        _snapshotRestorePreview.value = null
    }

    fun confirmSnapshotRestore() {
        val name = _snapshotRestoreTarget.value ?: return
        if (_snapshotRestorePreview.value == null) return
        _snapshotRestoreTarget.value = null
        _snapshotRestorePreview.value = null
        viewModelScope.launch {
            _snapshotUi.update { it.copy(actionFeedback = null) }
            runTrackedSnapshotRestore(name)
        }
    }

    private suspend fun runTrackedSnapshotRestore(name: String) {
        operations.runRestore(
            errorTitleRes = R.string.restore_failed,
            tooLargeResId = R.string.final_restore_too_large,
            tooLargeArgs = listOf(com.mcqapp.data.SafeZip.MAX_TOTAL_BYTES / (1024 * 1024)),
            genericResId = R.string.snapshot_restore_failed,
            renderError = { resId, args -> msg(resId, *args.toTypedArray()) },
            onSuccess = { refreshStorage() },
            restore = { restoreSnapshotFromFolder(name) }
        )
    }

    /** The folder restore core: same split-restore wiring as the file restore. */
    private suspend fun restoreSnapshotFromFolder(name: String): String {
        val updateAnswers = repository.updateAnswersOnDuplicate().first()
        return withContext(Dispatchers.IO) {
            snapshotManager.restoreSnapshot(
                name = name,
                updateAnswersOnDuplicate = updateAnswers,
                applySettings = { repository.settingsRestore(it) },
                applyInProgress = { snapshot -> repository.restoreTestProgress(snapshot) },
                renderPartialNote = { items ->
                    RestorePartialCopy.localized(items) { resId -> msg(resId) }
                }
            )
        }
    }

    /**
     * Reads only the picked archive's manifest and the current library counts.
     * Nothing is wiped here: the learner decides after seeing both sides. A
     * failed read surfaces as a normal Backup & data error instead of leaving
     * the confirmation with blank, misleading details.
     */
    fun prepareRestore(uri: Uri) {
        viewModelScope.launch {
            try {
                val info = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "backup.zip"
                    val input = app.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException(msg(R.string.final_read_file_failed))
                    val manifest = input.use { stream ->
                        McqBackupFormat.readManifest(
                            boundedStream(stream, limit = com.mcqapp.data.SafeZip.MAX_TOTAL_BYTES)
                        )
                    }
                    val db = repository.db()
                    RestorePreviewInfo(
                        fileName = name,
                        exportedAt = manifest.exportedAt,
                        papers = manifest.papers,
                        questions = manifest.questions,
                        reviews = manifest.reviews,
                        currentPapers = db.paperDao().getAll().size,
                        currentQuestions = db.questionDao().countQuestions(),
                        currentReviews = db.reviewLogDao().countAll()
                    )
                }
                _restorePreview.value = info
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not read backup manifest", e)
                operations.fail(
                    R.string.restore_failed,
                    msg(R.string.final_restore_failed)
                )
            }
        }
    }

    private val _shareRequest = MutableStateFlow<ShareRequest?>(null)
    internal val shareRequest: StateFlow<ShareRequest?> = _shareRequest.asStateFlow()
    private var nextShareId = 0L

    fun dismissOperationError() = operations.dismissError()
    fun dismissRestoreReport() = operations.dismissReport()

    /** The chooser failed to start; its friendly copy is resolved here, in the chosen language. */
    fun reportShareNoApp() {
        operations.fail(R.string.export_failed, msg(R.string.share_no_app))
    }

    /** An error raised outside a coroutine (log export, theme import) with a fixed title. */
    fun reportOperationError(titleRes: Int, message: String) = operations.fail(titleRes, message)

    internal fun shareRequestHandled(id: Long) {
        if (_shareRequest.value?.id == id) _shareRequest.value = null
    }

    private val _themeMode = MutableStateFlow("system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    init {
        viewModelScope.launch {
            repository.themeMode().collect { _themeMode.value = it }
        }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    private val _themePalette = MutableStateFlow(AppTheme.MATERIAL.key)
    val themePalette: StateFlow<String> = _themePalette.asStateFlow()

    private val _customThemes = MutableStateFlow<List<CustomTheme>>(emptyList())
    internal val customThemes: StateFlow<List<CustomTheme>> = _customThemes.asStateFlow()

    init {
        viewModelScope.launch {
            repository.themePalette().collect { _themePalette.value = it }
        }
        viewModelScope.launch {
            repository.customThemesJson().collect {
                _customThemes.value = CustomThemeCodec.decodeAll(it)
            }
        }
    }

    fun setThemePalette(key: String) {
        viewModelScope.launch { repository.setThemePalette(key) }
    }

    private val _appLanguage = MutableStateFlow(AppLanguage.SYSTEM)
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    /**
     * One-shot signal for the screen to recreate the activity after a language
     * change. It is emitted from the collector below (never from the setter), so
     * a user pick and a settings restore take exactly the same path. The first
     * emission — the stored value when Settings opens — is deliberately not a
     * change: treating it as one would recreate on every entry, and the fresh
     * ViewModel would then loop forever.
     */
    private val _languageChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    internal val languageChanged: SharedFlow<Unit> = _languageChanged.asSharedFlow()

    init {
        viewModelScope.launch {
            var first = true
            repository.appLanguage().collect { language ->
                _appLanguage.value = language
                if (first) {
                    first = false
                    return@collect
                }
                AppLocale.applyPlatform(getApplication(), language)
                // 33+ already recreates the activity for the new app locales;
                // emitting here too would restart it twice.
                if (needsExplicitLanguageRecreate()) _languageChanged.tryEmit(Unit)
            }
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        // DataStore emits on every write, even an identical one; ignoring a
        // no-op tap avoids an unnecessary locale rewrite and recreation.
        if (_appLanguage.value == language) return
        viewModelScope.launch { repository.setAppLanguage(language) }
    }

    /**
     * Imports a theme file picked by the user and selects it. The read is
     * capped at [MAX_THEME_FILE_BYTES]: the picker also
     * offers "any file" on some devices, and a bank or a backup must fail
     * with a sentence, not fill the heap.
     */
    fun importTheme(uri: Uri, onError: (String) -> Unit) {
        viewModelScope.launch {
            try {
                val source = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val stream = app.contentResolver.openInputStream(uri)
                        ?: throw InvalidThemeException(R.string.final_theme_open_failed)
                    stream.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8 * 1024)
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > MAX_THEME_FILE_BYTES) {
                                throw InvalidThemeException(
                                    R.string.final_theme_too_large,
                                    listOf(MAX_THEME_FILE_BYTES / 1024)
                                )
                            }
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                }
                importThemeText(source)
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidThemeException) {
                // The exception carries a plain res id and args, from the codec
                // or the size/limit checks above. Resolve here so the learner
                // gets friendly copy in the selected language. The theme cap
                // is a plural, so it needs a quantity as well as a format arg.
                onError(
                    if (e.resId == R.plurals.final_theme_limit) {
                        val count = e.args.firstOrNull() as? Int ?: MAX_CUSTOM_THEMES
                        pluralMsg(e.resId, count, count)
                    } else {
                        msg(e.resId, *e.args.toTypedArray())
                    }
                )
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Theme import failed", e)
                onError(msg(R.string.final_theme_import_failed))
            }
        }
    }

    /**
     * Validates and stores [source], then selects it. Same-name imports
     * replace the old theme instead of stacking duplicates, and the cap is
     * checked inside the edit so a failed import writes nothing.
     */
    internal suspend fun importThemeText(source: String): String {
        val parsed = CustomThemeCodec.parse(source)
        var imported: CustomTheme? = null
        repository.updateCustomThemesJson { raw ->
            val existing = CustomThemeCodec.decodeAll(raw)
            val key = existing.firstOrNull { it.name.equals(parsed.name, ignoreCase = true) }?.key
                ?: "custom-" + System.currentTimeMillis().toString(36)
            if (existing.none { it.key == key } &&
                existing.size >= MAX_CUSTOM_THEMES
            ) {
                throw InvalidThemeException(
                    R.plurals.final_theme_limit,
                    listOf(MAX_CUSTOM_THEMES)
                )
            }
            val theme = CustomTheme(key, parsed.name, parsed.spec)
            imported = theme
            CustomThemeCodec.encodeAll(
                existing.filterNot { it.key == key } + theme
            )
        }
        val theme = imported
            ?: throw InvalidThemeException(R.string.final_theme_not_stored)
        repository.setThemePalette(theme.key)
        return theme.name
    }

    fun removeCustomTheme(key: String) {
        viewModelScope.launch {
            try {
                repository.updateCustomThemesJson { raw ->
                    CustomThemeCodec.encodeAll(
                        CustomThemeCodec.decodeAll(raw)
                            .filterNot { it.key == key }
                    )
                }
                // SE4: compare against the authoritative stored value, not the
                // async-cached StateFlow snapshot. A removal that lands before
                // the collector publishes a just-imported key used to leave the
                // palette pointing at a deleted theme. Reading after the edit
                // sees what is actually stored, so the key is always cleared
                // when it names the removed theme.
                val storedPalette = repository.themePalette().first()
                val next = ThemePaletteOnRemoval.resolve(
                    storedPalette, key, AppTheme.MATERIAL.key
                )
                if (next != storedPalette) repository.setThemePalette(next)
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Removing an imported theme failed", e)
            }
        }
    }

    private val _updateAnswersOnDuplicate = MutableStateFlow(false)
    val updateAnswersOnDuplicate: StateFlow<Boolean> = _updateAnswersOnDuplicate.asStateFlow()

    private val _shuffleQuestions = MutableStateFlow(false)
    val shuffleQuestions: StateFlow<Boolean> = _shuffleQuestions.asStateFlow()

    private val _simplifiedStudy = MutableStateFlow(true)
    val simplifiedStudy: StateFlow<Boolean> = _simplifiedStudy.asStateFlow()

    private val _confirmGradeBeforeNext = MutableStateFlow(false)
    val confirmGradeBeforeNext: StateFlow<Boolean> = _confirmGradeBeforeNext.asStateFlow()

    private val _shuffleOptions = MutableStateFlow(false)
    val shuffleOptions: StateFlow<Boolean> = _shuffleOptions.asStateFlow()

    private val _hapticsEnabled = MutableStateFlow(true)
    val hapticsEnabled: StateFlow<Boolean> = _hapticsEnabled.asStateFlow()

    init {
        viewModelScope.launch {
            repository.shuffleQuestions().collect { _shuffleQuestions.value = it }
        }
        viewModelScope.launch {
            repository.simplifiedStudy().collect { _simplifiedStudy.value = it }
        }
        viewModelScope.launch {
            repository.confirmGradeBeforeNext().collect { _confirmGradeBeforeNext.value = it }
        }
        viewModelScope.launch {
            repository.shuffleOptions().collect { _shuffleOptions.value = it }
        }
        viewModelScope.launch {
            repository.hapticsEnabled().collect { _hapticsEnabled.value = it }
        }
    }

    init {
        viewModelScope.launch {
            repository.updateAnswersOnDuplicate()
                .collect { _updateAnswersOnDuplicate.value = it }
        }
    }

    fun setUpdateAnswersOnDuplicate(enabled: Boolean) {
        viewModelScope.launch { repository.setUpdateAnswersOnDuplicate(enabled) }
    }

    fun setShuffleQuestions(enabled: Boolean) {
        viewModelScope.launch { repository.setShuffleQuestions(enabled) }
    }

    fun setSimplifiedStudy(enabled: Boolean) {
        viewModelScope.launch { repository.setSimplifiedStudy(enabled) }
    }

    fun setConfirmGradeBeforeNext(enabled: Boolean) {
        viewModelScope.launch { repository.setConfirmGradeBeforeNext(enabled) }
    }

    fun setShuffleOptions(enabled: Boolean) {
        viewModelScope.launch { repository.setShuffleOptions(enabled) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setHapticsEnabled(enabled) }
    }

    private val _practiceMode = MutableStateFlow(false)
    val practiceMode: StateFlow<Boolean> = _practiceMode.asStateFlow()

    init {
        viewModelScope.launch {
            repository.practiceMode().collect { _practiceMode.value = it }
        }
    }

    fun setPracticeMode(enabled: Boolean) {
        viewModelScope.launch { repository.setPracticeMode(enabled) }
    }

    private val _strictMode = MutableStateFlow(false)
    val strictMode: StateFlow<Boolean> = _strictMode.asStateFlow()

    init {
        viewModelScope.launch {
            repository.strictMode().collect { _strictMode.value = it }
        }
    }

    fun setStrictMode(enabled: Boolean) {
        viewModelScope.launch { repository.setStrictMode(enabled) }
    }

    private val _autoAdvance = MutableStateFlow(false)
    val autoAdvance: StateFlow<Boolean> = _autoAdvance.asStateFlow()

    init {
        viewModelScope.launch {
            repository.autoAdvance().collect { _autoAdvance.value = it }
        }
    }

    fun setAutoAdvance(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoAdvance(enabled) }
    }

    private val _avoidRecentQuestions = MutableStateFlow(true)
    val avoidRecentQuestions: StateFlow<Boolean> = _avoidRecentQuestions.asStateFlow()

    init {
        viewModelScope.launch {
            repository.avoidRecentQuestions().collect { _avoidRecentQuestions.value = it }
        }
    }

    fun setAvoidRecentQuestions(enabled: Boolean) {
        viewModelScope.launch { repository.setAvoidRecentQuestions(enabled) }
    }

    // --- Reporting-only daily goal ---
    // Two plain preferences, collected like the other switches. Neither is a
    // scheduler knob: nothing here touches the study queue or a test sample.
    private val _dailyGoalEnabled = MutableStateFlow(DailyGoal.DEFAULT_ENABLED)
    val dailyGoalEnabled: StateFlow<Boolean> = _dailyGoalEnabled.asStateFlow()

    private val _dailyGoalCount = MutableStateFlow(DailyGoal.DEFAULT_COUNT)
    val dailyGoalCount: StateFlow<Int> = _dailyGoalCount.asStateFlow()

    init {
        viewModelScope.launch { repository.dailyGoalEnabled().collect { _dailyGoalEnabled.value = it } }
        viewModelScope.launch { repository.dailyGoalCount().collect { _dailyGoalCount.value = it } }
    }

    fun setDailyGoalEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setDailyGoalEnabled(enabled) }
    }

    fun setDailyGoalCount(count: Int) {
        viewModelScope.launch { repository.setDailyGoalCount(count) }
    }

    private val _loadRemoteImages = MutableStateFlow(false)
    val loadRemoteImages: StateFlow<Boolean> = _loadRemoteImages.asStateFlow()

    init {
        viewModelScope.launch {
            repository.loadRemoteImages().collect { _loadRemoteImages.value = it }
        }
    }

    fun setLoadRemoteImages(enabled: Boolean) {
        viewModelScope.launch { repository.setLoadRemoteImages(enabled) }
    }

    private val _fontScale = MutableStateFlow(com.mcqapp.util.FontScale.DEFAULT)
    val fontScale: StateFlow<Float> = _fontScale.asStateFlow()

    init {
        viewModelScope.launch {
            repository.fontScale().collect { _fontScale.value = it }
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { repository.setFontScale(scale) }
    }

    private val _pdfTwoColumn = MutableStateFlow(false)
    val pdfTwoColumn: StateFlow<Boolean> = _pdfTwoColumn.asStateFlow()

    init {
        viewModelScope.launch {
            repository.pdfTwoColumn().collect { _pdfTwoColumn.value = it }
        }
    }

    fun setPdfTwoColumn(enabled: Boolean) {
        viewModelScope.launch { repository.setPdfTwoColumn(enabled) }
    }

    /**
     * Null until the first stored (seeded) config is known. The screen renders
     * a loading state and leaves every control disabled while it is null: the
     * old non-null default published `SchedulerConfig()` immediately, so a tap
     * in the window where the first-start seed or the version seed was still
     * running could write the defaults over it.
     */
    private val _schedulerConfig =
        MutableStateFlow<com.mcqapp.domain.SchedulerConfig?>(null)
    val schedulerConfig: StateFlow<com.mcqapp.domain.SchedulerConfig?> =
        _schedulerConfig.asStateFlow()

    init {
        viewModelScope.launch {
            // The fresh-install seed is a preference write, so it must happen
            // here, in a one-shot suspend read, and not inside the DataStore
            // collection below: a collector must never trigger the database
            // probe behind the seed. The flow is then pure and its first
            // emission is the seeded value.
            val first = try {
                repository.schedulerConfigNow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not load the scheduler config", e)
                null
            }
            if (first != null) _schedulerConfig.value = first
            repository.schedulerConfig().collect { _schedulerConfig.value = it }
        }
    }

    /**
     * Applies a change to a knob without a dedicated setter.
     *
     * The edit is applied to the STORED config inside
     * [McqRepository.updateSchedulerConfig], under the repository's write
     * mutex, not to this screen's snapshot. That matters twice:
     *
     *  - `fsrsParameters`: the composition's snapshot can be a re-emit behind a
     *    fresh fit (the tuner persists with its own single-key write), and
     *    writing the snapshot's stale weights over it reverted the fit while
     *    the success banner showed (consolidated_bugs.md H4).
     *  - `correctnessOnlyGrading` and the two cuts: they have their own edit
     *    paths below, so a generic snapshot is by definition one that did not
     *    observe their newest stored value. Writing them from it reverted a
     *    Reset, a restore or a concurrent cut edit, and minted a spurious
     *    `rule`/`manual` version.
     *
     * The snapshot supplies only the fields without their own path; the other
     * four are taken from the value read under the mutex.
     */
    fun updateSchedulerConfig(config: com.mcqapp.domain.SchedulerConfig) {
        val sanitized = config.sanitized()
        applyEdit { stored ->
            sanitized.copy(
                fsrsParameters = stored.fsrsParameters,
                correctnessOnlyGrading = stored.correctnessOnlyGrading,
                fastSeconds = stored.fastSeconds,
                slowSeconds = stored.slowSeconds
            )
        }
    }

    /**
     * The correctness switch's own path: an atomic read-modify-write of the
     * stored config, never this screen's snapshot.
     */
    fun setGradeCorrectnessOnly(enabled: Boolean) {
        applyEdit { stored ->
            if (stored.correctnessOnlyGrading == enabled) stored
            else stored.copy(correctnessOnlyGrading = enabled)
        }
    }

    /** The Easy cut's own path: an atomic read-modify-write of the stored pair. */
    fun setFastSeconds(fastSeconds: Long) {
        applyEdit { stored -> stored.copy(fastSeconds = fastSeconds) }
    }

    /** The Hard cut's own path: an atomic read-modify-write of the stored pair. */
    fun setSlowSeconds(slowSeconds: Long) {
        applyEdit { stored -> stored.copy(slowSeconds = slowSeconds) }
    }

    /**
     * Runs one field edit through the repository, which reads the stored
     * config, transforms it and writes it back under the write mutex. The
     * returned value is what the store actually holds, so the screen publishes
     * it immediately instead of waiting for a flow re-emit.
     *
     * A failure leaves the previous state on screen: the old handlers read the
     * config first and then called a separate write, so two overlapping edits
     * could each start from the same stored value and the later write reverted
     * the earlier field.
     */
    private fun applyEdit(
        transform: (com.mcqapp.domain.SchedulerConfig) -> com.mcqapp.domain.SchedulerConfig
    ) {
        viewModelScope.launch {
            val updated = try {
                repository.updateSchedulerConfig(transform)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not save the scheduler config", e)
                return@launch
            }
            _schedulerConfig.value = updated
        }
    }

    /**
     * Reset is a pacing action: the grading rule is not a knob and must not be
     * reverted in the UI. The stored config is re-read after the reset so the
     * switch and both cuts show what the store actually kept.
     *
     * A failed reset leaves the previous state on screen and reports the
     * failure. The old fallback published `SchedulerConfig()`, which both hid
     * the failure and showed a rule the store never wrote — the next unrelated
     * edit would then have persisted that false.
     */
    fun resetSchedulerConfig() {
        viewModelScope.launch {
            try {
                repository.resetSchedulerConfig()
                _schedulerConfig.value = repository.schedulerConfigNow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Could not reset study settings", e)
                _resetError.value = msg(R.string.settings_reset_failed)
            }
        }
    }

    private val _resetError = MutableStateFlow<String?>(null)
    val resetError: StateFlow<String?> = _resetError.asStateFlow()

    fun dismissResetError() {
        _resetError.value = null
    }

    // --- FSRS parameter optimization ---

    private val _fsrsReviewCount = MutableStateFlow(0)
    val fsrsReviewCount: StateFlow<Int> = _fsrsReviewCount.asStateFlow()

    private val _fsrsOptimize = MutableStateFlow<FsrsOptimizeState>(FsrsOptimizeState.Idle)
    val fsrsOptimize: StateFlow<FsrsOptimizeState> = _fsrsOptimize.asStateFlow()

    /** The one-shot FSRS-7 migration notice, until the learner dismisses it. */
    private val _fsrs7Notice = MutableStateFlow(false)
    val fsrs7Notice: StateFlow<Boolean> = _fsrs7Notice.asStateFlow()

    init {
        viewModelScope.launch {
            repository.fsrs7Notice().collect { _fsrs7Notice.value = it }
        }
    }

    fun dismissFsrs7Notice() {
        viewModelScope.launch { repository.dismissFsrs7Notice() }
    }

    init {
        viewModelScope.launch {
            repository.fsrsReviewCount().collect { _fsrsReviewCount.value = it }
        }
    }

    /**
     * Runs the fit; the scheduler config flow delivers the stored weights
     * back through [schedulerConfig] once the tuner persists them, so the
     * screen never applies them by hand.
     */
    fun optimizeFsrsParameters() {
        if (_fsrsOptimize.value is FsrsOptimizeState.Running) return
        _fsrsOptimize.value = FsrsOptimizeState.Running(step = 0, total = 0)
        viewModelScope.launch {
            try {
                val outcome = repository.optimizeFsrsParameters { step, total ->
                    _fsrsOptimize.value = FsrsOptimizeState.Running(step, total)
                }
                _fsrsOptimize.value = FsrsOptimizeState.Done(outcome.result, outcome.stored)
            } catch (e: CancellationException) {
                // Leaving Settings cancels the fit; nothing was persisted
                // (the tuner writes only after a successful fit), so let the
                // cancellation propagate instead of logging it as a failure
                // and showing a JobCancellationException to the learner.
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "FSRS optimize failed", e)
                _fsrsOptimize.value = FsrsOptimizeState.Failed(
                    msg(R.string.final_optimize_failed)
                )
            }
        }
    }

    fun dismissFsrsOptimize() {
        _fsrsOptimize.value = FsrsOptimizeState.Idle
    }

    fun restoreFsrsDefaults() {
        viewModelScope.launch {
            repository.restoreFsrsDefaults()
            _fsrsOptimize.value = FsrsOptimizeState.Idle
        }
    }

    private val _storage = MutableStateFlow<com.mcqapp.domain.StorageInfo.Report?>(null)
    val storage: StateFlow<com.mcqapp.domain.StorageInfo.Report?> = _storage.asStateFlow()

    /**
     * A failed storage measurement, shown by the Backup & data card with a
     * Retry action. Null while loading and after a successful load. The old
     * code only logged the failure, so a locked database or an IO error left
     * `_storage` null and the card stuck on "Measuring…" with no recovery.
     */
    private val _storageError = MutableStateFlow<String?>(null)
    val storageError: StateFlow<String?> = _storageError.asStateFlow()

    init {
        refreshStorage()
    }

    fun refreshStorage() {
        refreshStorage { repository.storageReport() }
    }

    /**
     * The load is a parameter so the state transitions live in the pure
     * [loadStorageInto] helper and can be tested without a Robolectric
     * application or a database. The public [refreshStorage] (used by init and
     * by the card's Retry button) passes the real repository loader.
     */
    internal fun refreshStorage(load: suspend () -> com.mcqapp.domain.StorageInfo.Report) {
        viewModelScope.launch {
            loadStorageInto(
                load = load,
                onReport = { _storage.value = it },
                onError = { _storageError.value = it },
                errorMessage = msg(R.string.storage_load_failed),
                onException = { Logger.e("SETTINGS", "storageReport failed", it) }
            )
        }
    }

    /** Actionable, localized copy for a backup that would exceed a restore cap. */
    private fun backupTooLargeMessage(e: BackupTooLargeException): String {
        val bytes = if (e.entry) {
            com.mcqapp.data.SafeZip.MAX_ENTRY_BYTES
        } else {
            com.mcqapp.data.SafeZip.MAX_TOTAL_BYTES
        }
        return msg(
            if (e.entry) {
                R.string.data_honesty_backup_entry_too_large
            } else {
                R.string.data_honesty_backup_too_large
            },
            (bytes / (1024 * 1024)).toInt()
        )
    }

    fun exportAll(uri: Uri) {
        viewModelScope.launch {
            operations.begin()
            try {
                exportAllOn(uri, onError = { message ->
                    operations.fail(R.string.export_failed, message)
                })
            } finally {
                // H4: no matter how the export ends, the live screen is re-enabled.
                operations.finish()
            }
        }
    }

    /**
     * The whole bank's serialization plus the file write runs off the calling
     * dispatcher — the JSON export was the one sibling that did not hop:
     * `backupAll` and `restoreBackup` both wrap in `Dispatchers.IO`, and this
     * is what made "Export all data (JSON)" a jank/ANR paragraph-frame producer
     * on a few-thousand-question bank.
     *
     * The dispatcher is a seam so a test can prove the body actually runs on
     * it: the public [exportAll] passes `Dispatchers.IO` like its siblings
     * (launch always arrives on `Main.immediate`). It is handed to
     * [renderToTempThenCopy], so the render, the URI open and the verbatim copy
     * all run on it — including [open] in a test that injects it.
     *
     * The export renders into a scratch file first and only then copies the
     * finished bytes to the picked URI: a render-time failure or a process
     * death during the render can no longer leave a truncated JSON at the
     * user's document. The short final copy is opened in "wt" mode so a copy
     * error can ask the provider to truncate, but a death during that copy is
     * not covered. The bank is still streamed, never collected into one String.
     */
    internal suspend fun exportAllOn(
        uri: Uri,
        onError: (String) -> Unit,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        open: (String) -> OutputStream? = { mode ->
            getApplication<Application>().contentResolver.openOutputStream(uri, mode)
        }
    ) {
        try {
            renderToTempThenCopy(
                cacheDir = getApplication<Application>().cacheDir,
                openUriOutput = { mode ->
                    open(mode) ?: throw CouldNotOpenForWrite()
                },
                render = { out ->
                    Exporter(repository.db()).exportAllTo(
                        java.io.BufferedWriter(
                            java.io.OutputStreamWriter(out, Charsets.UTF_8),
                            1 shl 14
                        )
                    )
                },
                dispatcher = dispatcher
            )
            Logger.i("SETTINGS", "Exported all data (streamed)")
        } catch (_: CouldNotOpenForWrite) {
            onError(msg(R.string.final_open_for_write_failed))
        } catch (e: Exception) {
            Logger.e("SETTINGS", "Export failed", e)
            onError(msg(R.string.final_export_failed))
        }
    }

    /** Writes the full backup zip; every entry streams, nothing is held whole. */
    fun backupAll(uri: Uri) {
        viewModelScope.launch {
            operations.begin()
            try {
                val app = getApplication<Application>()
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val appVersion = try {
                        app.packageManager.getPackageInfo(app.packageName, 0).versionName
                    } catch (_: Exception) {
                        null
                    }
                    val db = repository.db()
                    val paperRows = db.paperDao().getAll()
                    val paperCreated = paperRows.map {
                        // Carry the drawer order: a restore recreates every paper
                        // as new (each takes the top slot), so without it the
                        // library comes back reversed and any custom order is
                        // lost. The restore side already honours this field.
                        McqBackupFormat.PaperCreated(it.id, it.createdAt, it.sortOrder)
                    }
                    // The session's answers are rows; the backup carries them
                    // inlined in the one document the format has always had.
                    val inProgressTest = repository.testProgressForBackup()
                    val manifest = McqBackupFormat.Manifest(
                        dbVersion = db.openHelper.readableDatabase.version,
                        appVersion = appVersion,
                        exportedAt = System.currentTimeMillis(),
                        papers = paperRows.size,
                        questions = db.questionDao().countQuestions(),
                        attempts = db.attemptDao().countAll(),
                        // Counted in SQL: the rows are streamed below, never listed.
                        reviews = db.reviewLogDao().countAll()
                    )
                    val settings = McqBackupFormat.SettingsFile(
                        preferences = repository.settingsSnapshot().preferences
                    )
                    // This snapshot and the study log streamed below are two
                    // reads of one instant, and a restore now trusts that: it
                    // keeps the restored `ladder_version` and the
                    // `grading_versions` row it names, so a settings snapshot
                    // taken across a cut save would pair restored cuts with a
                    // row that graded different ones. No lock is held across
                    // the stream (it takes minutes on a big bank and would
                    // stall every Settings write behind it), so the check is
                    // after it instead: an unchanged guard means the two halves
                    // still describe one instant.
                    // The write can take minutes; the study section stays
                    // interactive throughout. If a cut save or a rule switch
                    // landed in it, these settings and those rows describe two
                    // different rules and a restore would trust the pair it
                    // finds. The document is ours (the picker just created it),
                    // so any refusal or write failure drops it and a retry
                    // produces a consistent one — a truncated zip must never be
                    // left behind looking like a backup.
                    val wrote = writeBackupOrDrop(
                        open = { app.contentResolver.openOutputStream(uri) },
                        delete = { deletePickedDocument(app, uri) },
                        write = { out ->
                            McqBackupFormat.writeTo(
                                output = out,
                                manifest = manifest,
                                content = { w ->
                                    // The zip carries the rows verbatim in
                                    // study.json, so the question-keyed map would
                                    // only duplicate them.
                                    com.mcqapp.data.io.Exporter(db)
                                        .exportAllTo(w, withScheduling = false)
                                },
                                study = { w ->
                                    val source = com.mcqapp.data.backup.BackupSource(db)
                                    McqBackupFormat.writeStudyRows(
                                        w = w,
                                        cardState = { emit -> source.emitCards(emit) },
                                        reviewLog = { emit -> source.emitReviews(emit) },
                                        paperCreated = paperCreated,
                                        inProgressTest = inProgressTest,
                                        panels = source.panels(),
                                        blueprints = source.backupBlueprints(),
                                        gradingVersions = source.gradingVersions(),
                                        studySessions = source.studySessions()
                                    )
                                },
                                settings = settings
                            )
                        },
                        verify = {
                            if (!repository.settingsUnchangedSince(settings)) {
                                Logger.w(
                                    "SETTINGS",
                                    "Grading settings moved during the backup; dropping $uri"
                                )
                                throw IllegalStateException(BACKUP_RULE_MOVED)
                            }
                        }
                    )
                    if (!wrote) {
                        operations.fail(
                            R.string.backup_failed,
                            msg(R.string.final_open_for_write_failed)
                        )
                        return@withContext
                    }
                    Logger.i("SETTINGS", "Backup written (streamed)")
                }
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Backup failed", e)
                // A backup beyond the restore caps is refused with the concrete
                // limit and a way out — "generic failure" left the learner with
                // no idea why a large library could not be backed up.
                val message = when {
                    e.message == BACKUP_RULE_MOVED -> msg(R.string.final_backup_rule_moved)
                    e is BackupTooLargeException -> backupTooLargeMessage(e)
                    else -> msg(R.string.final_backup_failed)
                }
                operations.fail(R.string.backup_failed, message)
            } finally {
                // H4: the original fix was this `finally`; keep clearing busy here.
                operations.finish()
            }
        }
    }

    /**
     * Drops a document the backup picker created. A document URI is deleted
     * through the provider's own call, not `ContentResolver.delete`:
     * `DocumentsProvider` does not implement the latter.
     */
    private fun deletePickedDocument(app: Application, uri: Uri) {
        if (android.provider.DocumentsContract.isDocumentUri(app, uri)) {
            android.provider.DocumentsContract.deleteDocument(app.contentResolver, uri)
        } else {
            app.contentResolver.delete(uri, null, null)
        }
    }

    /**
     * Builds the share file on the ViewModel's scope, then hands the intent to
     * the screen through [shareRequest] so the chooser starts with the fresh
     * Activity context even if a language change recreated it mid-build.
     * Busy, the failure dialog and the report all live in [operations].
     */
    fun shareAll() = share(failureTitleRes = R.string.export_failed, build = { shareAllIntent() })

    fun shareBackup() = share(failureTitleRes = R.string.backup_failed, build = { shareBackupIntent() })

    private fun share(failureTitleRes: Int, build: suspend () -> Intent?) {
        // SE5: claim the slot synchronously on the tap, before launching the
        // build. The old code called begin() inside the coroutine, so a second
        // tap before recomposition could start a second build and hand two
        // chooser intents to the system.
        if (!operations.tryBegin()) return
        viewModelScope.launch {
            val intent = try {
                build()
            } catch (e: BackupTooLargeException) {
                operations.fail(failureTitleRes, backupTooLargeMessage(e))
                null
            } finally {
                operations.finish()
            }
            if (intent != null) {
                _shareRequest.value = ShareRequest(intent, ++nextShareId)
            } else {
                operations.fail(failureTitleRes, msg(R.string.share_failed))
            }
        }
    }

    /**
     * Renders the whole bank JSON into `cacheDir/shared` and returns the raw
     * `ACTION_SEND` intent (the screen wraps it in a chooser). Null on
     * failure; [share] reports it through the owned error state.
     */
    suspend fun shareAllIntent(): android.content.Intent? {
        return withContext(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val file = com.mcqapp.util.nextSharedFile(
                    app.cacheDir, stampedFileName("mcq-export", "json")
                )
                java.io.FileOutputStream(file).use { out ->
                    Exporter(repository.db()).exportAllTo(
                        java.io.BufferedWriter(java.io.OutputStreamWriter(out, Charsets.UTF_8), 1 shl 14)
                    )
                }
                Logger.i("SETTINGS", "Shared all data '${file.name}' (${file.length()} bytes)")
                com.mcqapp.util.shareIntent(app, file, "application/json")
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Share failed", e)
                null
            }
        }
    }

    /**
     * Renders the full backup zip into `cacheDir/shared` and returns the raw
     * `ACTION_SEND` intent. Null on failure; [share] reports it through the
     * owned error state.
     */
    suspend fun shareBackupIntent(): android.content.Intent? {
        return withContext(Dispatchers.IO) {
            try {
                val app = getApplication<Application>()
                val file = com.mcqapp.util.nextSharedFile(
                    app.cacheDir, stampedFileName("mcqapp-backup", "zip")
                )
                val appVersion = try {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                } catch (_: Exception) {
                    null
                }
                val db = repository.db()
                val paperRows = db.paperDao().getAll()
                val paperCreated = paperRows.map {
                    McqBackupFormat.PaperCreated(it.id, it.createdAt, it.sortOrder)
                }
                val inProgressTest = repository.testProgressForBackup()
                val manifest = McqBackupFormat.Manifest(
                    dbVersion = db.openHelper.readableDatabase.version,
                    appVersion = appVersion,
                    exportedAt = System.currentTimeMillis(),
                    papers = paperRows.size,
                    questions = db.questionDao().countQuestions(),
                    attempts = db.attemptDao().countAll(),
                    reviews = db.reviewLogDao().countAll()
                )
                val settings = McqBackupFormat.SettingsFile(
                    preferences = repository.settingsSnapshot().preferences
                )
                // Same invariant as `backupAll`: this snapshot and the study log
                // streamed below must describe one instant.
                java.io.FileOutputStream(file).use { out ->
                    McqBackupFormat.writeTo(
                        output = out,
                        manifest = manifest,
                        content = { w ->
                            com.mcqapp.data.io.Exporter(db).exportAllTo(w, withScheduling = false)
                        },
                        study = { w ->
                            val source = com.mcqapp.data.backup.BackupSource(db)
                            McqBackupFormat.writeStudyRows(
                                w = w,
                                cardState = { emit -> source.emitCards(emit) },
                                reviewLog = { emit -> source.emitReviews(emit) },
                                paperCreated = paperCreated,
                                inProgressTest = inProgressTest,
                                panels = source.panels(),
                                blueprints = source.backupBlueprints(),
                                gradingVersions = source.gradingVersions(),
                                studySessions = source.studySessions()
                            )
                        },
                        settings = settings
                    )
                }
                // Same guard, same reason as `backupAll`. A cache file left
                // behind would be shared as if it described one rule.
                if (!repository.settingsUnchangedSince(settings)) {
                    Logger.w(
                        "SETTINGS",
                        "Grading settings moved during the backup; dropping '${file.name}'"
                    )
                    if (!file.delete()) {
                        Logger.w("SETTINGS", "Could not drop '${file.name}'")
                    }
                    throw IllegalStateException(BACKUP_RULE_MOVED)
                }
                Logger.i("SETTINGS", "Shared backup '${file.name}' (${file.length()} bytes)")
                com.mcqapp.util.shareIntent(app, file, "application/zip")
            } catch (e: BackupTooLargeException) {
                // Let share() map this to the actionable cap message instead of
                // the generic "share failed".
                Logger.e("SETTINGS", "Share backup too large", e)
                throw e
            } catch (e: Exception) {
                Logger.e("SETTINGS", "Share backup failed", e)
                null
            }
        }
    }

    /**
     * Reads and restores a backup zip. The wipe-and-replace is atomic in
     * the database; settings flip after. Busy, the friendly error and the
     * success report all live in [operations], which the ViewModel owns, so a
     * language-change recreation mid-restore still receives the real result.
     * [handleRestoreCompletion]'s `finally` still clears busy on every path.
     */
    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            runTrackedRestore { restoreFrom(uri) }
        }
    }

    /** Shared restore wiring: the same resources and resolver [restoreBackupHandling] uses. */
    private suspend fun runTrackedRestore(restore: suspend () -> String) {
        operations.runRestore(
            errorTitleRes = R.string.restore_failed,
            tooLargeResId = R.string.final_restore_too_large,
            tooLargeArgs = listOf(com.mcqapp.data.SafeZip.MAX_TOTAL_BYTES / (1024 * 1024)),
            genericResId = R.string.final_restore_failed,
            renderError = { resId, args -> msg(resId, *args.toTypedArray()) },
            onSuccess = { refreshStorage() },
            restore = restore
        )
    }

    /**
     * Wires the ViewModel's success side effect into the shared, testable
     * restore handler. The fallible work is injected so a test can drive
     * either catch path without a real backup file; this function returns Unit.
     */
    internal suspend fun restoreBackupHandling(
        onError: (String) -> Unit,
        onDone: (String) -> Unit,
        onComplete: () -> Unit,
        restore: suspend () -> String
    ) {
        handleRestoreCompletion(
            onError = onError,
            onDone = onDone,
            onComplete = onComplete,
            onSuccess = { refreshStorage() },
            restore = restore,
            tooLargeResId = R.string.final_restore_too_large,
            tooLargeArgs = listOf(com.mcqapp.data.SafeZip.MAX_TOTAL_BYTES / (1024 * 1024)),
            genericResId = R.string.final_restore_failed,
            renderError = { resId, args -> msg(resId, *args.toTypedArray()) }
        )
    }

    /** The fallible restore core: read the streamed zip and apply it. */
    private suspend fun restoreFrom(uri: Uri): String {
        val app = getApplication<Application>()
        val updateAnswers = repository.updateAnswersOnDuplicate().first()
        // The backup is restored as it is read: the zip, the bank and
        // the study table are never held, so a backup bigger than the
        // heap restores instead of dying. The zip expansion cap still
        // applies, as does a cap on the archive's own bytes.
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val stream = app.contentResolver.openInputStream(uri)
                ?.let { boundedStream(it, limit = com.mcqapp.data.SafeZip.MAX_TOTAL_BYTES) }
                ?: throw IllegalStateException(msg(R.string.final_read_file_failed))
            stream.use { input ->
                BackupRestorer(repository.db()).restoreStreaming(
                    input,
                    updateAnswersOnDuplicate = updateAnswers,
                    applySettings = { repository.settingsRestore(it) },
                    applyInProgress = { snapshot ->
                        repository.restoreTestProgress(snapshot)
                    },
                    // SE3: the partial-restore note must follow the app's selected
                    // language, not the English fallback built into BackupRestorer.
                    // The throwable detail is already on Logger; only the stable
                    // RestorePartial flags reach the resolver.
                    renderPartialNote = { items ->
                        RestorePartialCopy.localized(items) { resId -> msg(resId) }
                    }
                )
            }
        }
    }

    private companion object {
        /**
         * A stable token (never user-facing copy) thrown when the grading
         * settings move while a backup is written. The catch maps it to the
         * friendly `final_backup_rule_moved` resource; the raw exception is
         * logged only.
         */
        const val BACKUP_RULE_MOVED = "backup_rule_moved"
    }
}
