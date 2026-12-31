package com.mcqapp

import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotManager
import com.mcqapp.data.snapshot.SnapshotNaming
import com.mcqapp.data.snapshot.SnapshotPreferences
import com.mcqapp.data.snapshot.SnapshotScheduler
import com.mcqapp.data.snapshot.SnapshotWriteResult
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.settings.SettingsViewModel
import com.mcqapp.ui.settings.SnapshotActionFeedback
import com.mcqapp.ui.settings.SnapshotListError
import com.mcqapp.ui.settings.snapshotCanRestore
import com.mcqapp.ui.settings.snapshotErrorRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * Robolectric integration of the Settings snapshot ViewModel with a real Room
 * database (the app's repository) and an [InMemorySnapshotFolder]. Pins the
 * folder-pick flow (persist + schedule + first snapshot), manual unchanged and
 * changed runs, the restore list/preview/confirm wiring including settings and
 * database restoration, missing content blobs, lost permission and folder
 * removal. CI x86_64 is authoritative for SQLite-backed tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class SnapshotSettingsViewModelTest {

    @get:Rule
    val watchdog = HangWatchdogRule(seconds = 120)

    private lateinit var app: McqApplication
    private lateinit var repository: com.mcqapp.data.repository.McqRepository
    private lateinit var folder: InMemorySnapshotFolder
    private lateinit var prefsScope: CoroutineScope
    private lateinit var prefs: SnapshotPreferences
    private lateinit var manager: SnapshotManager
    private lateinit var workDir: File

    private val paperId = "snapshot-vm-paper"
    private val categoryId = "snapshot-vm-cat"
    private val questionId = "snapshot-vm-q1"
    private val secondQuestionId = "snapshot-vm-q2"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        repository = app.repository
        SnapshotScheduler.cancel(app)
        workDir = Files.createTempDirectory("snapshot-vm").toFile()
        folder = InMemorySnapshotFolder(folderDisplayName = "VM Snapshots")
        prefsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = prefsScope) {
            File(workDir, "snapshot.preferences_pb")
        }
        prefs = SnapshotPreferences(store)
        val cacheDir = File(workDir, "cache").apply { mkdirs() }
        manager = SnapshotManager(
            db = repository.db(),
            prefs = prefs,
            storageFactory = { folder },
            cacheDir = cacheDir,
            appVersion = "test-1.0",
            readSettings = { repository.settingsSnapshot() },
            readInProgress = { repository.testProgressForBackup() }
        )
        app.snapshotManagerForTests = manager
        dbBlocking { repository.deletePaper(paperId) }
    }

    @After
    fun tearDown() {
        app.snapshotManagerForTests = null
        SnapshotScheduler.cancel(app)
        runCatching {
            app.contentResolver.persistedUriPermissions.toList().forEach { permission ->
                app.contentResolver.releasePersistableUriPermission(
                    permission.uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        dbBlocking { repository.deletePaper(paperId) }
        prefsScope.cancel()
        workDir.deleteRecursively()
        runCatching { repository.db().close() }
        AppDatabase.resetInstanceForTests()
    }

    private fun <T> dbBlocking(block: suspend () -> T): T = runOffMainWhilePumping(
        condition = "dbBlocking in SnapshotSettingsViewModelTest"
    ) {
        withContext(Dispatchers.IO) { block() }
    }

    private fun awaitCondition(description: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(5)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("timed out waiting for $description", condition())
    }

    private fun settleSchedulerSeed() {
        // SettingsViewModel's init launches repository.schedulerConfigNow(),
        // which on a fresh install writes the first-start grading keys. Wait
        // for that seed (and serialise with it via the store's mutex) before
        // taking a baseline snapshot or asserting a snapshot write result.
        dbBlocking { repository.schedulerConfigNow() }
    }

    private fun seedLibrary() {
        dbBlocking {
            repository.ensurePaperAndCategory(paperId, "Snapshot VM Paper", categoryId, "Snapshot VM Cat")
            repository.saveQuestion(
                Question(
                    id = questionId,
                    categoryId = categoryId,
                    text = "VM snapshot question?",
                    options = listOf(QuestionOption("a", "Alpha"), QuestionOption("b", "Beta")),
                    correctOptionIds = setOf("a")
                )
            )
        }
    }

    private fun questionExists(id: String): Boolean = dbBlocking {
        repository.db().questionDao().getCategoryIdById(id) != null
    }

    private fun snapshotNames(): List<String> =
        folder.names().filter { SnapshotNaming.parseProgressName(it) != null }

    private fun jobScheduler(): JobScheduler =
        app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler

    @Test
    fun noFolderLoadsWithoutListingBackupActions() {
        val viewModel = SettingsViewModel(app)
        awaitCondition("snapshot state to load") { viewModel.snapshotUi.value.loaded }
        settleSchedulerSeed()
        val ui = viewModel.snapshotUi.value
        assertFalse(ui.folderConfigured)
        assertNull(ui.folderName)
        assertFalse(ui.permissionLost)
        assertNull(snapshotErrorRes(ui))
        val failed = dbBlocking { manager.writeSnapshot() } as SnapshotWriteResult.Failed
        assertEquals(com.mcqapp.data.snapshot.SnapshotFailure.NO_FOLDER, failed.reason)
    }

    @Test
    fun settingFolderPersistsSchedulesAndWritesTheFirstSnapshot() {
        seedLibrary()
        val viewModel = SettingsViewModel(app)
        awaitCondition("snapshot state to load") { viewModel.snapshotUi.value.loaded }
        assertFalse(viewModel.snapshotUi.value.folderConfigured)
        settleSchedulerSeed()

        viewModel.setSnapshotFolder(Uri.parse("in-memory://snapshots"))
        awaitCondition("first snapshot to finish") {
            val ui = viewModel.snapshotUi.value
            ui.folderConfigured &&
                ui.actionFeedback == SnapshotActionFeedback.WRITTEN &&
                ui.lastSnapshotAt != null &&
                !viewModel.busy.value
        }
        assertEquals("in-memory://snapshots", dbBlocking { prefs.folderUri() })
        assertEquals("VM Snapshots", viewModel.snapshotUi.value.folderName)
        assertTrue("a progress snapshot must be written", snapshotNames().isNotEmpty())
        assertTrue("a content blob must be written", folder.names().any {
            SnapshotNaming.parseContentName(it) != null
        })
        assertNotNull(
            "the hourly job must be scheduled",
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )
        assertTrue((viewModel.snapshotUi.value.lastSnapshotBytes ?: 0L) > 0L)
    }

    @Test
    fun refusedFolderPermissionDoesNotScheduleAndReportsTheLostPermission() {
        folder.permitted = false
        val viewModel = SettingsViewModel(app)
        awaitCondition("snapshot state to load") { viewModel.snapshotUi.value.loaded }
        settleSchedulerSeed()

        viewModel.setSnapshotFolder(Uri.parse("in-memory://refused"))
        awaitCondition("failed first snapshot") {
            !viewModel.busy.value &&
                viewModel.snapshotUi.value.actionFeedback == SnapshotActionFeedback.PERMISSION_LOST
        }
        val ui = viewModel.snapshotUi.value
        assertTrue(ui.folderConfigured)
        assertTrue(ui.permissionLost)
        assertEquals(R.string.snapshot_status_error_permission, snapshotErrorRes(ui))
        assertNull(
            "a refused folder must not schedule automatic backups",
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )
        assertTrue(snapshotNames().isEmpty())
    }

    @Test
    fun backupNowSkipsUnchangedAndWritesChangedProgress() {
        seedLibrary()
        // Create the ViewModel first and let its fresh-install scheduler
        // seed land before taking the baseline snapshot; otherwise settings.json
        // changes underneath the baseline and the next run is correctly Written.
        val viewModel = SettingsViewModel(app)
        awaitCondition("snapshot state to load") { viewModel.snapshotUi.value.loaded }
        settleSchedulerSeed()
        dbBlocking { manager.setFolderUri("in-memory://snapshots") }
        val first = dbBlocking { manager.writeSnapshot() }
        assertTrue(first is SnapshotWriteResult.Written)
        val writesBefore = folder.writes.size
        assertEquals(1, snapshotNames().size)

        awaitCondition("pre-existing folder state") {
            val ui = viewModel.snapshotUi.value
            ui.loaded && ui.folderConfigured && ui.lastSnapshotAt != null
        }

        viewModel.backupSnapshotNow()
        awaitCondition("unchanged run result") {
            !viewModel.busy.value &&
                viewModel.snapshotUi.value.actionFeedback == SnapshotActionFeedback.UNCHANGED
        }
        assertEquals("unchanged run must not write a file", writesBefore, folder.writes.size)
        assertEquals(1, snapshotNames().size)

        dbBlocking {
            repository.saveQuestion(
                Question(
                    id = secondQuestionId,
                    categoryId = categoryId,
                    text = "Second VM snapshot question?",
                    options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                    correctOptionIds = setOf("b")
                )
            )
        }
        viewModel.backupSnapshotNow()
        awaitCondition("changed run result") {
            !viewModel.busy.value &&
                viewModel.snapshotUi.value.actionFeedback == SnapshotActionFeedback.WRITTEN
        }
        assertEquals(2, snapshotNames().size)
    }

    @Test
    fun restorePickerPreviewAndConfirmRestoreDatabaseAndSettings() {
        val originalRemoteImages = dbBlocking { repository.loadRemoteImages().first() }
        try {
            dbBlocking { repository.setLoadRemoteImages(true) }
            seedLibrary()
            dbBlocking { manager.setFolderUri("in-memory://snapshots") }
            val snapshot = dbBlocking { manager.writeSnapshot() } as SnapshotWriteResult.Written

            dbBlocking { repository.deleteQuestion(questionId) }
            dbBlocking { repository.setLoadRemoteImages(false) }
            val currentQuestions = dbBlocking { repository.db().questionDao().countQuestions() }

            val viewModel = SettingsViewModel(app)
            awaitCondition("folder state") {
                viewModel.snapshotUi.value.loaded && viewModel.snapshotUi.value.folderConfigured
            }
            settleSchedulerSeed()
            viewModel.openSnapshotRestorePicker()
            awaitCondition("snapshot list") {
                val list = viewModel.snapshotList.value
                list.visible && !list.loading && list.entries.isNotEmpty()
            }
            val entries = viewModel.snapshotList.value.entries
            assertEquals(listOf(snapshot.snapshotName), entries.map { it.name })
            val entry = entries.first()
            assertTrue(entry.contentBlobPresent)
            assertTrue(snapshotCanRestore(entry))

            viewModel.prepareSnapshotRestore(entry.name)
            awaitCondition("restore preview") { viewModel.snapshotRestorePreview.value != null }
            val preview = viewModel.snapshotRestorePreview.value!!
            assertEquals(entry.name, viewModel.snapshotRestoreTarget.value)
            assertFalse("the picker closes when the confirmation opens", viewModel.snapshotList.value.visible)
            assertEquals(entry.questions, preview.questions)
            assertEquals(currentQuestions, preview.currentQuestions)
            assertEquals(currentQuestions + 1, preview.questions)
            assertEquals(entry.papers, preview.papers)

            viewModel.confirmSnapshotRestore()
            awaitCondition("restore report") {
                viewModel.restoreReport.value != null && !viewModel.busy.value
            }
            assertTrue("the snapshotted question must be back", questionExists(questionId))
            assertTrue(
                "applySettings must restore the snapshotted preference",
                dbBlocking { repository.loadRemoteImages().first() }
            )
            assertNull("restoring must not leave an error dialog", viewModel.operationError.value)
            assertNull(viewModel.snapshotRestoreTarget.value)
        } finally {
            dbBlocking { repository.setLoadRemoteImages(originalRemoteImages) }
        }
    }

    @Test
    fun missingContentBlobCannotBeRestored() {
        seedLibrary()
        dbBlocking { manager.setFolderUri("in-memory://snapshots") }
        val snapshot = dbBlocking { manager.writeSnapshot() } as SnapshotWriteResult.Written
        dbBlocking { folder.delete(snapshot.contentBlobName) }

        val viewModel = SettingsViewModel(app)
        awaitCondition("folder state") {
            viewModel.snapshotUi.value.loaded && viewModel.snapshotUi.value.folderConfigured
        }
        settleSchedulerSeed()
        viewModel.openSnapshotRestorePicker()
        awaitCondition("snapshot list") {
            val list = viewModel.snapshotList.value
            list.visible && !list.loading && list.entries.isNotEmpty()
        }
        val entry = viewModel.snapshotList.value.entries.first()
        assertFalse(entry.contentBlobPresent)
        assertFalse(snapshotCanRestore(entry))

        viewModel.prepareSnapshotRestore(entry.name)
        awaitCondition("restore failure dialog") { viewModel.operationError.value != null }
        val error = viewModel.operationError.value!!
        assertEquals(R.string.restore_failed, error.titleRes)
        assertEquals(app.getString(R.string.snapshot_restore_failed), error.message)
        assertNull(viewModel.snapshotRestoreTarget.value)
        assertNull(viewModel.snapshotRestorePreview.value)
        assertTrue("the library must be untouched", questionExists(questionId))
    }

    @Test
    fun lostPermissionShowsTheErrorAndRejectsListingAndBackup() {
        seedLibrary()
        dbBlocking { manager.setFolderUri("in-memory://snapshots") }
        dbBlocking { manager.writeSnapshot() }
        val filesBefore = snapshotNames()
        SnapshotScheduler.schedule(app)
        folder.permitted = false

        val viewModel = SettingsViewModel(app)
        awaitCondition("permission loss") {
            val ui = viewModel.snapshotUi.value
            ui.loaded && ui.folderConfigured && ui.permissionLost
        }
        assertEquals(
            R.string.snapshot_status_error_permission,
            snapshotErrorRes(viewModel.snapshotUi.value)
        )
        settleSchedulerSeed()
        assertNull(
            "permission loss must cancel the hourly job instead of waking it forever",
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )

        viewModel.openSnapshotRestorePicker()
        awaitCondition("list permission error") {
            viewModel.snapshotList.value.error != null
        }
        assertEquals(SnapshotListError.PERMISSION_LOST, viewModel.snapshotList.value.error)
        viewModel.dismissSnapshotRestorePicker()

        viewModel.backupSnapshotNow()
        awaitCondition("failed backup") {
            !viewModel.busy.value &&
                viewModel.snapshotUi.value.actionFeedback == SnapshotActionFeedback.PERMISSION_LOST
        }
        assertTrue(viewModel.snapshotUi.value.permissionLost)
        assertEquals("failed writes must not delete files", filesBefore, snapshotNames())
        assertNull(
            "a failed write that lost permission must cancel the job",
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )
    }

    @Test
    fun refreshOnResumeDetectsRevokedPermissionAndCancelsTheJob() {
        seedLibrary()
        dbBlocking { manager.setFolderUri("in-memory://snapshots") }
        SnapshotScheduler.schedule(app)
        val viewModel = SettingsViewModel(app)
        awaitCondition("configured folder state") {
            val ui = viewModel.snapshotUi.value
            ui.loaded && ui.folderConfigured && !ui.permissionLost
        }
        settleSchedulerSeed()
        folder.permitted = false
        viewModel.refreshSnapshotState()
        awaitCondition("permission loss after resume refresh") {
            viewModel.snapshotUi.value.permissionLost
        }
        assertNull(
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )
    }

    @Test
    fun deletedFolderIsUnavailableWithoutShowingTheRawUriAndCancelsTheJob() {
        dbBlocking { manager.setFolderUri("in-memory://missing") }
        folder.folderDisplayName = null
        SnapshotScheduler.schedule(app)

        val viewModel = SettingsViewModel(app)
        awaitCondition("folder missing state") {
            val ui = viewModel.snapshotUi.value
            ui.loaded && ui.folderConfigured && ui.folderMissing
        }
        settleSchedulerSeed()
        val ui = viewModel.snapshotUi.value
        assertNull("the raw content:// URI must not be shown as the folder name", ui.folderName)
        assertEquals(R.string.snapshot_status_error_folder_missing, snapshotErrorRes(ui))
        val controls = com.mcqapp.ui.settings.snapshotControls(ui, busy = false)
        assertFalse(controls.backupNowEnabled)
        assertFalse(controls.restoreEnabled)
        assertTrue(controls.changeFolderEnabled)
        assertTrue(controls.removeFolderEnabled)
        assertNull(
            "a deleted folder must cancel the hourly job",
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )

        viewModel.openSnapshotRestorePicker()
        awaitCondition("list read error") {
            viewModel.snapshotList.value.error != null
        }
        assertEquals(SnapshotListError.READ_FAILED, viewModel.snapshotList.value.error)
        assertTrue(viewModel.snapshotList.value.entries.isEmpty())
    }

    @Test
    fun removingTheFolderClearsPreferencesCancelsTheJobAndKeepsFiles() {
        seedLibrary()
        dbBlocking { manager.setFolderUri("in-memory://snapshots") }
        dbBlocking { manager.writeSnapshot() }
        SnapshotScheduler.schedule(app)
        val filesBefore = folder.names()

        val viewModel = SettingsViewModel(app)
        awaitCondition("configured folder") {
            viewModel.snapshotUi.value.loaded && viewModel.snapshotUi.value.folderConfigured
        }
        settleSchedulerSeed()
        viewModel.removeSnapshotFolder()
        awaitCondition("folder removed") {
            !viewModel.busy.value &&
                viewModel.snapshotUi.value.loaded &&
                !viewModel.snapshotUi.value.folderConfigured
        }
        assertNull(dbBlocking { prefs.folderUri() })
        assertNull(viewModel.snapshotUi.value.folderName)
        assertNull(
            "removing the folder must cancel the hourly job",
            shadowOf(jobScheduler()).getPendingJob(SnapshotScheduler.JOB_ID)
        )
        assertEquals("existing snapshot files must stay in the folder", filesBefore, folder.names())
    }

    @Test
    fun changingAndRemovingFolderReleasesThePreviousPersistedPermission() {
        seedLibrary()
        val viewModel = SettingsViewModel(app)
        awaitCondition("snapshot state to load") { viewModel.snapshotUi.value.loaded }
        settleSchedulerSeed()
        val first = Uri.parse("content://com.mcqapp.test/tree/first")
        val second = Uri.parse("content://com.mcqapp.test/tree/second")

        viewModel.setSnapshotFolder(first)
        awaitCondition("first folder ready") {
            !viewModel.busy.value &&
                viewModel.snapshotUi.value.folderConfigured &&
                viewModel.snapshotUi.value.permissionLost.not() &&
                viewModel.snapshotUi.value.actionFeedback != null
        }
        assertTrue(
            "the picked folder permission must be persisted",
            app.contentResolver.persistedUriPermissions.any { it.uri == first }
        )

        viewModel.setSnapshotFolder(second)
        awaitCondition("second folder ready") {
            !viewModel.busy.value &&
                dbBlocking { prefs.folderUri() } == second.toString()
        }
        assertFalse(
            "changing folders must release the previous persisted permission",
            app.contentResolver.persistedUriPermissions.any { it.uri == first }
        )
        assertTrue(
            "the new folder permission must be persisted",
            app.contentResolver.persistedUriPermissions.any { it.uri == second }
        )

        viewModel.removeSnapshotFolder()
        awaitCondition("folder removed") {
            !viewModel.busy.value && !viewModel.snapshotUi.value.folderConfigured
        }
        assertFalse(
            "removing the folder must release its persisted permission",
            app.contentResolver.persistedUriPermissions.any { it.uri == second }
        )
    }
}
