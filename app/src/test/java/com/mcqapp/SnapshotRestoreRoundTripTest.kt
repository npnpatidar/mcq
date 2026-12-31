package com.mcqapp

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.backup.BackupRestorer
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.backup.SnapshotFormat
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.AttemptEntity
import com.mcqapp.data.local.BookmarkEntity
import com.mcqapp.data.local.ReviewLogEntity
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.snapshot.InMemorySnapshotFolder
import com.mcqapp.data.snapshot.SnapshotManager
import com.mcqapp.data.snapshot.SnapshotNaming
import com.mcqapp.data.snapshot.SnapshotPreferences
import com.mcqapp.data.snapshot.SnapshotWriteResult
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.file.Files
import java.time.ZoneOffset

/**
 * End-to-end snapshot round trip through the manager and split restore:
 * progress-only changes rewrite only the progress snapshot, library changes
 * write a new content blob, an unchanged library skips, and restoring the pair
 * returns the database and settings to exactly the snapshotted state.
 *
 * Robolectric/Room test (CI x86_64 runs it; ARM64 hosts cannot run the
 * Robolectric SQLite runtime).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SnapshotRestoreRoundTripTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var folder: InMemorySnapshotFolder
    private lateinit var prefsScope: CoroutineScope
    private lateinit var prefs: SnapshotPreferences
    private lateinit var manager: SnapshotManager
    private lateinit var workDir: File
    private var now = 1_800_000_000_000L
    private var settings = SnapshotDbFixtures.settings
    private var inProgress: String? = SnapshotDbFixtures.IN_PROGRESS

    @Before
    fun setup() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        folder = InMemorySnapshotFolder()
        workDir = Files.createTempDirectory("snapshot-roundtrip").toFile()
        val cacheDir = File(workDir, "cache").apply { mkdirs() }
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
            cacheDir = cacheDir,
            appVersion = "test-1.0",
            readSettings = { settings },
            readInProgress = { inProgress },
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

    @Test
    fun progressOnlyChangeRewritesOnlyProgressAndRestoresExactly() = runBlocking {
        val originalSettings = settings
        val originalInProgress = inProgress
        val before = SnapshotDbFixtures.dump(db, originalInProgress)

        val first = manager.writeSnapshot()
        assertTrue("first snapshot must be written: $first", first is SnapshotWriteResult.Written)
        first as SnapshotWriteResult.Written
        assertTrue(first.contentBlobWritten)
        val contentBytes = folder.bytes(first.contentBlobName)
        assertNotNull(contentBytes)
        val firstProgressNames = folder.names()
            .filter { SnapshotNaming.parseProgressName(it) != null }
        assertEquals(listOf(first.snapshotName), firstProgressNames)
        assertFalse(folder.exists(SnapshotNaming.tempName(first.contentBlobName)))
        assertFalse(folder.exists(SnapshotNaming.tempName(first.snapshotName)))

        // Mutate progress only: card schedule, review log, bookmark, attempt.
        val card = db.cardStateDao().getAll().first { it.questionId == "q-1" }
        db.cardStateDao().upsert(card.copy(ease = 9.5, reps = 42))
        db.reviewLogDao().insert(
            ReviewLogEntity(
                paperId = "paper-1",
                questionId = "q-2",
                rating = 4,
                reviewedAt = 1_800_000_111_000
            )
        )
        db.bookmarkDao().add(BookmarkEntity("q-1"))
        db.attemptDao().insertAttempt(
            AttemptEntity(
                paperId = "paper-1",
                title = "Mutated attempt",
                totalQuestions = 1,
                correctCount = 1,
                wrongCount = 0,
                skippedCount = 0,
                score = 1.0,
                maxScore = 1.0,
                durationSeconds = 10,
                finishedAt = 1_800_000_222_000
            )
        )
        settings = McqBackupFormat.SettingsFile(
            preferences = mapOf(
                "theme_mode" to McqBackupFormat.PreferenceEntry("string", JsonPrimitive("dark"))
            )
        )
        inProgress = """{"paperId":"paper-1","index":9}"""
        val afterMutation = SnapshotDbFixtures.dump(db, inProgress)
        assertNotEquals(before.content, afterMutation.content)
        assertNotEquals(
            "study rows (card schedule / review log) must have changed too",
            before.study,
            afterMutation.study
        )

        val contentTempWritesBefore = folder.writes
            .count { it == SnapshotNaming.tempName(first.contentBlobName) }
        val firstProgressTempWrites = folder.writes
            .count { it == SnapshotNaming.tempName(first.snapshotName) }

        now += 3_600_000
        val second = manager.writeSnapshot()
        assertTrue("second snapshot must be written: $second", second is SnapshotWriteResult.Written)
        second as SnapshotWriteResult.Written
        assertFalse("content blob must not be rewritten for a progress-only change", second.contentBlobWritten)
        assertEquals(first.contentHash, second.contentHash)
        assertEquals(first.contentBlobName, second.contentBlobName)
        assertEquals(
            "content blob temp must not be written again",
            contentTempWritesBefore,
            folder.writes.count { it == SnapshotNaming.tempName(first.contentBlobName) }
        )
        assertTrue(contentBytes!!.contentEquals(folder.bytes(first.contentBlobName)))
        assertEquals(1, folder.writes.count { it == SnapshotNaming.tempName(first.snapshotName) })
        assertEquals(firstProgressTempWrites, 1)
        assertNotEquals(first.snapshotName, second.snapshotName)
        assertEquals(2, folder.names().count { SnapshotNaming.parseProgressName(it) != null })

        // No change at all: skipped, no new file, lastSnapshotAt unchanged.
        val lastSnapshotAt = prefs.state().lastSnapshotAt
        val snapshotCount = folder.names().count { SnapshotNaming.parseProgressName(it) != null }
        now += 1000
        val third = manager.writeSnapshot()
        assertTrue("unchanged run must skip: $third", third is SnapshotWriteResult.Unchanged)
        assertEquals(snapshotCount, folder.names().count { SnapshotNaming.parseProgressName(it) != null })
        assertEquals(lastSnapshotAt, prefs.state().lastSnapshotAt)
        assertEquals(now, prefs.state().lastCheckedAt)
        assertEquals(null, prefs.state().lastError)

        // Restore the first snapshot: settings/in-progress callbacks and every
        // database row come back to the snapshotted state.
        var appliedSettings: McqBackupFormat.SettingsFile? = null
        var appliedInProgress: String? = null
        val report = manager.restoreSnapshot(
            first.snapshotName,
            applySettings = { appliedSettings = it },
            applyInProgress = { appliedInProgress = it }
        )
        assertEquals(originalSettings, appliedSettings)
        assertEquals(originalInProgress, appliedInProgress)
        assertEquals(before.content, SnapshotDbFixtures.dump(db, originalInProgress).content)
        assertEquals(before.study, SnapshotDbFixtures.dump(db, originalInProgress).study)
        assertTrue("report names the restored counts: $report", report.contains("Restored 1 papers, 2 questions"))
        assertTrue("report mentions attempts", report.contains("1 attempts"))
    }

    @Test
    fun libraryChangeWritesANewContentBlobAndKeepsReferencedOldBlobs() = runBlocking {
        val first = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertTrue(first.contentBlobWritten)
        val original = SnapshotDbFixtures.dump(db)

        val repository = McqRepository(db, context)
        repository.ensurePaperAndCategory("paper-2", "Second Paper", "cat-2", "Second Cat")
        repository.saveQuestion(
            Question(
                id = "q-new",
                categoryId = "cat-2",
                text = "A new question?",
                options = listOf(QuestionOption("a", "Nope"), QuestionOption("b", "Yep")),
                correctOptionIds = setOf("b")
            )
        )
        repository.deleteQuestion("q-2")
        val mutated = SnapshotDbFixtures.dump(db)

        now += 3_600_000
        val second = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertTrue("library change must write a new content blob", second.contentBlobWritten)
        assertNotEquals(first.contentHash, second.contentHash)
        assertNotEquals(first.contentBlobName, second.contentBlobName)
        assertTrue(folder.exists(first.contentBlobName))
        assertTrue(folder.exists(second.contentBlobName))
        assertEquals(2, folder.names().count { SnapshotNaming.parseContentName(it) != null })

        // The new snapshot restores the added and removed questions exactly.
        manager.restoreSnapshot(second.snapshotName)
        assertEquals(mutated.content, SnapshotDbFixtures.dump(db).content)
        assertNotNull(db.questionDao().getCategoryIdById("q-new"))
        assertEquals(null, db.questionDao().getCategoryIdById("q-2"))

        // The old snapshot still restores its own original library.
        manager.restoreSnapshot(first.snapshotName)
        assertEquals(original.content, SnapshotDbFixtures.dump(db).content)
        assertEquals(null, db.questionDao().getCategoryIdById("q-new"))
        assertEquals("cat-root", db.questionDao().getCategoryIdById("q-2"))
    }

    @Test
    fun legacyFullBackupStreamingRestoreStillWorks() = runBlocking {
        val dump = SnapshotDbFixtures.dump(db)
        val bytes = McqBackupFormat.write(
            manifest = dump.manifest.copy(
                format = McqBackupFormat.FORMAT,
                version = McqBackupFormat.VERSION
            ),
            content = dump.content,
            study = dump.study,
            settings = SnapshotDbFixtures.settings
        )
        db.bookmarkDao().add(BookmarkEntity("marker"))

        var appliedSettings: McqBackupFormat.SettingsFile? = null
        var appliedInProgress: String? = null
        val report = BackupRestorer(db).restoreStreaming(
            bytes.inputStream(),
            applySettings = { appliedSettings = it },
            applyInProgress = { appliedInProgress = it }
        )
        assertEquals(SnapshotDbFixtures.settings, appliedSettings)
        assertEquals(SnapshotDbFixtures.IN_PROGRESS, appliedInProgress)
        val after = SnapshotDbFixtures.dump(db)
        assertEquals(dump.content, after.content)
        assertEquals(dump.study, after.study)
        assertTrue(report.contains("Restored 1 papers, 2 questions"))
    }

    @Test
    fun listSnapshotsReturnsPickerEntriesNewestFirstWithBlobState() = runBlocking {
        val first = manager.writeSnapshot() as SnapshotWriteResult.Written
        now += 3_600_000
        inProgress = """{"paperId":"paper-1","index":5}"""
        val second = manager.writeSnapshot() as SnapshotWriteResult.Written
        // A foreign file is ignored.
        folder.put("notes.txt", "not a snapshot".toByteArray())

        val entries = manager.listSnapshots()
        assertEquals(listOf(second.snapshotName, first.snapshotName), entries.map { it.name })
        val newest = entries.first()
        assertEquals(second.contentBlobName, newest.contentBlobName)
        assertTrue(newest.contentBlobPresent)
        assertEquals(folder.bytes(second.contentBlobName)!!.size.toLong(), newest.contentBlobSizeBytes)
        assertEquals(second.contentHash, newest.contentHash)
        assertEquals(1, newest.papers)
        assertEquals(2, newest.questions)
        assertEquals(1, newest.attempts)
        assertTrue(newest.bookmarks >= 1)

        // Remove the content blob: listed as missing, restore fails cleanly.
        folder.delete(second.contentBlobName)
        val listedAgain = manager.listSnapshots().first { it.name == second.snapshotName }
        assertFalse(listedAgain.contentBlobPresent)
        val error = runCatching { manager.restoreSnapshot(second.snapshotName) }.exceptionOrNull()
        assertTrue(error is com.mcqapp.data.backup.SnapshotFormat.Invalid)
    }

    @Test
    fun corruptExistingContentBlobIsRewrittenBeforeBeingTrusted() = runBlocking {
        val first = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertTrue(first.contentBlobWritten)
        val blobTemp = SnapshotNaming.tempName(first.contentBlobName)
        val tempWritesBefore = folder.writes.count { it == blobTemp }
        // Truncated/garbage blob under the right name must not be trusted.
        folder.put(first.contentBlobName, byteArrayOf(1, 2, 3, 4))

        now += 1_000
        val second = manager.writeSnapshot()
        assertTrue(second is SnapshotWriteResult.Unchanged || second is SnapshotWriteResult.Written)
        assertTrue(
            "the corrupt blob must be rewritten",
            folder.writes.count { it == blobTemp } > tempWritesBefore
        )
        val repaired = com.mcqapp.data.backup.SnapshotFormat
            .readContentManifest(folder.bytes(first.contentBlobName)!!.inputStream())
        assertEquals(first.contentHash, repaired.contentHash)
        // And the restored library is intact.
        manager.restoreSnapshot(first.snapshotName)
        assertNotNull(db.questionDao().getCategoryIdById("q-1"))
    }

    @Test
    fun readableManifestWithTruncatedContentBlobIsDetectedAndRewritten() = runBlocking {
        val first = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertTrue(first.contentBlobWritten)

        // Change the library so the next snapshot's content hash differs from
        // prefs.lastContentHash — the state left by a direct-write fallback
        // killed before success was recorded.
        val repository = McqRepository(db, context)
        repository.saveQuestion(
            Question(
                id = "q-killed",
                categoryId = "cat-root",
                text = "Added before a killed write?",
                options = listOf(QuestionOption("a", "Yes"), QuestionOption("b", "No")),
                correctOptionIds = setOf("a")
            )
        )
        val contentFile = File(workDir, "killed-content.json")
        FileOutputStream(contentFile).use { out ->
            val writer = BufferedWriter(OutputStreamWriter(out, Charsets.UTF_8), 1 shl 14)
            Exporter(db).exportAllTo(
                writer,
                withScheduling = false,
                withBookmarks = false,
                withAttempts = false
            )
            writer.flush()
        }
        val newHash = SnapshotFormat.sha256Hex(contentFile)
        val contentText = contentFile.readText()
        val truncatedBlob = buildContentArchive(
            manifest = SnapshotFormat.ContentManifest(
                contentHash = newHash,
                exportedAt = now,
                appVersion = "test-1.0",
                dbVersion = 30,
                papers = 1,
                questions = 3
            ),
            contentJson = contentText.take(contentText.length / 2).toByteArray(Charsets.UTF_8)
        )
        val newBlobName = SnapshotNaming.contentBlobName(newHash)
        folder.put(newBlobName, truncatedBlob)

        now += 3_600_000
        val second = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertTrue(
            "a readable manifest with a truncated content payload must be rewritten",
            second.contentBlobWritten
        )
        assertEquals(newHash, second.contentHash)
        val repaired = folder.bytes(newBlobName)!!
        val zip = SnapshotFormat.SnapshotZip(repaired.inputStream())
        try {
            val manifest = SnapshotFormat.readContentHead(zip)
            assertEquals(newHash, manifest.contentHash)
            assertEquals(newHash, SnapshotFormat.sha256Hex(zip.stream()))
        } finally {
            zip.close()
        }
        manager.restoreSnapshot(second.snapshotName)
        assertNotNull(db.questionDao().getCategoryIdById("q-killed"))
    }

    @Test
    fun permissionLossAtWriteCancelsTheHourlyJob() = runBlocking {
        var cancelled = false
        val guarded = SnapshotManager(
            db = db,
            prefs = prefs,
            storageFactory = { folder },
            cacheDir = File(workDir, "cache").apply { mkdirs() },
            appVersion = "test-1.0",
            readSettings = { settings },
            readInProgress = { inProgress },
            clock = { now },
            zone = ZoneOffset.UTC,
            onAccessLost = { cancelled = true }
        )
        folder.permitted = false
        val result = guarded.writeSnapshot() as SnapshotWriteResult.Failed
        assertEquals(com.mcqapp.data.snapshot.SnapshotFailure.PERMISSION_LOST, result.reason)
        assertTrue("permission loss must cancel the scheduled job", cancelled)
    }

    @Test
    fun gradingSettingsChangeDuringExportAbortsSnapshotWithoutPartialFiles() = runBlocking {
        val guardA = McqBackupFormat.SettingsFile(
            preferences = mapOf(
                "ladder_version" to McqBackupFormat.PreferenceEntry("int", JsonPrimitive(1))
            )
        )
        val guardB = McqBackupFormat.SettingsFile(
            preferences = mapOf(
                "ladder_version" to McqBackupFormat.PreferenceEntry("int", JsonPrimitive(2))
            )
        )
        var reads = 0
        var stable = false
        val guarded = SnapshotManager(
            db = db,
            prefs = prefs,
            storageFactory = { folder },
            cacheDir = File(workDir, "cache").apply { mkdirs() },
            appVersion = "test-1.0",
            readSettings = {
                reads++
                if (stable) guardB else if (reads == 1) guardA else guardB
            },
            readInProgress = { inProgress },
            clock = { now },
            zone = ZoneOffset.UTC
        )
        val failed = guarded.writeSnapshot()
        assertTrue("snapshot must abort when grading settings moved: $failed",
            failed is SnapshotWriteResult.Failed)
        failed as SnapshotWriteResult.Failed
        assertEquals(com.mcqapp.data.snapshot.SnapshotFailure.SNAPSHOT_ERROR, failed.reason)
        assertTrue("no partial snapshot may be left in the folder", folder.names().isEmpty())
        assertTrue(
            "the failure reason must name the guard",
            prefs.state().lastError?.contains("Grading settings") == true
        )
        assertTrue(
            "cache temp files must be cleaned up",
            File(workDir, "cache").listFiles().orEmpty().none {
                it.name.startsWith("snapshot-")
            }
        )

        // Once the settings stay put, the next run retries and succeeds.
        stable = true
        val retried = guarded.writeSnapshot()
        assertTrue("retry must write after the guard passes: $retried",
            retried is SnapshotWriteResult.Written)
        assertEquals(1, folder.names().count { SnapshotNaming.parseProgressName(it) != null })
    }

    @Test
    fun restoreIntoEmptyDatabaseBringsBackContentStudySettingsAndInProgress() = runBlocking {
        val written = manager.writeSnapshot() as SnapshotWriteResult.Written
        val expected = SnapshotDbFixtures.dump(db)
        val progressBytes = folder.bytes(written.snapshotName)!!
        val contentBytes = folder.bytes(written.contentBlobName)!!
        val empty = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            var appliedSettings: McqBackupFormat.SettingsFile? = null
            var appliedInProgress: String? = null
            val report = BackupRestorer(empty).restoreSnapshot(
                progressBytes.inputStream(),
                contentBytes.inputStream(),
                applySettings = { appliedSettings = it },
                applyInProgress = { appliedInProgress = it }
            )
            assertEquals(settings, appliedSettings)
            assertEquals(inProgress, appliedInProgress)
            val restored = SnapshotDbFixtures.dump(empty)
            assertEquals(expected.content, restored.content)
            assertEquals(expected.study, restored.study)
            assertEquals(1, empty.bookmarkDao().getAll().size)
            assertEquals(1, empty.attemptDao().countAll())
            assertTrue(report.contains("Restored 1 papers, 2 questions"))
        } finally {
            empty.close()
        }
    }

    @Test
    fun restoringTheLatestThenTheFirstSnapshotReturnsMutatedThenOriginalState() = runBlocking {
        val originalSettings = settings
        val originalInProgress = inProgress
        val originalCard = db.cardStateDao().get("paper-1", "q-1")!!
        val before = SnapshotDbFixtures.dump(db)
        val first = manager.writeSnapshot() as SnapshotWriteResult.Written

        // Progress-only mutation: study, bookmark, attempt, settings, resume.
        db.cardStateDao().upsert(originalCard.copy(ease = 9.5, reps = 42))
        db.reviewLogDao().insert(
            ReviewLogEntity(
                paperId = "paper-1",
                questionId = "q-2",
                rating = 4,
                reviewedAt = 1_800_000_111_000
            )
        )
        db.bookmarkDao().add(BookmarkEntity("q-1"))
        db.attemptDao().insertAttempt(
            AttemptEntity(
                paperId = "paper-1",
                title = "Mutated attempt",
                totalQuestions = 1,
                correctCount = 1,
                wrongCount = 0,
                skippedCount = 0,
                score = 1.0,
                maxScore = 1.0,
                durationSeconds = 10,
                finishedAt = 1_800_000_222_000
            )
        )
        settings = McqBackupFormat.SettingsFile(
            preferences = mapOf(
                "theme_mode" to McqBackupFormat.PreferenceEntry("string", JsonPrimitive("dark"))
            )
        )
        inProgress = """{"paperId":"paper-1","index":9}"""
        val mutated = SnapshotDbFixtures.dump(db, inProgress)
        assertNotEquals(before.study, mutated.study)

        now += 3_600_000
        val second = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertFalse("progress-only change reuses the content blob", second.contentBlobWritten)
        assertNotEquals(first.snapshotName, second.snapshotName)

        var appliedSettings: McqBackupFormat.SettingsFile? = null
        var appliedInProgress: String? = null
        manager.restoreSnapshot(
            second.snapshotName,
            applySettings = { appliedSettings = it },
            applyInProgress = { appliedInProgress = it }
        )
        assertEquals(settings, appliedSettings)
        assertEquals(inProgress, appliedInProgress)
        val afterSecond = SnapshotDbFixtures.dump(db, inProgress)
        assertEquals(mutated.content, afterSecond.content)
        assertEquals(mutated.study, afterSecond.study)
        assertEquals(9.5, db.cardStateDao().get("paper-1", "q-1")!!.ease, 0.0001)
        assertTrue("the mutated bookmark must be back", db.bookmarkDao().getAll().contains("q-1"))
        assertTrue(
            "the mutated attempt must be back",
            db.attemptDao().getAllAttempts().any { it.title == "Mutated attempt" }
        )

        appliedSettings = null
        appliedInProgress = null
        manager.restoreSnapshot(
            first.snapshotName,
            applySettings = { appliedSettings = it },
            applyInProgress = { appliedInProgress = it }
        )
        assertEquals(originalSettings, appliedSettings)
        assertEquals(originalInProgress, appliedInProgress)
        val afterFirst = SnapshotDbFixtures.dump(db, originalInProgress)
        assertEquals(before.content, afterFirst.content)
        assertEquals(before.study, afterFirst.study)
        assertEquals(originalCard.ease, db.cardStateDao().get("paper-1", "q-1")!!.ease, 0.0001)
        assertFalse("the later bookmark must be gone", db.bookmarkDao().getAll().contains("q-1"))
        assertTrue(
            "the original bookmark must be back",
            db.bookmarkDao().getAll().contains("q-2")
        )
        assertTrue(
            "the later attempt must be gone",
            db.attemptDao().getAllAttempts().none { it.title == "Mutated attempt" }
        )
    }

    @Test
    fun attemptChangeCreatesANewProgressSnapshotAndSurvivesRestore() = runBlocking {
        val first = manager.writeSnapshot() as SnapshotWriteResult.Written
        db.attemptDao().insertAttempt(
            AttemptEntity(
                paperId = "paper-1",
                title = "Attempt added later",
                totalQuestions = 2,
                correctCount = 2,
                wrongCount = 0,
                skippedCount = 0,
                score = 2.0,
                maxScore = 2.0,
                durationSeconds = 20,
                finishedAt = 1_800_000_333_000
            )
        )
        now += 3_600_000
        val second = manager.writeSnapshot() as SnapshotWriteResult.Written
        assertFalse("an attempt change does not rewrite the content blob", second.contentBlobWritten)
        assertNotEquals(first.snapshotName, second.snapshotName)

        manager.restoreSnapshot(first.snapshotName)
        assertTrue(
            db.attemptDao().getAllAttempts().none { it.title == "Attempt added later" }
        )
        manager.restoreSnapshot(second.snapshotName)
        assertTrue(
            db.attemptDao().getAllAttempts().any { it.title == "Attempt added later" }
        )
    }

    @Test
    fun largeAttemptHistoryOverTheSmallPartCapWritesAndRestores() = runBlocking {
        val longTitle = "A".repeat(50_000)
        val extra = 180
        for (i in 0 until extra) {
            db.attemptDao().insertAttempt(
                AttemptEntity(
                    paperId = "paper-1",
                    title = "$i-$longTitle",
                    totalQuestions = 0,
                    correctCount = 0,
                    wrongCount = 0,
                    skippedCount = 0,
                    score = 0.0,
                    maxScore = 0.0,
                    durationSeconds = 1,
                    finishedAt = 1_700_000_100_000L + i
                )
            )
        }
        val expectedCount = 1 + extra
        // Sanity: the serialized attempts payload is over the 8 MB small-part
        // cap that the old whole-progress part was limited by.
        assertTrue(
            extra.toLong() * longTitle.length > SnapshotFormat.MAX_PART_BYTES
        )
        val written = manager.writeSnapshot()
        assertTrue("a large attempt history must snapshot: $written",
            written is SnapshotWriteResult.Written)
        written as SnapshotWriteResult.Written
        val report = manager.restoreSnapshot(written.snapshotName)
        assertEquals(expectedCount, db.attemptDao().countAll())
        val titles = db.attemptDao().getAllAttempts().map { it.title }
        assertTrue("the long attempt history must survive restore",
            titles.any { it.startsWith("${extra - 1}-") })
        assertTrue(report.contains(", $expectedCount attempts"))
    }
}
