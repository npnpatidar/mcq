package com.mcqapp.data.snapshot

import android.content.Context
import androidx.core.net.toUri
import com.mcqapp.BuildConfig
import com.mcqapp.data.SafeZip
import com.mcqapp.data.backup.BackupRestorer
import com.mcqapp.data.backup.BackupSource
import com.mcqapp.data.backup.McqBackupFormat
import com.mcqapp.data.backup.RestorePartial
import com.mcqapp.data.backup.RestorePartialCopy
import com.mcqapp.data.backup.SnapshotFormat
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.repository.gradingGuard
import com.mcqapp.util.Logger
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.time.ZoneId
import java.util.UUID

/** Why a snapshot write did not produce a folder update. */
enum class SnapshotFailure {
    NO_FOLDER,
    PERMISSION_LOST,
    STORAGE,
    SNAPSHOT_ERROR
}

sealed interface SnapshotWriteResult {
    /** A new progress snapshot was written (and the content blob if it changed). */
    data class Written(
        val snapshotName: String,
        val contentHash: String,
        val snapshotBytes: Long,
        val contentBlobName: String,
        val contentBlobWritten: Boolean,
        val prunedProgress: Int,
        val prunedContent: Int
    ) : SnapshotWriteResult

    /** Nothing changed since the last snapshot; no file was written. */
    data class Unchanged(
        val snapshotName: String,
        val contentHash: String
    ) : SnapshotWriteResult

    data class Failed(
        val reason: SnapshotFailure,
        val message: String
    ) : SnapshotWriteResult
}

/** Pure change-detection rule, separated so it is directly JVM-testable. */
data class SnapshotWriteDecision(
    val writeContentBlob: Boolean,
    val writeProgressSnapshot: Boolean
)

object SnapshotWritePlan {
    fun decide(
        contentHash: String,
        progressHash: String,
        lastContentHash: String?,
        lastProgressHash: String?,
        lastSnapshotName: String?,
        folderNames: Set<String>,
        blobValid: Boolean = true
    ): SnapshotWriteDecision {
        val blobName = SnapshotNaming.contentBlobName(contentHash)
        // A blob present by name alone is not enough: the caller validates it
        // is readable and its manifest matches contentHash and passes false
        // when it must be rewritten.
        val blobPresent = blobValid && blobName in folderNames
        val snapshotPresent = lastSnapshotName != null && lastSnapshotName in folderNames
        val unchanged = contentHash == lastContentHash &&
            progressHash == lastProgressHash &&
            snapshotPresent
        // The blob is written whenever the folder does not have it, even if
        // the hash matches the last recorded one (someone may have deleted it
        // outside the app). If only the blob was missing, the progress
        // snapshot still points at the same hash and need not be rewritten.
        return SnapshotWriteDecision(
            writeContentBlob = !blobPresent,
            writeProgressSnapshot = !unchanged
        )
    }

    /**
     * The next whole-second timestamp (UTC) whose progress name is free. Two
     * changed snapshots within the same second must not overwrite each other.
     */
    fun nextProgressTimestamp(nowMs: Long, deviceId: String, takenNames: Set<String>): Long {
        var t = nowMs
        repeat(3600) {
            if (SnapshotNaming.progressName(deviceId, t) !in takenNames) return t
            t += 1000L
        }
        return t
    }
}

/**
 * Orchestrates split snapshots in a user-chosen folder: builds the split
 * payloads, writes changed blobs/snapshots, prunes retention, lists the
 * restore picker's entries and restores a pair. All folder writes are
 * single-flight so the hourly job and a manual run cannot race.
 */
class SnapshotManager(
    private val db: AppDatabase,
    private val prefs: SnapshotPreferences,
    private val storageFactory: (folderUri: String) -> SnapshotFolder,
    private val cacheDir: File,
    private val appVersion: String?,
    private val readSettings: suspend () -> McqBackupFormat.SettingsFile = { McqBackupFormat.SettingsFile() },
    private val readInProgress: suspend () -> String? = { null },
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Cancels the hourly job when the folder's access is lost mid-run. */
    private val onAccessLost: () -> Unit = {}
) {
    private val operationMutex = Mutex()

    fun stateFlow(): Flow<SnapshotState> = prefs.stateFlow()

    suspend fun state(): SnapshotState = withContext(ioDispatcher) { prefs.state() }

    /**
     * Changing the configured folder is serialized with snapshot writes and
     * restores through [operationMutex], so an in-flight job cannot record a
     * success against the folder this call just replaced or removed.
     */
    suspend fun setFolderUri(uri: String?) = operationMutex.withLock {
        withContext(ioDispatcher) { prefs.setFolderUri(uri) }
    }

    suspend fun checkFolderPermission(): Boolean = withContext(ioDispatcher) {
        val uri = prefs.folderUri() ?: return@withContext false
        runCatching { storageFactory(uri).permissionHeld() }.getOrDefault(false)
    }

    suspend fun folderDisplayName(): String? = withContext(ioDispatcher) {
        val uri = prefs.folderUri() ?: return@withContext null
        runCatching { storageFactory(uri).displayName() }.getOrNull()
    }

    /**
     * Writes a snapshot pair if anything changed. Never throws for an ordinary
     * folder/permission/provider failure: records [SnapshotState.lastError]
     * and returns [SnapshotWriteResult.Failed].
     */
    suspend fun writeSnapshot(): SnapshotWriteResult = operationMutex.withLock {
        withContext(ioDispatcher) {
            val now = clock()
            val folderUri = prefs.folderUri()
            if (folderUri.isNullOrBlank()) {
                return@withContext recordFailure(
                    SnapshotFailure.NO_FOLDER,
                    "No snapshot folder is configured."
                )
            }
            val folder = try {
                storageFactory(folderUri)
            } catch (e: Exception) {
                return@withContext recordFailure(
                    SnapshotFailure.STORAGE,
                    e.message ?: "The snapshot folder is not available."
                )
            }
            if (!folder.permissionHeld()) {
                return@withContext recordFailure(
                    SnapshotFailure.PERMISSION_LOST,
                    "The snapshot folder permission was lost."
                )
            }
            val folderName = runCatching { folder.displayName() }.getOrNull()
            if (folderName == null) {
                return@withContext recordFailure(
                    SnapshotFailure.STORAGE,
                    "The snapshot folder no longer exists.",
                    accessLost = true
                )
            }
            val nonce = UUID.randomUUID().toString()
            val contentTemp = File(cacheDir, SnapshotNaming.cacheTempName("content", nonce))
            val studyTemp = File(cacheDir, SnapshotNaming.cacheTempName("study", nonce))
            val progressTemp = File(cacheDir, SnapshotNaming.cacheTempName("progress", nonce))
            val attemptsTemp = File(cacheDir, SnapshotNaming.cacheTempName("attempts", nonce))
            val contentZipTemp = File(cacheDir, SnapshotNaming.cacheTempName("content-zip", nonce))
            val progressZipTemp = File(cacheDir, SnapshotNaming.cacheTempName("progress-zip", nonce))
            var contentBlobWritten = false
            var progressWritten = false
            var blobName = ""
            var blobExistedBefore = false
            try {
                cacheDir.mkdirs()
                val state = prefs.state()
                val deviceId = prefs.deviceId()
                val settings = readSettings()
                // Read once at the same instant as the settings snapshot and
                // embedded opaquely in study.json. The manual backup does the
                // same: it is a point-in-time document, not part of the
                // grading pairing, so a session progress change during the
                // export leaves a consistent older document in this snapshot
                // and the next hourly run records the newer one; no guard is
                // needed for it.
                val inProgress = readInProgress()
                val settingsJson = SnapshotFormat.encodeSettings(settings)

                var contentHash = ""
                var dbVersion = 0
                var papers = 0
                var questions = 0
                var attemptsCount = 0
                var reviewsCount = 0
                var bookmarksCount = 0
                db.withTransaction {
                    dbVersion = db.openHelper.readableDatabase.version
                    // content.json: stable bank export without scheduling,
                    // bookmarks or attempts.
                    FileOutputStream(contentTemp).use { fos ->
                        val writer = BufferedWriter(
                            OutputStreamWriter(fos, Charsets.UTF_8), 1 shl 14
                        )
                        Exporter(db).exportAllTo(
                            writer,
                            withScheduling = false,
                            withBookmarks = false,
                            withAttempts = false
                        )
                        writer.flush()
                    }
                    papers = db.paperDao().getAll().size
                    questions = db.questionDao().countQuestions()
                    attemptsCount = db.attemptDao().countAll()
                    reviewsCount = db.reviewLogDao().countAll()
                    bookmarksCount = db.bookmarkDao().countAll()

                    // study.json: the exact Backup study payload, streamed.
                    val source = BackupSource(db)
                    val paperRows = db.paperDao().getAll()
                    FileOutputStream(studyTemp).use { fos ->
                        val writer = BufferedWriter(
                            OutputStreamWriter(fos, Charsets.UTF_8), 1 shl 14
                        )
                        McqBackupFormat.writeStudyRows(
                            w = writer,
                            cardState = { emit -> source.emitCards(emit) },
                            reviewLog = { emit -> source.emitReviews(emit) },
                            paperCreated = paperRows.map {
                                McqBackupFormat.PaperCreated(it.id, it.createdAt, it.sortOrder)
                            },
                            inProgressTest = inProgress,
                            panels = source.panels(),
                            blueprints = source.backupBlueprints(),
                            gradingVersions = source.gradingVersions(),
                            studySessions = source.studySessions()
                        )
                        writer.flush()
                    }
                    val exporter = Exporter(db)
                    // progress.json: bookmarks only; bounded and small.
                    FileOutputStream(progressTemp).use { fos ->
                        val writer = BufferedWriter(
                            OutputStreamWriter(fos, Charsets.UTF_8), 1 shl 14
                        )
                        writer.write("{\"bookmarks\":[")
                        exporter.writeBookmarks(writer)
                        writer.write("]}")
                        writer.flush()
                    }
                    // attempts.json: its own streamed array so a long attempt
                    // history is bounded by SafeZip's entry cap, not the small
                    // part cap.
                    FileOutputStream(attemptsTemp).use { fos ->
                        val writer = BufferedWriter(
                            OutputStreamWriter(fos, Charsets.UTF_8), 1 shl 14
                        )
                        writer.write("[")
                        exporter.writeAttempts(writer)
                        writer.write("]")
                        writer.flush()
                    }
                }
                contentHash = SnapshotFormat.sha256Hex(contentTemp)
                if (contentTemp.length() > SafeZip.MAX_ENTRY_BYTES) {
                    throw SnapshotFormat.TooLargeException(
                        true, (SafeZip.MAX_ENTRY_BYTES / (1024 * 1024)).toInt()
                    )
                }
                if (studyTemp.length() > SafeZip.MAX_ENTRY_BYTES) {
                    throw SnapshotFormat.TooLargeException(
                        true, (SafeZip.MAX_ENTRY_BYTES / (1024 * 1024)).toInt()
                    )
                }
                if (attemptsTemp.length() > SafeZip.MAX_ENTRY_BYTES) {
                    throw SnapshotFormat.TooLargeException(
                        true, (SafeZip.MAX_ENTRY_BYTES / (1024 * 1024)).toInt()
                    )
                }
                if (progressTemp.length() > SnapshotFormat.MAX_PART_BYTES) {
                    throw SnapshotFormat.TooLargeException(
                        true, (SnapshotFormat.MAX_PART_BYTES / (1024 * 1024)).toInt()
                    )
                }
                if (settingsJson.size > SnapshotFormat.MAX_PART_BYTES) {
                    throw SnapshotFormat.TooLargeException(
                        true, (SnapshotFormat.MAX_PART_BYTES / (1024 * 1024)).toInt()
                    )
                }
                // Same invariant as the manual backup: the settings snapshot
                // and the study rows streamed above must describe one grading
                // instant. The screen stays interactive during a long export; if
                // a cut save or rule switch landed in it, refuse before touching
                // the folder so the next hourly run retries cleanly.
                if (readSettings().gradingGuard() != settings.gradingGuard()) {
                    throw GradingSettingsMovedException()
                }
                val progressHash = studyTemp.inputStream().use { studyIn ->
                    progressTemp.inputStream().use { progressIn ->
                        attemptsTemp.inputStream().use { attemptsIn ->
                            SnapshotFormat.progressHash(
                                studyIn, progressIn, settingsJson, attemptsIn
                            )
                        }
                    }
                }

                val fileEntries = folder.list()
                val filesByName = fileEntries.associateBy { it.name }
                blobName = SnapshotNaming.contentBlobName(contentHash)
                val existingBlob = filesByName[blobName]
                // Full payload verification is reserved for two cases: a blob
                // the recorded state has never confirmed (contentHash differs
                // from lastContentHash, which covers a direct-write fallback
                // killed/truncated after its manifest was written, because
                // lastContentHash is only recorded after a complete write),
                // and the read-back after any write below. When the recorded
                // content hash already matches, an earlier successful run
                // verified that exact blob and the hourly path only checks its
                // manifest, avoiding re-hashing a large library every hour.
                val verifyExistingPayload = contentHash != state.lastContentHash
                val existingBlobValid = existingBlob != null &&
                    contentBlobValid(
                        folder,
                        existingBlob,
                        blobName,
                        contentHash,
                        verifyPayload = verifyExistingPayload
                    )
                val folderNames = filesByName.keys
                val decision = SnapshotWritePlan.decide(
                    contentHash = contentHash,
                    progressHash = progressHash,
                    lastContentHash = state.lastContentHash,
                    lastProgressHash = state.lastProgressHash,
                    lastSnapshotName = state.lastSnapshotName,
                    folderNames = folderNames,
                    blobValid = existingBlobValid
                )
                blobExistedBefore = existingBlobValid

                if (decision.writeContentBlob) {
                    val contentManifest = SnapshotFormat.ContentManifest(
                        contentHash = contentHash,
                        exportedAt = now,
                        appVersion = appVersion,
                        dbVersion = dbVersion,
                        papers = papers,
                        questions = questions
                    )
                    // Build the replacement temp before deleting anything: a
                    // failure here must not destroy the existing blob (even
                    // one that failed validation transiently).
                    FileOutputStream(contentZipTemp).use { out ->
                        SnapshotFormat.writeContentArchive(
                            output = out,
                            manifest = contentManifest,
                            content = { target ->
                                contentTemp.inputStream().use { it.copyTo(target) }
                            }
                        )
                    }
                    // Delete a known-invalid existing blob only now, just
                    // before rewriting it.
                    if (existingBlob != null && !existingBlobValid) {
                        runCatching { folder.delete(existingBlob) }
                    }
                    // Write, then read back the whole blob (manifest plus
                    // content payload, including after a non-atomic direct
                    // fallback) so a provider that accepted the bytes but
                    // cannot return them is never trusted.
                    var blobValid = false
                    for (attempt in 0 until 2) {
                        if (attempt > 0) {
                            runCatching { folder.delete(blobName) }
                        }
                        folder.writeAtomically(blobName) { contentZipTemp.inputStream() }
                        contentBlobWritten = true
                        blobValid = contentBlobValid(
                            folder,
                            null,
                            blobName,
                            contentHash,
                            verifyPayload = true
                        )
                        if (blobValid) break
                    }
                    if (!blobValid) {
                        throw SnapshotStorageException(
                            "The saved content file could not be read back."
                        )
                    }
                }

                if (decision.writeProgressSnapshot) {
                    val snapshotTime = SnapshotWritePlan.nextProgressTimestamp(
                        now, deviceId, folderNames
                    )
                    val snapshotName = SnapshotNaming.progressName(deviceId, snapshotTime)
                    val progressManifest = SnapshotFormat.ProgressManifest(
                        contentHash = contentHash,
                        deviceId = deviceId,
                        exportedAt = snapshotTime,
                        appVersion = appVersion,
                        dbVersion = dbVersion,
                        papers = papers,
                        questions = questions,
                        attempts = attemptsCount,
                        reviews = reviewsCount,
                        bookmarks = bookmarksCount
                    )
                    val progressBytes = progressTemp.readBytes()
                    FileOutputStream(progressZipTemp).use { out ->
                        SnapshotFormat.writeProgressArchive(
                            output = out,
                            manifest = progressManifest,
                            progressJson = progressBytes,
                            settingsJson = settingsJson,
                            study = { target ->
                                studyTemp.inputStream().use { it.copyTo(target) }
                            },
                            attempts = { target ->
                                attemptsTemp.inputStream().use { it.copyTo(target) }
                            }
                        )
                    }
                    val snapshotBytes = progressZipTemp.length()
                    folder.writeAtomically(snapshotName) { progressZipTemp.inputStream() }
                    progressWritten = true
                    val prune = runCatching {
                        pruneSnapshotFolder(folder, now, contentHash, zone)
                    }.onFailure {
                        Logger.w("SNAPSHOT", "Pruning snapshots failed after a successful write", it)
                    }.getOrNull()
                    // A failed status write must not be reported as a
                    // successful run: the outer catch records the failure and
                    // the next run retries.
                    prefs.recordWritten(
                        snapshotName = snapshotName,
                        snapshotAt = snapshotTime,
                        snapshotBytes = snapshotBytes,
                        contentHash = contentHash,
                        progressHash = progressHash
                    )
                    Logger.i(
                        "SNAPSHOT",
                        "Wrote $snapshotName (${snapshotBytes}B, content " +
                            contentHash.take(16) + (if (contentBlobWritten) " written" else " reused") + ")"
                    )
                    SnapshotWriteResult.Written(
                        snapshotName = snapshotName,
                        contentHash = contentHash,
                        snapshotBytes = snapshotBytes,
                        contentBlobName = blobName,
                        contentBlobWritten = contentBlobWritten,
                        prunedProgress = prune?.deletedProgress?.size ?: 0,
                        prunedContent = prune?.deletedContent?.size ?: 0
                    )
                } else {
                    val prune = runCatching {
                        pruneSnapshotFolder(folder, now, contentHash, zone)
                    }.onFailure {
                        Logger.w("SNAPSHOT", "Pruning snapshots failed after a skip", it)
                    }.getOrNull()
                    prefs.recordChecked(now)
                    val last = state.lastSnapshotName
                    if (last == null) {
                        // decide() only skips when a snapshot name is present.
                        throw IllegalStateException("Unchanged decision without a snapshot name")
                    }
                    Logger.i("SNAPSHOT", "Progress unchanged; keeping $last")
                    SnapshotWriteResult.Unchanged(
                        snapshotName = last,
                        contentHash = contentHash
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!progressWritten && contentBlobWritten && !blobExistedBefore) {
                    runCatching { folder.delete(blobName) }
                }
                val permissionLostNow = runCatching { !folder.permissionHeld() }
                    .getOrDefault(false)
                val folderGoneNow = e is SnapshotStorageException &&
                    runCatching { folder.displayName() }.getOrNull() == null
                val reason = when {
                    e is SnapshotStorageException && permissionLostNow ->
                        SnapshotFailure.PERMISSION_LOST
                    e is SnapshotStorageException -> SnapshotFailure.STORAGE
                    else -> SnapshotFailure.SNAPSHOT_ERROR
                }
                recordFailure(
                    reason,
                    e.message ?: e.javaClass.simpleName,
                    accessLost = folderGoneNow
                )
            } finally {
                listOf(
                    contentTemp, studyTemp, progressTemp, attemptsTemp,
                    contentZipTemp, progressZipTemp
                ).forEach { runCatching { it.delete() } }
            }
        }
    }

    private class GradingSettingsMovedException : Exception(
        "Grading settings changed while the snapshot was being written; " +
            "the next hourly run will retry."
    )

    private suspend fun contentBlobValid(
        folder: SnapshotFolder,
        file: SnapshotFile?,
        name: String,
        expectedHash: String,
        verifyPayload: Boolean
    ): Boolean = try {
        val stream = if (file != null) folder.read(file) else folder.read(name)
        stream.use { input ->
            SnapshotFormat.SnapshotZip(input).use { zip ->
                val manifest = SnapshotFormat.readContentHead(zip)
                when {
                    manifest.contentHash != expectedHash -> false
                    !verifyPayload -> true
                    // Stream content.json through the digest; never hold the
                    // payload in memory.
                    else -> SnapshotFormat.sha256Hex(zip.stream()) == expectedHash
                }
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private suspend fun recordFailure(
        reason: SnapshotFailure,
        message: String,
        accessLost: Boolean = false
    ): SnapshotWriteResult {
        Logger.w("SNAPSHOT", "Snapshot write failed ($reason): $message")
        if (reason == SnapshotFailure.PERMISSION_LOST || accessLost) {
            runCatching { onAccessLost() }
                .onFailure { Logger.w("SNAPSHOT", "Could not cancel the snapshot job", it) }
        }
        runCatching { prefs.recordError(message) }
            .onFailure { Logger.e("SNAPSHOT", "Could not record snapshot error", it) }
        return SnapshotWriteResult.Failed(reason, message)
    }

    /**
     * Entries for the restore picker. Foreign files and unreadable snapshots
     * are skipped; sorted newest first. Returns empty when no folder is
     * configured, permission was lost, or the folder cannot be listed.
     */
    suspend fun listSnapshots(): List<SnapshotListEntry> = withContext(ioDispatcher) {
        val folderUri = prefs.folderUri() ?: return@withContext emptyList()
        val folder = runCatching { storageFactory(folderUri) }.getOrNull()
            ?: return@withContext emptyList()
        if (!runCatching { folder.permissionHeld() }.getOrDefault(false)) {
            return@withContext emptyList()
        }
        val files = try {
            folder.list()
        } catch (e: Exception) {
            Logger.w("SNAPSHOT", "Could not list snapshot folder", e)
            return@withContext emptyList()
        }
        val byName = files.associateBy { it.name }
        val out = ArrayList<SnapshotListEntry>()
        for (file in files) {
            if (SnapshotNaming.parseProgressName(file.name) == null) continue
            val manifest = try {
                folder.read(file).use { SnapshotFormat.readProgressManifest(it) }
            } catch (e: Exception) {
                Logger.w("SNAPSHOT", "Skipping unreadable snapshot ${file.name}", e)
                continue
            }
            val blobName = runCatching { SnapshotNaming.contentBlobName(manifest.contentHash) }
                .getOrNull() ?: continue
            val blob = byName[blobName]
            out += SnapshotListEntry(
                name = file.name,
                exportedAt = manifest.exportedAt,
                deviceId = manifest.deviceId,
                papers = manifest.papers,
                questions = manifest.questions,
                reviews = manifest.reviews,
                attempts = manifest.attempts,
                bookmarks = manifest.bookmarks,
                sizeBytes = file.sizeBytes,
                contentHash = manifest.contentHash,
                contentBlobName = blobName,
                contentBlobPresent = blob != null,
                contentBlobSizeBytes = blob?.sizeBytes
            )
        }
        out.sortedWith(SnapshotListEntry.NEWEST_FIRST)
    }

    /**
     * Restores the named progress snapshot from the configured folder. The
     * content blob is resolved from the snapshot's manifest; a missing blob is
     * a clean [SnapshotFormat.Invalid]. Read-only folder errors surface as
     * [SnapshotStorageException]; malformed archives as [SnapshotFormat.Invalid].
     */
    suspend fun restoreSnapshot(
        name: String,
        updateAnswersOnDuplicate: Boolean = false,
        applySettings: suspend (McqBackupFormat.SettingsFile) -> Unit = {},
        applyInProgress: suspend (String?) -> Unit = {},
        renderPartialNote: (List<RestorePartial>) -> String = { RestorePartialCopy.fallback(it) }
    ): String = operationMutex.withLock {
        withContext(ioDispatcher) {
            val folderUri = prefs.folderUri()
                ?: throw SnapshotStorageException("No snapshot folder is configured.")
            val folder = storageFactory(folderUri)
            if (!folder.permissionHeld()) {
                throw SnapshotStorageException("The snapshot folder permission was lost.")
            }
            restoreSnapshotFrom(
                folder = folder,
                name = name,
                updateAnswersOnDuplicate = updateAnswersOnDuplicate,
                applySettings = applySettings,
                applyInProgress = applyInProgress,
                renderPartialNote = renderPartialNote
            )
        }
    }

    /** Folder-injected restore, usable directly by tests (and Phase 2). */
    suspend fun restoreSnapshotFrom(
        folder: SnapshotFolder,
        name: String,
        updateAnswersOnDuplicate: Boolean = false,
        applySettings: suspend (McqBackupFormat.SettingsFile) -> Unit = {},
        applyInProgress: suspend (String?) -> Unit = {},
        renderPartialNote: (List<RestorePartial>) -> String = { RestorePartialCopy.fallback(it) }
    ): String = withContext(ioDispatcher) {
        val manifest = folder.read(name).use { SnapshotFormat.readProgressManifest(it) }
        val blobName = try {
            SnapshotNaming.contentBlobName(manifest.contentHash)
        } catch (e: IllegalArgumentException) {
            throw SnapshotFormat.Invalid("The progress snapshot's content hash is invalid.")
        }
        if (!folder.exists(blobName)) {
            throw SnapshotFormat.Invalid(
                "The snapshot's content file $blobName is missing; it cannot be restored."
            )
        }
        folder.read(name).use { progressInput ->
            folder.read(blobName).use { contentInput ->
                BackupRestorer(db).restoreSnapshot(
                    progressInput = progressInput,
                    contentInput = contentInput,
                    updateAnswersOnDuplicate = updateAnswersOnDuplicate,
                    applySettings = applySettings,
                    applyInProgress = applyInProgress,
                    renderPartialNote = renderPartialNote
                )
            }
        }
    }

    companion object {
        fun production(
            context: Context,
            db: AppDatabase,
            readSettings: suspend () -> McqBackupFormat.SettingsFile = { McqBackupFormat.SettingsFile() },
            readInProgress: suspend () -> String? = { null }
        ): SnapshotManager {
            val appContext = context.applicationContext
            return SnapshotManager(
                db = db,
                prefs = SnapshotPreferences(appContext),
                storageFactory = { uri -> SafSnapshotFolder(appContext, uri.toUri()) },
                cacheDir = appContext.cacheDir,
                appVersion = BuildConfig.VERSION_NAME,
                readSettings = readSettings,
                readInProgress = readInProgress,
                onAccessLost = { SnapshotScheduler.cancel(appContext) }
            )
        }
    }
}
