package com.mcqapp

import android.app.job.JobScheduler
import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotManager
import com.mcqapp.data.snapshot.SnapshotPreferences
import com.mcqapp.data.snapshot.SnapshotScheduler
import com.mcqapp.data.snapshot.SnapshotWriteResult
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.common.COMPLETION_OK_TAG
import com.mcqapp.ui.settings.SettingsScreen
import com.mcqapp.ui.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * CI-only Compose coverage of the Settings Backup & data reorganisation: the
 * three groups, the unconfigured Choose folder state, Back up now, the snapshot
 * picker (including a missing content blob), the confirmation and the restore
 * completion report, plus the lost-permission error state. Robolectric/SQLite
 * and Compose UI tests cannot run on the ARM64 host; CI x86_64 is authoritative.
 */
@RunWith(AndroidJUnit4::class)
class SnapshotBackupScreenUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<McqApplication>()
    private val repository get() = app.repository

    private lateinit var folder: InMemorySnapshotFolder
    private lateinit var prefsScope: CoroutineScope
    private lateinit var prefs: SnapshotPreferences
    private lateinit var manager: SnapshotManager
    private lateinit var workDir: File
    private lateinit var store: ViewModelStore
    private lateinit var vm: SettingsViewModel

    private val paperId = "snapshot-ui-paper"
    private val categoryId = "snapshot-ui-cat"
    private val questionId = "snapshot-ui-q1"

    @Before
    fun setUp() {
        SnapshotScheduler.cancel(app)
        workDir = File(app.cacheDir, "snapshot-ui-${System.nanoTime()}").apply { mkdirs() }
        folder = InMemorySnapshotFolder(folderDisplayName = "UI Snapshots")
        prefsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val storeFile = PreferenceDataStoreFactory.create(scope = prefsScope) {
            File(workDir, "snapshot.preferences_pb")
        }
        // Keep the test's folder private from the process-wide snapshot store.
        prefs = SnapshotPreferences(storeFile)
        manager = SnapshotManager(
            db = repository.db(),
            prefs = prefs,
            storageFactory = { folder },
            cacheDir = File(workDir, "cache").apply { mkdirs() },
            appVersion = "test-1.0",
            readSettings = { repository.settingsSnapshot() },
            readInProgress = { repository.testProgressForBackup() }
        )
        app.snapshotManagerForTests = manager
        runBlocking { withContext(Dispatchers.IO) { repository.deletePaper(paperId) } }
    }

    @After
    fun tearDown() {
        if (::store.isInitialized) store.clear()
        app.snapshotManagerForTests = null
        SnapshotScheduler.cancel(app)
        runBlocking { withContext(Dispatchers.IO) { repository.deletePaper(paperId) } }
        prefsScope.cancel()
        workDir.deleteRecursively()
    }

    private fun createViewModel() {
        store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return SettingsViewModel(app) as T
            }
        }
        vm = ViewModelProvider(store, factory)[SettingsViewModel::class.java]
    }

    private fun setScreen() {
        compose.setContent {
            SettingsScreen(
                repository = repository,
                navController = rememberNavController(),
                viewModel = vm
            )
        }
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun seedAndWriteSnapshot(): SnapshotWriteResult.Written = runBlocking {
        withContext(Dispatchers.IO) {
            repository.ensurePaperAndCategory(paperId, "Snapshot UI Paper", categoryId, "Snapshot UI Cat")
            repository.saveQuestion(
                Question(
                    id = questionId,
                    categoryId = categoryId,
                    text = "Snapshot UI question?",
                    options = listOf(QuestionOption("a", "Alpha"), QuestionOption("b", "Beta")),
                    correctOptionIds = setOf("a")
                )
            )
            manager.setFolderUri("in-memory://snapshots")
            val result = manager.writeSnapshot()
            check(result is SnapshotWriteResult.Written) { "snapshot write failed: $result" }
            result
        }
    }

    @Test
    fun unconfiguredFolderShowsChooseFolderAndAllThreeGroups() {
        createViewModel()
        setScreen()
        waitForTag("snapshot-choose-folder")
        val section = app.getString(R.string.settings_section_backup_data)
        assertTrue(section.isNotBlank())
        compose.onNodeWithTag("settings-section-backup-data").performScrollTo()
        compose.onNodeWithTag("snapshot-choose-folder").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("snapshot-backup-now").assertDoesNotExist()
        compose.onNodeWithTag("snapshot-restore-open").assertDoesNotExist()
        compose.onNodeWithTag("snapshot-remove-folder").assertDoesNotExist()
        assertTrue(
            compose.onAllNodesWithTag("snapshot-change-folder").fetchSemanticsNodes().isEmpty()
        )

        listOf(
            R.string.automatic_backup_title,
            R.string.manual_backup_title,
            R.string.export_share_title,
            R.string.backup_full,
            R.string.share_backup,
            R.string.restore_backup,
            R.string.export_all_data_json,
            R.string.share_all_data
        ).forEach { res ->
            assertTrue(
                "missing ${app.getString(res)}",
                compose.onAllNodesWithText(app.getString(res), substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            )
        }
    }

    @Test
    fun backUpNowListsSnapshotAndConfirmsRestore() {
        val first = seedAndWriteSnapshot()
        runBlocking { withContext(Dispatchers.IO) { repository.deleteQuestion(questionId) } }
        createViewModel()
        setScreen()
        waitForTag("snapshot-backup-now")
        compose.onNodeWithTag("settings-section-backup-data").performScrollTo()
        compose.onNodeWithTag("snapshot-folder-name")
            .assertTextContains("UI Snapshots", substring = true)

        compose.onNodeWithTag("snapshot-backup-now").performScrollTo().performClick()
        waitForText(app.getString(R.string.snapshot_result_written))
        compose.onNodeWithTag("snapshot-result")
            .assertTextContains(app.getString(R.string.snapshot_result_written))

        compose.onNodeWithTag("snapshot-restore-open").performScrollTo().performClick()
        waitForTag("snapshot-list")
        val rowTag = "snapshot-row-${first.snapshotName}"
        waitForTag(rowTag)
        compose.onNodeWithTag(rowTag).assertIsEnabled().performClick()

        waitForTag("snapshot-confirm")
        waitForTag("snapshot-restore-confirm")
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("snapshot-restore-confirm").fetchSemanticsNodes().any {
                !it.config.contains(SemanticsProperties.Disabled)
            }
        }
        compose.onNodeWithTag("snapshot-restore-confirm").assertIsEnabled().performClick()

        waitForTag(COMPLETION_OK_TAG)
        assertNotNull(runBlocking {
            withContext(Dispatchers.IO) {
                repository.db().questionDao().getCategoryIdById(questionId)
            }
        })
    }

    @Test
    fun missingContentBlobRowIsDisabledWithItsNoteAndCannotBeSelected() {
        val written = seedAndWriteSnapshot()
        runBlocking {
            withContext(Dispatchers.IO) {
                val entry = manager.listSnapshots().first { it.name == written.snapshotName }
                folder.delete(entry.contentBlobName)
            }
        }
        createViewModel()
        setScreen()
        waitForTag("snapshot-restore-open")
        compose.onNodeWithTag("settings-section-backup-data").performScrollTo()
        compose.onNodeWithTag("snapshot-restore-open").performScrollTo().performClick()
        waitForTag("snapshot-list")
        val rowTag = "snapshot-row-${written.snapshotName}"
        waitForTag(rowTag)
        compose.onNodeWithTag(rowTag).assertIsNotEnabled()
        compose.onNodeWithText(
            app.getString(R.string.snapshot_list_missing_blob),
            substring = true
        ).assertExists()
        compose.onNodeWithTag("snapshot-confirm").assertDoesNotExist()
    }

    @Test
    fun deletedFolderShowsMissingStateAndDisablesBackupAndRestore() {
        runBlocking {
            withContext(Dispatchers.IO) {
                manager.setFolderUri("in-memory://snapshots")
            }
        }
        folder.folderDisplayName = null
        createViewModel()
        setScreen()
        waitForTag("snapshot-backup-now")
        compose.onNodeWithTag("settings-section-backup-data").performScrollTo()
        compose.onNodeWithTag("snapshot-folder-name")
            .assertTextContains(app.getString(R.string.snapshot_folder_missing))
        compose.onNodeWithTag("snapshot-status").assertTextContains(
            app.getString(R.string.snapshot_status_error_folder_missing),
            substring = true
        )
        compose.onNodeWithTag("snapshot-backup-now").assertIsNotEnabled()
        compose.onNodeWithTag("snapshot-restore-open").assertIsNotEnabled()
        compose.onNodeWithTag("snapshot-change-folder").assertIsEnabled()
        compose.onNodeWithTag("snapshot-remove-folder").assertIsEnabled()
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        assertNull(scheduler.getPendingJob(SnapshotScheduler.JOB_ID))
    }

    @Test
    fun lostPermissionShowsErrorStateAndDisablesBackupAndRestore() {
        runBlocking {
            withContext(Dispatchers.IO) {
                manager.setFolderUri("in-memory://snapshots")
            }
        }
        folder.permitted = false
        createViewModel()
        setScreen()
        waitForTag("snapshot-backup-now")
        compose.onNodeWithTag("settings-section-backup-data").performScrollTo()
        val error = app.getString(R.string.snapshot_status_error_permission)
        compose.onNodeWithTag("snapshot-status").assertTextContains(error, substring = true)
        compose.onNodeWithTag("snapshot-backup-now").assertIsNotEnabled()
        compose.onNodeWithTag("snapshot-restore-open").assertIsNotEnabled()
        compose.onNodeWithTag("snapshot-change-folder").assertIsEnabled()
        compose.onNodeWithTag("snapshot-remove-folder").assertIsEnabled()
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        assertNull(scheduler.getPendingJob(SnapshotScheduler.JOB_ID))
    }

    @Test
    fun removingTheFolderRequiresConfirmationAndCancelKeepsItConfigured() {
        seedAndWriteSnapshot()
        createViewModel()
        setScreen()
        waitForTag("snapshot-remove-folder")
        compose.onNodeWithTag("settings-section-backup-data").performScrollTo()

        compose.onNodeWithTag("snapshot-remove-folder").performScrollTo().performClick()
        waitForTag("snapshot-remove-confirm")
        compose.onAllNodesWithText(app.getString(R.string.cancel))[0].performClick()
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("snapshot-remove-confirm").fetchSemanticsNodes().isEmpty()
        }
        assertTrue("cancel must keep the folder configured", vm.snapshotUi.value.folderConfigured)
        waitForTag("snapshot-backup-now")

        compose.onNodeWithTag("snapshot-remove-folder").performScrollTo().performClick()
        waitForTag("snapshot-remove-confirm")
        compose.onNodeWithTag("snapshot-remove-confirm").performClick()
        waitForTag("snapshot-choose-folder")
        compose.waitUntil(60_000) { !vm.snapshotUi.value.folderConfigured }
        val scheduler = app.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        assertNull(scheduler.getPendingJob(SnapshotScheduler.JOB_ID))
    }
}
