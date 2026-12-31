package com.mcqapp.data.backup

import com.mcqapp.data.SafeZip
import com.mcqapp.data.ZipLimitException
import com.mcqapp.data.io.McqFileDto
import com.mcqapp.data.io.StreamingImporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.BlueprintEntity
import com.mcqapp.data.local.BlueprintSectionEntity
import com.mcqapp.data.local.CardStateEntity
import com.mcqapp.data.local.GradingVersionEntity
import com.mcqapp.data.local.PanelEntity
import com.mcqapp.data.local.PanelQuestionEntity
import com.mcqapp.data.local.ReviewLogEntity
import com.mcqapp.data.local.StudySessionEntity
import com.mcqapp.data.io.Importer
import com.mcqapp.util.ImportTooLargeException
import com.mcqapp.util.Logger
import com.mcqapp.util.readBounded
import androidx.room.withTransaction
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The app's full backup: one zip, human-readable inside, that restores the
 * library to exactly the state it was exported from.
 *
 * Layout (pretty-printed JSON, one concern per file):
 *  - `manifest.json`  — format id, versions, counts, when it was taken
 *  - `content.json`   — every paper, category, question, option, correct
 *    answer, passage, bookmark and attempt (the full-schema shape the
 *    importer reads)
 *  - `study.json`     — `card_state` rows verbatim (per paper, with their
 *    content hashes) and the `review_log` history, neither of which the
 *    question-keyed scheduling map can carry, plus the resume snapshot
 *  - `settings.json`  — every preference with its type
 *
 * Images stay inline in `content.json` as data URIs: extracting them to
 * files and re-encoding on restore could not guarantee byte-identical
 * strings, and a changed string would orphan the schedules keyed to the
 * question's content hash.
 */
object McqBackupFormat {

    const val FORMAT = "mcqapp-backup"

    /** Bumped when the layout changes; readers accept any version ≤ [VERSION]. */
    const val VERSION = 2

    const val MANIFEST = "manifest.json"
    const val CONTENT = "content.json"
    const val STUDY = "study.json"
    const val SETTINGS = "settings.json"

    val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

    /**
     * Ceiling for the two small parts — the manifest and the settings — which
     * are held whole while they are decoded. The manifest is a handful of
     * numbers and the settings a map of primitives, so anything past this is a
     * corrupt or hostile file rather than a large backup; the two parts that
     * can genuinely be large stream and have their own caps.
     */
    private const val MAX_PART_BYTES: Long = 8L * 1024 * 1024

    /** The files this app's own writer puts in a backup. */
    private val PART_NAMES = setOf(MANIFEST, CONTENT, STUDY, SETTINGS)

    /**
     * The cap [isBackupArchive] reads the manifest under, so the picker's
     * streamed classifier can read it the same way.
     */
    internal const val MANIFEST_LIMIT_BYTES: Long = MAX_PART_BYTES

    /**
     * Whether [name] is a member one of our backups can carry (or a note a file
     * manager dropped in). The picker's streamed classifier walks an archive's
     * entries with this before deciding the file is not one of ours, so a
     * foreign archive is never inflated to be told so.
     */
    internal fun isBackupMemberName(name: String): Boolean =
        name in PART_NAMES || name.startsWith("__MACOSX/")

    /**
     * The `format` field of a manifest entry as it was written — not decoded
     * through the serializer, which is lenient and would call any JSON object a
     * backup. Null when the entry is not readable JSON or has no field.
     */
    internal fun manifestFormat(text: String): String? = try {
        json.parseToJsonElement(text).jsonObject["format"]?.jsonPrimitive?.content
    } catch (e: Exception) {
        null
    }

    @Serializable
    data class Manifest(
        val format: String = FORMAT,
        val version: Int = VERSION,
        val dbVersion: Int = 0,
        val appVersion: String? = null,
        val exportedAt: Long = 0,
        val papers: Int = 0,
        val questions: Int = 0,
        val attempts: Int = 0,
        val reviews: Int = 0
    )

    @Serializable
    data class PreferenceEntry(val type: String, val value: JsonElement)

    @Serializable
    data class SettingsFile(val preferences: Map<String, PreferenceEntry> = emptyMap())

    @Serializable
    data class CardStateRow(
        val paperId: String,
        val questionId: String,
        val ease: Double,
        val intervalDays: Int,
        val dueAt: Long,
        val reps: Int,
        val lapses: Int,
        val leech: Boolean,
        val lastReviewedAt: Long,
        val contentHash: String,
        val difficulty: Double = 0.0,
        val stability: Double = 0.0,
        /** FSRS-7's fast trace; backups written before v27 decode this as 0. */
        val stabilityFast: Double = 0.0,
        val cardState: String = "NEW",
        val reviewCount: Int = 0,
        /** Suspend / bury (v30). Older backups decode these as ordinary cards. */
        val suspended: Boolean = false,
        val buriedUntil: Long? = null
    )

    @Serializable
    data class ReviewLogRow(
        val id: Long,
        val paperId: String,
        val questionId: String,
        val rating: Int,
        val reviewedAt: Long,
        val elapsedSeconds: Long? = null,
        val stateBefore: String? = null,
        val stabilityAfter: Double? = null,
        val difficultyAfter: Double? = null,
        /** FSRS-7's fast trace after the review; null on pre-v27 rows. */
        val stabilityFastAfter: Double? = null,
        val intervalDaysAfter: Int? = null,
        // Added with the v19 columns. Defaults keep older backups readable;
        // null means the row predates guess tracking.
        val wasGuess: Boolean? = null,
        val wasCorrect: Boolean? = null,
        // Added with the v26 columns. A v1 backup decodes these as null/0.
        // [ladderVersion] is the grading version id and keeps its v26 wire
        // name, so a backup written before the ladder was removed still
        // imports each row's provenance.
        val proposedRating: Int? = null,
        val gradeSource: String? = null,
        val ladderVersion: Int = 0,
        val predictedRecall: Double? = null,
        val fsrsFitVersion: Int? = null,
        val readingAllowanceSeconds: Int? = null,
        val wasSkipped: Boolean? = null
    )

    /** One `grading_versions` row: the cut pair that graded a span of reviews. */
    @Serializable
    data class GradingVersionRow(
        val id: Long,
        val easySeconds: Long,
        val slowSeconds: Long,
        val effectiveFrom: Long,
        val reason: String,
        /** (v28): reviews under this version were graded by correctness alone. */
        val correctnessOnly: Boolean = false
    )

    /** One `study_sessions` row: real study time for one sitting. */
    @Serializable
    data class StudySessionRow(
        val id: Long,
        val paperId: String,
        val startedAt: Long,
        val endedAt: Long,
        val activeSeconds: Long
    )

    /**
     * [sortOrder] is null in backups written before v20. Restore skips the
     * column for those instead of stamping every paper with 0, which would
     * flatten the order the importer just rebuilt.
     */
    @Serializable
    data class PaperCreated(
        val id: String,
        val createdAt: Long,
        val sortOrder: Long? = null
    )

    @Serializable
    data class StudyFile(
        val cardState: List<CardStateRow> = emptyList(),
        val reviewLog: List<ReviewLogRow> = emptyList(),
        /**
         * Paper creation times. The import format has no field for them
         * (the importer stamps fresh rows), and a restored library must
         * not look like it was born during the restore.
         */
        val paperCreated: List<PaperCreated> = emptyList(),
        /**
         * User-created fixed panels (phase 3). They are device state, not
         * importable content: a shared deck should not carry another
         * library's named question sets. The ids are preserved because an
         * attempt's `variant` refers to the panel by id.
         */
        val panels: List<PanelRow> = emptyList(),
        /**
         * Exam blueprints: device state, like panels — a shared deck must
         * not carry another library's weightings. The ids are preserved
         * because an attempt's `variant` refers to the blueprint by id.
         */
        val blueprints: List<BlueprintRow> = emptyList(),
        /**
         * The cut points' audit trail. The wire key keeps its v26 name so a
         * backup written before the ladder was removed still imports its
         * versions, and every restored review row keeps a pair behind it.
         */
        @SerialName("ladderVersions")
        val gradingVersions: List<GradingVersionRow> = emptyList(),
        /** Study sittings (v26); real time, not summed dwell. */
        val studySessions: List<StudySessionRow> = emptyList(),
        val inProgressTest: String? = null
    )

    /** One fixed panel with its frozen ids, in creation order. */
    @Serializable
    data class PanelRow(
        val id: Long,
        val paperId: String,
        val name: String,
        val createdAt: Long,
        val questionIds: List<String> = emptyList()
    )

    @Serializable
    data class BlueprintRow(
        val id: Long,
        val paperId: String,
        val name: String,
        val createdAt: Long,
        val sections: List<BlueprintSectionRow> = emptyList()
    )

    @Serializable
    data class BlueprintSectionRow(
        val categoryId: String,
        val parts: Int,
        val children: List<BlueprintSectionRow> = emptyList()
    )

    /** Everything one backup zip holds, decoded. */
    data class Backup(
        val manifest: Manifest,
        val content: McqFileDto,
        val study: StudyFile,
        val settings: SettingsFile
    )

    class Invalid(message: String) : Exception(message)

    /**
     * A backup we are writing would exceed the same [SafeZip] caps the restore
     * enforces. Writing an un-restorable archive is worse than refusing: the
     * learner would only discover it at the moment they needed the backup.
     * [entry] distinguishes a single oversized member from the whole archive so
     * the UI can give an actionable message for either.
     */
    class BackupTooLargeException(val entry: Boolean, limitMb: Int) :
        IOException("Backup exceeds the ${limitMb} MB restore limit${if (entry) " for one part" else ""}.")

    /**
     * Counts uncompressed bytes as the writer emits them — the same metric
     * [SafeZip] checks when reading — so an over-cap backup fails while it is
     * being written, not days later during a restore. [total] is shared across
     * the four members by [writeTo].
     */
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
                throw BackupTooLargeException(
                    entry = true, limitMb = (maxEntryBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
                )
            }
            if (total[0] > maxTotalBytes) {
                throw BackupTooLargeException(
                    entry = false, limitMb = (maxTotalBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
                )
            }
        }
    }

    /**
     * Receives a backup's parts as its zip is read. Every callback runs while
     * its entry is still streaming, so an implementation has to be finished
     * with the stream before it returns: the next entry cannot be opened until
     * it is. Only the two small parts (the manifest, the settings) arrive
     * decoded; the bank and the study rows arrive as they are, because those
     * are the two that can outgrow memory.
     *
     * The content always comes first: study rows reference the papers and
     * questions it creates, so a backup that holds them the other way round is
     * refused before any of them is offered.
     */
    interface StreamingSink {
        /** The content entry, still streaming; read it to the end. */
        suspend fun content(json: InputStream) {}
        suspend fun cardState(row: CardStateRow) {}
        suspend fun reviewLog(row: ReviewLogRow) {}
        suspend fun paperCreated(row: PaperCreated) {}
        suspend fun panel(row: PanelRow) {}
        suspend fun blueprint(row: BlueprintRow) {}
        suspend fun gradingVersion(row: GradingVersionRow) {}
        suspend fun studySession(row: StudySessionRow) {}
        suspend fun inProgressTest(json: String?) {}
        suspend fun settings(settings: SettingsFile) {}
    }

    /**
     * Reads a backup straight off [input], handing each part to [sink] as the
     * archive is unzipped and returning the manifest. Neither the archive, nor
     * the bank, nor the study table ever exists as one object, which is what
     * lets a backup far larger than the heap be restored at all.
     *
     * Parts are read in the order [write] and [writeTo] lay them out. Only one
     * ordering is a hard requirement: the content must arrive before the study
     * rows, because those rows reference the papers and questions it creates.
     * A backup that holds them the other way round — a zip unpacked and
     * re-packed by hand — cannot be read without buffering the rows, which is
     * the memory this exists to avoid, so its rows are dropped and it is
     * refused with a message that says so. The app has only ever written them
     * in this order.
     */
    suspend fun readStreaming(input: InputStream, sink: StreamingSink): Manifest {
        var entries = 0
        var manifest: Manifest? = null
        var content = false
        var study = false
        var settings = false
        var studyBeforeContent = false
        try {
            SafeZip.stream(input) { name, entry ->
                when (name) {
                    MANIFEST -> manifest = validate(
                        readPart(
                            entry,
                            Manifest.serializer(),
                            failure = { "Not an mcqapp backup (unreadable manifest)." }
                        )
                    )
                    CONTENT -> {
                        content = true
                        sink.content(entry)
                    }
                    STUDY -> {
                        study = true
                        // Rows reference the bank, so they are only handed
                        // over once it has been. A backup whose content is
                        // missing or came later is refused below with the
                        // message that names the part, and its rows are
                        // dropped rather than upserted into a library that is
                        // about to be left alone.
                        if (content) readStudy(entry, sink) else studyBeforeContent = true
                    }
                    SETTINGS -> {
                        settings = true
                        sink.settings(
                            readPart(
                                entry,
                                SettingsFile.serializer(),
                                failure = { "The backup's settings file is unreadable: $it" }
                            )
                        )
                    }
                    // Anything else is ignored, the way unzip's map used to
                    // keep it and nobody ever looked.
                    else -> Unit
                }
                entries++
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: ZipLimitException) {
            throw Invalid("The backup is too large to read (${e.message}).")
        } catch (e: ImportTooLargeException) {
            // The cap on the archive's own bytes is applied by the reader's
            // caller, which has a message that talks about the restore limit.
            throw e
        } catch (e: IOException) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        if (entries == 0) throw Invalid("Not a readable zip file: the archive is empty.")
        // A zip without our manifest is not one of our backups, which is the
        // message [read] gives it too — its missing-part error surfaces from
        // inside the manifest decode and is reported as an unreadable one.
        val found = manifest ?: throw Invalid("Not an mcqapp backup (unreadable manifest).")
        if (!content) throw Invalid("This backup is missing $CONTENT — it may be truncated.")
        if (!study) throw Invalid("This backup is missing $STUDY — it may be truncated.")
        if (!settings) throw Invalid("This backup is missing $SETTINGS — it may be truncated.")
        if (studyBeforeContent) {
            throw Invalid(
                "This backup holds its study rows before its content — mcqapp " +
                    "cannot read a backup re-packed in that order."
            )
        }
        return found
    }

    /**
     * The manifest's two promises: this is an mcqapp backup, and this app is
     * new enough to read it. Checked the moment the manifest is read, exactly
     * as [read] checks them — and in every archive this app has written the
     * manifest comes first, so a foreign file is refused before its content
     * can wipe anything. Even a re-packed one that moves the manifest later is
     * safe: a restore runs in a transaction that refusing rolls back.
     */
    private fun validate(manifest: Manifest): Manifest {
        if (manifest.format != FORMAT) {
            throw Invalid("Not an mcqapp backup (found format '${manifest.format}').")
        }
        if (manifest.version > VERSION) {
            throw Invalid(
                "This backup was made by a newer app version (format ${manifest.version} " +
                    "vs $VERSION here). Update the app and try again."
            )
        }
        return manifest
    }

    /**
     * The study file, row by row. Each row's text goes through the serializer
     * that wrote it, so a row gains and loses fields exactly as it does for
     * [read]; unknown fields are skipped and absent ones take their defaults.
     */
    private suspend fun readStudy(entry: InputStream, sink: StreamingSink) {
        val stream = JsonValueStream(entry)
        stream.beginObject()
        while (true) {
            val field = stream.readName() ?: break
            when (field) {
                "cardState" -> stream.readArray {
                    sink.cardState(row(CardStateRow.serializer(), it))
                }
                "reviewLog" -> stream.readArray {
                    sink.reviewLog(row(ReviewLogRow.serializer(), it))
                }
                "paperCreated" -> stream.readArray {
                    sink.paperCreated(row(PaperCreated.serializer(), it))
                }
                "panels" -> stream.readArray {
                    sink.panel(row(PanelRow.serializer(), it))
                }
                "blueprints" -> stream.readArray {
                    sink.blueprint(row(BlueprintRow.serializer(), it))
                }
                "ladderVersions" -> stream.readArray {
                    sink.gradingVersion(row(GradingVersionRow.serializer(), it))
                }
                // A legacy backup's evidence blocks have no table any more;
                // skipping them keeps the rest of the archive importable.
                "ladderBlocks" -> stream.readArray { }
                "studySessions" -> stream.readArray {
                    sink.studySession(row(StudySessionRow.serializer(), it))
                }
                "inProgressTest" -> sink.inProgressTest(
                    row(String.serializer().nullable, stream.readValue())
                )
                else -> stream.skipValue()
            }
        }
        stream.endObject()
    }

    private fun <T> row(serializer: KSerializer<T>, raw: String): T = try {
        json.decodeFromString(serializer, raw)
    } catch (e: Exception) {
        throw Invalid("The backup's study file is unreadable: ${e.message}")
    }

    /**
     * The study file, streamed row by row for a caller outside the backup zip
     * readers — the split snapshot restore reuses exactly this parser so its
     * rows decode with the same serializers and defaults as a full backup.
     */
    internal suspend fun readStudyStreaming(entry: InputStream, sink: StreamingSink) =
        readStudy(entry, sink)

    /**
     * A part small enough to hold whole (the manifest, the settings). Reading
     * those as text is what keeps their counts and preferences exactly the
     * bytes [write] produced; the two big parts never come through here.
     */
    private fun <T> readPart(
        entry: InputStream,
        serializer: KSerializer<T>,
        failure: (String?) -> String
    ): T {
        val text = try {
            readBounded(entry, limit = MAX_PART_BYTES)
        } catch (e: ImportTooLargeException) {
            throw Invalid(failure("it is larger than ${MAX_PART_BYTES / (1024 * 1024)} MB"))
        }
        return try {
            json.decodeFromString(serializer, text.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw Invalid(failure(e.message))
        }
    }

    /**
     * Reads only the manifest from a picked archive, so the restore
     * confirmation can name the file and its date/counts before the learner
     * agrees to replace their library. The rest of the zip is walked past,
     * never inflated into memory, and the small part is read under the same
     * bound the full readers use.
     */
    fun readManifest(input: InputStream): Manifest {
        try {
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    try {
                        if (!entry.isDirectory && entry.name == MANIFEST) {
                            val text = readBounded(zip, limit = MAX_PART_BYTES)
                                .toString(Charsets.UTF_8)
                            val manifest = try {
                                json.decodeFromString(Manifest.serializer(), text)
                            } catch (e: Exception) {
                                throw Invalid("Not an mcqapp backup (unreadable manifest).")
                            }
                            return validate(manifest)
                        }
                    } finally {
                        zip.closeEntry()
                    }
                }
            }
        } catch (e: Invalid) {
            throw e
        } catch (e: Exception) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        throw Invalid("Not an mcqapp backup (no manifest).")
    }

    /** The whole backup to zip bytes. Pure JVM: no Android types involved. */
    fun write(
        manifest: Manifest,
        content: McqFileDto,
        study: StudyFile,
        settings: SettingsFile
    ): ByteArray = write(
        manifest, content, study, settings, SafeZip.MAX_ENTRY_BYTES, SafeZip.MAX_TOTAL_BYTES
    )

    /** Test seam: the same writer with small caps so the boundaries are testable. */
    internal fun write(
        manifest: Manifest,
        content: McqFileDto,
        study: StudyFile,
        settings: SettingsFile,
        maxEntryBytes: Long,
        maxTotalBytes: Long
    ): ByteArray {
        val out = ByteArrayOutputStream()
        var uncompressed = 0L
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, text: String) {
                val bytes = text.toByteArray(Charsets.UTF_8)
                if (bytes.size > maxEntryBytes) {
                    throw BackupTooLargeException(
                        entry = true,
                        limitMb = (maxEntryBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
                    )
                }
                uncompressed += bytes.size
                if (uncompressed > maxTotalBytes) {
                    throw BackupTooLargeException(
                        entry = false,
                        limitMb = (maxTotalBytes / (1024 * 1024)).toInt().coerceAtLeast(1)
                    )
                }
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            entry(MANIFEST, json.encodeToString(Manifest.serializer(), manifest))
            entry(CONTENT, json.encodeToString(McqFileDto.serializer(), content))
            entry(STUDY, json.encodeToString(StudyFile.serializer(), study))
            entry(SETTINGS, json.encodeToString(SettingsFile.serializer(), settings))
        }
        return out.toByteArray()
    }

    /**
     * The streaming write: every entry's body is produced through a writer
     * while the zip entry is open, so the content (the whole bank) and the
     * study rows never exist as one object or one String. The in-memory
     * [write] stays for tests and small callers.
     */
    fun writeTo(
        output: OutputStream,
        manifest: Manifest,
        content: suspend (java.io.BufferedWriter) -> Unit,
        study: suspend (java.io.BufferedWriter) -> Unit,
        settings: SettingsFile
    ) = writeTo(
        output, manifest, content, study, settings,
        SafeZip.MAX_ENTRY_BYTES, SafeZip.MAX_TOTAL_BYTES
    )

    /** Test seam with small caps for the same streaming writer. */
    internal fun writeTo(
        output: OutputStream,
        manifest: Manifest,
        content: suspend (java.io.BufferedWriter) -> Unit,
        study: suspend (java.io.BufferedWriter) -> Unit,
        settings: SettingsFile,
        maxEntryBytes: Long,
        maxTotalBytes: Long
    ) {
        val total = LongArray(1)
        ZipOutputStream(output.buffered()).use { zip ->
            suspend fun entry(name: String, body: suspend (java.io.BufferedWriter) -> Unit) {
                zip.putNextEntry(ZipEntry(name))
                val guarded = SizeGuard(zip, total, maxEntryBytes, maxTotalBytes)
                val w = java.io.BufferedWriter(
                    java.io.OutputStreamWriter(guarded, Charsets.UTF_8), 1 shl 14
                )
                body(w)
                w.flush()
                zip.closeEntry()
            }
            runBlocking {
                entry(MANIFEST) { it.write(json.encodeToString(Manifest.serializer(), manifest)) }
                entry(CONTENT, content)
                entry(STUDY, study)
                entry(SETTINGS) { it.write(json.encodeToString(SettingsFile.serializer(), settings)) }
            }
        }
    }

    fun stateRow(entity: com.mcqapp.data.local.CardStateEntity): CardStateRow = CardStateRow(
        paperId = entity.paperId,
        questionId = entity.questionId,
        ease = entity.ease,
        intervalDays = entity.intervalDays,
        dueAt = entity.dueAt,
        reps = entity.reps,
        lapses = entity.lapses,
        leech = entity.leech,
        lastReviewedAt = entity.lastReviewedAt,
        contentHash = entity.contentHash,
        difficulty = entity.difficulty,
        stability = entity.stability,
        stabilityFast = entity.stabilityFast,
        cardState = entity.cardState.name,
        reviewCount = entity.reviewCount,
        suspended = entity.suspended,
        buriedUntil = entity.buriedUntil
    )

    fun logRow(entity: com.mcqapp.data.local.ReviewLogEntity): ReviewLogRow = ReviewLogRow(
        id = entity.id,
        paperId = entity.paperId,
        questionId = entity.questionId,
        rating = entity.rating,
        reviewedAt = entity.reviewedAt,
        elapsedSeconds = entity.elapsedSeconds,
        stateBefore = entity.stateBefore,
        stabilityAfter = entity.stabilityAfter,
        difficultyAfter = entity.difficultyAfter,
        stabilityFastAfter = entity.stabilityFastAfter,
        intervalDaysAfter = entity.intervalDaysAfter,
        wasGuess = entity.wasGuess,
        wasCorrect = entity.wasCorrect,
        proposedRating = entity.proposedRating,
        gradeSource = entity.gradeSource,
        ladderVersion = entity.gradingVersion,
        predictedRecall = entity.predictedRecall,
        fsrsFitVersion = entity.fsrsFitVersion,
        readingAllowanceSeconds = entity.readingAllowanceSeconds,
        wasSkipped = entity.wasSkipped
    )

    /**
     * The study file, written one row at a time. The two big tables arrive as
     * emitters rather than lists, so the caller pages them ([BackupSource] does,
     * for the settings screen) and a backup of a million reviews never holds the
     * table in memory in order to write it.
     */
    suspend fun writeStudyRows(
        w: java.io.BufferedWriter,
        cardState: suspend (emit: suspend (com.mcqapp.data.local.CardStateEntity) -> Unit) -> Unit,
        reviewLog: suspend (emit: suspend (com.mcqapp.data.local.ReviewLogEntity) -> Unit) -> Unit,
        paperCreated: List<PaperCreated>,
        inProgressTest: String?,
        panels: List<PanelRow> = emptyList(),
        blueprints: List<BlueprintRow> = emptyList(),
        gradingVersions: List<GradingVersionRow> = emptyList(),
        studySessions: List<StudySessionRow> = emptyList()
    ) {
        w.write("{\"cardState\":[")
        var first = true
        cardState { entity ->
            if (!first) w.write(",")
            first = false
            w.write(json.encodeToString(CardStateRow.serializer(), stateRow(entity)))
        }
        w.write("],\"reviewLog\":[")
        first = true
        reviewLog { entity ->
            if (!first) w.write(",")
            first = false
            w.write(json.encodeToString(ReviewLogRow.serializer(), logRow(entity)))
        }
        w.write("],\"paperCreated\":[")
        paperCreated.forEachIndexed { i, row ->
            if (i > 0) w.write(",")
            w.write(json.encodeToString(PaperCreated.serializer(), row))
        }
        w.write("],\"panels\":[")
        panels.forEachIndexed { i, row ->
            if (i > 0) w.write(",")
            w.write(json.encodeToString(PanelRow.serializer(), row))
        }
        w.write("],\"blueprints\":[")
        blueprints.forEachIndexed { i, row ->
            if (i > 0) w.write(",")
            w.write(json.encodeToString(BlueprintRow.serializer(), row))
        }
        // The wire key keeps its v26 name; see [StudyFile.gradingVersions].
        w.write("],\"ladderVersions\":[")
        gradingVersions.forEachIndexed { i, row ->
            if (i > 0) w.write(",")
            w.write(json.encodeToString(GradingVersionRow.serializer(), row))
        }
        w.write("],\"studySessions\":[")
        studySessions.forEachIndexed { i, row ->
            if (i > 0) w.write(",")
            w.write(json.encodeToString(StudySessionRow.serializer(), row))
        }
        w.write("],\"inProgressTest\":")
        w.write(if (inProgressTest == null) "null" else json.encodeToString(String.serializer(), inProgressTest))
        w.write("}")
    }

    /**
     * Whether [bytes] is one of this app's backup archives: a zip holding our
     * `manifest.json`.
     *
     * Only the manifest is ever held in memory — the bank, the study table and
     * any image are walked past, never read — because this runs on a file the
     * user has just picked, to say what they picked. A backup is restored from
     * Settings, not imported as a bank; the picker used to hand one to the Anki
     * reader, which answered with an Anki-shaped error about a file that was
     * never an Anki package.
     */
    fun isBackupArchive(bytes: ByteArray): Boolean {
        if (bytes.size < 4 ||
            bytes[0] != 'P'.code.toByte() ||
            bytes[1] != 'K'.code.toByte()
        ) {
            return false
        }
        return try {
            ZipInputStream(bytes.inputStream()).use { zip ->
                // Our writer lays the manifest out first, so this is one entry
                // in practice. A re-pack — a file manager's "compress" may
                // prepend its own notes — can move it, so the scan keeps
                // looking. What it walks past says whether the archive is ours:
                // our own files, whatever their size (a re-pack can put a large
                // bank in front of the manifest) and the notes a file manager
                // drops in. Anything else ends the scan, so an Anki package or
                // a Word file is never inflated to be told it is not a backup.
                // The member's own size field cannot decide this: a zip written
                // with a data descriptor reports it as -1.
                var checked = 0
                var entry = zip.nextEntry
                while (entry != null && checked < 12) {
                    if (!entry.isDirectory && entry.name == MANIFEST) {
                        val text = readBounded(zip, limit = MAX_PART_BYTES)
                            .toString(Charsets.UTF_8)
                        return manifestFormat(text) == FORMAT
                    }
                    val ours = entry.isDirectory || isBackupMemberName(entry.name)
                    if (!ours) return false
                    zip.closeEntry()
                    entry = zip.nextEntry
                    checked++
                }
                false
            }
        } catch (e: Exception) {
            // Unreadable, truncated, or not JSON where the manifest should be:
            // all of them mean "not one of ours" to a caller deciding what to
            // do with a file.
            false
        }
    }

    /** Zip bytes to a decoded [Backup]; every part must be present and valid. */
    fun read(bytes: ByteArray): Backup {
        val entries = try {
            SafeZip.unzip(bytes)
        } catch (e: ZipLimitException) {
            throw Invalid("The backup is too large to read (${e.message}).")
        } catch (e: Exception) {
            throw Invalid("Not a readable zip file: ${e.message}")
        }
        if (entries.isEmpty()) {
            throw Invalid("Not a readable zip file: the archive is empty.")
        }
        fun part(name: String): String =
            entries[name]?.toString(Charsets.UTF_8)
                ?: throw Invalid("This backup is missing $name — it may be truncated.")
        val manifest = try {
            json.decodeFromString(Manifest.serializer(), part(MANIFEST))
        } catch (e: Exception) {
            throw Invalid("Not an mcqapp backup (unreadable manifest).")
        }
        if (manifest.format != FORMAT) {
            throw Invalid("Not an mcqapp backup (found format '${manifest.format}').")
        }
        if (manifest.version > VERSION) {
            throw Invalid(
                "This backup was made by a newer app version (format ${manifest.version} " +
                    "vs ${VERSION} here). Update the app and try again."
            )
        }
        val content = try {
            json.decodeFromString(McqFileDto.serializer(), part(CONTENT))
        } catch (e: Exception) {
            throw Invalid("The backup's content file is unreadable: ${e.message}")
        }
        val study = try {
            json.decodeFromString(StudyFile.serializer(), part(STUDY))
        } catch (e: Exception) {
            throw Invalid("The backup's study file is unreadable: ${e.message}")
        }
        val settings = try {
            json.decodeFromString(SettingsFile.serializer(), part(SETTINGS))
        } catch (e: Exception) {
            throw Invalid("The backup's settings file is unreadable: ${e.message}")
        }
        return Backup(manifest, content, study, settings)
    }
}

/** Collects the live database into a backup. */
class BackupSource(private val db: AppDatabase) {

    /**
     * One snapshot, one transaction: a concurrent study session cannot
     * slip a review between the content and the study rows, and the
     * manifest's counts come from the same content the zip carries —
     * the export is built once, not twice.
     */
    suspend fun collect(
        appVersion: String?,
        inProgressTest: String?
    ): McqBackupFormat.Backup {
        lateinit var content: McqFileDto
        lateinit var study: McqBackupFormat.StudyFile
        var papers = 0
        var attempts = 0
        var reviews = 0
        db.withTransaction {
            content = com.mcqapp.data.io.Exporter(db)
                .exportAllDto(withScheduling = false)
            val cardState = db.cardStateDao().getAll()
            val reviewLog = db.reviewLogDao().getAll()
            val paperRows = db.paperDao().getAll()
            study = McqBackupFormat.StudyFile(
                cardState = cardState.map { it.toRow() },
                reviewLog = reviewLog.map { it.toRow() },
                paperCreated = paperRows.map {
                    McqBackupFormat.PaperCreated(it.id, it.createdAt, it.sortOrder)
                },
                panels = panels(),
                blueprints = backupBlueprints(),
                gradingVersions = gradingVersions(),
                studySessions = db.studySessionDao().getAll().map { it.toRow() },
                inProgressTest = inProgressTest
            )
            papers = paperRows.size
            attempts = db.attemptDao().countAll()
            reviews = reviewLog.size
        }
        val manifest = McqBackupFormat.Manifest(
            dbVersion = db.openHelper.readableDatabase.version,
            appVersion = appVersion,
            exportedAt = System.currentTimeMillis(),
            papers = papers,
            questions = content.papers.sumOf { paper ->
                paper.categories.sumOf { it.questions.size } + paper.questions.size
            },
            attempts = attempts,
            reviews = reviews
        )
        return McqBackupFormat.Backup(
            manifest = manifest,
            content = content,
            study = study,
            settings = McqBackupFormat.SettingsFile()
        )
    }

    /**
     * Every fixed panel with its frozen ids, for the backup's study file.
     * Panels are small (one row per question id, at most a test's length),
     * so they are read as a list rather than paged.
     */
    suspend fun panels(): List<McqBackupFormat.PanelRow> =
        db.panelDao().allPanels().map { panel ->
            McqBackupFormat.PanelRow(
                id = panel.id,
                paperId = panel.paperId,
                name = panel.name,
                createdAt = panel.createdAt,
                questionIds = db.panelDao().questionIds(panel.id)
            )
        }

    /**
     * Every blueprint with its section tree, for the backup's study file.
     * Blueprints are small (a section row per category node), so they are
     * read as a list rather than paged; the tree is re-linked by categoryId
     * on restore, with section ids reallocated.
     */
    suspend fun backupBlueprints(): List<McqBackupFormat.BlueprintRow> =
        db.blueprintDao().all().map { bp ->
            val rows = db.blueprintDao().sections(bp.id)
            val byParent = rows.groupBy { it.parentSectionId }
            fun sec(id: Long): McqBackupFormat.BlueprintSectionRow {
                val r = rows.first { it.id == id }
                val kids = (byParent[id] ?: emptyList())
                    .map { sec(it.id) }
                return McqBackupFormat.BlueprintSectionRow(
                    categoryId = r.categoryId,
                    parts = r.parts,
                    children = kids
                )
            }
            val top = (byParent[null] ?: emptyList()).map { sec(it.id) }
            McqBackupFormat.BlueprintRow(
                id = bp.id,
                paperId = bp.paperId,
                name = bp.name,
                createdAt = bp.createdAt,
                sections = top
            )
        }

    /** Alias for [backupBlueprints] mirroring [panels]. */
    suspend fun blueprints(): List<McqBackupFormat.BlueprintRow> = backupBlueprints()

    /** The grading versions, small enough to carry as a list. */
    suspend fun gradingVersions(): List<McqBackupFormat.GradingVersionRow> =
        db.gradingRulesDao().allVersions().map {
            McqBackupFormat.GradingVersionRow(
                id = it.id,
                easySeconds = it.easySeconds,
                slowSeconds = it.slowSeconds,
                effectiveFrom = it.effectiveFrom,
                reason = it.reason,
                correctnessOnly = it.correctnessOnly
            )
        }

    /** Sittings, for the study-time guardrail. */
    suspend fun studySessions(): List<McqBackupFormat.StudySessionRow> =
        db.studySessionDao().getAll().map { it.toRow() }

    /**
     * Pages every card into [emit] in physical (`rowid`) order — the order
     * `getAll()` returns and the order the backup has always written — with one
     * page live at a time.
     */
    suspend fun emitCards(emit: suspend (CardStateEntity) -> Unit) {
        var afterRowId = 0L
        while (true) {
            val page = db.cardStateDao().pageAfterRowId(afterRowId, PAGE)
            if (page.isEmpty()) break
            page.forEach { emit(it.state) }
            afterRowId = page.last().rowid
            if (page.size < PAGE) break
        }
    }

    /** Pages every review into [emit] in `id` order, one page at a time. */
    suspend fun emitReviews(emit: suspend (ReviewLogEntity) -> Unit) {
        var afterId = 0L
        while (true) {
            val page = db.reviewLogDao().pageAfterId(afterId, PAGE)
            if (page.isEmpty()) break
            page.forEach { emit(it) }
            afterId = page.last().id
            if (page.size < PAGE) break
        }
    }

    internal fun CardStateEntity.toRow() = McqBackupFormat.CardStateRow(
        paperId = paperId,
        questionId = questionId,
        ease = ease,
        intervalDays = intervalDays,
        dueAt = dueAt,
        reps = reps,
        lapses = lapses,
        leech = leech,
        lastReviewedAt = lastReviewedAt,
        contentHash = contentHash,
        difficulty = difficulty,
        stability = stability,
        stabilityFast = stabilityFast,
        cardState = cardState.name,
        reviewCount = reviewCount,
        suspended = suspended,
        buriedUntil = buriedUntil
    )

    internal fun ReviewLogEntity.toRow() = McqBackupFormat.ReviewLogRow(
        id = id,
        paperId = paperId,
        questionId = questionId,
        rating = rating,
        reviewedAt = reviewedAt,
        elapsedSeconds = elapsedSeconds,
        stateBefore = stateBefore,
        stabilityAfter = stabilityAfter,
        difficultyAfter = difficultyAfter,
        stabilityFastAfter = stabilityFastAfter,
        intervalDaysAfter = intervalDaysAfter,
        wasGuess = wasGuess,
        wasCorrect = wasCorrect,
        proposedRating = proposedRating,
        gradeSource = gradeSource,
        ladderVersion = gradingVersion,
        predictedRecall = predictedRecall,
        fsrsFitVersion = fsrsFitVersion,
        readingAllowanceSeconds = readingAllowanceSeconds,
        wasSkipped = wasSkipped
    )

    internal fun StudySessionEntity.toRow() = McqBackupFormat.StudySessionRow(
        id = id,
        paperId = paperId,
        startedAt = startedAt,
        endedAt = endedAt,
        activeSeconds = activeSeconds
    )

    private companion object {
        /** Rows per page while streaming a table into a backup. */
        const val PAGE = 2000
    }
}

/**
 * Restores a backup: wipes the database, replays the content through the
 * importer, then writes the study rows back with their original ids and
 * hashes. The wipe and the restore share one transaction, so a failed
 * restore leaves the library exactly as it was.
 */
class BackupRestorer(private val db: AppDatabase) {

    /**
     * Writes one fixed panel back with its original id (an attempt's
     * `variant` names the panel by id) and its frozen member order.
     */
    private suspend fun restorePanel(row: McqBackupFormat.PanelRow) {
        db.panelDao().insertPanel(
            PanelEntity(
                id = row.id,
                paperId = row.paperId,
                name = row.name,
                createdAt = row.createdAt
            )
        )
        if (row.questionIds.isNotEmpty()) {
            db.panelDao().insertQuestions(
                row.questionIds.mapIndexed { index, questionId ->
                    PanelQuestionEntity(row.id, questionId, index)
                }
            )
        }
    }

    /**
     * Writes one blueprint back with its original id (an attempt's `variant`
     * names the blueprint by id) and its section tree re-linked by
     * categoryId. Section ids are reallocated; the backup stores the tree
     * shape, not section ids.
     */
    private suspend fun restoreBlueprint(row: McqBackupFormat.BlueprintRow) {
        db.blueprintDao().insertBlueprint(
            BlueprintEntity(
                id = row.id,
                paperId = row.paperId,
                name = row.name,
                createdAt = row.createdAt
            )
        )
        suspend fun insertTree(
            sections: List<McqBackupFormat.BlueprintSectionRow>,
            parentSectionId: Long?
        ) {
            for (sec in sections) {
                val ids = db.blueprintDao().insertSections(
                    listOf(
                        BlueprintSectionEntity(
                            blueprintId = row.id,
                            categoryId = sec.categoryId,
                            parentSectionId = parentSectionId,
                            parts = sec.parts
                        )
                    )
                )
                val newId = ids.single()
                if (sec.children.isNotEmpty()) insertTree(sec.children, newId)
            }
        }
        if (row.sections.isNotEmpty()) insertTree(row.sections, null)
    }

    /**
     * @param applySettings receives [McqBackupFormat.SettingsFile]; the
     *   caller owns the preference store, the core restore owns the database.
     * @param applyInProgress receives the resume snapshot (null clears it).
     * @return a human-readable report of what came back.
     */
    suspend fun restore(
        backup: McqBackupFormat.Backup,
        updateAnswersOnDuplicate: Boolean = false,
        applySettings: suspend (McqBackupFormat.SettingsFile) -> Unit = {},
        applyInProgress: suspend (String?) -> Unit = {},
        // Renders the generic partial-restore copy. The throwable detail is
        // already on Logger; only the stable RestorePartial flags reach here.
        // A UI caller can pass a localized resolver; the default is a
        // detail-free generic sentence.
        renderPartialNote: (List<RestorePartial>) -> String = { RestorePartialCopy.fallback(it) }
    ): String {
        val content = backup.content
        // A paper's standalone questions (the bank wire format keeps a
        // paper-level `questions` list beside its categories; the importer
        // folds them into the paper's Uncategorized category and restores
        // them) are restored just the same, so both the log line and the
        // report must count them.
        val questionCount = content.papers.sumOf { paper ->
            paper.categories.sumOf { it.questions.size } + paper.questions.size
        }
        Logger.i(
            "BACKUP",
            "Restoring ${content.papers.size} papers, $questionCount questions, " +
                "${backup.study.cardState.size} card states, " +
                "${backup.study.reviewLog.size} reviews"
        )
        db.withTransaction {
            wipeAllTables()
            // The importer's own nested transaction joins this one: papers,
            // categories, questions, options, correct answers, passages,
            // bookmarks and attempts (results remapped onto fresh ids) all
            // land inside the same atomic wipe-and-replace.
            Importer(db, updateAnswersOnDuplicate = updateAnswersOnDuplicate, preserveIds = true)
                .import(content)
            db.cardStateDao().upsertAll(backup.study.cardState.map { it.toEntity() })
            db.reviewLogDao().insertAll(backup.study.reviewLog.map { it.toEntity() })
            // The content import may have rewritten a question's hash (a
            // one-option question becomes a flashcard, or an older hash
            // formula changed). The study rows arrive verbatim, so reconcile
            // them before the transaction commits or the next study pull's
            // stale sweep deletes the schedule.
            reconcileRestoredCardHashes()
            for (paper in backup.study.paperCreated) {
                db.paperDao().updateCreatedAt(paper.id, paper.createdAt)
                // Missing on pre-v20 backups: leave the importer's order.
                paper.sortOrder?.let { db.paperDao().updateSortOrder(paper.id, it) }
            }
            for (panel in backup.study.panels) restorePanel(panel)
            for (bp in backup.study.blueprints) restoreBlueprint(bp)
            restoreGradingTrail(backup.study)
        }
        // The database restore above is atomic and has committed by now;
        // a failure in the caller-owned preference stores must not read
        // as a failed restore — it is reported as a partial one.
        val partial = mutableListOf<RestorePartial>()
        try {
            applySettings(backup.settings)
        } catch (e: Exception) {
            partial.add(
                RestorePartialCopy.flagged(RestorePartial.SETTINGS, e) {
                    Logger.e("BACKUP", "Settings restore failed", it)
                }
            )
        }
        try {
            applyInProgress(backup.study.inProgressTest)
        } catch (e: Exception) {
            partial.add(
                RestorePartialCopy.flagged(RestorePartial.IN_PROGRESS, e) {
                    Logger.e("BACKUP", "Resume-snapshot restore failed", it)
                }
            )
        }
        val attemptNote = if (content.attempts.isNotEmpty()) {
            ", ${content.attempts.size} attempts"
        } else {
            ""
        }
        val newerAppNote = if (backup.manifest.dbVersion > db.openHelper.readableDatabase.version) {
            " Note: the backup was taken on a newer app (database v" +
                "${backup.manifest.dbVersion}, v${db.openHelper.readableDatabase.version} " +
                "here); its study rows may use fields this version ignores."
        } else {
            ""
        }
        val partialNote = if (partial.isEmpty()) "" else " " + renderPartialNote(partial)
        return "Restored ${content.papers.size} papers, $questionCount questions" +
            "$attemptNote, ${backup.study.cardState.size} schedules, " +
            "${backup.study.reviewLog.size} reviews." + newerAppNote + partialNote
    }

    /**
     * Restores straight off [input], the way [restore] restores a decoded one:
     * the zip is unzipped as it is read, the bank goes through the streaming
     * importer and the study rows are written a batch at a time, so neither
     * the file, nor the bank, nor the study table ever exists as one object.
     * That is what lets a backup larger than the heap come back at all.
     *
     * Same promise as [restore]: the wipe and the replace share one
     * transaction, so any failure — a truncated archive, an unreadable row, a
     * full disk — leaves the library exactly as it was. The stream is read
     * inside that transaction, which holds the write lock while the file is
     * read; a restore is a deliberate, modal operation, and atomicity is worth
     * the lock. Readers are not blocked (the journal is WAL).
     *
     * The report is the same one [restore] produces for the same backup: the
     * manifest's counts come from the snapshot the archive was written from,
     * so they are the payload's counts, and the study rows are counted as they
     * stream past.
     */
    suspend fun restoreStreaming(
        input: InputStream,
        updateAnswersOnDuplicate: Boolean = false,
        applySettings: suspend (McqBackupFormat.SettingsFile) -> Unit = {},
        applyInProgress: suspend (String?) -> Unit = {},
        // Same detail-free partial copy as restore(); see its parameter note.
        renderPartialNote: (List<RestorePartial>) -> String = { RestorePartialCopy.fallback(it) }
    ): String {
        var settings = McqBackupFormat.SettingsFile()
        var inProgress: String? = null
        var schedules = 0
        var reviews = 0
        val cards = ArrayList<CardStateEntity>(BATCH)
        val logs = ArrayList<ReviewLogEntity>(BATCH)

        suspend fun flushCards() {
            if (cards.isEmpty()) return
            db.cardStateDao().upsertAll(cards.toList())
            cards.clear()
        }

        suspend fun flushLogs() {
            if (logs.isEmpty()) return
            db.reviewLogDao().insertAll(logs.toList())
            logs.clear()
        }

        val started = System.currentTimeMillis()
        Logger.i("BACKUP", "Restoring from a streamed backup")
        val manifest = db.withTransaction {
            val read = McqBackupFormat.readStreaming(
                input,
                object : McqBackupFormat.StreamingSink {
                    override suspend fun content(json: InputStream) {
                        wipeAllTables()
                        // The importer's own nested transactions join this
                        // one, so the wipe and everything after it is a single
                        // atomic swap. No dispatcher hop here: a hop would
                        // take the batch writes off this transaction's thread.
                        StreamingImporter(
                            db,
                            updateAnswersOnDuplicate = updateAnswersOnDuplicate,
                            // The archive's study rows reference these ids.
                            preserveIds = true
                        ).importInTransaction({ json })
                    }

                    override suspend fun cardState(row: McqBackupFormat.CardStateRow) {
                        cards += row.toEntity()
                        schedules++
                        if (cards.size >= BATCH) flushCards()
                    }

                    override suspend fun reviewLog(row: McqBackupFormat.ReviewLogRow) {
                        logs += row.toEntity()
                        reviews++
                        if (logs.size >= BATCH) flushLogs()
                    }

                    override suspend fun paperCreated(row: McqBackupFormat.PaperCreated) {
                        db.paperDao().updateCreatedAt(row.id, row.createdAt)
                        row.sortOrder?.let { db.paperDao().updateSortOrder(row.id, it) }
                    }

                    override suspend fun panel(row: McqBackupFormat.PanelRow) {
                        restorePanel(row)
                    }

                    override suspend fun blueprint(row: McqBackupFormat.BlueprintRow) {
                        restoreBlueprint(row)
                    }

                    override suspend fun gradingVersion(row: McqBackupFormat.GradingVersionRow) {
                        db.gradingRulesDao().insertVersion(row.toEntity())
                    }

                    override suspend fun studySession(row: McqBackupFormat.StudySessionRow) {
                        db.studySessionDao().insert(row.toEntity())
                    }

                    override suspend fun inProgressTest(json: String?) {
                        inProgress = json
                    }

                    override suspend fun settings(backup: McqBackupFormat.SettingsFile) {
                        settings = backup
                    }
                }
            )
            flushCards()
            flushLogs()
            // Both sides were replayed from this one archive, so the
            // question's freshly written hash is the truth for its restored
            // card. Reconcile inside the transaction: the study pull treats a
            // mismatch as edited content and deletes the schedule.
            reconcileRestoredCardHashes()
            read
        }
        // The heap after a restore reads as a gate on this path: a streamed
        // restore of a backup much bigger than the heap must finish far below
        // the file's size, and a regression that holds the archive shows up in
        // this line (the same signal the importer logs).
        val elapsed = System.currentTimeMillis() - started
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1048576
        Logger.i(
            "BACKUP",
            "Restored ${manifest.papers} papers, ${manifest.questions} questions, " +
                "$schedules card states, $reviews reviews in ${elapsed}ms, heap " +
                "${usedMb}MB/${runtime.maxMemory() / 1048576}MB"
        )
        // The database restore above is atomic and has committed by now;
        // a failure in the caller-owned preference stores must not read
        // as a failed restore — it is reported as a partial one.
        val partial = mutableListOf<RestorePartial>()
        try {
            applySettings(settings)
        } catch (e: Exception) {
            partial.add(
                RestorePartialCopy.flagged(RestorePartial.SETTINGS, e) {
                    Logger.e("BACKUP", "Settings restore failed", it)
                }
            )
        }
        try {
            applyInProgress(inProgress)
        } catch (e: Exception) {
            partial.add(
                RestorePartialCopy.flagged(RestorePartial.IN_PROGRESS, e) {
                    Logger.e("BACKUP", "Resume-snapshot restore failed", it)
                }
            )
        }
        val attemptNote = if (manifest.attempts > 0) ", ${manifest.attempts} attempts" else ""
        val newerAppNote = if (manifest.dbVersion > db.openHelper.readableDatabase.version) {
            " Note: the backup was taken on a newer app (database v" +
                "${manifest.dbVersion}, v${db.openHelper.readableDatabase.version} " +
                "here); its study rows may use fields this version ignores."
        } else {
            ""
        }
        val partialNote = if (partial.isEmpty()) "" else " " + renderPartialNote(partial)
        return "Restored ${manifest.papers} papers, ${manifest.questions} questions" +
            "$attemptNote, $schedules schedules, $reviews reviews." + newerAppNote + partialNote
    }

    /**
     * Restores a split snapshot: a progress snapshot stream and the content
     * blob stream its manifest names. Same promise as [restoreStreaming] — one
     * transaction wipes and replaces the library, content streams through the
     * importer, study rows land in bounded batches, and every validation
     * failure leaves the database untouched — with bookmarks and attempts
     * injected from the progress file through the importer's session so they
     * behave like a full backup's tail.
     *
     * The progress archive's small parts (manifest, progress.json,
     * settings.json) and the content manifest are validated before the wipe;
     * the content entry is then streamed as the archive is read, and
     * study.json is streamed row by row from the still-open progress stream.
     * Neither archive nor bank is ever held whole.
     */
    suspend fun restoreSnapshot(
        progressInput: InputStream,
        contentInput: InputStream,
        updateAnswersOnDuplicate: Boolean = false,
        applySettings: suspend (McqBackupFormat.SettingsFile) -> Unit = {},
        applyInProgress: suspend (String?) -> Unit = {},
        renderPartialNote: (List<RestorePartial>) -> String = { RestorePartialCopy.fallback(it) }
    ): String {
        var inProgress: String? = null
        var schedules = 0
        var reviews = 0
        val cards = ArrayList<CardStateEntity>(BATCH)
        val logs = ArrayList<ReviewLogEntity>(BATCH)

        suspend fun flushCards() {
            if (cards.isEmpty()) return
            db.cardStateDao().upsertAll(cards.toList())
            cards.clear()
        }

        suspend fun flushLogs() {
            if (logs.isEmpty()) return
            db.reviewLogDao().insertAll(logs.toList())
            logs.clear()
        }

        val started = System.currentTimeMillis()
        Logger.i("BACKUP", "Restoring from a split progress snapshot")
        val progressZip = SnapshotFormat.SnapshotZip(progressInput)
        val contentZip = SnapshotFormat.SnapshotZip(contentInput)
        val manifest: SnapshotFormat.ProgressManifest
        val settings: McqBackupFormat.SettingsFile
        try {
            val head = SnapshotFormat.readProgressHead(progressZip)
            val contentManifest = SnapshotFormat.readContentHead(contentZip)
            if (contentManifest.contentHash != head.manifest.contentHash) {
                throw SnapshotFormat.Invalid(
                    "The snapshot's content file does not belong to this progress snapshot " +
                        "(content hash mismatch)."
                )
            }
            manifest = head.manifest
            settings = head.settings
            db.withTransaction {
                wipeAllTables()
                // The content entry is hashed as it streams, so a corrupted
                // or swapped content payload (valid zip and manifest, wrong
                // bytes) is refused before this transaction commits.
                val contentDigest = java.security.MessageDigest.getInstance("SHA-256")
                val digestingContent = DigestingInputStream(
                    contentZip.stream(),
                    contentDigest
                )
                // Nested transactions join this one. The content's own
                // bookmarks/attempts are absent; the progress file's are
                // injected through the same session handlers. Attempts stream
                // page by page from the still-open progress archive. A content
                // parse failure from JsonPull/LegacyParser surfaces as
                // IllegalArgumentException; map it to the snapshot's clean
                // invalid error so the transaction rolls back.
                try {
                    StreamingImporter(
                        db,
                        updateAnswersOnDuplicate = updateAnswersOnDuplicate,
                        preserveIds = true
                    ).importInTransaction(
                        source = { digestingContent },
                        extraBookmarks = head.progress.bookmarks,
                        extraAttemptsStream = { emitPage ->
                            SnapshotFormat.readAttemptsStreaming(
                                input = progressZip.stream(),
                                onPage = emitPage
                            )
                        }
                    )
                } catch (e: SnapshotFormat.Invalid) {
                    throw e
                } catch (e: IllegalArgumentException) {
                    throw SnapshotFormat.Invalid(
                        "The snapshot's content file is unreadable: " +
                            (e.message ?: "malformed JSON")
                    )
                }
                // The parser stops at the end of the JSON value; drain any
                // trailing bytes so the digest covers the whole entry.
                drainAll(digestingContent)
                val actualContentHash = SnapshotFormat.hex(contentDigest.digest())
                if (actualContentHash != contentManifest.contentHash) {
                    throw SnapshotFormat.Invalid(
                        "The snapshot's content file does not match its manifest " +
                            "(content hash mismatch)."
                    )
                }
                contentZip.drain()
                val studyEntry = progressZip.nextEntry()
                if (studyEntry != SnapshotFormat.STUDY) {
                    throw SnapshotFormat.Invalid(
                        "This progress snapshot is missing ${SnapshotFormat.STUDY} — " +
                            "it may be truncated."
                    )
                }
                McqBackupFormat.readStudyStreaming(
                    progressZip.stream(),
                    object : McqBackupFormat.StreamingSink {
                        override suspend fun cardState(row: McqBackupFormat.CardStateRow) {
                            cards += row.toEntity()
                            schedules++
                            if (cards.size >= BATCH) flushCards()
                        }

                        override suspend fun reviewLog(row: McqBackupFormat.ReviewLogRow) {
                            logs += row.toEntity()
                            reviews++
                            if (logs.size >= BATCH) flushLogs()
                        }

                        override suspend fun paperCreated(row: McqBackupFormat.PaperCreated) {
                            db.paperDao().updateCreatedAt(row.id, row.createdAt)
                            row.sortOrder?.let { db.paperDao().updateSortOrder(row.id, it) }
                        }

                        override suspend fun panel(row: McqBackupFormat.PanelRow) {
                            restorePanel(row)
                        }

                        override suspend fun blueprint(row: McqBackupFormat.BlueprintRow) {
                            restoreBlueprint(row)
                        }

                        override suspend fun gradingVersion(row: McqBackupFormat.GradingVersionRow) {
                            db.gradingRulesDao().insertVersion(row.toEntity())
                        }

                        override suspend fun studySession(row: McqBackupFormat.StudySessionRow) {
                            db.studySessionDao().insert(row.toEntity())
                        }

                        override suspend fun inProgressTest(json: String?) {
                            inProgress = json
                        }
                    }
                )
                progressZip.drain()
                flushCards()
                flushLogs()
                reconcileRestoredCardHashes()
            }
        } catch (e: SnapshotFormat.Invalid) {
            throw e
        } catch (e: McqBackupFormat.Invalid) {
            throw SnapshotFormat.Invalid(e.message ?: "This snapshot is unreadable.")
        } catch (e: ZipLimitException) {
            throw SnapshotFormat.Invalid("The snapshot is too large to read (${e.message}).")
        } catch (e: IOException) {
            throw SnapshotFormat.Invalid("Not a readable snapshot zip: ${e.message}")
        } finally {
            runCatching { contentZip.close() }
            runCatching { progressZip.close() }
        }
        val elapsed = System.currentTimeMillis() - started
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1048576
        Logger.i(
            "BACKUP",
            "Restored ${manifest.papers} papers, ${manifest.questions} questions, " +
                "$schedules card states, $reviews reviews in ${elapsed}ms, heap " +
                "${usedMb}MB/${runtime.maxMemory() / 1048576}MB"
        )
        // Same partial-restore semantics as restoreStreaming: the database
        // restore has committed; a caller-owned preference failure is reported
        // as a partial restore, never as a failed one.
        val partial = mutableListOf<RestorePartial>()
        try {
            applySettings(settings)
        } catch (e: Exception) {
            partial.add(
                RestorePartialCopy.flagged(RestorePartial.SETTINGS, e) {
                    Logger.e("BACKUP", "Settings restore failed", it)
                }
            )
        }
        try {
            applyInProgress(inProgress)
        } catch (e: Exception) {
            partial.add(
                RestorePartialCopy.flagged(RestorePartial.IN_PROGRESS, e) {
                    Logger.e("BACKUP", "Resume-snapshot restore failed", it)
                }
            )
        }
        val attemptNote = if (manifest.attempts > 0) ", ${manifest.attempts} attempts" else ""
        val newerAppNote = if (manifest.dbVersion > db.openHelper.readableDatabase.version) {
            " Note: the backup was taken on a newer app (database v" +
                "${manifest.dbVersion}, v${db.openHelper.readableDatabase.version} " +
                "here); its study rows may use fields this version ignores."
        } else {
            ""
        }
        val partialNote = if (partial.isEmpty()) "" else " " + renderPartialNote(partial)
        return "Restored ${manifest.papers} papers, ${manifest.questions} questions" +
            "$attemptNote, $schedules schedules, $reviews reviews." + newerAppNote + partialNote
    }

    /**
     * Makes every restored schedule carry its question's current hash.
     *
     * A backup taken before database v29 stores a one-option question and the
     * old option-inclusive hash; the content import converts that question to a
     * flashcard and writes the prompt-only hash. The `card_state` rows are
     * replayed verbatim (that is what preserves their ids and FSRS memory), so
     * without this write the study pull's stale-content sweep sees a mismatch
     * and deletes a schedule the learner earned. The same reconciliation also
     * repairs a backup written before any other hash-formula change.
     *
     * The database was wiped and both sides came from the same archive, so the
     * question's hash — just written by the import — is authoritative. Rows are
     * matched by question id; a card whose question is not in the archive is
     * left untouched rather than given a null hash.
     */
    private fun reconcileRestoredCardHashes() {
        db.openHelper.writableDatabase.execSQL(
            "UPDATE card_state SET contentHash = " +
                "(SELECT questions.contentHash FROM questions " +
                "WHERE questions.id = card_state.questionId) " +
                "WHERE EXISTS (SELECT 1 FROM questions " +
                "WHERE questions.id = card_state.questionId)"
        )
    }

    /**
     * Deletes every user table, derived from the schema so a future table
     * cannot silently survive a restore. Room's and Android's own bookkeeping
     * tables are excluded — wiping those would break the framework, not the
     * library. Every foreign key in the schema is ON DELETE CASCADE, so any
     * order is safe.
     */
    private fun wipeAllTables() {
        val database = db.openHelper.writableDatabase
        database.query(
            "SELECT name FROM sqlite_master WHERE type = 'table' " +
                "AND name NOT LIKE 'sqlite_%' " +
                "AND name NOT LIKE 'android_%' " +
                "AND name NOT LIKE 'room_%'"
        ).use { cursor ->
            val tables = buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
            for (table in tables) {
                database.execSQL("DELETE FROM \"$table\"")
            }
        }
    }

    private fun McqBackupFormat.CardStateRow.toEntity() = CardStateEntity(
        paperId = paperId,
        questionId = questionId,
        ease = ease,
        intervalDays = intervalDays,
        dueAt = dueAt,
        reps = reps,
        lapses = lapses,
        leech = leech,
        lastReviewedAt = lastReviewedAt,
        contentHash = contentHash,
        difficulty = difficulty,
        stability = stability,
        stabilityFast = stabilityFast,
        cardState = com.mcqapp.domain.CardStateKind.valueOf(cardState),
        reviewCount = reviewCount,
        suspended = suspended,
        buriedUntil = buriedUntil
    )

    /** Restores the grading versions with their original ids, then sittings. */
    private suspend fun restoreGradingTrail(study: McqBackupFormat.StudyFile) {
        if (study.gradingVersions.isNotEmpty()) {
            db.gradingRulesDao().insertVersions(study.gradingVersions.map { it.toEntity() })
        }
        if (study.studySessions.isNotEmpty()) {
            db.studySessionDao().insertAll(study.studySessions.map { it.toEntity() })
        }
    }

    private fun McqBackupFormat.GradingVersionRow.toEntity() = GradingVersionEntity(
        id = id,
        easySeconds = easySeconds,
        slowSeconds = slowSeconds,
        effectiveFrom = effectiveFrom,
        reason = reason,
        correctnessOnly = correctnessOnly
    )

    private fun McqBackupFormat.StudySessionRow.toEntity() = StudySessionEntity(
        id = id,
        paperId = paperId,
        startedAt = startedAt,
        endedAt = endedAt,
        activeSeconds = activeSeconds
    )

    private fun McqBackupFormat.ReviewLogRow.toEntity() = ReviewLogEntity(
        id = id,
        paperId = paperId,
        questionId = questionId,
        rating = rating,
        reviewedAt = reviewedAt,
        elapsedSeconds = elapsedSeconds,
        stateBefore = stateBefore,
        stabilityAfter = stabilityAfter,
        difficultyAfter = difficultyAfter,
        stabilityFastAfter = stabilityFastAfter,
        intervalDaysAfter = intervalDaysAfter,
        wasGuess = wasGuess,
        wasCorrect = wasCorrect,
        proposedRating = proposedRating,
        gradeSource = gradeSource,
        gradingVersion = ladderVersion,
        predictedRecall = predictedRecall,
        fsrsFitVersion = fsrsFitVersion,
        readingAllowanceSeconds = readingAllowanceSeconds,
        wasSkipped = wasSkipped
    )

    private companion object {
        /**
         * Study rows per insert while a streamed restore runs. The same size
         * as the importer's batches: big enough that a million reviews cost
         * hundreds of statements, small enough that a batch stays a couple of
         * megabytes.
         */
        const val BATCH = 2000
    }
}

/**
 * Hashes bytes as they pass through, without closing the underlying entry
 * stream (the zip owns it). The parser may read only to the end of the JSON
 * value, so the caller drains the rest before checking the digest.
 */
private class DigestingInputStream(
    private val delegate: InputStream,
    private val digest: java.security.MessageDigest
) : InputStream() {
    override fun read(): Int {
        val b = delegate.read()
        if (b >= 0) digest.update(b.toByte())
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = delegate.read(b, off, len)
        if (n > 0) digest.update(b, off, n)
        return n
    }

    override fun close() = Unit
}

private fun drainAll(input: InputStream) {
    val buf = ByteArray(64 * 1024)
    while (input.read(buf) >= 0) {
        // Counted into the digest and dropped.
    }
}
