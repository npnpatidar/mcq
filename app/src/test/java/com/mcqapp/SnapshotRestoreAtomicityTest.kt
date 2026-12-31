package com.mcqapp

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.backup.BackupRestorer
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.backup.SnapshotFormat
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.BookmarkEntity
import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotManager
import com.mcqapp.data.snapshot.SnapshotPreferences
import com.mcqapp.data.snapshot.SnapshotWriteResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset

/**
 * A corrupt/truncated/mismatched split snapshot must refuse cleanly and leave
 * the database exactly as it was: validation runs before the wipe, and a
 * failure while streaming study.json rolls the single restore transaction back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SnapshotRestoreAtomicityTest {

    private lateinit var db: AppDatabase
    private lateinit var folder: InMemorySnapshotFolder
    private lateinit var prefsScope: CoroutineScope
    private lateinit var prefs: SnapshotPreferences
    private lateinit var manager: SnapshotManager
    private lateinit var workDir: File
    private var now = 1_800_000_000_000L

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        folder = InMemorySnapshotFolder()
        workDir = Files.createTempDirectory("snapshot-atomicity").toFile()
        prefsScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val store = PreferenceDataStoreFactory.create(scope = prefsScope) {
            File(workDir, "snapshot.preferences_pb")
        }
        prefs = SnapshotPreferences(store)
        prefs.setFolderUri("in-memory://snapshots")
        manager = SnapshotManager(
            db = db,
            prefs = prefs,
            storageFactory = { folder },
            cacheDir = File(workDir, "cache").apply { mkdirs() },
            appVersion = "test-1.0",
            readSettings = { SnapshotDbFixtures.settings },
            readInProgress = { SnapshotDbFixtures.IN_PROGRESS },
            clock = { now },
            zone = ZoneOffset.UTC
        )
        SnapshotDbFixtures.seed(db)
    }

    @After
    fun teardown() {
        prefsScope.cancel()
        db.close()
        workDir.deleteRecursively()
    }

    private suspend fun expectInvalid(block: suspend () -> Unit): SnapshotFormat.Invalid {
        try {
            block()
        } catch (e: SnapshotFormat.Invalid) {
            return e
        } catch (e: Throwable) {
            fail("expected SnapshotFormat.Invalid but got ${e.javaClass.name}: ${e.message}")
        }
        fail("expected SnapshotFormat.Invalid")
        error("unreachable")
    }

    private suspend fun snapshotPair(): Pair<SnapshotWriteResult.Written, ByteArray> {
        val written = manager.writeSnapshot() as SnapshotWriteResult.Written
        // Add a marker mutation after the snapshot so "untouched" is visible.
        db.bookmarkDao().add(BookmarkEntity("marker"))
        return written to folder.bytes(written.snapshotName)!!
    }

    private suspend fun assertDbUnchanged(before: McqBackupFormat.Backup) {
        val after = SnapshotDbFixtures.dump(db)
        assertEquals(before.content, after.content)
        assertEquals(before.study, after.study)
    }

    @Test
    fun mismatchedContentHashRefusesBeforeWiping() = runBlocking {
        val (written, progressBytes) = snapshotPair()
        val before = SnapshotDbFixtures.dump(db)
        val wrongContent = buildContentArchive(
            manifest = SnapshotFormat.ContentManifest(
                contentHash = snapshotHash("different-library"),
                dbVersion = 30
            ),
            contentJson = snapshotContentJson(db).toByteArray()
        )
        val error = expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                progressBytes.inputStream(),
                wrongContent.inputStream()
            )
        }
        assertEquals(true, error.message!!.contains("content hash mismatch"))
        assertDbUnchanged(before)
        // The folder snapshot is untouched too.
        assertEquals(written.snapshotName, folder.names().first { it.startsWith("progress-") })
    }

    @Test
    fun truncatedProgressSnapshotIsRefusedAndLeavesDbUntouched() = runBlocking {
        val (_, progressBytes) = snapshotPair()
        val contentBytes = folder.bytes(
            folder.names().first { it.startsWith("content-") }
        )!!
        val before = SnapshotDbFixtures.dump(db)
        expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                progressBytes.copyOf(progressBytes.size / 2).inputStream(),
                contentBytes.inputStream()
            )
        }
        assertDbUnchanged(before)
    }

    @Test
    fun wrongProgressFormatIsRefused() = runBlocking {
        val (_, progressBytes) = snapshotPair()
        val contentBytes = folder.bytes(
            folder.names().first { it.startsWith("content-") }
        )!!
        val contentManifest = SnapshotFormat.readContentManifest(contentBytes.inputStream())
        val wrongFormat = buildProgressArchive(
            manifest = SnapshotFormat.ProgressManifest(
                format = "not-ours",
                contentHash = contentManifest.contentHash,
                deviceId = SNAPSHOT_TEST_DEVICE
            )
        )
        val before = SnapshotDbFixtures.dump(db)
        expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                wrongFormat.inputStream(),
                contentBytes.inputStream()
            )
        }
        assertDbUnchanged(before)
    }

    @Test
    fun mutatedContentPayloadIsRejectedAndRollsBack() = runBlocking {
        val (_, progressBytes) = snapshotPair()
        val contentBytes = folder.bytes(
            folder.names().first { it.startsWith("content-") }
        )!!
        val zip = SnapshotFormat.SnapshotZip(contentBytes.inputStream())
        val manifest: SnapshotFormat.ContentManifest
        val originalText: String
        try {
            manifest = SnapshotFormat.readContentHead(zip)
            originalText = zip.stream().readBytes().toString(Charsets.UTF_8)
            zip.drain()
        } finally {
            zip.close()
        }
        val mutatedText = originalText.replace("What is 2+4?", "What is 2+2?")
            .replace("What is 2+2?", "What is 2+3?")
        assertTrue(mutatedText != originalText)
        val tampered = buildContentArchive(
            manifest = manifest,
            contentJson = mutatedText.toByteArray(Charsets.UTF_8)
        )
        val before = SnapshotDbFixtures.dump(db)
        val error = expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                progressBytes.inputStream(),
                tampered.inputStream()
            )
        }
        assertTrue(error.message!!.contains("content hash mismatch"))
        assertDbUnchanged(before)
        assertEquals(true, db.bookmarkDao().getAll().contains("marker"))
    }

    @Test
    fun corruptContentJsonRollsBackTheWholeRestoreTransaction() = runBlocking {
        val (_, progressBytes) = snapshotPair()
        val contentBytes = folder.bytes(
            folder.names().first { it.startsWith("content-") }
        )!!
        val contentManifest = SnapshotFormat.readContentManifest(contentBytes.inputStream())
        val corruptContent = buildContentArchive(
            manifest = contentManifest,
            contentJson = "{not valid content json".toByteArray()
        )
        val before = SnapshotDbFixtures.dump(db)
        expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                progressBytes.inputStream(),
                corruptContent.inputStream()
            )
        }
        assertDbUnchanged(before)
        assertEquals(true, db.bookmarkDao().getAll().contains("marker"))
    }

    @Test
    fun corruptAttemptsPartRollsBackAtomically() = runBlocking {
        val (_, progressBytes) = snapshotPair()
        val contentBytes = folder.bytes(
            folder.names().first { it.startsWith("content-") }
        )!!
        val contentManifest = SnapshotFormat.readContentManifest(contentBytes.inputStream())
        val corruptAttempts = buildProgressArchive(
            manifest = SnapshotFormat.ProgressManifest(
                contentHash = contentManifest.contentHash,
                deviceId = SNAPSHOT_TEST_DEVICE,
                dbVersion = 30,
                papers = 1,
                questions = 2
            ),
            attemptsJson = """[{"paperId":"paper-1","title":"truncated""".toByteArray()
        )
        val before = SnapshotDbFixtures.dump(db)
        expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                corruptAttempts.inputStream(),
                contentBytes.inputStream()
            )
        }
        assertDbUnchanged(before)
        assertEquals(true, db.bookmarkDao().getAll().contains("marker"))
        // The original pair still restores after the rolled-back attempt.
        val restoreResult = runCatching {
            BackupRestorer(db).restoreSnapshot(
                progressBytes.inputStream(),
                contentBytes.inputStream()
            )
        }
        assertEquals(true, restoreResult.isSuccess)
    }

    @Test
    fun corruptStudyJsonRollsBackTheWholeRestoreTransaction() = runBlocking {
        val (_, progressBytes) = snapshotPair()
        val contentBytes = folder.bytes(
            folder.names().first { it.startsWith("content-") }
        )!!
        val contentManifest = SnapshotFormat.readContentManifest(contentBytes.inputStream())
        val corruptProgress = buildProgressArchive(
            manifest = SnapshotFormat.ProgressManifest(
                contentHash = contentManifest.contentHash,
                deviceId = SNAPSHOT_TEST_DEVICE,
                dbVersion = 30,
                papers = 1,
                questions = 2
            ),
            study = { it.write("{not valid study json".toByteArray()) }
        )
        val before = SnapshotDbFixtures.dump(db)
        expectInvalid {
            BackupRestorer(db).restoreSnapshot(
                corruptProgress.inputStream(),
                contentBytes.inputStream()
            )
        }
        assertDbUnchanged(before)
        // The marker added after the snapshot survived the rolled-back wipe.
        assertEquals(true, db.bookmarkDao().getAll().contains("marker"))
        // Sanity: the original pair is still restorable.
        val restoreResult = runCatching {
            BackupRestorer(db).restoreSnapshot(progressBytes.inputStream(), contentBytes.inputStream())
        }
        assertEquals(true, restoreResult.isSuccess)
    }

    private suspend fun snapshotContentJson(db: AppDatabase): String {
        val backup = com.mcqapp.data.backup.BackupSource(db).collect("test-1.0", inProgressTest = null)
        return McqBackupFormat.json.encodeToString(
            com.mcqapp.data.io.McqFileDto.serializer(),
            backup.content
        )
    }
}
