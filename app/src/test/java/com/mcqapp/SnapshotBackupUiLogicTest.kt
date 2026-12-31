package com.mcqapp

import com.mcqapp.data.snapshot.SnapshotFailure
import com.mcqapp.data.snapshot.SnapshotListEntry
import com.mcqapp.data.snapshot.SnapshotWriteResult
import com.mcqapp.ui.settings.SnapshotActionFeedback
import com.mcqapp.ui.settings.SnapshotBackupUiState
import com.mcqapp.ui.settings.SnapshotControls
import com.mcqapp.ui.settings.SnapshotListError
import com.mcqapp.ui.settings.formatSnapshotDateTime
import com.mcqapp.ui.settings.snapshotActionFeedback
import com.mcqapp.ui.settings.snapshotActionMessageRes
import com.mcqapp.ui.settings.snapshotCanRestore
import com.mcqapp.ui.settings.snapshotControls
import com.mcqapp.ui.settings.snapshotErrorRes
import com.mcqapp.ui.settings.snapshotListErrorRes
import com.mcqapp.ui.settings.snapshotPreviewInfo
import com.mcqapp.ui.settings.snapshotRowTag
import com.mcqapp.ui.settings.snapshotSizeLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

/**
 * BEHAVIOUR: pure decisions behind the Settings Automatic backup group —
 * which controls show/enable, how a snapshot write result maps to feedback and
 * error copy, the restore preview mapping, formatting, and EN/HI string parity
 * for the new snapshot copy.
 */
class SnapshotBackupUiLogicTest {

    private fun loaded(
        configured: Boolean,
        permissionLost: Boolean = false,
        folderMissing: Boolean = false,
        feedback: SnapshotActionFeedback? = null,
        persistedError: Boolean = false
    ) = SnapshotBackupUiState(
        loaded = true,
        folderConfigured = configured,
        folderName = if (configured && !folderMissing) "Snapshots" else null,
        permissionLost = permissionLost,
        folderMissing = folderMissing,
        persistedError = persistedError,
        actionFeedback = feedback
    )

    @Test
    fun beforeTheFolderIsLoadedNoActionIsOffered() {
        val controls = snapshotControls(SnapshotBackupUiState(), busy = false)
        assertFalse(controls.showChooseFolder)
        assertFalse(controls.showConfiguredControls)
        assertFalse(controls.chooseFolderEnabled)
        assertFalse(controls.backupNowEnabled)
        assertFalse(controls.restoreEnabled)
    }

    @Test
    fun withNoFolderOnlyChooseFolderIsOffered() {
        val controls = snapshotControls(loaded(configured = false), busy = false)
        assertTrue(controls.showChooseFolder)
        assertFalse(controls.showConfiguredControls)
        assertTrue(controls.chooseFolderEnabled)
        assertFalse(controls.backupNowEnabled)
        assertFalse(controls.changeFolderEnabled)
        assertFalse(controls.removeFolderEnabled)
        assertFalse(controls.restoreEnabled)
        assertFalse(
            "a busy app must also disable Choose folder",
            snapshotControls(loaded(configured = false), busy = true).chooseFolderEnabled
        )
    }

    @Test
    fun configuredFolderOffersItsActionsAndBusyDisablesThemAll() {
        val ready = snapshotControls(loaded(configured = true), busy = false)
        assertFalse(ready.showChooseFolder)
        assertTrue(ready.showConfiguredControls)
        assertTrue(ready.backupNowEnabled)
        assertTrue(ready.changeFolderEnabled)
        assertTrue(ready.removeFolderEnabled)
        assertTrue(ready.restoreEnabled)

        val busy = snapshotControls(loaded(configured = true), busy = true)
        assertFalse(busy.showChooseFolder)
        assertTrue(busy.showConfiguredControls)
        assertFalse(busy.backupNowEnabled)
        assertFalse(busy.changeFolderEnabled)
        assertFalse(busy.removeFolderEnabled)
        assertFalse(busy.restoreEnabled)
    }

    @Test
    fun lostPermissionDisablesBackupAndRestoreButStillAllowsPickingAgain() {
        val controls = snapshotControls(loaded(configured = true, permissionLost = true), busy = false)
        assertFalse(controls.backupNowEnabled)
        assertFalse(controls.restoreEnabled)
        assertTrue("Change folder must remain available to recover", controls.changeFolderEnabled)
        assertTrue(controls.removeFolderEnabled)
    }

    @Test
    fun missingFolderDisablesBackupAndRestoreButStillAllowsChangingOrRemoving() {
        val ui = loaded(configured = true, folderMissing = true)
        assertNull("raw URI must never become the folder name", ui.folderName)
        val controls = snapshotControls(ui, busy = false)
        assertFalse(controls.backupNowEnabled)
        assertFalse(controls.restoreEnabled)
        assertTrue("Change folder must stay available to recover", controls.changeFolderEnabled)
        assertTrue(controls.removeFolderEnabled)
        assertEquals(R.string.snapshot_status_error_folder_missing, snapshotErrorRes(ui))
    }

    @Test
    fun writeResultsMapToFeedbackAndPermissionFailureProducesNoActionMessage() {
        val written = SnapshotWriteResult.Written(
            snapshotName = "progress-11111111-20261231-102030.zip",
            contentHash = snapshotHash("c"),
            snapshotBytes = 100,
            contentBlobName = "content-${snapshotHash("c").take(16)}.zip",
            contentBlobWritten = true,
            prunedProgress = 0,
            prunedContent = 0
        )
        assertEquals(SnapshotActionFeedback.WRITTEN, snapshotActionFeedback(written))
        assertEquals(
            R.string.snapshot_result_written,
            snapshotActionMessageRes(SnapshotActionFeedback.WRITTEN)
        )

        val unchanged = SnapshotWriteResult.Unchanged(
            snapshotName = "progress-11111111-20261231-102030.zip",
            contentHash = snapshotHash("c")
        )
        assertEquals(SnapshotActionFeedback.UNCHANGED, snapshotActionFeedback(unchanged))
        assertEquals(
            R.string.snapshot_result_unchanged,
            snapshotActionMessageRes(SnapshotActionFeedback.UNCHANGED)
        )

        for (reason in listOf(SnapshotFailure.NO_FOLDER, SnapshotFailure.PERMISSION_LOST)) {
            assertEquals(
                SnapshotActionFeedback.PERMISSION_LOST,
                snapshotActionFeedback(SnapshotWriteResult.Failed(reason, "lost"))
            )
        }
        for (reason in listOf(SnapshotFailure.STORAGE, SnapshotFailure.SNAPSHOT_ERROR)) {
            assertEquals(
                SnapshotActionFeedback.FAILED,
                snapshotActionFeedback(SnapshotWriteResult.Failed(reason, "failed"))
            )
        }
        assertNull(snapshotActionMessageRes(SnapshotActionFeedback.FAILED))
        assertNull(snapshotActionMessageRes(SnapshotActionFeedback.PERMISSION_LOST))
        assertNull(snapshotActionMessageRes(null))
    }

    @Test
    fun errorLinePrefersPermissionLossAndOtherwiseShowsWriteFailure() {
        assertNull(snapshotErrorRes(loaded(configured = true)))
        assertEquals(
            R.string.snapshot_status_error_permission,
            snapshotErrorRes(loaded(configured = true, permissionLost = true))
        )
        assertEquals(
            R.string.snapshot_status_error_permission,
            snapshotErrorRes(
                loaded(configured = true, feedback = SnapshotActionFeedback.PERMISSION_LOST)
            )
        )
        assertEquals(
            R.string.snapshot_status_error_write,
            snapshotErrorRes(loaded(configured = true, persistedError = true))
        )
        assertEquals(
            R.string.snapshot_status_error_write,
            snapshotErrorRes(loaded(configured = true, feedback = SnapshotActionFeedback.FAILED))
        )
        assertEquals(
            "permission loss must win over a generic write error",
            R.string.snapshot_status_error_permission,
            snapshotErrorRes(
                loaded(
                    configured = true,
                    permissionLost = true,
                    feedback = SnapshotActionFeedback.FAILED
                )
            )
        )
        assertEquals(
            R.string.snapshot_list_error_permission,
            snapshotListErrorRes(SnapshotListError.PERMISSION_LOST)
        )
        assertEquals(
            R.string.snapshot_list_error_read,
            snapshotListErrorRes(SnapshotListError.READ_FAILED)
        )
    }

    private fun entry(
        name: String = "progress-11111111-20261231-102030.zip",
        blobPresent: Boolean = true
    ) = SnapshotListEntry(
        name = name,
        exportedAt = 1_795_430_700_000L,
        deviceId = SNAPSHOT_TEST_DEVICE,
        papers = 2,
        questions = 5,
        reviews = 12,
        attempts = 3,
        bookmarks = 1,
        sizeBytes = 1536L,
        contentHash = snapshotHash("c"),
        contentBlobName = "content-${snapshotHash("c").take(16)}.zip",
        contentBlobPresent = blobPresent,
        contentBlobSizeBytes = 4096L
    )

    @Test
    fun aSnapshotRowIsRestorableOnlyWhenItsContentBlobIsPresent() {
        assertTrue(snapshotCanRestore(entry(blobPresent = true)))
        assertFalse(snapshotCanRestore(entry(blobPresent = false)))
    }

    @Test
    fun restorePreviewCarriesTheSnapshotCountsBesideTheCurrentLibraryCounts() {
        val preview = snapshotPreviewInfo(
            entry = entry(),
            currentPapers = 4,
            currentQuestions = 9,
            currentReviews = 20
        )
        assertEquals("progress-11111111-20261231-102030.zip", preview.fileName)
        assertEquals(1_795_430_700_000L, preview.exportedAt)
        assertEquals(2, preview.papers)
        assertEquals(5, preview.questions)
        assertEquals(12, preview.reviews)
        assertEquals(4, preview.currentPapers)
        assertEquals(9, preview.currentQuestions)
        assertEquals(20, preview.currentReviews)
    }

    @Test
    fun sizeAndDateTimeFormattingAreHumanReadableAndLocal() {
        assertEquals("0 B", snapshotSizeLabel(0L))
        assertEquals("512 B", snapshotSizeLabel(512L))
        assertEquals("1.5 KB", snapshotSizeLabel(1536L))
        assertEquals("1.5 MB", snapshotSizeLabel(1_572_864L))
        assertEquals("snapshot-row-progress-11111111-20261231-102030.zip",
            snapshotRowTag("progress-11111111-20261231-102030.zip"))

        val previous = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            assertEquals("2026-11-23 10:45", formatSnapshotDateTime(1_795_430_700_000L))
        } finally {
            TimeZone.setDefault(previous)
        }
    }

    private data class StringResource(val value: String)

    private data class StringsFile(
        val strings: Map<String, StringResource>,
        val plurals: Map<String, Map<String, StringResource>>
    )

    private fun parseStrings(path: String): StringsFile {
        val xml = File(path).readText()
        val strings = Regex("""<string name="([a-z0-9_]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .associate { it.groupValues[1] to StringResource(it.groupValues[2]) }
        val plurals = Regex("""<plurals name="([a-z0-9_]+)"[^>]*>(.*?)</plurals>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(xml)
            .associate { match ->
                val items = Regex("""<item quantity="([a-z]+)">(.*?)</item>""", RegexOption.DOT_MATCHES_ALL)
                    .findAll(match.groupValues[2])
                    .associate { it.groupValues[1] to StringResource(it.groupValues[2]) }
                match.groupValues[1] to items
            }
        return StringsFile(strings, plurals)
    }

    private val formatSpecifier = Regex("""%\d+\$[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z]""")

    private fun specifiers(value: String): List<String> =
        formatSpecifier.findAll(value).map { it.value }.toList()

    @Test
    fun snapshotStringsAndPluralsMatchOneForOneAcrossEnglishAndHindi() {
        val en = parseStrings("src/main/res/values/strings_snapshots.xml")
        val hi = parseStrings("src/main/res/values-hi/strings_snapshots_hi.xml")
        assertEquals("English string keys", en.strings.keys.sorted(), hi.strings.keys.sorted())
        assertEquals("English plural keys", en.plurals.keys.sorted(), hi.plurals.keys.sorted())
        for ((name, value) in en.strings) {
            assertTrue("$name must not be empty", value.value.isNotBlank())
            val hindi = hi.strings.getValue(name).value
            assertTrue("$name Hindi must not be empty", hindi.isNotBlank())
            assertEquals(
                "$name format specifiers must match in both locales",
                specifiers(value.value),
                specifiers(hindi)
            )
        }
        for ((name, items) in en.plurals) {
            assertEquals(
                "$name must carry one and other",
                setOf("one", "other"),
                items.keys
            )
            val hindiItems = hi.plurals.getValue(name)
            assertEquals("$name Hindi must carry one and other", setOf("one", "other"), hindiItems.keys)
            for (quantity in listOf("one", "other")) {
                assertEquals(
                    "$name/$quantity format specifiers must match in both locales",
                    specifiers(items.getValue(quantity).value),
                    specifiers(hindiItems.getValue(quantity).value)
                )
            }
        }
    }

    @Test
    fun everyNewSnapshotStringIsReferencedFromMainSources() {
        val snapshotStrings = parseStrings("src/main/res/values/strings_snapshots.xml")
        val referenced = File("src/main/java/com/mcqapp").walkTopDown()
            .filter { it.extension == "kt" }
            .flatMap { file ->
                Regex("""R\.(?:string|plurals)\.([a-z0-9_]+)""")
                    .findAll(file.readText())
                    .map { it.groupValues[1] }
            }
            .toSet()
        val declared = snapshotStrings.strings.keys + snapshotStrings.plurals.keys
        assertEquals(
            "new snapshot resources declared but not used in the app",
            emptySet<String>(),
            declared - referenced
        )
    }
}
