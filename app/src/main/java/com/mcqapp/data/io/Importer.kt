package com.mcqapp.data.io

import com.mcqapp.data.io.ImportDecision.StoredCandidate
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.CardStateEntity
import com.mcqapp.data.local.PassageEntity
import com.mcqapp.data.local.CorrectAnswerEntity
import com.mcqapp.data.local.OptionEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.local.applyQuestionStats
import com.mcqapp.data.local.deleteByQuestionsChunked
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.local.getForQuestionsChunked
import com.mcqapp.data.local.getMatchesByContentHashesChunked
import com.mcqapp.data.local.placeWithGroup
import com.mcqapp.data.local.replaceQuestionTags
import com.mcqapp.data.repository.resetForNewContent
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.backFromSingleOption
import com.mcqapp.domain.mergedBackContent
import com.mcqapp.domain.passageSearchText
import com.mcqapp.domain.searchableText
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.domain.textContent
import com.mcqapp.domain.toContentJson
import com.mcqapp.util.CELL_IMAGE_MAX_DIMENSION
import com.mcqapp.util.Logger
import com.mcqapp.util.normalizeCellImages
import androidx.room.withTransaction
import kotlinx.serialization.json.Json

/**
 * Stable fallback titles used when a picked file carries no paper/category name.
 *
 * These are deliberately the canonical English values, not localized copy: the
 * importer writes them into the database and out-of-scope readers (the browse
 * "Uncategorized" filter and its SQL) compare the stored title by equality. The
 * UI maps these tokens to localized display strings (see `final_fallback_*`
 * resources and `ImportViewModel.resolveFallbackTitle`).
 */
const val FALLBACK_CATEGORY_TITLE = "Uncategorized"
const val FALLBACK_PAPER_TITLE = "Imported Questions"
const val FALLBACK_UNTITLED_PAPER_TITLE = "Untitled Paper"

/**
 * Stable tokens for the other data-layer fallbacks that used to be raw English
 * literals (a blank DOCX heading, a blank passage, a cloze explanation). Their
 * values are deliberately unchanged: the importer writes them into the database
 * and search/SQL compare them by equality. The UI alone resolves them to
 * localized copy through `fallbackTitleRes` (see `r2_import_*` resources).
 */
const val FALLBACK_CATEGORY_LABEL = "Category"
const val FALLBACK_PASSAGE_TITLE = "Passage"
const val FALLBACK_CLOZE_EXPLANATION = "Cloze card from Anki."

/**
 * Kept as the package-level name the existing JVM tests pin; the rule itself
 * lives in [ImportDecision] alongside the other shared import decisions, so
 * the whole-file and streaming paths cannot disagree about it.
 */
internal fun allDuplicatesPaperSkip(
    isNewPaper: Boolean,
    needsWrite: Boolean,
    sawAnyQuestion: Boolean
): Boolean = ImportDecision.allDuplicatesPaperSkip(isNewPaper, needsWrite, sawAnyQuestion)

/** Package-level delegate to [ImportDecision.countPaper]; see [allDuplicatesPaperSkip]. */
internal fun countPaper(isNewPaper: Boolean, skipped: Boolean): Pair<Int, Int> =
    ImportDecision.countPaper(isNewPaper, skipped)

/** A reason a source did not import verbatim, resolved to copy in the UI. */
sealed interface ImportNote {
    /** Cards a reader dropped because their front or answer was blank. */
    data class AnkiDroppedCards(val count: Int) : ImportNote
    /** Distinct package-local pictures a card referenced but the deck did not carry. */
    data class AnkiMissingMedia(val count: Int) : ImportNote
}

data class ImportReport(
    val newPapers: Int,
    val updatedPapers: Int,
    val newQuestions: Int,
    val updatedQuestions: Int,
    val duplicateQuestions: Int,
    /** Answers corrected on a question that matched existing content. */
    val answersRefreshed: Int = 0,
    val restoredBookmarks: Int = 0,
    val restoredAttempts: Int = 0,
    /** Cards whose review progress was carried in, e.g. from an Anki package. */
    val restoredSchedules: Int = 0,
    /** Card instances dropped for a blank stem or a blank answer. */
    val droppedAnkiStems: Int = 0,
    /** Cards actually imported: questions with no options after normalisation. */
    val recallConverted: Int = 0,
    /**
     * Study schedules deleted because the content the card was learned from
     * changed (text, options, answer key, passage body). The learner is told
     * that these cards start again — a reset must never be silent.
     */
    val schedulesReset: Int = 0,
    /**
     * Rows the JSON/DOCX reader dropped while parsing. The reasons were already
     * shown in the preview's import notes; this count makes the completion
     * report point at them instead of implying a clean import.
     */
    val rowsSkipped: Int = 0,
    /**
     * Short, structured reasons a source (currently Anki) did not come across
     * verbatim. Kept as stable types rather than localized text so the report
     * stays pure; the UI resolves each kind to the selected locale.
     */
    val importNotes: List<ImportNote> = emptyList(),
    /**
     * The streamed restore hit its explicit memory budget: the questions were
     * imported, but review progress was deliberately skipped (with a notice).
     */
    val progressRestoreSkipped: Boolean = false
)

/**
 * Imports an [McqFileDto] into the database.
 *
 * Single-use by design: an instance carries per-import mutable state
 * (`importedFile`, `writtenThisImport`, `storedCandidates`, `sameIdCache`,
 * `importHashCache`) that must not leak between files, so a fresh [Importer] is
 * constructed for every import — reusing one across imports would collide
 * questions against the previous file's written hashes and cached candidates.
 * It is also not safe to run two imports concurrently on one instance.
 *
 * The whole import runs in one `db.withTransaction` block, so a failure at any point
 * rolls back every paper, category, question, passage, schedule, bookmark,
 * attempt and pre-existing row it touched. The streamed path (`StreamingImporter`
 * / `AnkiApkgImporter`) gives the same per-file atomicity by wrapping its whole
 * run in one transaction too; only the memory profile differs.
 */
class Importer(
    private val db: AppDatabase,
    /**
     * Refresh the stored answer key when a file repeats a question's text and
     * options but corrects its answers. Off by default, matching the
     * long-standing "duplicates are skipped" behaviour; the Settings toggle
     * turns it on.
     */
    private val updateAnswersOnDuplicate: Boolean = false,
    /**
     * Keep every question id exactly as the source carries it. Restore sets
     * this: a backup's `card_state`, `review_log`, bookmarks and panel members
     * all reference its ids, so re-deriving one would orphan the learner's
     * progress. A fresh JSON/DOCX import leaves it false and may correct the
     * one id the file never authored.
     */
    private val preserveIds: Boolean = false
) {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * @param scheduling review progress keyed by question id, applied to the
     * questions this import accepts. It sits beside the file rather than in it
     * because scheduling is per-device progress, not question content: see
     * [CardScheduleDto].
     */
    suspend fun import(
        file: McqFileDto,
        scheduling: Map<String, CardScheduleDto> = emptyMap()
    ): ImportReport {
        // One option is not a question with a choice: it is a flashcard whose
        // answer was written as the only option (an older backup, a legacy
        // JSON bank, a one-choice question). Normalise before anything is
        // hashed or written, so the hash, the duplicate checks, the rows and
        // the restored schedules all describe the flashcard this import
        // actually stores. Restores preserve the archive's ids; a fresh import
        // may re-derive the id the file never authored.
        val source = file.withNormalizedFlashcards(preserveIds)
        importedFile = source
        // Per-import state: a reused Importer must not carry the previous
        // file's collision candidates into this one.
        storedCandidates = null
        sameIdCache = null
        importHashCache = null
        writtenThisImport.clear()
        seenPassageIds.clear()
        importProgressLogs = 0
        // A file this app exported carries its own review progress; an explicit
        // map (the Anki path) still wins.
        val restoreScheduling = scheduling.ifEmpty { source.scheduling }
        // currentTimeMillis (not elapsedRealtime): JVM-testable, and this is log timing only.
        val started = System.currentTimeMillis()
        Logger.i("IMPORT", "Starting import of ${source.papers.size} papers")
        var newPapers = 0
        var updatedPapers = 0
        var newQuestions = 0
        var updatedQuestions = 0
        var duplicateQuestions = 0
        var answersRefreshed = 0
        var restoredBookmarks = 0
        var restoredAttempts = 0
        var restoredSchedules = 0
        var schedulesReset = 0
        /** Cards actually written, i.e. questions with no options after normalisation. */
        var importedCards = 0

        db.withTransaction {
            // Snapshot BEFORE any writes: an update can change a stored
            // question's hash, so a probe taken later could miss a hash that
            // was there. Only the hashes this import probes are read — the
            // whole table was a million-row scan to answer a question about
            // one file's hashes (the same reason `getExistingIds` exists).
            val probeHashes = importHashes() + unscaledImportHashes()
            val existingHashes = db.questionDao()
                .getMatchesByContentHashesChunked(probeHashes)
                .mapTo(HashSet()) { it.contentHash }

            // Scale each paper's images just before writing it and drop the
            // scaled twin when the paper is done. The previous whole-file
            // deep copy held a second full bank (every DTO, every base64
            // image) on top of the parsed one, which is what pushed a 100k
            // bank over the heap; one paper at a time keeps the peak flat.
            for (paperDto in source.papers) {
                val scaledPaper = paperDto.withDownscaledImages()
                // Paper identity: match by id first, then by title — the title
                // is the destination the user picks in the import preview
                // ("fill that paper, or make a new one"). See
                // [matchImportedPaper] for why an empty same-title paper keeps
                // its exam settings.
                val paperMatch = matchImportedPaper(db, paperDto.id, paperDto.title)
                val effectivePaperId = paperMatch?.paper?.id ?: paperDto.id
                val isNewPaper = paperMatch == null
                Logger.d("IMPORT", "Paper '${paperDto.title}' (${paperDto.id} -> $effectivePaperId): " +
                    "${if (isNewPaper) "NEW" else "UPDATE"}" +
                    (if (paperMatch?.byTitle == true) " (matched by title)" else "") +
                    (if (paperMatch?.keepStoredTiming == true) ", keeping its exam settings" else "") +
                    ", ${paperDto.categories.size} categories")

                // Per paper: the passage id a question's `passageId` resolves to
                // for THIS paper. A remap decided for one paper must not leak
                // into the next (consolidated_bugs.md A3).
                val passageIdRemap = HashMap<String, String>()

                // Per paper, per category: the current maximum sortOrder, read
                // from the database once and advanced in memory for each new
                // row. The streaming twin does the same (its maxSortLoaded flag
                // resets on every category/paper), so both paths write
                // identical sortOrders from the same file. A fresh query per
                // insert asked the database the same question after every
                // write had already bumped the max by exactly one.
                val maxSortByCategory = HashMap<String, Int>()

                // Never REPLACE papers/categories: REPLACE deletes the row and
                // FK CASCADE wipes its questions, which dedup would then skip.
                if (isNewPaper) {
                    db.paperDao().insertIgnore(
                        PaperEntity(
                            id = effectivePaperId,
                            title = paperDto.title,
                            description = paperDto.description,
                            durationMinutes = paperDto.durationMinutes,
                            negativeMarking = sanitizedNegativeMarking(paperDto.negativeMarking),
                            // Same top slot the streaming importer gives a
                            // new paper, so both paths write identical rows
                            // (the equivalence tests compare whole tables).
                            sortOrder = (db.paperDao().minSortOrder() ?: 0L) - 1L
                        )
                    )
                } else if (paperMatch.keepStoredTiming) {
                    // An empty paper the user made: fill it, but do not
                    // rewrite the exam settings they typed. A blank file
                    // description must not wipe theirs either.
                    db.paperDao().updateTitleAndDescription(
                        id = effectivePaperId,
                        title = paperDto.title,
                        description = paperDto.description.ifBlank { paperMatch.paper.description }
                    )
                } else {
                    db.paperDao().updateFields(
                        id = effectivePaperId,
                        title = paperDto.title,
                        description = paperDto.description,
                        durationMinutes = paperDto.durationMinutes,
                        negativeMarking = sanitizedNegativeMarking(paperDto.negativeMarking)
                    )
                }

                val effectiveCategories = if (paperDto.categories.isEmpty()) {
                    listOf(CategoryDto(id = "$effectivePaperId-uncat", title = FALLBACK_CATEGORY_TITLE, questions = paperDto.topLevelQuestions()))
                } else if (paperDto.questions.isNotEmpty()) {
                    // A bank that keeps a paper's standalone questions beside
                    // its categories: the whole-file JSON reader folds them
                    // into a synthesized "Uncategorized" category, and the
                    // Anki reader hands them over the same way. This DTO path
                    // has to agree with both, or the questions are dropped on
                    // the floor while the restore report counts them.
                    paperDto.categories + CategoryDto(
                        id = "$effectivePaperId-root",
                        title = FALLBACK_CATEGORY_TITLE,
                        questions = paperDto.topLevelQuestions()
                    )
                } else {
                    paperDto.categories
                }
                // Scaled twin of effectiveCategories, in the same order: the
                // synthesized category mirrors the paper's top-level questions.
                val scaledCategories = if (paperDto.categories.isEmpty()) {
                    listOf(CategoryDto(id = "$effectivePaperId-uncat", title = FALLBACK_CATEGORY_TITLE, questions = scaledPaper.topLevelQuestions()))
                } else if (paperDto.questions.isNotEmpty()) {
                    scaledPaper.categories + CategoryDto(
                        id = "$effectivePaperId-root",
                        title = FALLBACK_CATEGORY_TITLE,
                        questions = scaledPaper.topLevelQuestions()
                    )
                } else {
                    scaledPaper.categories
                }

                // A brand-new paper whose questions ALL already exist adds
                // nothing beyond its shell, which was already inserted above:
                // skip writing its categories and questions, so the library
                // does not fill with empty stubs. A paper with no questions at
                // all is not this case — the skip needs a non-empty set.
                val incomingQuestions = effectiveCategories.flatMap { it.questions }
                val incomingHashes = incomingQuestions.map { q -> ContentHash.of(q) }
                if (isNewPaper && incomingHashes.isNotEmpty() &&
                    incomingHashes.all { it in existingHashes }) {
                    // Matching hashes alone are not enough to skip: a question
                    // kept under the same id with a fixed answer key (or other
                    // non-hashed field) must still reach the per-question loop
                    // as an update.
                    val incomingIds = incomingQuestions.map { it.id }
                    val storedById = db.questionDao().getByIdsChunked(incomingIds).associateBy { it.id }
                    val storedCorrectById = db.correctAnswerDao().getForQuestionsChunked(incomingIds)
                        .groupBy({ it.questionId }, { it.optionId })
                    // The scaled twins, because those hold the bytes the rows
                    // store (see ContentHash.nonHashedFieldsDiffer).
                    val incomingScaled = scaledCategories.flatMap { it.questions }
                    val hasAnswerOnlyChange = incomingQuestions.zip(incomingScaled).any { (q, scaledQ) ->
                        storedById[q.id]?.let { stored ->
                            ContentHash.nonHashedFieldsDiffer(
                                stored,
                                storedCorrectById[q.id].orEmpty().toSet(),
                                scaledQ
                            )
                        } == true
                    }
                    if (!hasAnswerOnlyChange) {
                        duplicateQuestions += incomingHashes.size
                        // The shell inserted above holds nothing: remove it
                        // instead of leaving an empty paper in the library.
                        if (isNewPaper) db.paperDao().deleteById(effectivePaperId)
                        Logger.i("IMPORT", "Paper '${paperDto.title}' ($effectivePaperId): " +
                            "all ${incomingHashes.size} questions already exist, skipping paper creation")
                        continue
                    }
                }

                // Passages this paper wrote; their members must end up in the
                // passage's category (the fold below enforces it).
                val paperPassageIds = mutableSetOf<String>()
                // The paper's category rows, read once. Re-reading inside the
                // loop made adding a category O(categories²) row reads — a
                // 2000-category paper paid 2000 full table scans. The list is
                // kept in sync with what we write so a later same-id or
                // same-title entry still matches, exactly as a re-read would.
                val catsInPaper = db.categoryDao().getByPaper(effectivePaperId).toMutableList()
                // Raw file id -> the row this import wrote, for the parent
                // links resolved below. A child can name a parent that appears
                // later in the file, so resolution waits until every category
                // of the paper has been written.
                val rawToEffectiveCategory = HashMap<String, String>()
                val parentLinks = ArrayList<Pair<String, String?>>()
                effectiveCategories.forEachIndexed { categoryIndex, categoryDto ->
                    val scaledCategory = scaledCategories[categoryIndex]
                    // Category identity within the paper: match by id first, then
                    // by title, so re-imports reuse the same category instead of
                    // piling up same-named ones.
                    val matchInPaper = catsInPaper.find { it.id == categoryDto.id }
                        ?: catsInPaper.find { it.title == categoryDto.title }
                    // A category id owned by a DIFFERENT paper must never be
                    // reused: remap to stay unique (else CASCADE wipe).
                    val ownedElsewhere = db.categoryDao().getById(categoryDto.id)
                        ?.takeIf { it.paperId != effectivePaperId }
                    val effectiveCatId = ImportDecision.categoryIdForWrite(
                        categoryDto.id, ownedElsewhere?.paperId, effectivePaperId, matchInPaper?.id
                    )
                    if (ownedElsewhere != null) {
                        Logger.w("IMPORT", "Category id ${categoryDto.id} belongs to paper " +
                            "${ownedElsewhere.paperId}, remapping for paper $effectivePaperId")
                    }
                    rawToEffectiveCategory[categoryDto.id] = effectiveCatId
                    parentLinks += effectiveCatId to categoryDto.parentId

                    if (db.categoryDao().getById(effectiveCatId) == null) {
                        db.categoryDao().insertIgnore(
                            CategoryEntity(
                                id = effectiveCatId,
                                paperId = effectivePaperId,
                                title = categoryDto.title,
                                parentId = categoryDto.parentId,
                                sortOrder = categoryIndex
                            )
                        )
                    } else {
                        db.categoryDao().updateFields(
                            id = effectiveCatId,
                            paperId = effectivePaperId,
                            title = categoryDto.title,
                            parentId = categoryDto.parentId,
                            sortOrder = categoryIndex
                        )
                    }
                    // Mirror the write in the in-memory index so a later entry in
                    // this paper can match it (id or title) without a re-read.
                    catsInPaper.removeAll { it.id == effectiveCatId }
                    catsInPaper += CategoryEntity(
                        id = effectiveCatId,
                        paperId = effectivePaperId,
                        title = categoryDto.title,
                        parentId = categoryDto.parentId,
                        sortOrder = categoryIndex
                    )

                    // Passages referenced by this category's questions are written
                    // right here, inside the same transaction and AFTER the owning
                    // category row exists: a passage's categoryId FK needs it. The
                    // file's `passages` array is global, so the row write happens
                    // once per effective id (first member wins) via seenPassageIds.
                    // The resolution below runs for every referencing category so
                    // each paper's member questions follow the same remap.
                    val categoryPassageIds = categoryDto.questions
                        .mapNotNull { it.passageId }
                        .distinct()
                    for (passageId in categoryPassageIds) {
                        val passageDto = source.passages.firstOrNull { it.id == passageId }
                            ?: continue
                        // A passage id owned by a DIFFERENT paper must never be
                        // reused: REPLACE would move the row, and the stray-fold
                        // below would drag its members into this paper. Remap to
                        // stay unique (consolidated_bugs.md A3).
                        val existing = db.passageDao().getById(passageId)
                        val existingOwner = existing?.let {
                            db.categoryDao().getById(it.categoryId)?.paperId
                        }
                        val effectivePassageId = ImportDecision.passageIdForWrite(
                            passageId, existingOwner, effectivePaperId
                        )
                        if (existingOwner != null && existingOwner != effectivePaperId) {
                            Logger.w(
                                "IMPORT",
                                "Passage id $passageId belongs to paper $existingOwner, " +
                                    "remapping for paper $effectivePaperId"
                            )
                        }
                        passageIdRemap[passageId] = effectivePassageId
                        if (!seenPassageIds.add(effectivePassageId)) continue
                        paperPassageIds.add(effectivePassageId)
                        val existingEffective =
                            if (effectivePassageId == passageId) existing
                            else db.passageDao().getById(effectivePassageId)
                        val incomingPassage = passageDto.withDownscaledImages().toPassageEntity(
                            categoryId = effectiveCatId,
                            sortOrder = existingEffective?.sortOrder ?: 0,
                            json = json
                        )
                        val passageChanged = existingEffective != null &&
                            CardContent.passageChanged(existingEffective, incomingPassage)
                        db.passageDao().upsert(incomingPassage)
                        if (passageChanged) {
                            val members = db.passageDao().memberIds(effectivePassageId)
                            if (members.isNotEmpty()) {
                                // Count only rows that really held a schedule: a
                                // member never studied has nothing to reset, and
                                // counting it would inflate the report.
                                schedulesReset += resetSchedulesForQuestions(members)
                                Logger.i(
                                    "IMPORT",
                                    "  Passage $effectivePassageId changed, reset schedules for ${members.size} card(s)"
                                )
                            }
                        }
                    }

                    categoryDto.questions.forEachIndexed { questionIndex, questionDto ->
                        // Members follow their passage's remap: a question row
                        // must point at the passage row this import wrote
                        // (consolidated_bugs.md A3). The hash follows the
                        // written shape, because that is what the study layer
                        // recomputes from the row.
                        val scaledQuestion = scaledCategory.questions[questionIndex]
                            .passageId
                            ?.let { passageIdRemap[it] }
                            ?.takeIf { it != scaledCategory.questions[questionIndex].passageId }
                            ?.let { scaledCategory.questions[questionIndex].copy(passageId = it) }
                            ?: scaledCategory.questions[questionIndex]
                        // Hash the scaled twin: its images are the bytes this
                        // import actually stores, so a later re-import of an
                        // export (which carries the stored bytes) hashes the
                        // same and deduplicates instead of updating.
                        val contentHash = ContentHash.of(scaledQuestion)
                        // Per-question tracing is O(file size) string building
                        // unless gated: a 100k bank pays it inside the write
                        // transaction. One line per 500 keeps a progress
                        // trace; Logger.verbose turns every line on.
                        importProgressLogs++
                        if (Logger.verbose || importProgressLogs % 500 == 0L) {
                            Logger.d("IMPORT", "  Question id=${questionDto.id}, hash=${contentHash.take(12)}, " +
                                "options=${questionDto.options.size}, correct=${questionDto.correctOptionIds}, " +
                                "textLength=${questionDto.text.length}")
                        }

                        if (contentHash in existingHashes && updateAnswersOnDuplicate) {
                            // Same text and options under a different id: the
                            // file is probably a regenerated bank carrying a
                            // corrected key. Refresh the stored answers.
                            // Resolved from the candidates fetched once for the
                            // whole import rather than three lookups per question.
                            val candidates = collisionCandidates()
                            // Only a candidate whose *content* matches can be
                            // refreshed: the hash deliberately cannot see a
                            // table or a formula, so the first hash hit may be
                            // a different question. Refreshing that one used to
                            // write this file's key onto the wrong row.
                            val candidate = ImportDecision.candidateFor(contentHash, scaledQuestion, candidates)
                            val sameContentId = candidate?.entity?.id
                            if (candidate != null && sameContentId != null) {
                                if (ImportDecision.needsAnswerRefresh(candidate, scaledQuestion)) {
                                    if (ImportDecision.refreshInvalidatesSchedule(candidate, scaledQuestion)) {
                                        // The refreshed key (or image) invalidates the
                                        // schedule the stored content earned, even though
                                        // the question was matched by text. The learner's
                                        // own hide flags are not part of that schedule:
                                        // keep them on a flag-only row so a suspended card
                                        // does not silently reappear in Study.
                                        schedulesReset += resetScheduleFor(
                                            sameContentId, candidate.entity.contentHash
                                        )
                                    }
                                    db.correctAnswerDao().deleteByQuestion(sameContentId)
                                    // Keep the stored option rows, so map the file's
                                    // key onto their ids by position instead of writing
                                    // re-minted ids that reference no option at all.
                                    db.correctAnswerDao().upsertAll(
                                        ContentHash.remapCorrectIdsOntoStored(
                                            candidate.options, scaledQuestion
                                        ).map { optionId ->
                                            com.mcqapp.data.local.CorrectAnswerEntity(
                                                questionId = sameContentId,
                                                optionId = optionId
                                            )
                                        }
                                    )
                                    val tagsCsv = TagNormalizer.toCsv(questionDto.tags)
                                    db.questionDao().updateNonHashedFields(
                                        id = sameContentId,
                                        explanation = scaledQuestion.storedExplanationJson(json),
                                        // Derived from the same blocks written above,
                                        // so answer search never keeps the old text.
                                        backText = scaledQuestion.storedBackSearchText(),
                                        backTextFolded =
                                            scaledQuestion.storedBackSearchText().lowercase(),
                                        marks = questionDto.marks,
                                        difficulty = questionDto.difficulty,
                                        // One CSV folded in Kotlin for both binds:
                                        // SQL lower() is the A-Z fold this bug is.
                                        tags = tagsCsv,
                                        tagsFolded = tagsCsv.lowercase(),
                                        image = scaledQuestion.image,
                                        explanationImage = scaledQuestion.explanationImage
                                    )
                                    // The CSV pair above is only half the tag
                                    // write: the exact-tag index has to be
                                    // rebuilt from the same list, exactly as the
                                    // ordinary write path does below. Without
                                    // it a re-import that changed only a tag
                                    // left the old `question_tags` row behind,
                                    // so the tag vanished from the Study/Test
                                    // pickers and per-tag statistics while
                                    // staying in export, search and the editor.
                                    db.questionTagDao().replaceQuestionTags(
                                        sameContentId, questionDto.tags
                                    )
                                    answersRefreshed++
                                    if (scaledQuestion.options.isEmpty()) importedCards++
                                    Logger.i(
                                        "IMPORT",
                                        "  Refreshed answers on duplicate id=$sameContentId"
                                    )
                                    return@forEachIndexed
                                }
                            }
                        }

                        if (contentHash in existingHashes &&
                            ImportDecision.isSameContent(
                                contentHash, scaledQuestion, collisionCandidates(), writtenThisImport
                            )
                        ) {
                            // The hash only sees text, so two questions differing
                            // solely in a table or a formula share one. Without
                            // the content check the second is dropped as a
                            // duplicate of the first, silently.
                            //
                            // Same text and options, but the hash ignores the
                            // answer key and metadata: the same question id with
                            // a fixed key (or explanation/marks/etc.) is an
                            // update, not a duplicate.
                            // Prefetched once for every id in the file: a missing
                            // id means no stored row, exactly as a null lookup did.
                            val sameId = sameIdRows()[questionDto.id]
                            val changedAnswer = sameId != null &&
                                ContentHash.nonHashedFieldsDiffer(
                                    sameId.first,
                                    sameId.second,
                                    scaledQuestion
                                )
                            if (!changedAnswer) {
                                duplicateQuestions++
                                if (Logger.verbose) {
                                    Logger.d("IMPORT", "  Duplicate question skipped: id=${questionDto.id}")
                                }
                                return@forEachIndexed
                            }
                            if (Logger.verbose) {
                                Logger.d("IMPORT", "  Same content hash but changed answer/metadata: updating id=${questionDto.id}")
                            }
                        }

                        // New questions append after existing ones; updates keep
                        // their current position so re-imports never reorder.
                        val existingQuestion = db.questionDao().getById(questionDto.id)
                        // A question id is global, but a foreign file may reuse
                        // an id the library already stores under a different
                        // paper: REPLACE would move that row (and its options
                        // and answer key) into this paper. Remap to stay unique,
                        // exactly as the category path above does
                        // (consolidated_bugs.md A2).
                        val existingOwner = existingQuestion?.let {
                            db.categoryDao().getById(it.categoryId)?.paperId
                        }
                        val ownedElsewhere = existingOwner != null &&
                            existingOwner != effectivePaperId
                        val effectiveQuestionId = ImportDecision.questionIdForWrite(
                            questionDto.id, existingOwner, effectivePaperId
                        )
                        if (ownedElsewhere) {
                            Logger.w(
                                "IMPORT",
                                "Question id ${questionDto.id} belongs to paper $existingOwner, " +
                                    "remapping for paper $effectivePaperId"
                            )
                        }
                        val questionForWrite = if (effectiveQuestionId == scaledQuestion.id) {
                            scaledQuestion
                        } else {
                            scaledQuestion.copy(id = effectiveQuestionId)
                        }
                        // Did the content this card was learned from change?
                        // A different hash means text, option text/images or
                        // the passage moved — all card content, so no read-back
                        // is needed. A matching hash can still hide a table, a
                        // formula, the key or the question image, so only that
                        // case pays for the full comparison.
                        val contentChanged = ImportDecision.contentChanged(
                            existingQuestion,
                            ownedElsewhere,
                            hashMatches = existingQuestion?.contentHash == contentHash,
                            incoming = questionForWrite
                        ) {
                            val storedOptions = db.optionDao().getByQuestion(effectiveQuestionId)
                            val storedCorrect = db.correctAnswerDao()
                                .getCorrectIds(effectiveQuestionId).toSet()
                            CardContent.of(existingQuestion!!, storedOptions, storedCorrect) !=
                                CardContent.of(questionForWrite)
                        }
                        if (contentChanged) {
                            // Reset means the schedule memory disappears: the
                            // question is now indistinguishable from one nobody
                            // has studied. Review history stays, and so does the
                            // learner's suspend/bury choice — capture the flags
                            // before the delete and re-write them on a fresh row.
                            schedulesReset += resetScheduleFor(effectiveQuestionId, contentHash)
                            Logger.i(
                                "IMPORT",
                                "  Content changed for id=$effectiveQuestionId, schedule reset"
                            )
                        }
                        val resolvedSortOrder = if (existingQuestion == null || ownedElsewhere) {
                            newQuestions++
                            val nextSort = (maxSortByCategory.getOrPut(effectiveCatId) {
                                db.questionDao().getMaxSortOrder(effectiveCatId) ?: -1
                            }) + 1
                            maxSortByCategory[effectiveCatId] = nextSort
                            nextSort
                        } else {
                            updatedQuestions++
                            existingQuestion.sortOrder
                        }
                        if (Logger.verbose || importProgressLogs % 500 == 1L) {
                            Logger.d("IMPORT", "  ${if (existingQuestion == null || ownedElsewhere) "INSERT" else "UPDATE"} " +
                                "id=$effectiveQuestionId, sortOrder=$resolvedSortOrder")
                        }

                        // NOTE: the question row below carries the passageId the
                        // passage rows above were written under, so the id always
                        // resolves inside this transaction.
                        // Built from the scaled twin: the row's element JSON is
                        // what the content hash reads back on the next import.
                        if (questionForWrite.options.isEmpty()) importedCards++
                        db.questionDao().upsert(
                            questionForWrite.toQuestionEntity(
                                categoryId = effectiveCatId,
                                sortOrder = resolvedSortOrder,
                                contentHash = contentHash,
                                json = json
                            )
                        )
                        // An upsert of an existing row can MOVE it: it keeps its
                        // stored sortOrder but lands under effectiveCatId, which
                        // changes the real max of both categories behind our
                        // cache. Drop the source (it may have lost its maximum)
                        // and the destination (it has gained a row at an order
                        // we did not compute) so the next insert in either one
                        // re-reads the database. Pure inserts and same-category
                        // updates leave the cache exact — nextSort above is the
                        // new max — so a run of fresh inserts still hits it.
                        if (existingQuestion != null) {
                            if (existingQuestion.categoryId != effectiveCatId) {
                                maxSortByCategory.remove(existingQuestion.categoryId)
                            }
                            maxSortByCategory.remove(effectiveCatId)
                        }
                        db.questionTagDao().replaceQuestionTags(effectiveQuestionId, questionForWrite.tags)
                        existingHashes.add(contentHash)
                        // A later question in this same file carrying the same
                        // content must collapse onto this one, as it did when
                        // each collision was resolved with its own query.
                        writtenThisImport.getOrPut(contentHash) { mutableListOf() }
                            .add(questionForWrite)

                        // Review progress is applied only to a question this
                        // import accepted. A duplicate is skipped above, so
                        // re-importing a deck does not overwrite a schedule
                        // the user has since moved on with. A question whose
                        // content changed gets no schedule either: the file's
                        // progress describes the old content. Which key names
                        // the card depends on the format the file declares;
                        // [lookupCardSchedule] is the one rule, shared with the
                        // streaming importer.
                        val schedule = if (contentChanged) {
                            null
                        } else {
                            ImportDecision.scheduleFor(
                                restoreScheduling,
                                paperDto.id,
                                questionDto.id,
                                source.version
                            )
                        }
                        schedule?.let { schedule ->
                            // The hash of the bytes as stored, because that is
                            // what the study session recomputes it from: a
                            // mismatch reads as edited content and would reset
                            // the card on the next load.
                            db.cardStateDao().upsert(
                                CardStateEntity(
                                    paperId = effectivePaperId,
                                    questionId = effectiveQuestionId,
                                    ease = schedule.ease,
                                    intervalDays = schedule.intervalDays,
                                    dueAt = schedule.dueAt,
                                    reps = schedule.reps,
                                    lapses = schedule.lapses,
                                    leech = schedule.leech,
                                    lastReviewedAt = schedule.lastReviewedAt,
                                    difficulty = schedule.difficulty,
                                    stability = schedule.stability,
                                    stabilityFast = schedule.stabilityFast,
                                    cardState = importedCardState(
                                        schedule.cardState, schedule.stability
                                    ),
                                    reviewCount = schedule.reviewCount,
                                    suspended = schedule.suspended,
                                    buriedUntil = schedule.buriedUntil,
                                    contentHash = contentHash
                                )
                            )
                            restoredSchedules++
                        }

                        db.optionDao().deleteByQuestion(effectiveQuestionId)
                        db.optionDao().upsertAll(questionForWrite.toOptionEntities(json))
                        db.correctAnswerDao().deleteByQuestion(effectiveQuestionId)
                        db.correctAnswerDao().upsertAll(
                            questionDto.correctOptionIds.map { CorrectAnswerEntity(effectiveQuestionId, it) }
                        )
                    }
                }

                // Resolve every parent link now that the whole paper's raw -> row
                // map exists: a remapped id, a title-matched row or an unknown
                // parent all resolve the same way as the category itself did.
                // A parent the destination paper does not hold (a subtree
                // export, or an ancestor outside the file) becomes a root, so
                // the child is not silently dropped from the drawer and counts.
                for ((categoryId, rawParentId) in parentLinks) {
                    val parentId = rawParentId?.let { raw ->
                        rawToEffectiveCategory[raw]
                            ?: db.categoryDao().getById(raw)
                                ?.takeIf { it.paperId == effectivePaperId }?.id
                    }?.takeIf { it != categoryId }
                    db.categoryDao().updateParent(categoryId, parentId)
                }

                // A passage group only occurs together when its members share
                // the passage's category. A file that scattered members across
                // categories folds them in here, each placed right after the
                // group's last member — the same placement an assignment uses.
                // Appending at the category tail could leave two runs of the
                // same passage separated by unrelated questions, which the
                // session layer then treats as two smaller passages.
                for (passageId in paperPassageIds) {
                    val passage = db.passageDao().getById(passageId) ?: continue
                    val strays = db.questionDao().getMemberCategoriesByPassage(passageId)
                        .filter { it.categoryId != passage.categoryId }
                    if (strays.isEmpty()) continue
                    Logger.i("IMPORT", "Folding ${strays.size} passage member(s) of " +
                        "$passageId into ${passage.categoryId}")
                    for (stray in strays) {
                        db.questionDao().updateCategory(listOf(stray.id), passage.categoryId)
                        db.placeWithGroup(stray.id)
                    }
                }

                // An all-duplicates paper took `continue` above: no shell, no
                // count. Every other paper is a real new or updated paper.
                if (isNewPaper) newPapers++ else updatedPapers++
            }

            // Backup payload: bookmarks restore by id (harmless if the
            // question doesn't exist — BookmarksScreen skips missing rows);
            // attempts restore with fresh ids, results remapped onto them.
            for (questionId in source.bookmarks) {
                if (questionId.isNotBlank() && !db.bookmarkDao().isBookmarked(questionId)) {
                    db.bookmarkDao().add(com.mcqapp.data.local.BookmarkEntity(questionId))
                    restoredBookmarks++
                }
            }
            // Same backup re-imported twice must not double history.
            val knownAttempts = db.attemptDao().getAllAttempts()
                .map { Triple(it.paperId, it.finishedAt, it.score) }.toHashSet()
            for (attempt in source.attempts) {
                if (!knownAttempts.add(Triple(attempt.paperId, attempt.finishedAt, attempt.score))) {
                    continue
                }
                val attemptId = db.attemptDao().insertAttempt(
                    com.mcqapp.data.local.AttemptEntity(
                        paperId = attempt.paperId,
                        title = attempt.title,
                        totalQuestions = attempt.totalQuestions,
                        correctCount = attempt.correctCount,
                        wrongCount = attempt.wrongCount,
                        skippedCount = attempt.skippedCount,
                        score = attempt.score,
                        maxScore = attempt.maxScore,
                        durationSeconds = attempt.durationSeconds,
                        finishedAt = attempt.finishedAt,
                        testType = attempt.testType,
                        requestedCount = attempt.requestedCount,
                        scopeCategoryIds = attempt.scopeCategoryIds,
                        scopeKey = attempt.scopeKey,
                        samplingVersion = attempt.samplingVersion,
                        seed = attempt.seed,
                        exclusionMode = attempt.exclusionMode,
                        targetTopicIds = attempt.targetTopicIds,
                        compositionJson = attempt.compositionJson,
                        variant = attempt.variant,
                        negativeMarking = attempt.negativeMarking
                    )
                )
                val restoredRows = attempt.results.map { r ->
                    com.mcqapp.data.local.QuestionResultEntity(
                        attemptId = attemptId,
                        questionId = r.questionId,
                        categoryTitle = r.categoryTitle,
                        text = r.text,
                        optionsJson = normaliseOptionsJson(json, r.optionsJson),
                        correctOptionIds = r.correctOptionIds,
                        selectedOptionIds = r.selectedOptionIds,
                        isCorrect = r.isCorrect,
                        explanation = r.explanation,
                        explanationImage = r.explanationImage,
                        dwellSeconds = r.dwellSeconds
                    )
                }
                db.attemptDao().insertResults(restoredRows)
                db.questionStatsDao().applyQuestionStats(
                    attempt.paperId, attempt.title, attempt.finishedAt, restoredRows,
                    testType = attempt.testType,
                    samplingVersion = attempt.samplingVersion
                )
                restoredAttempts++
            }
            if (restoredBookmarks > 0 || restoredAttempts > 0) {
                Logger.i("IMPORT", "Restored $restoredBookmarks bookmarks, $restoredAttempts attempts")
            }
        }
        val elapsed = System.currentTimeMillis() - started
        val runtime = Runtime.getRuntime()
        val usedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1048576
        Logger.i("IMPORT", "Import complete: papers $newPapers new/$updatedPapers updated, " +
            "questions $newQuestions new/$updatedQuestions updated, $duplicateQuestions duplicates skipped " +
            "in ${elapsed}ms, heap ${usedMb}MB/${runtime.maxMemory() / 1048576}MB")
        return ImportReport(
            newPapers = newPapers,
            updatedPapers = updatedPapers,
            newQuestions = newQuestions,
            updatedQuestions = updatedQuestions,
            duplicateQuestions = duplicateQuestions,
            answersRefreshed = answersRefreshed,
            restoredBookmarks = restoredBookmarks,
            restoredAttempts = restoredAttempts,
            restoredSchedules = restoredSchedules,
            recallConverted = importedCards,
            schedulesReset = schedulesReset
        )
    }

    /**
     * Deletes one card's schedule because its content changed, keeping the
     * learner's suspend/bury flags on a fresh, empty row. Returns 1 only when a
     * schedule actually existed, so a card that was never studied is not counted
     * as a reset it never had.
     */
    private suspend fun resetScheduleFor(questionId: String, newHash: String): Int {
        val states = db.cardStateDao().getForQuestionsChunked(listOf(questionId))
        if (states.isEmpty()) return 0
        val hidden = states.filter { it.suspended || it.buriedUntil != null }
        db.cardStateDao().deleteByQuestion(questionId)
        hidden.forEach { state ->
            db.cardStateDao().upsert(state.resetForNewContent(newHash))
        }
        return 1
    }

    /** The passage-body version of [resetScheduleFor], for a whole member group. */
    private suspend fun resetSchedulesForQuestions(questionIds: List<String>): Int {
        val states = db.cardStateDao().getForQuestionsChunked(questionIds)
        val withSchedule = states.size
        db.cardStateDao().deleteByQuestionsChunked(questionIds)
        // A passage-body edit does not change a member's own content hash, so
        // a hidden card keeps its stored hash on the flag-only row — the same
        // rule PassageStore applies to its group resets (G07).
        states.filter { it.suspended || it.buriedUntil != null }.forEach { state ->
            db.cardStateDao().upsert(state.resetForNewContent(state.contentHash))
        }
        return withSchedule
    }

    /**
     * Every content hash this import could produce, from the scaled DTOs —
     * the same inputs the question loop hashes (and the row stores), so the
     * collision prefetch, the existing-hash snapshot and the per-question
     * lookup always agree. Scaled once per import: the snapshot needs it up
     * front now, and [loadCollisionCandidates] reuses it.
     */
    private fun importHashes(): Set<String> {
        importHashCache?.let { return it }
        val hashes = importedFile?.papers.orEmpty()
            .flatMap { paper ->
                // Scale one paper at a time: only this paper's scaled twin and
                // the hash set are live, never a second copy of the whole bank.
                val scaled = paper.withDownscaledImages()
                scaled.categories.flatMap { it.questions } + scaled.topLevelQuestions()
            }
            .mapTo(mutableSetOf()) { question ->
                ContentHash.of(question)
            }
        importHashCache = hashes
        return hashes
    }

    /**
     * The hashes the paper-skip pre-check probes, which are taken *before*
     * scaling. Downscaling can change a picture's bytes and so a question's
     * hash, so these are not always in [importHashes]; the snapshot has to
     * cover both or a re-import could stop skipping a paper.
     */
    private fun unscaledImportHashes(): Set<String> = importedFile?.papers.orEmpty()
        .flatMap { paper -> paper.categories.flatMap { it.questions } + paper.topLevelQuestions() }
        .mapTo(mutableSetOf()) { ContentHash.of(it) }

    /** Memoised [importHashes], reset with the per-import state. */
    private var importHashCache: Set<String>? = null

    /** The file being imported, kept so collision candidates can be gathered. */
    private var importedFile: McqFileDto? = null

    /** Questions this import has already written, by content hash. */
    private val writtenThisImport = mutableMapOf<String, MutableList<QuestionDto>>()

    /**
     * Counter for the gated per-question trace lines (one per 500 instead of
     * one per row); reset with the per-import state below.
     */
    private var importProgressLogs = 0L

    /**
     * Passage ids whose rows this import has already written, so a passage
     * referenced by questions in several categories lands in the database
     * exactly once — under the first member's category.
     */
    private val seenPassageIds = mutableSetOf<String>()

    /** Collision candidates, fetched once per import and then reused. */
    private var storedCandidates: Map<String, List<StoredCandidate>>? = null

    /**
     * One pass over the questions and options of everything whose hash is
     * present before this import, keyed by hash.
     *
     * Every hash the file can produce is needed up front, which the parsed DTOs
     * already give us. Nothing is fetched at all unless a collision actually
     * happens, so a first import — where no hash can match — is unaffected.
     */
    private suspend fun loadCollisionCandidates(): Map<String, List<StoredCandidate>> {
        val hashes = importHashes()
        if (hashes.isEmpty()) return emptyMap()
        val matches = db.questionDao().getMatchesByContentHashesChunked(hashes)
        if (matches.isEmpty()) return emptyMap()
        val ids = matches.map { it.id }
        val entities = db.questionDao().getByIdsChunked(ids).associateBy { it.id }
        val optionsByQuestion = db.optionDao().getForQuestionsChunked(ids).groupBy { it.questionId }
        val correctByQuestion = db.correctAnswerDao().getForQuestionsChunked(ids)
            .groupBy({ it.questionId }, { it.optionId })
        // `matches` arrives in row order, as `getIdByContentHash` did, so taking
        // the first for a hash picks the same row that call would have.
        return matches
            .mapNotNull { match -> entities[match.id]?.let { it to match.contentHash } }
            .groupBy({ it.second }, { pair ->
                StoredCandidate(
                    pair.first,
                    optionsByQuestion[pair.first.id].orEmpty(),
                    correctByQuestion[pair.first.id].orEmpty().toSet()
                )
            })
    }

    /** Stored question + answer key per incoming id, fetched once. */
    private var sameIdCache: Map<String, Pair<com.mcqapp.data.local.QuestionEntity, Set<String>>>? = null

    private suspend fun sameIdRows(): Map<String, Pair<com.mcqapp.data.local.QuestionEntity, Set<String>>> {
        sameIdCache?.let { return it }
        val ids = importQuestionIds()
        if (ids.isEmpty()) {
            val none = emptyMap<String, Pair<com.mcqapp.data.local.QuestionEntity, Set<String>>>()
            sameIdCache = none
            return none
        }
        val idList = ids.toList()
        val entities = db.questionDao().getByIdsChunked(idList).associateBy { it.id }
        val correct = db.correctAnswerDao().getForQuestionsChunked(idList)
            .groupBy({ it.questionId }, { it.optionId })
        val rows: Map<String, Pair<com.mcqapp.data.local.QuestionEntity, Set<String>>> =
            buildMap {
                for (entity in entities.values) {
                    put(entity.id, entity to correct[entity.id].orEmpty().toSet())
                }
            }
        sameIdCache = rows
        return rows
    }

    private fun importQuestionIds(): Set<String> = importedFile?.papers.orEmpty()
        .flatMap { paper -> paper.categories.flatMap { it.questions } + paper.topLevelQuestions() }
        .mapTo(mutableSetOf()) { it.id }

    /** Collision candidates, fetched on first need and then reused. */
    private suspend fun collisionCandidates(): Map<String, List<StoredCandidate>> {
        if (storedCandidates == null) storedCandidates = loadCollisionCandidates()
        return storedCandidates.orEmpty()
    }

/**
 * Coerces an imported result's `optionsJson` into something decodable.
 *
 * The column is read back with a strict decoder, so a backup carrying
 * `"optionsJson": "x"` would otherwise store a value that throws forever.
 * Anything that is not a JSON array of options becomes an empty list.
 */
private fun normaliseOptionsJson(json: Json, raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "[]"
    return try {
        // Only the shape is checked here, so a valid array is stored verbatim
        // with no re-encoding drift. The strict decode happens on read, and is
        // guarded there too.
        if (json.parseToJsonElement(trimmed) is kotlinx.serialization.json.JsonArray) {
            trimmed
        } else {
            Logger.w("IMPORT", "Dropping optionsJson that is not an array")
            "[]"
        }
    } catch (e: Exception) {
        Logger.w("IMPORT", "Dropping unreadable optionsJson: ${e.message}")
        "[]"
    }
}

}

/**
 * The one-option rule applied to every incoming DTO from every path (JSON,
 * `.apkg`, backup restore).
 *
 * A single option is not a choice: it is the answer of a flashcard, written in
 * the only shape a legacy file had. Converting it here — before hashing,
 * duplicate detection, row building or schedule restore — keeps every one of
 * those describing the card that is actually stored. The rule itself is
 * [backFromSingleOption], shared with the database migration and the editor, so
 * a cloze placeholder is replaced rather than appended and an existing
 * explanation follows the answer.
 *
 * A zero-option DTO passes through untouched: it is already a flashcard. A
 * two-or-more-option DTO is a multiple-choice card and also passes through.
 *
 * [preserveId] is for restore: a backup's ids are referenced by its study rows
 * (`card_state`, `review_log`, bookmarks, panels), so the replay must keep every
 * id exactly as the archive stored it. A fresh import leaves it false and may
 * re-derive the one id the file never authored (see [promptOnlyIdIfGenerated]).
 */
internal fun QuestionDto.normalizedFlashcard(preserveId: Boolean = false): QuestionDto {
    if (!convertsToFlashcard()) return this
    val answer = options.single()
    // A DTO may carry its explanation as flat text only; treat that exactly as
    // the writer would (one text block), or the merge would read it as absent
    // and drop it.
    val explanationBlocks = explanationElements.ifEmpty {
        if (explanation.isBlank()) emptyList() else listOf(ContentElement.TextElement(explanation))
    }
    // No answer content may disappear when the back already has a picture of
    // its own: the shared merge decides where the answer's picture goes.
    val merged = mergedBackContent(
        optionElements = answer.elements,
        optionText = answer.text,
        optionImage = answer.image,
        explanationElements = explanationBlocks,
        explanationImage = explanationImage
    )
    return copy(
        id = if (preserveId) id else promptOnlyIdIfGenerated(),
        options = emptyList(),
        // A flashcard has no answer key: the option *is* the answer.
        correctOptionIds = emptyList(),
        explanation = merged.elements.textContent,
        explanationElements = merged.elements,
        explanationImage = merged.image
    )
}

/** One option and no choice: exactly the shape the importers turn into a card. */
internal fun QuestionDto.convertsToFlashcard(): Boolean = options.size == 1

/**
 * The prompt-only id for a normalised card, when the file authored none.
 *
 * [LegacyParser.stableQuestionId] mints an id from text *and* options for an
 * id-less question. A one-option source therefore minted an id the card no
 * longer matches after conversion; this re-derives the prompt-only identity so
 * a re-import of the same prompt with a corrected answer lands on the stored
 * card. The check is the exact value the parser would mint for this DTO, not
 * the id's shape: an id the file authored — including a generated-looking one
 * from an older database — is kept.
 */
private fun QuestionDto.promptOnlyIdIfGenerated(): String {
    val promptText = elements.ifEmpty { listOf(ContentElement.TextElement(text)) }.textContent
    if (id.isNotBlank() && id != LegacyParser.stableQuestionId(promptText, options)) return id
    return LegacyParser.stableQuestionId(promptText, emptyList())
}

/** [normalizedFlashcard] over a whole file, so every write path sees one shape. */
internal fun McqFileDto.withNormalizedFlashcards(preserveIds: Boolean = false): McqFileDto = copy(
    papers = papers.map { it.withNormalizedFlashcards(preserveIds) }
)

internal fun PaperDto.withNormalizedFlashcards(preserveIds: Boolean = false): PaperDto = copy(
    questions = questions.map { it.normalizedFlashcard(preserveIds) },
    categories = categories.map { category ->
        category.copy(questions = category.questions.map { it.normalizedFlashcard(preserveIds) })
    }
)

/**
 * Deep-copies the file with every question image downscaled — the single
 * scaler, also what the import path calls (it takes the papers back out and
 * zips them against the originals). Pure DTO work: no database calls, safe to
 * run before the import transaction.
 */
internal fun McqFileDto.withDownscaledImages(): McqFileDto = copy(
    passages = passages.map { it.withDownscaledImages() },
    papers = papers.map { it.withDownscaledImages() }
)

/**
 * The single paper-level scaler, reused by the whole-file scaler above and by
 * the import loop (which scales one paper at a time so a large bank never
 * holds both the parsed and a fully scaled copy at once).
 */
internal fun PaperDto.withDownscaledImages(): PaperDto = copy(
    questions = questions.map { it.withDownscaledImages() },
    categories = categories.map { category ->
        category.copy(questions = category.questions.map { it.withDownscaledImages() })
    }
)

/**
 * The question-level scaler. An image hides in more than the scalar fields:
 * the structured elements of the question, the explanation and every option
 * can each carry a [ContentElement.ImageElement], and a foreign file (an Anki
 * deck's media, a legacy JSON with an inline base64 picture) can put a
 * full-size one there. Storing those untouched keeps the bloat this scaler
 * exists to remove. Table cells carry pictures too, at the smaller
 * [CELL_IMAGE_MAX_DIMENSION] cap.
 *
 * [scale] is injectable only so the cap wiring can be asserted off-device:
 * the default is [ImageDownscale.downscaleDataUri], and the two call sites are
 * where 1280 (top level) and 800 (cell) are decided.
 */
internal fun QuestionDto.withDownscaledImages(
    scale: (src: String?, maxDimension: Int) -> String? = ImageDownscale::downscaleDataUri
): QuestionDto =
    withScaledImages(
        scale = { downscaleAt(scale, it, ImageDownscale.DEFAULT_MAX_DIMENSION) },
        cellScale = { downscaleAt(scale, it, CELL_IMAGE_MAX_DIMENSION) }
    )

/**
 * The same traversal with the scaler injected, so the pure part can be
 * asserted off-device: [withDownscaledImages] hands it [ImageDownscale], whose
 * bitmap work needs a real device (Robolectric passes every image through
 * untouched), so a fake scaler is the only way to pin which fields are visited.
 * [cellScale] has no default: a cell image has a different cap from a
 * top-level one, and a caller that forgets it must not silently inherit 1280.
 *
 * [includeCells] off leaves every [ContentElement.TableElement] untouched. The
 * preview hash needs that: `ContentHash.of` reads `textContent`, which drops
 * tables, so normalising a cell there is dead work — and an oversized cell
 * picture would spend the once-per-session warning before the real import.
 */
internal fun QuestionDto.withScaledImages(
    scale: (String?) -> String?,
    cellScale: (String?) -> String?,
    includeCells: Boolean = true
): QuestionDto = copy(
    elements = elements.withScaledImages(scale, cellScale, includeCells),
    image = scale(image),
    options = options.map {
        it.copy(
            elements = it.elements.withScaledImages(scale, cellScale, includeCells),
            image = scale(it.image)
        )
    },
    explanationElements = explanationElements.withScaledImages(scale, cellScale, includeCells),
    explanationImage = scale(explanationImage)
)

/**
 * Every image element's src goes through [scale]; every table cell goes through
 * [normalizeCellImages] with [cellScale]. The normaliser also canonicalises the
 * payload and drops torn tags, so the cell that reaches the row is the same
 * shape a re-import reads back and the content comparison compares.
 *
 * With [includeCells] off a [ContentElement.TableElement] is returned exactly
 * as it arrived: [cellScale] is never called, nothing is logged, and even a
 * torn tag survives. Only callers that never read the cells (the preview hash)
 * may pass false; the import and the 800-scaled comparison keep it on.
 */
internal fun List<ContentElement>.withScaledImages(
    scale: (String?) -> String?,
    cellScale: (String?) -> String?,
    includeCells: Boolean = true
): List<ContentElement> =
    map { element ->
        when (element) {
            is ContentElement.ImageElement -> ContentElement.ImageElement(scale(element.src) ?: element.src)
            is ContentElement.TableElement -> if (!includeCells) {
                element
            } else {
                element.copy(
                    rows = element.rows.map { row ->
                        row.map { cell ->
                            normalizeCellImages(cell, cellScale) { message ->
                                Logger.warnOnce("IMPORT", message)
                            }
                        }
                    }
                )
            }
            else -> element
        }
    }

/** One image through the injected scaler at an explicit cap. */
private fun downscaleAt(
    scale: (String?, Int) -> String?,
    src: String?,
    maxDimension: Int
): String? = scale(src, maxDimension)

/**
 * The passage-level scaler: a passage's elements carry pictures too, plus the
 * scalar one, at the same 1280/800 caps as a question.
 */
internal fun PassageDto.withDownscaledImages(
    scale: (src: String?, maxDimension: Int) -> String? = ImageDownscale::downscaleDataUri
): PassageDto =
    withScaledImages(
        scale = { downscaleAt(scale, it, ImageDownscale.DEFAULT_MAX_DIMENSION) },
        cellScale = { downscaleAt(scale, it, CELL_IMAGE_MAX_DIMENSION) }
    )

internal fun PassageDto.withScaledImages(
    scale: (String?) -> String?,
    cellScale: (String?) -> String?,
    includeCells: Boolean = true
): PassageDto = copy(
    elements = elements.withScaledImages(scale, cellScale, includeCells),
    image = scale(image)
)

/**
 * The row a scaled question is stored as. [this] must be the scaled twin: the
 * row's element JSON is what [ContentHash.sameQuestionContent] reads back, so a
 * row built from the file's original bytes would read as changed on every
 * re-import and the full-size picture would survive the scaler after all.
 */
internal fun QuestionDto.toQuestionEntity(
    categoryId: String,
    sortOrder: Int,
    contentHash: String,
    json: Json
): QuestionEntity {
    val elements = elements.ifEmpty { listOf(ContentElement.TextElement(text)) }
    // A flashcard's back is its explanation: the same blocks are the searchable
    // back and a card that will show nothing on reveal. Written for every
    // question (an MCQ's explanation is searchable there too), from the scaled
    // twin, so search and the stored row agree.
    val backElements = explanationElements.ifEmpty { listOf(ContentElement.TextElement(explanation)) }
    val backSearchText = backElements.searchableText
    // One normalised list cuts the CSV and the `question_tags` index
    // (`replaceQuestionTags` reads the same list), so a file carrying "Java"
    // and "java" stores one tag in both rather than two in the CSV and one in
    // the index.
    val tagsCsv = TagNormalizer.toCsv(tags)
    return QuestionEntity(
        id = id,
        categoryId = categoryId,
        passageId = passageId,
        text = elements.toContentJson(json),
        searchText = elements.searchableText,
        searchTextFolded = elements.searchableText.lowercase(),
        image = image,
        explanation = backElements.toContentJson(json),
        explanationImage = explanationImage,
        backText = backSearchText,
        backTextFolded = backSearchText.lowercase(),
        difficulty = difficulty,
        marks = marks,
        tags = tagsCsv,
        tagsFolded = tagsCsv.lowercase(),
        sortOrder = sortOrder,
        contentHash = contentHash
    )
}

/** The explanation column of a scaled question, derived the way `text` is. */
internal fun QuestionDto.storedExplanationJson(json: Json): String =
    explanationElements.ifEmpty { listOf(ContentElement.TextElement(explanation)) }.toContentJson(json)

/**
 * The back's searchable text, from the same blocks [storedExplanationJson]
 * writes. The duplicate-refresh path rewrites the explanation in place, so its
 * `backText`/`backTextFolded` twins must be recomputed from those blocks in the
 * same write; never from the old row or a flattened field.
 */
internal fun QuestionDto.storedBackSearchText(): String =
    explanationElements.ifEmpty { listOf(ContentElement.TextElement(explanation)) }.searchableText

/** The option rows a scaled question is stored as, in file order. */
internal fun QuestionDto.toOptionEntities(json: Json): List<OptionEntity> =
    options.mapIndexed { index, option ->
        val elements = option.elements.ifEmpty { listOf(ContentElement.TextElement(option.text)) }
        OptionEntity(
            id = option.id,
            questionId = id,
            text = elements.toContentJson(json),
            searchText = elements.searchableText,
            searchTextFolded = elements.searchableText.lowercase(),
            image = option.image,
            sortOrder = index
        )
    }

/** The row a scaled passage is stored as; its elements are the rendered body. */
internal fun PassageDto.toPassageEntity(
    categoryId: String,
    sortOrder: Int,
    json: Json
): PassageEntity {
    val elements = elements.ifEmpty { listOf(ContentElement.TextElement("")) }
    return PassageEntity(
        id = id,
        categoryId = categoryId,
        title = title,
        text = elements.toContentJson(json),
        searchText = passageSearchText(title, elements),
        searchTextFolded = passageSearchText(title, elements).lowercase(),
        image = image,
        sortOrder = sortOrder
    )
}

/**
 * A `negativeMarking` the scoring treats as a magnitude: the UI cannot type a
 * minus, so only an imported or restored bank can carry one, and a negative
 * value would make every wrong answer *add* marks. Non-finite values are
 * rejected the same way (consolidated_bugs.md D11).
 */
internal fun sanitizedNegativeMarking(value: Double): Double =
    if (value.isFinite() && value > 0.0) value else 0.0
