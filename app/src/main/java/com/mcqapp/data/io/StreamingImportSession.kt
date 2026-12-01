package com.mcqapp.data.io

import com.mcqapp.data.io.ImportDecision.StoredCandidate
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.AttemptEntity
import com.mcqapp.data.local.BookmarkEntity
import com.mcqapp.data.local.CardStateEntity
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.ContentHashMatch
import com.mcqapp.data.local.CorrectAnswerEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.local.QuestionResultEntity
import com.mcqapp.data.local.addAllChunked
import com.mcqapp.data.local.applyQuestionStats
import com.mcqapp.data.local.deleteByQuestionsChunked
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.local.getForQuestionsChunked
import com.mcqapp.data.local.getMatchesByContentHashesChunked
import com.mcqapp.data.local.placeWithGroup
import com.mcqapp.data.local.replaceQuestionTags
import com.mcqapp.data.repository.resetForNewContent
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.util.Logger
import androidx.room.withTransaction
import kotlinx.serialization.json.Json

/**
 * Generous caps on the two O(cards) structures a streamed restore buffers:
 * pages of the file's `scheduling` tail, and one target per accepted question.
 * The preview deliberately streams the tail without holding it; without these
 * caps the writer quietly grew to the whole-file importer's heap profile and a
 * studied million-card backup could OOM. Hitting a cap is never silent: the
 * questions still import and the completion dialog says progress was skipped.
 */
internal const val DEFAULT_MAX_SCHEDULE_PAGES = 256
internal const val DEFAULT_MAX_SCHEDULE_TARGETS = 500_000

internal fun schedulePageWithinCap(
    currentPages: Int,
    incoming: Int,
    maxPages: Int = DEFAULT_MAX_SCHEDULE_PAGES
): Boolean = currentPages + incoming <= maxPages

internal fun scheduleTargetWithinCap(
    currentTargets: Int,
    maxTargets: Int = DEFAULT_MAX_SCHEDULE_TARGETS
): Boolean = currentTargets < maxTargets

/** Pure, stateful form of the cap decision, so the boundary is JVM-testable. */
internal class ScheduleRestoreBudget(
    private val maxPages: Int = DEFAULT_MAX_SCHEDULE_PAGES,
    private val maxTargets: Int = DEFAULT_MAX_SCHEDULE_TARGETS
) {
    private var pages = 0
    private var targets = 0

    /** Once true, no further pages or targets are accepted and progress is skipped. */
    var exhausted: Boolean = false
        private set

    fun tryAddPage(size: Int): Boolean {
        if (exhausted || size <= 0) return false
        if (!schedulePageWithinCap(pages, size, maxPages)) {
            exhausted = true
            return false
        }
        pages += size
        return true
    }

    fun tryAddTarget(): Boolean {
        if (exhausted) return false
        if (!scheduleTargetWithinCap(targets, maxTargets)) {
            exhausted = true
            return false
        }
        targets++
        return true
    }
}

/**
 * The per-batch writer shared by every streaming import (`StreamingImporter` for
 * JSON, `AnkiApkgImporter` for `.apkg`).
 *
 * It deliberately mirrors `Importer.import` step for step, replacing its
 * whole-file maps (`existingHashes`, `collisionCandidates`, `sameIdRows`,
 * `writtenThisImport`) with per-batch equivalents: a batch asks the database
 * only about its own ids and hashes, so nothing scales with the file. The paper
 * and category bookkeeping is emitted by the feeder — a JSON parser or the Anki
 * reader — which announces a paper, then each category, then that category's
 * questions in batches.
 *
 * Review progress ([onQuestions]' `schedules`) is applied to a question the
 * import accepted, exactly as `Importer` applies the file's `scheduling`: a
 * duplicate is skipped, so re-importing a deck does not overwrite a schedule
 * the user has since moved on with. The JSON streaming reader carries schedules
 * in its tail and warns that they are ignored; the Anki reader hands them in
 * per batch, which is where the whole-file importer had them too.
 */
internal class StreamingImportSession(
    private val db: AppDatabase,
    private val json: Json,
    private val updateAnswersOnDuplicate: Boolean,
    val batchSize: Int,
    private val overrides: ImportOverrides,
    private val onProgress: ((Int) -> Unit)?,
    /**
     * Record where each accepted question landed, so the tail's `scheduling`
     * can be applied once it is read. Off for files with no review progress:
     * the map is per accepted question, and a plain bank does not pay it.
     */
    private val captureSchedules: Boolean = false,
    /** Bounds on the two progress-buffering structures; see [ScheduleRestoreBudget]. */
    private val maxSchedulePages: Int = DEFAULT_MAX_SCHEDULE_PAGES,
    private val maxScheduleTargets: Int = DEFAULT_MAX_SCHEDULE_TARGETS,
    /** Keep the source's ids verbatim; backup restore sets this. */
    private val preserveIds: Boolean = false
) {
    private val scheduleBudget = ScheduleRestoreBudget(maxSchedulePages, maxScheduleTargets)
    private var warnedScheduleCap = false

    /** One log line when a cap is hit; the UI notice comes from [report]. */
    private fun noteScheduleCap(limit: String) {
        if (warnedScheduleCap) return
        warnedScheduleCap = true
        Logger.w(
            "STREAMIMPORT",
            "Review progress exceeded the restore budget ($limit): importing questions " +
                "only and skipping progress to stay within memory bounds"
        )
    }
    private var newPapers = 0
    private var updatedPapers = 0
    private var newQuestions = 0
    private var updatedQuestions = 0
    private var duplicateQuestions = 0
    private var answersRefreshed = 0
    private var restoredBookmarks = 0
    private var restoredAttempts = 0
    private var restoredSchedules = 0
    private var schedulesReset = 0
    private var questionsSeen = 0
    /** Cards actually written: questions with no options after normalisation. */
    private var importedCards = 0

    private var paperOpen = false
    private var paperIndex = 0
    private var effectivePaperId = ""

    /** The file's own id for the open paper — the schedule map's key prefix. */
    private var sourcePaperId = ""
    private var isNewPaper = false
    private var categoryIndex = 0
    private val catsInPaper = mutableListOf<CategoryEntity>()
    /** Raw file category id -> effective id we wrote, for the current paper. */
    private val effectiveCatByRawId = HashMap<String, String>()
    /**
     * Effective category id -> the file's raw parent id, resolved at
     * [finishPaper] when every category of the paper is known. A child can
     * name a parent that streams past later, and the parent may have been
     * remapped or title-matched.
     */
    private val parentLinks = ArrayList<Pair<String, String?>>()
    private val pendingCategories = mutableListOf<CategoryEntity>()
    private var flushEnabled = false
    private var needsWrite = false

    /**
     * Whether this paper had any question to consider at all — written,
     * refreshed or found to be a duplicate. The whole-file importer's
     * "all questions already exist" skip needs a non-empty set, so a
     * brand-new paper with no questions must not be skipped; see [finishPaper].
     */
    private var sawAnyQuestion = false
    private var currentCategoryId: String? = null
    private var currentMaxSort = -1
    private var maxSortLoaded = false

    /** passageId -> categoryId of its first member, for this paper. */
    private val paperPassageRecords = LinkedHashMap<String, String>()
    /** raw passage id -> the effective id this import resolves it to, first paper wins */
    private val passageEffective = HashMap<String, String>()
    /** effective passage id -> the raw id the file's tail names the passage by */
    private val passageRawByEffective = HashMap<String, String>()
    /** per paper: raw -> effective for this paper's member questions */
    private val passageIdRemap = HashMap<String, String>()

    /**
     * One entry per accepted question: where it landed, under which of the
     * file's own identities it was named, and its stored content hash. The
     * tail's `scheduling` is read after every paper, so it can only be applied
     * at [finish]. Null unless [captureSchedules] was set.
     */
    private val acceptedSchedules: ArrayList<ScheduleTarget>? =
        if (captureSchedules) ArrayList() else null

    /**
     * One accepted question. [sourcePaperId] and [sourceQuestionId] are the
     * file's own ids — the composite and bare halves of a `scheduling` key —
     * while [paperId] and [questionId] are the effective rows actually
     * written.
     */
    private class ScheduleTarget(
        val sourcePaperId: String,
        val sourceQuestionId: String,
        val paperId: String,
        val questionId: String,
        val contentHash: String
    )

    /** Logged once when a file carries schedules but the import did not ask for them. */
    private var warnedNoScheduleCapture = false

    /** Cards the file had a schedule for that this import did not accept, for the summary. */
    private var skippedSchedules = 0

    /**
     * The file's schedule pages, held from [onSchedules] until [finish] applies
     * them against the settled [acceptedSchedules]. Empty when the import did
     * not ask to restore progress (those pages are dropped and logged there).
     */
    private val bufferedSchedules = mutableListOf<Pair<String, CardScheduleDto>>()

    /** Written passages, globally, in first-member order. */
    private val passagePaper = LinkedHashMap<String, String>()
    private val passageCategory = LinkedHashMap<String, String>()
    private val seenPassageIds = HashSet<String>()

    suspend fun onPaper(header: LegacyParser.PaperHeader) {
        finishPaper()
        startPaper(header)
    }

    suspend fun onCategory(category: CategoryDto) {
        val paperId = effectivePaperId
        val isFirstCategory = categoryIndex == 0
        val title = if (paperIndex == 1 && isFirstCategory && overrides.categoryTitle != null) {
            overrides.categoryTitle
        } else {
            category.title
        }
        val match = catsInPaper.find { it.id == category.id }
            ?: catsInPaper.find { it.title == title }
        val ownedElsewhere = db.categoryDao().getById(category.id)
            ?.takeIf { it.paperId != paperId }
        val effectiveCatId = ImportDecision.categoryIdForWrite(
            category.id, ownedElsewhere?.paperId, paperId, match?.id
        )
        val entity = CategoryEntity(
            id = effectiveCatId,
            paperId = paperId,
            title = title,
            parentId = category.parentId,
            sortOrder = categoryIndex++
        )
        catsInPaper.removeAll { it.id == effectiveCatId }
        catsInPaper += entity
        effectiveCatByRawId[category.id] = effectiveCatId
        parentLinks += effectiveCatId to category.parentId
        if (flushEnabled) writeCategoryRow(entity) else pendingCategories += entity
        currentCategoryId = effectiveCatId
        maxSortLoaded = false
    }

    suspend fun onQuestions(
        categoryId: String,
        questions: List<QuestionDto>,
        schedules: Map<String, CardScheduleDto> = emptyMap()
    ) {
        if (questions.isEmpty()) return
        // The feeder hands back the file's category id; the row may have been
        // matched by title or remapped, so resolve it to what we wrote.
        val effective = effectiveCatByRawId[categoryId] ?: categoryId
        currentCategoryId = effective
        db.withTransaction { processBatch(effective, questions, schedules) }
        questionsSeen += questions.size
        onProgress?.invoke(questionsSeen)
    }

    /**
     * One page of the file's `bookmarks`, written as it streams past. Replaces
     * collecting them into the tail: a "bookmark everything" backup is up to a
     * million ids, which used to be a live list until [finish].
     */
    suspend fun onBookmarks(ids: List<String>) {
        if (ids.isEmpty()) return
        db.withTransaction { restoreBookmarksPage(ids) }
    }

    /**
     * One page of the file's `scheduling`, buffered until the questions have
     * settled. Applying at streaming time only worked when a page arrived
     * after the questions it names — the order the app's own writer puts them
     * in but not one the parser owns: a backup-style file whose member order
     * puts `scheduling` before `papers` (or splits it around them) applied
     * against [acceptedSchedules] while it was still filling, skipped every
     * entry, and silently discarded the bank's review progress. The pages wait
     * here and [finish] applies them once the last paper's questions are in
     * the target map; the memory profile is the whole-file importer's, which
     * already holds the `scheduling` map outright.
     */
    suspend fun onSchedules(entries: List<Pair<String, CardScheduleDto>>) {
        if (entries.isEmpty()) return
        val targets = acceptedSchedules
        if (targets == null) {
            if (!warnedNoScheduleCapture) {
                warnedNoScheduleCapture = true
                Logger.w(
                    "STREAMIMPORT",
                    "Ignoring the file's schedule entries: this import did not " +
                        "ask to restore review progress"
                )
            }
            return
        }
        if (!scheduleBudget.tryAddPage(entries.size)) {
            noteScheduleCap("$maxSchedulePages pages")
            // Release what was buffered: the questions matter, the progress
            // does not, and holding it would defeat the cap entirely.
            bufferedSchedules.clear()
            return
        }
        bufferedSchedules += entries
    }

    /** One page of the file's `attempts`, written as it streams past. */
    suspend fun onAttempts(attempts: List<AttemptDto>) {
        if (attempts.isEmpty()) return
        db.withTransaction { restoreAttemptsPage(attempts) }
    }

    /** Everything after the papers: passages, bookmarks, attempts, schedules. */
    suspend fun finish(tail: LegacyParser.StreamedFile) {
        finishPaper()
        writePassages(tail)
        foldPassageStrays()
        // The streamed path already wrote these through the `on*` handlers
        // above, so what is left here is the whole-tail shape (`streamPapers`,
        // the apkg importer) and the end-of-import summary.
        restoreBookmarksPage(tail.bookmarks)
        restoreAttemptsPage(tail.attempts)
        applyTailSchedules(tail)
        if (skippedSchedules > 0) {
            Logger.i(
                "STREAMIMPORT",
                "Restored $restoredSchedules card states; skipped $skippedSchedules " +
                    "cards the file had a schedule for but this import did not accept"
            )
        }
    }

    fun report() = ImportReport(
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
        schedulesReset = schedulesReset,
        progressRestoreSkipped = scheduleBudget.exhausted
    )

    // --- paper / category -------------------------------------------------

    private suspend fun startPaper(header: LegacyParser.PaperHeader) {
        paperIndex++
        // Preview edits describe the first paper only.
        val editedHeader = if (paperIndex == 1) {
            header.copy(
                title = overrides.paperTitle ?: header.title,
                description = overrides.paperDescription ?: header.description,
                durationMinutes = overrides.durationMinutes ?: header.durationMinutes,
                negativeMarking = overrides.negativeMarking ?: header.negativeMarking
            )
        } else {
            header
        }
        val paperMatch = matchImportedPaper(db, editedHeader.id, editedHeader.title)
        sourcePaperId = editedHeader.id
        effectivePaperId = paperMatch?.paper?.id ?: editedHeader.id
        isNewPaper = paperMatch == null
        if (paperMatch != null) {
            Logger.d("IMPORT", "Paper '${editedHeader.title}' (${editedHeader.id} -> " +
                "$effectivePaperId): UPDATE" +
                (if (paperMatch.byTitle) " (matched by title)" else "") +
                (if (paperMatch.keepStoredTiming) ", keeping its exam settings" else ""))
        }
        if (isNewPaper) {
            db.paperDao().insertIgnore(
                PaperEntity(
                    id = effectivePaperId,
                    title = editedHeader.title,
                    description = editedHeader.description,
                    durationMinutes = editedHeader.durationMinutes,
                    negativeMarking = sanitizedNegativeMarking(editedHeader.negativeMarking),
                    // A freshly imported paper joins the library at the top,
                    // like a hand-made one; a re-import keeps its old slot.
                    sortOrder = (db.paperDao().minSortOrder() ?: 0L) - 1L
                )
            )
        } else if (paperMatch != null && paperMatch.keepStoredTiming) {
            // An empty paper the user made: fill it, but do not rewrite the
            // exam settings they typed. A blank file description must not wipe
            // theirs either.
            db.paperDao().updateTitleAndDescription(
                id = effectivePaperId,
                title = editedHeader.title,
                description = editedHeader.description.ifBlank { paperMatch.paper.description }
            )
        } else {
            db.paperDao().updateFields(
                id = effectivePaperId,
                title = editedHeader.title,
                description = editedHeader.description,
                durationMinutes = editedHeader.durationMinutes,
                negativeMarking = sanitizedNegativeMarking(editedHeader.negativeMarking)
            )
        }
        catsInPaper.clear()
        catsInPaper += db.categoryDao().getByPaper(effectivePaperId)
        effectiveCatByRawId.clear()
        parentLinks.clear()
        pendingCategories.clear()
        // A re-import always writes its categories; a brand-new paper only
        // does once a question actually needs writing. That reproduces the
        // whole-file importer's "all questions already exist" skip, which
        // leaves the paper shell but no categories. A paper with no questions
        // at all is not that case and writes them in finishPaper instead.
        flushEnabled = !isNewPaper
        needsWrite = false
        sawAnyQuestion = false
        categoryIndex = 0
        currentCategoryId = null
        currentMaxSort = -1
        maxSortLoaded = false
        paperPassageRecords.clear()
        passageIdRemap.clear()
        paperOpen = true
    }

    private suspend fun finishPaper() {
        if (!paperOpen) return
        if (flushEnabled) flushNow()
        // The whole-file skip is `isNewPaper && incomingHashes.isNotEmpty() &&
        // all already exist`: a brand-new paper with ZERO questions is not
        // skipped, so its categories are still created (and its paper shell is
        // already written by startPaper). Without `sawAnyQuestion` this treated
        // zero questions like all-duplicates and dropped the empty categories.
        val skipped = ImportDecision.allDuplicatesPaperSkip(isNewPaper, needsWrite, sawAnyQuestion)
        if (skipped) {
            // Every question already exists: nothing was added, so remove the
            // shell startPaper wrote and report no paper at all.
            pendingCategories.clear()
            if (isNewPaper) db.paperDao().deleteById(effectivePaperId)
        } else {
            // No question ever turned writes on, so the pending categories are
            // still unwritten: a new paper with no questions writes them now.
            // (After the flush above this is a no-op.)
            flushNow()
            for ((passageId, categoryId) in paperPassageRecords) {
                if (seenPassageIds.add(passageId)) {
                    passagePaper[passageId] = effectivePaperId
                    passageCategory[passageId] = categoryId
                }
            }
        }
        val (newForPaper, updatedForPaper) = ImportDecision.countPaper(isNewPaper, skipped)
        newPapers += newForPaper
        updatedPapers += updatedForPaper
        // Resolve parent links now that every category of the paper has
        // streamed past. A remapped/title-matched parent resolves to the row
        // this import wrote; a parent the destination paper does not hold (a
        // subtree export, or an ancestor outside the file) makes the category
        // a root instead of a dangling child the tree silently drops.
        for ((categoryId, rawParentId) in parentLinks) {
            val parentId = rawParentId?.let { raw ->
                effectiveCatByRawId[raw]
                    ?: db.categoryDao().getById(raw)
                        ?.takeIf { it.paperId == effectivePaperId }?.id
            }?.takeIf { it != categoryId }
            db.categoryDao().updateParent(categoryId, parentId)
        }
        parentLinks.clear()
        paperOpen = false
    }

    private suspend fun enableWrites() {
        if (flushEnabled) return
        flushEnabled = true
        flushNow()
    }

    private suspend fun flushNow() {
        if (pendingCategories.isEmpty()) return
        for (entity in pendingCategories) writeCategoryRow(entity)
        pendingCategories.clear()
    }

    private suspend fun writeCategoryRow(entity: CategoryEntity) {
        if (db.categoryDao().getById(entity.id) == null) {
            db.categoryDao().insertIgnore(entity)
        } else {
            db.categoryDao().updateFields(
                entity.id, entity.paperId, entity.title, entity.parentId, entity.sortOrder
            )
        }
    }

    // --- questions --------------------------------------------------------

    private suspend fun processBatch(
        categoryId: String,
        questions: List<QuestionDto>,
        schedules: Map<String, CardScheduleDto>
    ) {
        // Normalise first: the one-option rule (see `normalizedFlashcard`) is
        // what the preview showed and what the importer writes, so the preview's
        // delete/edit keys are the normalised ids too. Applying overrides before
        // this left an id-less one-option row keyed by the parser's
        // option-inclusive id: a delete never matched and an edit was dropped.
        val normalizedAll = questions.map { it.normalizedFlashcard(preserveIds) }
        // Apply the bounded preview's edits now that ids and shape agree: a
        // deleted question must not claim a passage's first member, and an
        // edited one is what the whole-file importer would have been handed.
        val applied = if (paperIndex == 1 && !overrides.isEmpty) {
            normalizedAll.mapNotNull { q ->
                when {
                    q.id in overrides.deletedIds -> null
                    else -> overrides.editedQuestions[q.id]?.normalizedFlashcard(preserveIds) ?: q
                }
            }
        } else {
            normalizedAll
        }
        if (applied.isEmpty()) return
        // A question of this paper was seen, whether it is written or turns out
        // to be a duplicate: the whole-file importer's skip needs at least one.
        sawAnyQuestion = true
        val scaled = applied.map { it.withDownscaledImages() }
        // Members follow their passage's remap: a question row must point at
        // the passage row this import writes (consolidated_bugs.md A3). The
        // hash follows the written shape, because that is what the study
        // layer recomputes from the row.
        val effective = scaled.map { q ->
            val pid = q.passageId ?: return@map q
            val eff = passageIdRemap.getOrPut(pid) { resolvePassageId(pid) }
            if (eff == pid) q else q.copy(passageId = eff)
        }
        val hashes = effective.map { ContentHash.of(it) }
        val matchIds = db.questionDao().getMatchesByContentHashesChunked(hashes)
        val matchedIds = matchIds.map { it.id }.distinct()
        val candidates = candidates(matchIds, matchedIds)
        val dbHashes = matchIds.mapTo(HashSet()) { it.contentHash }

        val ids = applied.map { it.id }
        val idEntities = db.questionDao().getByIdsChunked(ids).associateBy { it.id }
        val idCorrect = db.correctAnswerDao().getForQuestionsChunked(ids)
            .groupBy({ it.questionId }, { it.optionId })
        val sameId = idEntities.mapValues { (k, v) -> v to idCorrect[k].orEmpty().toSet() }

        val batchWritten = HashMap<String, MutableList<QuestionDto>>()
        val writtenById = HashMap<String, QuestionEntity>()

        applied.forEachIndexed { index, dto ->
            val scaledQuestion = effective[index]
            val contentHash = hashes[index]
            // Record the passage before any duplicate/refresh decision: the
            // whole-file importer writes passages while scanning a
            // category's questions, so even an all-duplicate category still
            // files its passage under this category. The id recorded is the
            // effective one the member rows carry.
            scaledQuestion.passageId?.let { passageId ->
                paperPassageRecords.putIfAbsent(passageId, currentCategoryId!!)
            }
            val inExisting = contentHash in dbHashes || contentHash in batchWritten

            if (inExisting && updateAnswersOnDuplicate) {
                // The hash cannot see tables or formulas, so a hash hit is only
                // a candidate: refresh a row only when its content is the same
                // question, never write this file's key onto a different one.
                val candidate = ImportDecision.candidateFor(contentHash, scaledQuestion, candidates)
                val sameContentId = candidate?.entity?.id
                if (candidate != null && sameContentId != null &&
                    ImportDecision.needsAnswerRefresh(candidate, scaledQuestion)
                ) {
                    // A refreshed answer means the whole-file importer would
                    // not have taken its "all questions already exist" skip,
                    // so this paper's categories must be written.
                    enableWrites()
                    needsWrite = true
                    if (ImportDecision.refreshInvalidatesSchedule(candidate, scaledQuestion)) {
                        // The key or an image changed: the stored schedule
                        // describes content the learner no longer sees. The
                        // hide flags are the learner's choice, not part of the
                        // invalidated schedule, so keep them on a flag-only row.
                        schedulesReset += resetScheduleFor(
                            sameContentId, candidate.entity.contentHash
                        )
                    }
                    db.correctAnswerDao().deleteByQuestion(sameContentId)
                    // The stored option rows keep their ids: translate the
                    // file's key by position, never write re-minted ids that
                    // point at options this row does not have.
                    db.correctAnswerDao().upsertAll(
                        ContentHash.remapCorrectIdsOntoStored(candidate.options, scaledQuestion)
                            .map { CorrectAnswerEntity(sameContentId, it) }
                    )
                    val tagsCsv = TagNormalizer.toCsv(dto.tags)
                    db.questionDao().updateNonHashedFields(
                        id = sameContentId,
                        explanation = scaledQuestion.storedExplanationJson(json),
                        // Same blocks as the explanation above: the folded
                        // search twins follow the refreshed back, not the row
                        // the refresh replaces.
                        backText = scaledQuestion.storedBackSearchText(),
                        backTextFolded = scaledQuestion.storedBackSearchText().lowercase(),
                        marks = dto.marks,
                        difficulty = dto.difficulty,
                        // One CSV folded in Kotlin for both binds: SQL lower()
                        // is the A-Z fold this bug is.
                        tags = tagsCsv,
                        tagsFolded = tagsCsv.lowercase(),
                        image = scaledQuestion.image,
                        explanationImage = scaledQuestion.explanationImage
                    )
                    // Same as the whole-file importer's refresh: the CSV pair
                    // above is half the tag write. The exact-tag index is
                    // rebuilt from the same list the ordinary write path
                    // below uses, so a re-import that changed only a tag
                    // cannot leave the previous `question_tags` row behind and
                    // strand the tag in export/search/editor while it
                    // disappears from every picker and statistic.
                    db.questionTagDao().replaceQuestionTags(sameContentId, dto.tags)
                    answersRefreshed++
                    if (scaledQuestion.options.isEmpty()) importedCards++
                    return@forEachIndexed
                }
            }

            if (inExisting && ImportDecision.isSameContent(
                    contentHash, scaledQuestion, candidates, batchWritten
                )
            ) {
                val same = sameId[dto.id]
                val changedAnswer = same != null &&
                    ContentHash.nonHashedFieldsDiffer(same.first, same.second, scaledQuestion)
                if (!changedAnswer) {
                    duplicateQuestions++
                    return@forEachIndexed
                }
            }

            val existingQuestion = writtenById[dto.id] ?: sameId[dto.id]?.first
            // A question id is global, but a foreign file may reuse an id the
            // library already stores under a different paper: REPLACE would
            // move that row (and its options and answer key) into this paper.
            // Remap to stay unique, as the whole-file importer's category path
            // does (consolidated_bugs.md A2). A row this import already wrote
            // (writtenById) is adopted with its id, remapped or not.
            val existingOwner = existingQuestion?.let {
                db.categoryDao().getById(it.categoryId)?.paperId
            }
            val ownedElsewhere = existingOwner != null && existingOwner != effectivePaperId
            val effectiveQuestionId = ImportDecision.questionIdForWrite(
                dto.id, existingOwner, effectivePaperId,
                adoptId = existingQuestion?.id?.takeIf { !ownedElsewhere }
            )
            if (ownedElsewhere) {
                Logger.w(
                    "STREAMIMPORT",
                    "Question id ${dto.id} belongs to paper $existingOwner, " +
                        "remapping for paper $effectivePaperId"
                )
            }
            val questionForWrite = if (effectiveQuestionId == scaledQuestion.id) {
                scaledQuestion
            } else {
                scaledQuestion.copy(id = effectiveQuestionId)
            }
            // A changed hash means text, option text/images or the passage
            // changed — all card content. A matching hash can still hide a
            // table, a formula, the key or the question image, so only that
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
                // Absent is "never studied": delete the schedule memory rather
                // than writing a NEW row, and keep the review log. The v30 hide
                // flags survive on a flag-only row so the card stays hidden.
                schedulesReset += resetScheduleFor(effectiveQuestionId, contentHash)
            }
            val resolvedSortOrder = if (existingQuestion == null || ownedElsewhere) {
                if (!maxSortLoaded) {
                    currentMaxSort = db.questionDao().getMaxSortOrder(currentCategoryId!!) ?: -1
                    maxSortLoaded = true
                }
                newQuestions++
                ++currentMaxSort
            } else {
                updatedQuestions++
                // An update of a row stored under another category MOVES it
                // here at its old sortOrder, changing this category's real max
                // behind the cache. Drop the cache so the next insert here
                // re-reads the database, exactly as the whole-file importer's
                // invalidation does. A same-category update leaves the max
                // alone, so a run of fresh inserts still hits the cache.
                if (existingQuestion.categoryId != currentCategoryId) {
                    maxSortLoaded = false
                }
                existingQuestion.sortOrder
            }

            // The question row needs its category row first (FK); for a
            // brand-new paper this is also the moment its categories stop
            // being provisional. Covers updates too: an existing question
            // under a new paper's category still needs that category.
            enableWrites()
            needsWrite = true
            val entity = questionForWrite.toQuestionEntity(
                categoryId = categoryId,
                sortOrder = resolvedSortOrder,
                contentHash = contentHash,
                json = json
            )
            if (questionForWrite.options.isEmpty()) importedCards++
            db.questionDao().upsert(entity)
            db.questionTagDao().replaceQuestionTags(effectiveQuestionId, questionForWrite.tags)
            writtenById[dto.id] = entity
            batchWritten.getOrPut(contentHash) { mutableListOf() }.add(questionForWrite)

            db.optionDao().deleteByQuestion(effectiveQuestionId)
            db.optionDao().upsertAll(questionForWrite.toOptionEntities(json))
            db.correctAnswerDao().deleteByQuestion(effectiveQuestionId)
            db.correctAnswerDao().upsertAll(
                dto.correctOptionIds.map { CorrectAnswerEntity(effectiveQuestionId, it) }
            )

            // A content-changed question gets no restored schedule: the file's
            // progress describes the old content. Its entry is not remembered
            // either, so a tail `scheduling` page reports it as skipped.
            if (!contentChanged) {
                // Accepted, so a tail `scheduling` entry naming it applies at
                // [finish]: remember the file's own ids, the row it landed
                // under and the hash of its stored bytes — while the budget
                // still allows one more target. Beyond it the questions keep
                // importing; only progress is dropped.
                val targets = acceptedSchedules
                if (targets != null) {
                    if (scheduleBudget.tryAddTarget()) {
                        targets.add(
                            ScheduleTarget(
                                sourcePaperId = sourcePaperId,
                                sourceQuestionId = dto.id,
                                paperId = effectivePaperId,
                                questionId = effectiveQuestionId,
                                contentHash = contentHash
                            )
                        )
                    } else {
                        noteScheduleCap("$maxScheduleTargets targets")
                    }
                }

                // Review progress is applied only to a question this import
                // accepted, exactly as the whole-file importer applies the file's
                // `scheduling` map. The hash is the stored bytes' hash, because
                // that is what the study session recomputes: a mismatch reads as
                // edited content and would reset the card on the next load.
                // This map comes from the Anki reader, one paper at a time and
                // keyed by bare question id — the version-1 shape — so the
                // version-1 precedence is the one that describes it; a
                // composite key cannot occur here.
                if (!scheduleBudget.exhausted) {
                    ImportDecision.scheduleFor(schedules, sourcePaperId, dto.id, JSON_LEGACY_VERSION)?.let { schedule ->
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
                                cardState = importedCardState(schedule.cardState, schedule.stability),
                                reviewCount = schedule.reviewCount,
                                suspended = schedule.suspended,
                                buriedUntil = schedule.buriedUntil,
                                contentHash = contentHash
                            )
                        )
                        restoredSchedules++
                    }
                }
            }
        }
    }

    /**
     * Deletes one card's schedule because its content changed, preserving the
     * learner's hide flags on a fresh empty row. Returns 1 only when a schedule
     * actually existed so the report never claims a reset for an unstudied card.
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

    private suspend fun candidates(
        matches: List<ContentHashMatch>,
        matchedIds: List<String>
    ): Map<String, List<StoredCandidate>> {
        if (matchedIds.isEmpty()) return emptyMap()
        val entities = db.questionDao().getByIdsChunked(matchedIds).associateBy { it.id }
        val options = db.optionDao().getForQuestionsChunked(matchedIds).groupBy { it.questionId }
        val correct = db.correctAnswerDao().getForQuestionsChunked(matchedIds)
            .groupBy({ it.questionId }, { it.optionId })
        return matches
            .mapNotNull { match -> entities[match.id]?.let { it to match.contentHash } }
            .groupBy({ it.second }, { pair ->
                StoredCandidate(
                    pair.first,
                    options[pair.first.id].orEmpty(),
                    correct[pair.first.id].orEmpty().toSet()
                )
            })
    }

    // --- tail -------------------------------------------------------------

    /**
     * The passage id this import writes [rawId] under, decided at the first
     * member reference (the rows themselves are written at [writePassages]).
     * A passage owned by another paper — a stored row, or a claim by an
     * earlier paper of this same import whose row only lands at the tail —
     * is remapped for this paper, as the whole-file importer remaps it
     * (consolidated_bugs.md A3).
     */
    private suspend fun resolvePassageId(rawId: String): String {
        val claimed = passageEffective[rawId]
        val effective = if (claimed != null) {
            if (claimed == rawId || claimed == "$effectivePaperId-$rawId") {
                claimed
            } else {
                Logger.w(
                    "STREAMIMPORT",
                    "Passage id $rawId belongs to another paper, " +
                        "remapping for paper $effectivePaperId"
                )
                ImportDecision.passageIdForWrite(rawId, claimed, effectivePaperId)
            }
        } else {
            val existing = db.passageDao().getById(rawId)
            val owner = existing?.let { db.categoryDao().getById(it.categoryId)?.paperId }
            val resolved = ImportDecision.passageIdForWrite(rawId, owner, effectivePaperId)
            if (resolved != rawId) {
                Logger.w(
                    "STREAMIMPORT",
                    "Passage id $rawId belongs to paper $owner, " +
                        "remapping for paper $effectivePaperId"
                )
            }
            resolved
        }
        passageEffective.putIfAbsent(rawId, effective)
        passageRawByEffective[effective] = rawId
        return effective
    }

    private suspend fun writePassages(tail: LegacyParser.StreamedFile) {
        if (passagePaper.isEmpty()) return
        val byId = tail.passages.associateBy { it.id }
        for (passageId in passagePaper.keys.toList()) {
            // The maps are keyed by the effective id; the tail names the
            // passage by its raw file id.
            val rawId = passageRawByEffective[passageId] ?: passageId
            val passageDto = byId[rawId]
            if (passageDto == null) {
                // The whole-file importer only writes a passage that is
                // present in the file's `passages` list.
                passagePaper.remove(passageId)
                passageCategory.remove(passageId)
                continue
            }
            val existing = db.passageDao().getById(passageId)
            val incoming = passageDto.withDownscaledImages().toPassageEntity(
                categoryId = passageCategory.getValue(passageId),
                sortOrder = existing?.sortOrder ?: 0,
                json = json
            )
            val passageChanged = existing != null && CardContent.passageChanged(existing, incoming)
            db.passageDao().upsert(incoming)
            if (passageChanged) {
                val members = db.passageDao().memberIds(passageId)
                if (members.isNotEmpty()) {
                    schedulesReset += resetSchedulesForQuestions(members)
                }
            }
        }
    }

    private suspend fun foldPassageStrays() {
        val byPaper = LinkedHashMap<String, MutableList<String>>()
        for ((passageId, paperId) in passagePaper) {
            byPaper.getOrPut(paperId) { mutableListOf() }.add(passageId)
        }
        for (passageIds in byPaper.values) {
            for (passageId in passageIds) {
                val passage = db.passageDao().getById(passageId) ?: continue
                val strays = db.questionDao().getMemberCategoriesByPassage(passageId)
                    .filter { it.categoryId != passage.categoryId }
                if (strays.isEmpty()) continue
                Logger.i("STREAMIMPORT", "Folding ${strays.size} passage member(s) of " +
                    "$passageId into ${passage.categoryId}")
                for (stray in strays) {
                    db.questionDao().updateCategory(listOf(stray.id), passage.categoryId)
                    // Beside the group, not at the category tail: two runs of
                    // one passage would be read as two smaller passages.
                    db.placeWithGroup(stray.id)
                }
            }
        }
    }

    private suspend fun restoreBookmarksPage(ids: List<String>) {
        // One chunked read of this page's already-stored rows, then one bulk
        // insert of the missing ids. Per-id isBookmarked()+add() paid a query
        // and a statement for every bookmark — a million-id backup was a
        // million round trips. Reading and writing stay in the page's existing
        // transaction, and the count is the number of rows we actually add.
        val candidates = ids.filter { it.isNotBlank() }.distinct()
        if (candidates.isEmpty()) return
        val existing = db.bookmarkDao().getForQuestionsChunked(candidates)
            .mapTo(HashSet()) { it.questionId }
        val missing = candidates.filterNot { it in existing }
        if (missing.isEmpty()) return
        db.bookmarkDao().addAllChunked(missing.map { BookmarkEntity(it) })
        restoredBookmarks += missing.size
    }

    /** Already-stored attempts, read once for the whole import, never per page. */
    private var knownAttempts: HashSet<Triple<String, Long, Double>>? = null

    private suspend fun restoreAttemptsPage(attempts: List<AttemptDto>) {
        if (attempts.isEmpty()) return
        val known = knownAttempts ?: db.attemptDao().getAllAttempts()
            .mapTo(HashSet()) { Triple(it.paperId, it.finishedAt, it.score) }
            .also { knownAttempts = it }
        for (attempt in attempts) {
            if (!known.add(Triple(attempt.paperId, attempt.finishedAt, attempt.score))) {
                continue
            }
            val attemptId = db.attemptDao().insertAttempt(
                AttemptEntity(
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
                QuestionResultEntity(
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
    }

    /**
     * The file's `scheduling`, applied to the questions this import accepted —
     * the same rule the whole-file importer uses for `file.scheduling`, and the
     * same key precedence ([ImportDecision.scheduleFor]), so the two readers cannot
     * disagree about which entry names a card. The tail is read only after
     * every paper, so the entries are applied here rather than while their
     * batch was written: [acceptedSchedules] remembered where each accepted
     * question landed. An entry naming a question this import did not accept
     * was a skipped duplicate, so it is dropped and a schedule the user has
     * since moved on with is not rolled back. The streamed JSON pages wait in
     * [bufferedSchedules] and join the tail here; the tail's own `scheduling`
     * stays empty on that path (the streaming reader consumes it), so both
     * member orders stream into the same apply.
     */
    private suspend fun applyTailSchedules(tail: LegacyParser.StreamedFile) {
        if (scheduleBudget.exhausted) {
            // The cap was hit: questions are already written, progress is not.
            bufferedSchedules.clear()
            return
        }
        val pages = bufferedSchedules + tail.scheduling.map { it.key to it.value }
        bufferedSchedules.clear()
        if (pages.isEmpty()) return
        val targets = acceptedSchedules
        if (targets == null) {
            if (!warnedNoScheduleCapture) {
                warnedNoScheduleCapture = true
                Logger.w("STREAMIMPORT", "Ignoring the file's schedule entries: " +
                    "this import did not ask to restore review progress")
            }
            return
        }
        db.withTransaction { applySchedulePage(pages.toMap(), targets, tail.version) }
    }

    /**
     * The file's schedule entries for the questions [targets] remembers, one
     * write per accepted card.
     *
     * Iterating the accepted cards rather than the entries is what makes a
     * version-2 file apply once: it names an unambiguous card under both the
     * composite and the bare key, and resolving each key separately would
     * count (and write) the same schedule twice. The entry map is the
     * whole-file importer's profile, which holds `file.scheduling` outright.
     */
    private suspend fun applySchedulePage(
        schedules: Map<String, CardScheduleDto>,
        targets: List<ScheduleTarget>,
        version: Int
    ) {
        val acceptedKeys = HashSet<String>(targets.size * 2)
        for (target in targets) {
            acceptedKeys += target.sourceQuestionId
            acceptedKeys += cardScheduleKey(target.sourcePaperId, target.sourceQuestionId)
            val schedule = ImportDecision.scheduleFor(
                schedules,
                target.sourcePaperId,
                target.sourceQuestionId,
                version
            ) ?: continue
            db.cardStateDao().upsert(
                CardStateEntity(
                    paperId = target.paperId,
                    questionId = target.questionId,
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
                    cardState = importedCardState(schedule.cardState, schedule.stability),
                    reviewCount = schedule.reviewCount,
                    suspended = schedule.suspended,
                    buriedUntil = schedule.buriedUntil,
                    contentHash = target.contentHash
                )
            )
            restoredSchedules++
        }
        // A version-2 file names an unambiguous card twice — the composite key
        // and the bare alias — so counting unmatched keys would report one
        // rejected card as two skips. Count the cards instead: a composite key
        // names one outright, and a bare key folds into the card whose
        // composite key was skipped as well. A version-1 file has bare keys
        // only, so every skipped key is its own card.
        val skippedComposites = schedules.keys.filterTo(HashSet()) { key ->
            key !in acceptedKeys && CARD_SCHEDULE_KEY_SEPARATOR in key
        }
        val skippedQuestionIds = skippedComposites.mapTo(HashSet()) { key ->
            key.substringAfter(CARD_SCHEDULE_KEY_SEPARATOR)
        }
        skippedSchedules += skippedComposites.size + schedules.keys.count { key ->
            key !in acceptedKeys &&
                CARD_SCHEDULE_KEY_SEPARATOR !in key &&
                key !in skippedQuestionIds
        }
    }
}

/**
 * Coerces an imported result's `optionsJson` into something decodable. Same
 * rule the whole-file importer uses; kept here so a streaming restore cannot
 * store a value that throws on read.
 */
internal fun normaliseOptionsJson(json: Json, raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "[]"
    return try {
        if (json.parseToJsonElement(trimmed) is kotlinx.serialization.json.JsonArray) {
            trimmed
        } else {
            Logger.w("STREAMIMPORT", "Dropping optionsJson that is not an array")
            "[]"
        }
    } catch (e: Exception) {
        Logger.w("STREAMIMPORT", "Dropping unreadable optionsJson: ${e.message}")
        "[]"
    }
}

/**
 * The importers share [ImportDecision.StoredCandidate]; this file no longer
 * declares a second copy, because two shapes with the same purpose drifted
 * once already (the "options it needs to be told apart" rule lives in the
 * decision object, not in a duplicate data class).
 */
