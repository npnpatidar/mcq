package com.mcqapp.data.backup

import com.mcqapp.data.SafeZip
import com.mcqapp.data.ZipLimitException
import com.mcqapp.data.io.AttemptDto
import com.mcqapp.util.ImportTooLargeException
import com.mcqapp.util.readBounded
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The on-folder split snapshot format: a reusable content blob that only
 * changes when the library changes, plus a small progress snapshot per backup
 * run.
 *
 * Content blob (`content-<hash16>.zip`):
 *  - `manifest.json`  — format, version, full content hash, counts
 *  - `content.json`   — the bank export (no scheduling, no bookmarks, no
 *    attempts) so progress changes do not change the blob's hash
 *
 * Progress snapshot (`progress-<deviceId8>-<yyyyMMdd-HHmmss>.zip`):
 *  - `manifest.json`  — format, version, content hash it belongs to, counts
 *  - `progress.json`  — bookmarks only (small, bounded)
 *  - `settings.json`  — the preferences snapshot (small, bounded)
 *  - `attempts.json`  — attempts as a streamed JSON array of AttemptDto; can
 *    grow forever, so it is its own streamed entry under the SafeZip caps
 *  - `study.json`     — card_state/review_log/paperCreated/panels/blueprints/
 *    gradingVersions/studySessions/inProgressTest (streamed)
 *
 * Entry order in the progress archive is fixed by the writer as manifest,
 * progress, settings, attempts, study. The small parts come first so a restore
 * can validate the archive (and refuse a wrong format, version, missing part or
 * bad content hash) before touching the database, while the two potentially
 * large parts (attempts.json, study.json) are still streamed in bounded pages
 * after the content import. A zip re-packed with study.json first cannot be
 * restored single-pass and is refused cleanly.
 *
 * Determinism: every zip entry uses a fixed DOS timestamp and the progress
 * change hash covers the four payloads (not the manifest, whose exportedAt
 * changes every run), so an unchanged library + progress yields the same hash
 * and the hourly job skips writing a new file.
 */
object SnapshotFormat {

    const val CONTENT_FORMAT = "mcqapp-snapshot-content"
    const val PROGRESS_FORMAT = "mcqapp-snapshot-progress"
    const val VERSION = 1

    const val MANIFEST = "manifest.json"
    const val CONTENT = "content.json"
    const val PROGRESS = "progress.json"
    const val SETTINGS = "settings.json"
    const val ATTEMPTS = "attempts.json"
    const val STUDY = "study.json"

    /** Page size for streaming attempts.json into the restore session. */
    const val ATTEMPT_PAGE_SIZE = 25

    /**
     * Same bound the backup's small parts use: manifest, settings and
     * progress.json are held whole when decoded, so anything past this is a
     * corrupt or hostile file rather than a big snapshot. attempts.json,
     * study.json and content.json stream under [SafeZip]'s larger entry/total
     * caps.
     */
    const val MAX_PART_BYTES: Long = 8L * 1024 * 1024

    /**
     * 1980-01-01T00:00:00Z, the earliest representable DOS zip time. A fixed
     * entry timestamp makes two writes of the same payload byte-identical.
     */
    const val FIXED_ENTRY_TIME_MS: Long = 315532800000L

    val json: Json = McqBackupFormat.json

    private val HASH_RE = Regex("^[0-9a-f]{64}$")

    @Serializable
    data class ContentManifest(
        val format: String = CONTENT_FORMAT,
        val version: Int = VERSION,
        val contentHash: String = "",
        val exportedAt: Long = 0,
        val appVersion: String? = null,
        val dbVersion: Int = 0,
        val papers: Int = 0,
        val questions: Int = 0
    )

    @Serializable
    data class ProgressManifest(
        val format: String = PROGRESS_FORMAT,
        val version: Int = VERSION,
        val contentHash: String = "",
        val deviceId: String = "",
        val exportedAt: Long = 0,
        val appVersion: String? = null,
        val dbVersion: Int = 0,
        val papers: Int = 0,
        val questions: Int = 0,
        val attempts: Int = 0,
        val reviews: Int = 0,
        val bookmarks: Int = 0
    )

    /**
     * `progress.json`: the small progress that does not belong in the content
     * blob. Attempts live in their own streamed `attempts.json` entry because
     * they carry full question/result payloads and grow without bound.
     */
    @Serializable
    data class ProgressFile(
        val bookmarks: List<String> = emptyList()
    )

    class Invalid(message: String) : Exception(message)

    class TooLargeException(val entry: Boolean, limitMb: Int) :
        IOException(
            "Snapshot exceeds the ${limitMb} MB size limit${if (entry) " for one part" else ""}."
        )

    // --- hashes -----------------------------------------------------------

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    fun sha256Hex(file: File): String =
        file.inputStream().use { sha256Hex(it) }

    fun sha256Hex(input: InputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            md.update(buf, 0, n)
        }
        return md.digest().toHex()
    }

    /**
     * Hash of the progress snapshot's payload — study.json, progress.json,
     * attempts.json and settings.json, each prefixed with its name and a
     * separator. The manifest is deliberately excluded: its exportedAt changes
     * on every write, so hashing the archive bytes would defeat the
     * unchanged-progress skip.
     */
    fun progressHash(
        study: InputStream,
        progress: InputStream,
        settingsJson: ByteArray,
        attempts: InputStream
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        fun part(name: String, body: InputStream) {
            md.update(name.toByteArray(Charsets.UTF_8))
            md.update(0)
            while (true) {
                val n = body.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
            md.update(0)
        }
        // Does not close the caller's streams; the caller owns them.
        part(STUDY, study)
        part(PROGRESS, progress)
        part(ATTEMPTS, attempts)
        part(SETTINGS, settingsJson.inputStream())
        return md.digest().toHex()
    }

    /** Lowercase hex of a digest, for callers that hash a stream themselves. */
    internal fun hex(bytes: ByteArray): String = bytes.toHex()

    fun encodeSettings(settings: McqBackupFormat.SettingsFile): ByteArray =
        json.encodeToString(McqBackupFormat.SettingsFile.serializer(), settings)
            .toByteArray(Charsets.UTF_8)

    private fun ByteArray.toHex(): String {
        val chars = CharArray(size * 2)
        val digits = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xff
            chars[i * 2] = digits[v ushr 4]
            chars[i * 2 + 1] = digits[v and 0x0f]
        }
        return String(chars)
    }

    // --- validation -------------------------------------------------------

    fun validateProgressManifest(manifest: ProgressManifest): ProgressManifest {
        if (manifest.format != PROGRESS_FORMAT) {
            throw Invalid("Not an mcqapp progress snapshot (found format '${manifest.format}').")
        }
        if (manifest.version < 1) {
            throw Invalid("Unsupported progress snapshot version ${manifest.version}.")
        }
        if (manifest.version > VERSION) {
            throw Invalid(
                "This progress snapshot was made by a newer app version (format " +
                    "${manifest.version} vs $VERSION here). Update the app and try again."
            )
        }
        if (!HASH_RE.matches(manifest.contentHash)) {
            throw Invalid("The progress snapshot's content hash is invalid.")
        }
        if (manifest.deviceId.isBlank()) {
            throw Invalid("The progress snapshot is missing its device id.")
        }
        return manifest
    }

    fun validateContentManifest(manifest: ContentManifest): ContentManifest {
        if (manifest.format != CONTENT_FORMAT) {
            throw Invalid("Not an mcqapp content snapshot (found format '${manifest.format}').")
        }
        if (manifest.version < 1) {
            throw Invalid("Unsupported content snapshot version ${manifest.version}.")
        }
        if (manifest.version > VERSION) {
            throw Invalid(
                "This content snapshot was made by a newer app version (format " +
                    "${manifest.version} vs $VERSION here). Update the app and try again."
            )
        }
        if (!HASH_RE.matches(manifest.contentHash)) {
            throw Invalid("The content snapshot's content hash is invalid.")
        }
        return manifest
    }

    // --- writing ----------------------------------------------------------

    private class SizeGuard(
        private val delegate: OutputStream,
        private val total: LongArray,
        private val maxEntryBytes: Long,
        private val maxTotalBytes: Long
    ) : OutputStream() {
        private var inEntry = 0L

        override fun write(b: Int) {
            add(1)
            delegate.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len <= 0) return
            add(len.toLong())
            delegate.write(b, off, len)
        }

        private fun add(bytes: Long) {
            inEntry += bytes
            total[0] += bytes
            if (inEntry > maxEntryBytes) {
                throw TooLargeException(
                    entry = true,
                    limitMb = (maxEntryBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
                )
            }
            if (total[0] > maxTotalBytes) {
                throw TooLargeException(
                    entry = false,
                    limitMb = (maxTotalBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
                )
            }
        }
    }

    private class EntrySpec(
        val name: String,
        val limitBytes: Long,
        val body: suspend (OutputStream) -> Unit
    )

    private suspend fun writeZip(
        output: OutputStream,
        entries: List<EntrySpec>,
        maxTotalBytes: Long
    ) {
        val total = LongArray(1)
        ZipOutputStream(output.buffered()).use { zip ->
            for (spec in entries) {
                val entry = ZipEntry(spec.name).apply { time = FIXED_ENTRY_TIME_MS }
                zip.putNextEntry(entry)
                val guard = SizeGuard(
                    delegate = zip,
                    total = total,
                    maxEntryBytes = minOf(spec.limitBytes, SafeZip.MAX_ENTRY_BYTES),
                    maxTotalBytes = maxTotalBytes
                )
                spec.body(guard)
                guard.flush()
                zip.closeEntry()
            }
        }
    }

    suspend fun writeContentArchive(
        output: OutputStream,
        manifest: ContentManifest,
        content: suspend (OutputStream) -> Unit
    ) = writeContentArchive(
        output, manifest, content,
        SafeZip.MAX_ENTRY_BYTES, SafeZip.MAX_TOTAL_BYTES, MAX_PART_BYTES
    )

    internal suspend fun writeContentArchive(
        output: OutputStream,
        manifest: ContentManifest,
        content: suspend (OutputStream) -> Unit,
        maxEntryBytes: Long,
        maxTotalBytes: Long,
        maxPartBytes: Long
    ) {
        val manifestBytes = json
            .encodeToString(ContentManifest.serializer(), manifest)
            .toByteArray(Charsets.UTF_8)
        if (manifestBytes.size > maxPartBytes) {
            throw TooLargeException(true, (maxPartBytes / (1024 * 1024)).toInt().coerceAtLeast(1))
        }
        writeZip(
            output,
            listOf(
                EntrySpec(MANIFEST, maxPartBytes) { it.write(manifestBytes) },
                EntrySpec(CONTENT, maxEntryBytes, content)
            ),
            maxTotalBytes
        )
    }

    suspend fun writeProgressArchive(
        output: OutputStream,
        manifest: ProgressManifest,
        progressJson: ByteArray,
        settingsJson: ByteArray,
        study: suspend (OutputStream) -> Unit,
        attempts: suspend (OutputStream) -> Unit = { it.write(EMPTY_ARRAY) }
    ) = writeProgressArchive(
        output, manifest, progressJson, settingsJson, study, attempts,
        SafeZip.MAX_ENTRY_BYTES, SafeZip.MAX_TOTAL_BYTES, MAX_PART_BYTES
    )

    internal suspend fun writeProgressArchive(
        output: OutputStream,
        manifest: ProgressManifest,
        progressJson: ByteArray,
        settingsJson: ByteArray,
        study: suspend (OutputStream) -> Unit,
        attempts: suspend (OutputStream) -> Unit = { it.write(EMPTY_ARRAY) },
        maxEntryBytes: Long,
        maxTotalBytes: Long,
        maxPartBytes: Long
    ) {
        val manifestBytes = json
            .encodeToString(ProgressManifest.serializer(), manifest)
            .toByteArray(Charsets.UTF_8)
        val partMb = (maxPartBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
        if (manifestBytes.size > maxPartBytes) throw TooLargeException(true, partMb)
        if (progressJson.size > maxPartBytes) throw TooLargeException(true, partMb)
        if (settingsJson.size > maxPartBytes) throw TooLargeException(true, partMb)
        writeZip(
            output,
            listOf(
                EntrySpec(MANIFEST, maxPartBytes) { it.write(manifestBytes) },
                EntrySpec(PROGRESS, maxPartBytes) { it.write(progressJson) },
                EntrySpec(SETTINGS, maxPartBytes) { it.write(settingsJson) },
                EntrySpec(ATTEMPTS, maxEntryBytes, attempts),
                EntrySpec(STUDY, maxEntryBytes, study)
            ),
            maxTotalBytes
        )
    }

    private val EMPTY_ARRAY = "[]".toByteArray(Charsets.UTF_8)

    // --- reading ----------------------------------------------------------

    /**
     * One bounded pass over a snapshot zip. The caller must consume the
     * current entry (or let [nextEntry]/[drain] drain it) before reading the
     * next. Caps mirror [SafeZip] (64 MB per entry, 256 MB total, 4096 files)
     * and are test-seamable through the constructor parameters.
     */
    internal class SnapshotZip(
        input: InputStream,
        private val maxEntryBytes: Long = SafeZip.MAX_ENTRY_BYTES,
        private val maxTotalBytes: Long = SafeZip.MAX_TOTAL_BYTES
    ) : Closeable {
        private val zip = ZipInputStream(input.buffered(64 * 1024))
        private var entries = 0
        private var total = 0L
        private var inEntry = 0L
        private var currentName: String? = null
        private var entryOpen = false

        private val entryStream = object : InputStream() {
            override fun read(): Int {
                val b = zip.read()
                if (b >= 0) counted(1)
                return b
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = zip.read(b, off, len)
                if (n > 0) counted(n.toLong())
                return n
            }

            // Owned by the zip; a parser closing the entry stream must not
            // close the archive the caller still needs to drain/close.
            override fun close() = Unit

            private fun counted(bytes: Long) {
                inEntry += bytes
                total += bytes
                if (inEntry > maxEntryBytes) {
                    throw ZipLimitException(
                        "'$currentName' expands to more than " +
                            "${maxEntryBytes / (1024 * 1024)} MB."
                    )
                }
                if (total > maxTotalBytes) {
                    throw ZipLimitException(
                        "Archive expands to more than " +
                            "${maxTotalBytes / (1024 * 1024)} MB."
                    )
                }
            }
        }

        /** Stream over the current entry, with the caps applied as bytes pass. */
        fun stream(): InputStream = entryStream

        /** Advances to the next non-directory entry and returns its name. */
        fun nextEntry(): String? {
            drain()
            while (true) {
                val entry = zip.nextEntry ?: run {
                    currentName = null
                    entryOpen = false
                    return null
                }
                if (entry.isDirectory) continue
                if (entries >= SafeZip.MAX_ENTRIES) {
                    throw ZipLimitException("Archive has more than ${SafeZip.MAX_ENTRIES} files.")
                }
                entries++
                currentName = entry.name
                inEntry = 0L
                entryOpen = true
                return entry.name
            }
        }

        /** Reads whatever the current entry has left, enforcing the caps. */
        fun drain() {
            if (!entryOpen) return
            val buf = ByteArray(64 * 1024)
            while (entryStream.read(buf) >= 0) {
                // Counted and dropped.
            }
            entryOpen = false
        }

        override fun close() {
            zip.close()
        }
    }

    private fun readPart(entry: InputStream, failure: (String?) -> String): String {
        val bytes = try {
            readBounded(entry, limit = MAX_PART_BYTES)
        } catch (e: ImportTooLargeException) {
            throw Invalid(failure("it is larger than ${MAX_PART_BYTES / (1024 * 1024)} MB"))
        }
        return bytes.toString(Charsets.UTF_8)
    }

    private fun decodeProgressManifest(text: String): ProgressManifest = try {
        json.decodeFromString(ProgressManifest.serializer(), text)
    } catch (e: Exception) {
        throw Invalid("Not an mcqapp progress snapshot (unreadable manifest).")
    }

    private fun decodeContentManifest(text: String): ContentManifest = try {
        json.decodeFromString(ContentManifest.serializer(), text)
    } catch (e: Exception) {
        throw Invalid("Not an mcqapp content snapshot (unreadable manifest).")
    }

    private fun decodeProgress(text: String): ProgressFile = try {
        json.decodeFromString(ProgressFile.serializer(), text)
    } catch (e: Exception) {
        throw Invalid("The progress snapshot's progress file is unreadable: ${e.message}")
    }

    private fun decodeSettings(text: String): McqBackupFormat.SettingsFile = try {
        json.decodeFromString(McqBackupFormat.SettingsFile.serializer(), text)
    } catch (e: Exception) {
        throw Invalid("The progress snapshot's settings file is unreadable: ${e.message}")
    }

    /**
     * Reads only the progress manifest, for the restore picker and pruning.
     * The rest of the archive is walked past, never inflated into memory.
     */
    fun readProgressManifest(input: InputStream): ProgressManifest {
        try {
            SnapshotZip(input).use { zip ->
                while (true) {
                    val name = zip.nextEntry() ?: break
                    if (name == MANIFEST) {
                        return validateProgressManifest(
                            decodeProgressManifest(
                                readPart(zip.stream()) {
                                    "Not an mcqapp progress snapshot (unreadable manifest)."
                                }
                            )
                        )
                    }
                }
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: ZipLimitException) {
            throw Invalid("The progress snapshot is too large to read (${e.message}).")
        } catch (e: IOException) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        throw Invalid("Not an mcqapp progress snapshot (no manifest).")
    }

    /** Reads only the content blob's manifest. */
    fun readContentManifest(input: InputStream): ContentManifest {
        try {
            SnapshotZip(input).use { zip ->
                while (true) {
                    val name = zip.nextEntry() ?: break
                    if (name == MANIFEST) {
                        return validateContentManifest(
                            decodeContentManifest(
                                readPart(zip.stream()) {
                                    "Not an mcqapp content snapshot (unreadable manifest)."
                                }
                            )
                        )
                    }
                }
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: ZipLimitException) {
            throw Invalid("The content snapshot is too large to read (${e.message}).")
        } catch (e: IOException) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        throw Invalid("Not an mcqapp content snapshot (no manifest).")
    }

    /** What a restore needs from a progress archive before it touches the DB. */
    internal data class ProgressHead(
        val manifest: ProgressManifest,
        val progress: ProgressFile,
        val settings: McqBackupFormat.SettingsFile
    )

    /**
     * Validates and reads the small parts of a progress archive, leaving
     * [zip] positioned on the `attempts.json` entry (its stream ready) so the
     * caller can stream the attempts into the import session after the content
     * parse and then stream `study.json` into the same transaction. Refuses a
     * missing/out-of-order part cleanly.
     */
    internal suspend fun readProgressHead(zip: SnapshotZip): ProgressHead {
        var manifest: ProgressManifest? = null
        var progress: ProgressFile? = null
        var settings: McqBackupFormat.SettingsFile? = null
        try {
            while (true) {
                val name = zip.nextEntry() ?: break
                when (name) {
                    MANIFEST -> {
                        if (manifest != null) {
                            throw Invalid("The progress snapshot has more than one $MANIFEST.")
                        }
                        manifest = validateProgressManifest(
                            decodeProgressManifest(
                                readPart(zip.stream()) {
                                    "Not an mcqapp progress snapshot (unreadable manifest)."
                                }
                            )
                        )
                    }
                    PROGRESS -> {
                        if (progress != null) {
                            throw Invalid("The progress snapshot has more than one $PROGRESS.")
                        }
                        progress = decodeProgress(
                            readPart(zip.stream()) {
                                "The progress snapshot's progress file is unreadable: $it"
                            }
                        )
                    }
                    SETTINGS -> {
                        if (settings != null) {
                            throw Invalid("The progress snapshot has more than one $SETTINGS.")
                        }
                        settings = decodeSettings(
                            readPart(zip.stream()) {
                                "The progress snapshot's settings file is unreadable: $it"
                            }
                        )
                    }
                    ATTEMPTS -> {
                        val m = manifest ?: throw Invalid(
                            "This progress snapshot is missing $MANIFEST before $ATTEMPTS — " +
                                "it may be truncated."
                        )
                        val p = progress ?: throw Invalid(
                            "This progress snapshot is missing $PROGRESS — it may be truncated."
                        )
                        val s = settings ?: throw Invalid(
                            "This progress snapshot is missing $SETTINGS — it may be truncated."
                        )
                        return ProgressHead(m, p, s)
                    }
                }
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: ZipLimitException) {
            throw Invalid("The progress snapshot is too large to read (${e.message}).")
        } catch (e: IOException) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        val missing = when {
            manifest == null -> MANIFEST
            progress == null -> PROGRESS
            settings == null -> SETTINGS
            else -> ATTEMPTS
        }
        throw Invalid("This progress snapshot is missing $missing — it may be truncated.")
    }

    /**
     * Consumes an `attempts.json` array from [input], handing DTOs to [onPage]
     * in pages of at most [pageSize] so a long attempt history never lives
     * whole in memory. Does not close [input] (the zip owns the entry stream).
     */
    suspend fun readAttemptsStreaming(
        input: InputStream,
        pageSize: Int = ATTEMPT_PAGE_SIZE,
        onPage: suspend (List<AttemptDto>) -> Unit
    ) {
        require(pageSize > 0) { "pageSize must be positive" }
        val page = ArrayList<AttemptDto>(pageSize)
        suspend fun flush() {
            if (page.isEmpty()) return
            val batch = ArrayList(page)
            page.clear()
            onPage(batch)
        }
        try {
            JsonValueStream(input).use { stream ->
                stream.readArray { raw ->
                    val attempt = try {
                        json.decodeFromString(AttemptDto.serializer(), raw)
                    } catch (e: Exception) {
                        throw Invalid(
                            "The progress snapshot's attempts file is unreadable: ${e.message}"
                        )
                    }
                    page += attempt
                    if (page.size >= pageSize) flush()
                }
            }
            flush()
        } catch (e: Invalid) {
            throw e
        } catch (e: McqBackupFormat.Invalid) {
            throw Invalid(
                "The progress snapshot's attempts file is unreadable: ${e.message}"
            )
        } catch (e: IOException) {
            throw Invalid("The progress snapshot's attempts file is unreadable: ${e.message}")
        }
    }

    /**
     * Validates the content archive's manifest and leaves [zip] positioned on
     * its `content.json` entry for the streaming importer. The manifest must
     * come before the content entry so an archive can be refused before any
     * DB write.
     */
    internal fun readContentHead(zip: SnapshotZip): ContentManifest {
        var manifest: ContentManifest? = null
        try {
            while (true) {
                val name = zip.nextEntry() ?: break
                when (name) {
                    MANIFEST -> {
                        if (manifest != null) {
                            throw Invalid("The content snapshot has more than one $MANIFEST.")
                        }
                        manifest = validateContentManifest(
                            decodeContentManifest(
                                readPart(zip.stream()) {
                                    "Not an mcqapp content snapshot (unreadable manifest)."
                                }
                            )
                        )
                    }
                    CONTENT -> {
                        val m = manifest ?: throw Invalid(
                            "This content snapshot is missing $MANIFEST before $CONTENT — " +
                                "it may be truncated."
                        )
                        return m
                    }
                }
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: ZipLimitException) {
            throw Invalid("The content snapshot is too large to read (${e.message}).")
        } catch (e: IOException) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        val missing = if (manifest == null) MANIFEST else CONTENT
        throw Invalid("This content snapshot is missing $missing — it may be truncated.")
    }
}
