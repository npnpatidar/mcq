package com.mcqapp.data.repository

import androidx.room.withTransaction
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.BookmarkEntity
import com.mcqapp.data.local.CardStateEntity
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.CorrectAnswerEntity
import com.mcqapp.data.local.OptionEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.local.QuestionStatsEntity
import com.mcqapp.data.local.ReviewLogEntity
import com.mcqapp.data.local.COPY_ID_PROBE
import com.mcqapp.data.local.addAllChunked
import com.mcqapp.data.local.deleteByQuestionsChunked
import com.mcqapp.data.local.deleteOtherPapersChunked
import com.mcqapp.data.local.existingQuestionIdsInPaperChunked
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.local.getByCategoriesChunked
import com.mcqapp.data.local.getByQuestionsChunked
import com.mcqapp.data.local.getContentHashesByIdsChunked
import com.mcqapp.data.local.getExistingIdsChunked
import com.mcqapp.data.local.getForQuestionsChunked
import com.mcqapp.data.local.getRefsByCategoriesChunked
import com.mcqapp.data.local.getIdCategoriesByIdsChunked
import com.mcqapp.data.local.getIdCategoryPassageByIdsChunked
import com.mcqapp.data.local.getOrderedIdsByIdsChunked
import com.mcqapp.data.local.likePrefixPattern
import com.mcqapp.data.local.moveAfterAnchor
import com.mcqapp.data.local.placeWithGroup
import com.mcqapp.data.local.rekeyToPaperChunked
import com.mcqapp.data.local.removeAllChunked
import com.mcqapp.data.local.replaceQuestionTags
import com.mcqapp.data.local.tagsForQuestionsChunked
import com.mcqapp.data.local.updateBulkFieldsChunked
import com.mcqapp.data.local.updateCategoryChunked
import com.mcqapp.data.io.CardContent
import com.mcqapp.data.io.FALLBACK_CATEGORY_TITLE
import com.mcqapp.data.io.FALLBACK_PAPER_TITLE
import com.mcqapp.domain.Difficulty
import com.mcqapp.domain.Question
import com.mcqapp.domain.SessionOrder
import com.mcqapp.domain.searchableText
import com.mcqapp.data.local.QuestionTagEntity
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.domain.toContentJson
import com.mcqapp.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** The clone id and how many history rows changed paper while creating it. */
internal data class DuplicateQuestionResult(
    val questionId: String,
    val reviewRowsChanged: Int
)

/**
 * Question CRUD and bulk operations. Split out of [McqRepository]; the paper
 * delegate calls into it for [getQuestionsForCategories] and [insertCopies]
 * (paper duplication deep-copies questions), and the study delegate reads
 * through [getQuestionsForPaper] and [getQuestion].
 */
internal class QuestionStore(
    private val db: AppDatabase,
    private val mapper: QuestionContentMapper
) {

    fun observeQuestionsForPaper(paperId: String): Flow<List<Question>> =
        // Bulk load (one options + one answers query for all rows) and map off
        // the main thread: the per-row re-fetch version stalled Browse badly.
        // One IN query replaces the per-category fetch; Room's invalidation
        // works per table, so a one-row probe (`observeAnyQuestion`) refreshes
        // this paper's list on any question write exactly like the aggregate
        // did — without re-scanning a million rows to produce a value nobody
        // here reads. Any CATEGORIES write refreshes it too: a category moved
        // in the drawer or inline changes the section order, and the questions
        // follow it.
        kotlinx.coroutines.flow.combine(
            db.questionDao().observeAnyQuestion(),
            db.categoryDao().observeAll()
        ) { _, _ -> Unit }
            .map {
                val started = android.os.SystemClock.elapsedRealtime()
                val categoryIds = db.categoryDao().getByPaper(paperId).map { it.id }
                // An empty IN list is invalid SQL; a paper with no categories has
                // no questions to load.
                if (categoryIds.isEmpty()) return@map emptyList()
                val entities = db.questionDao().getByCategoriesChunked(categoryIds)
                val result = mapper.toDomainBulk(entities)
                Logger.d("REPO", "observeQuestionsForPaper($paperId): " +
                    "mapped ${result.size} questions in " +
                    "${android.os.SystemClock.elapsedRealtime() - started}ms")
                result
            }
            .flowOn(Dispatchers.IO)

    suspend fun getQuestionsForCategories(categoryIds: List<String>): List<Question> {
        Logger.d("REPO", "getQuestionsForCategories(${categoryIds.size} categories)")
        // An empty IN list is invalid SQL; nothing can match anyway.
        if (categoryIds.isEmpty()) return emptyList()
        val entities = db.questionDao().getByCategoriesChunked(categoryIds)
        val result = mapper.toDomainBulk(entities)
        Logger.d("REPO", "getQuestionsForCategories returned ${result.size} questions")
        return result
    }

    suspend fun getQuestionsForPaper(paperId: String): List<Question> {
        Logger.d("REPO", "getQuestionsForPaper($paperId)")
        val categoryIds = db.categoryDao().getByPaper(paperId).map { it.id }
        return getQuestionsForCategories(categoryIds)
    }

    /** Observed refs for browse: the list re-emits on any write (probe, not aggregate). */
    fun observeRefsForPaper(paperId: String): kotlinx.coroutines.flow.Flow<List<com.mcqapp.data.local.QuestionRef>> =
        kotlinx.coroutines.flow.combine(
            db.questionDao().observeAnyQuestion(),
            db.categoryDao().observeAll()
        ) { _, _ -> Unit }
            .map {
                val categoryIds = db.categoryDao().getByPaper(paperId).map { it.id }
                if (categoryIds.isEmpty()) emptyList()
                else db.questionDao().getRefsByCategoriesChunked(categoryIds)
            }
            .flowOn(kotlinx.coroutines.Dispatchers.IO)

    /**
     * The paper's questions as a session order — the ids it is answered by and
     * the passages they move with, never the stem, options or explanation. A
     * session walks this by index and resolves the one question on screen by
     * id.
     */
    suspend fun getOrderForPaper(paperId: String): SessionOrder {
        val categoryIds = db.categoryDao().getByPaper(paperId).map { it.id }
        return loadOrder(categoryIds)
    }

    /**
     * [getOrderForPaper] over an explicit category selection, ordered the way
     * the old paper-wide join ordered it: by `(categories.sortOrder,
     * categories.title)`, then `(questions.sortOrder, rowid)` inside each.
     *
     * [paperId] is required, not defaulted: it is what stops a stale id from
     * another paper entering the selection, and a default would let the next
     * caller forget it. Ids are looked up in chunks (a scope can exceed
     * SQLite's bind limit) and ids belonging to a different paper are dropped.
     */
    suspend fun getOrderForCategories(paperId: String, categoryIds: List<String>): SessionOrder =
        loadOrder(flatCategoryOrder(paperId, categoryIds))

    /**
     * The ids that belong to [paperId], in the flat `(categories.sortOrder,
     * categories.title)` order **every** SQL list surface orders by — the
     * paper-wide session order (`getByPaper`), the scoped pool queries' own
     * `ORDER BY` inside each chunk (`dueForCategories`, `newQuestionsForCategories`),
     * browse's paging cursor and the old join order this store served before it
     * went streaming. A caller that chunks its scope into pool queries must cut
     * the chunk sequence on this order too: within a chunk the SQL re-sorts by
     * it regardless of the passed order, so an unordered chunk boundary is the
     * one place a hand-built scope's relative category order would not match
     * what every other screen shows.
     *
     * Ids are looked up in chunks (a scope can exceed SQLite's bind limit) and
     * ids belonging to a different paper are dropped.
     */
    suspend fun flatCategoryOrder(paperId: String, categoryIds: List<String>): List<String> {
        if (categoryIds.isEmpty()) return emptyList()
        return db.categoryDao().getByIdsChunked(categoryIds)
            .filter { it.paperId == paperId }
            .sortedWith(compareBy({ it.sortOrder }, { it.title }))
            .map { it.id }
    }

    /**
     * Streams one category at a time into [SessionOrder.Builder], a keyset
     * page at a time, so the refs are never all in memory at once: a
     * million-question paper is a byte pool and two IntArrays, not a million
     * objects. The keyset cursor is the last row's `(sortOrder, rowid)`, and
     * the sentinel is below every stored value, so one query serves the first
     * page too.
     */
    private suspend fun loadOrder(categoryIds: List<String>): SessionOrder {
        val builder = SessionOrder.Builder()
        for (categoryId in categoryIds) {
            var afterSortOrder = Int.MIN_VALUE
            var afterRowId = Long.MIN_VALUE
            while (true) {
                val page = db.questionDao().pageSessionRefsByCategory(
                    categoryId, afterSortOrder, afterRowId, ORDER_PAGE
                )
                for (row in page) builder.add(row.id, row.passageId)
                if (page.size < ORDER_PAGE) break
                val last = page.last()
                afterSortOrder = last.sortOrder
                afterRowId = last.rowId
            }
        }
        return builder.build()
    }

    /** Domain questions for entities a batch surface already loaded. */
    suspend fun toDomain(entities: List<QuestionEntity>): List<Question> =
        mapper.toDomainBulk(entities)

    suspend fun getQuestion(questionId: String): Question? {
        Logger.d("REPO", "getQuestion($questionId)")
        return db.questionDao().getById(questionId)?.let { mapper.toDomain(it) }
    }

    /**
     * Many questions by id in three queries instead of three per question.
     * Results follow the order of [ids], and unknown ids are dropped, so this
     * replaces a `mapNotNull { getQuestion(it) }` loop.
     */
    suspend fun getQuestionsByIds(ids: List<String>): List<Question> {
        if (ids.isEmpty()) return emptyList()
        val byId = mapper.toDomainBulk(db.questionDao().getByIdsChunked(ids)).associateBy { it.id }
        return ids.mapNotNull { byId[it] }
    }

    suspend fun ensurePaperAndCategory(paperId: String, paperTitle: String, categoryId: String, categoryTitle: String) {
        // IGNORE + targeted fields, never REPLACE — at BOTH levels. The
        // paper half keeps its children (see upsertPaperKeepingChildren);
        // the CATEGORY half is the same finding one level down and it is
        // NOT cosmetic: CategoryDao.upsert was REPLACE, so re-writing an
        // existing category row DELETED it and the foreign-key cascade
        // removed its questions, options, answers and schedules. Latent
        // today, like the paper half: the only caller is the unused
        // McqRepository.ensurePaperAndCategory wrapper, nothing in the UI
        // reaches it in main — so this store method is exercised directly
        // by the tests, as the report specified. The identity update
        // deliberately excludes parentId and sortOrder: a replace used to
        // zero the sort order (part of the same bug) and streak the row's
        // parent; those belong to the editor's own calls.
        db.paperDao().insertIgnore(
            PaperEntity(
                id = paperId,
                title = paperTitle.ifBlank { FALLBACK_PAPER_TITLE },
                sortOrder = (db.paperDao().minSortOrder() ?: 0L) - 1L
            )
        )
        db.paperDao().updateFields(id = paperId, title = paperTitle.ifBlank { FALLBACK_PAPER_TITLE }, description = "", durationMinutes = 0, negativeMarking = 0.0)
        db.categoryDao().insertIgnore(
            CategoryEntity(
                id = categoryId,
                paperId = paperId,
                title = categoryTitle.ifBlank { FALLBACK_CATEGORY_TITLE }
            )
        )
        db.categoryDao().updateIdentity(
            id = categoryId,
            paperId = paperId,
            title = categoryTitle.ifBlank { FALLBACK_CATEGORY_TITLE }
        )
    }

    /**
     * Saves a question and returns the number of `review_log` rows re-keyed by
     * the transaction.
     *
     * Normally that number is zero. Assigning the question to a passage in a
     * different category can enforce the passage's category, which may make
     * the question (or another member of its passage group) cross a paper
     * boundary. The count is every `review_log` row whose paper attribution
     * changed — re-keyed to the new paper, or deleted when a destination card
     * collided — so the repository invalidates the calibration cache only when
     * a per-paper report really changed.
     */
    suspend fun saveQuestion(question: Question): Int {
        Logger.d("REPO", "saveQuestion(id=${question.id}, category=${question.categoryId}, " +
            "options=${question.options.size}, correct=${question.correctOptionIds}, " +
            "textLength=${question.text.length})")
        // One transaction: the question row, its options and its answer key
        // must land together, so a crash can never leave options without a key.
        var reviewRowsChanged = 0
        db.withTransaction {
            val existing = db.questionDao().getById(question.id)
            val sortOrder = existing?.sortOrder
                ?: ((db.questionDao().getMaxSortOrder(question.categoryId) ?: -1) + 1)
            Logger.d("REPO", "saveQuestion(id=${question.id}): existing=${existing != null}, " +
                "existingSortOrder=${existing?.sortOrder}, resolvedSortOrder=$sortOrder")
            val contentHash = mapper.contentHashOf(question)
            Logger.d("REPO", "saveQuestion(id=${question.id}): contentHash=${contentHash.take(12)}")
            // A schedule describes the content the learner studied. Any change
            // to a block, an option, the key or the passage makes the card a
            // never-studied one, so its row is dropped rather than reset to a
            // NEW flag: absent is what "new" already means everywhere else.
            // Explanation and metadata are outside the fingerprint, so fixing
            // those keeps the interval.
            if (existing != null) {
                val storedOptions = db.optionDao().getByQuestion(question.id)
                val storedCorrect = db.correctAnswerDao().getCorrectIds(question.id).toSet()
                val changed = CardContent.of(existing, storedOptions, storedCorrect) !=
                    CardContent.of(question)
                if (changed) {
                    // The schedule describes the old content and must go, but a
                    // suspend/bury is the learner's own decision: re-create a
                    // flag-only row for the new content so the card stays out
                    // of Study and still appears in the unsuspend list.
                    val hidden = db.cardStateDao()
                        .getForQuestions(listOf(question.id))
                        .filter { it.suspended || it.buriedUntil != null }
                    db.cardStateDao().deleteByQuestion(question.id)
                    hidden.forEach { state ->
                        db.cardStateDao().upsert(state.resetForNewContent(contentHash))
                    }
                    Logger.i("REPO", "saveQuestion(id=${question.id}): content changed, schedule reset")
                }
            }
            // The back as search matches it. For a flashcard this is the
            // answer; for a multiple-choice card it is the explanation shown
            // after answering. searchText stays the stem alone — it is the
            // list row's preview.
            val backText = question.explanationElements.searchableText
            // The editor's tag field splits and trims but does not dedupe case
            // variants, so typing "Java, java" used to write the CSV
            // "Java,java" while the index — normalised — held one row. The CSV
            // is cut from the same normalised list the index is built from.
            val tagsCsv = TagNormalizer.toCsv(question.tags)
            db.questionDao().upsert(
                QuestionEntity(
                    id = question.id,
                    categoryId = question.categoryId,
                    passageId = question.passageId,
                    text = question.elements.toContentJson(mapper.json),
                    searchText = question.elements.searchableText,
                    searchTextFolded = question.elements.searchableText.lowercase(),
                    image = question.image,
                    explanation = question.explanationElements.toContentJson(mapper.json),
                    explanationImage = question.explanationImage,
                    backText = backText,
                    backTextFolded = backText.lowercase(),
                    difficulty = question.difficulty.label,
                    marks = question.marks,
                    tags = tagsCsv,
                    tagsFolded = tagsCsv.lowercase(),
                    sortOrder = sortOrder,
                    contentHash = contentHash
                )
            )
            Logger.d("REPO", "saveQuestion(id=${question.id}): question row upserted")
            db.questionTagDao().replaceQuestionTags(question.id, question.tags)
            db.optionDao().deleteByQuestion(question.id)
            db.optionDao().upsertAll(
                question.options.mapIndexed { index, o ->
                    OptionEntity(
                        id = o.id,
                        questionId = question.id,
                        text = o.elements.toContentJson(mapper.json),
                        searchText = o.elements.searchableText,
                        searchTextFolded = o.elements.searchableText.lowercase(),
                        image = o.image,
                        sortOrder = index
                    )
                }
            )
            Logger.d("REPO", "saveQuestion(id=${question.id}): ${question.options.size} options written")
            db.correctAnswerDao().deleteByQuestion(question.id)
            db.correctAnswerDao().upsertAll(
                question.correctOptionIds.map {
                    CorrectAnswerEntity(question.id, it)
                }
            )
            Logger.d("REPO", "saveQuestion(id=${question.id}): ${question.correctOptionIds.size} correct answers written - done")
            // A newly assigned (or newly created) member joins the passage's
            // category — a group can only occur together when its members
            // share one — and then moves next to the group's last member, so
            // "questions of a passage occur together" holds in Browse, tests
            // and exports without the user hand-placing it. Contiguous
            // imports are no-ops.
            if (question.passageId != null && existing?.passageId != question.passageId) {
                reviewRowsChanged += enforcePassageCategory(question.id, question.passageId)
                placeWithGroup(question.id)
            }
        }
        return reviewRowsChanged
    }

    /**
     * Writes freshly minted clones — question rows, options and keys — in one
     * pass, for callers already inside a transaction. Every candidate id
     * contains "-copy", so the caller's probe proves each one unused: no
     * read-back, no delete-before-write, and one max-sortOrder read per target
     * category instead of one per row (clones append after that category's
     * current tail, in the order given). The bound: one insert per row plus
     * one read per distinct category, all inside the caller's single
     * transaction.
     */
    internal suspend fun insertCopies(clones: List<Question>) {
        if (clones.isEmpty()) return
        // The map pass reads every base before a single row is written, so no
        // base can include a row from this run; the counter then carries each
        // category forward instead of re-reading its tail per clone.
        val nextSortOrder = mutableMapOf<String, Int>()
        val questions = clones.map { q ->
            val sortOrder = nextSortOrder.getOrPut(q.categoryId) {
                (db.questionDao().getMaxSortOrder(q.categoryId) ?: -1) + 1
            }
            nextSortOrder[q.categoryId] = sortOrder + 1
            // The clone's index rows are built from TagNormalizer.fromList
            // below, so its CSV comes from the same normalised list: a row a
            // pre-fix build left desynced ("Java,java" in the CSV, one index
            // row) is repaired in the copy, not carried forward.
            val tagsCsv = TagNormalizer.toCsv(q.tags)
            QuestionEntity(
                id = q.id,
                categoryId = q.categoryId,
                passageId = q.passageId,
                text = q.elements.toContentJson(mapper.json),
                searchText = q.elements.searchableText,
                searchTextFolded = q.elements.searchableText.lowercase(),
                image = q.image,
                explanation = q.explanationElements.toContentJson(mapper.json),
                explanationImage = q.explanationImage,
                backText = q.explanationElements.searchableText,
                backTextFolded = q.explanationElements.searchableText.lowercase(),
                difficulty = q.difficulty.label,
                marks = q.marks,
                tags = tagsCsv,
                tagsFolded = tagsCsv.lowercase(),
                sortOrder = sortOrder,
                contentHash = mapper.contentHashOf(q)
            )
        }
        val options = clones.flatMap { q ->
            q.options.mapIndexed { index, o ->
                OptionEntity(
                    questionId = q.id,
                    id = o.id,
                    text = o.elements.toContentJson(mapper.json),
                    searchText = o.elements.searchableText,
                    searchTextFolded = o.elements.searchableText.lowercase(),
                    image = o.image,
                    sortOrder = index
                )
            }
        }
        val answers = clones.flatMap { q ->
            q.correctOptionIds.map { CorrectAnswerEntity(q.id, it) }
        }
        // Parents first: foreign keys are checked immediately, so options and
        // keys cannot land before the rows they reference.
        db.questionDao().upsertAll(questions)
        db.optionDao().upsertAll(options)
        db.correctAnswerDao().upsertAll(answers)
        val cloneIds = clones.map { it.id }
        db.questionTagDao().deleteByQuestionsChunked(cloneIds)
        val tagRows = clones.flatMap { clone ->
            TagNormalizer.fromList(clone.tags).map {
                QuestionTagEntity(clone.id, it.tag, it.folded)
            }
        }
        if (tagRows.isNotEmpty()) db.questionTagDao().insertIgnore(tagRows)
    }

    suspend fun deleteQuestion(questionId: String) {
        Logger.d("REPO", "deleteQuestion($questionId)")
        // One transaction: the question row, its schedule, its bookmark and
        // its review log must disappear together.
        db.withTransaction {
            db.questionDao().deleteById(questionId)
            db.cardStateDao().deleteByQuestion(questionId)
            db.reviewLogDao().deleteByQuestion(questionId)
            // question_stats has no FK to questions, so without this the
            // lifetime aggregate outlives the question and History's
            // "Hardest questions" keeps listing it forever.
            db.questionStatsDao().deleteByQuestion(questionId)
            // No FK on bookmarks: backup restores tolerate dangling bookmark ids,
            // so stale ones are removed here instead of by cascade.
            db.bookmarkDao().remove(questionId)
        }
    }

    suspend fun deleteQuestions(questionIds: Collection<String>) {
        Logger.i("REPO", "deleteQuestions(${questionIds.size} ids)")
        // One transaction: a partial bulk delete must not strand rows.
        db.withTransaction {
            questionIds.forEach {
                db.questionDao().deleteById(it)
                db.cardStateDao().deleteByQuestion(it)
                db.questionStatsDao().deleteByQuestion(it)
            }
            // The log has no FK to questions, so it is swept in the same bulk
            // form rather than per id — the log must not outlive its card.
            if (questionIds.isNotEmpty()) db.reviewLogDao().deleteByQuestionsChunked(questionIds)
            if (questionIds.isNotEmpty()) db.bookmarkDao().removeAllChunked(questionIds)
        }
    }

    /**
     * Deep-copies a question (options, key, explanation, marks) after siblings.
     *
     * The clone itself has no history, but the same passage-category
     * enforcement as [saveQuestion] runs for it. In a malformed group that can
     * move another member across a paper and re-key or delete that member's
     * review rows, so the result carries the exact change count to the repository.
     */
    suspend fun duplicateQuestion(questionId: String): DuplicateQuestionResult? {
        val source = getQuestion(questionId) ?: return null
        // A generated id is `${questionId}-copy(-n)`, so only ids in that
        // namespace can collide; the scoped check replaces materializing every
        // question id in the database.
        val namespace = db.questionDao()
            .getIdsLike(likePrefixPattern("$questionId-copy")).toSet()
        val newId = com.mcqapp.domain.BulkOps.copyId(namespace, questionId)
        val reviewRowsChanged = saveQuestion(source.copy(id = newId))
        Logger.i("REPO", "duplicateQuestion($questionId -> $newId)")
        return DuplicateQuestionResult(newId, reviewRowsChanged)
    }

    /**
     * Moves questions into another category, appended after its siblings.
     *
     * @return how many `review_log` rows had their paper attribution changed —
     *   re-keyed to the destination for a normal cross-paper move, or deleted
     *   for an id whose card collided with an existing destination card. The
     *   repository uses this to invalidate the calibration cache only when a
     *   per-paper report really changed; same-paper moves return 0.
     *
     * A cross-paper move keeps each card's schedule and review history: the
     * rows are re-pointed at the destination paper, not deleted, so the learner
     * keeps the memory the app has built. The one exception is a collision: if
     * the destination already holds a card for a question, that card and its
     * own history win, and the source's history is dropped rather than merged
     * into it. Same-paper moves change none of it.
     */
    suspend fun moveQuestionsToCategory(questionIds: Collection<String>, targetCategoryId: String): Int {
        Logger.i("REPO", "moveQuestionsToCategory(${questionIds.size} ids -> $targetCategoryId)")
        // One transaction: a partial move must not strand questions, and the
        // cross-paper schedule/history transfer below belongs to the same move.
        var reviewRowsChanged = 0
        db.withTransaction {
            val targetPaperId = db.categoryDao().getById(targetCategoryId)?.paperId
            // A slim read and one UPDATE per chunk replace a full
            // getQuestion/saveQuestion round-trip (a delete-and-reinsert of
            // options and keys with unchanged values) per question.
            val requested = db.questionDao().getIdCategoryPassageByIdsChunked(questionIds.toList())
            // A passage group occurs together: moving one member away from
            // its passage row stranded the group — the editor/picker stopped
            // offering the passage, Browse split it, and deletePassage stayed
            // refused. The whole group follows the move: the passage row is
            // re-homed and every sibling member comes along, in member order
            // (consolidated_bugs.md C1).
            val movedIds = LinkedHashSet(requested.map { it.id })
            val affectedPassages = requested.mapNotNull { it.passageId }.distinct()
            for (passageId in affectedPassages) {
                val passage = db.passageDao().getById(passageId) ?: continue
                if (passage.categoryId != targetCategoryId) {
                    db.passageDao().updateCategory(passageId, targetCategoryId)
                }
                movedIds += db.passageDao().memberIds(passageId)
            }
            val rows = db.questionDao().getIdCategoryPassageByIdsChunked(movedIds.toList())
            val paperIdByCategory = db.categoryDao().getByIdsChunked(
                rows.map { it.categoryId }.distinct()
            ).associate { it.id to it.paperId }
            db.questionDao().updateCategoryChunked(rows.map { it.id }, targetCategoryId)
            if (targetPaperId != null) {
                val crossPaperIds = rows
                    .filter { paperIdByCategory[it.categoryId] != targetPaperId }
                    .map { it.id }
                if (crossPaperIds.isNotEmpty()) {
                    // A schedule is keyed to a paper. On a cross-paper move its
                    // card row and its lifetime stats are re-pointed at the
                    // destination, not dropped.
                    val collisions = db.cardStateDao()
                        .existingQuestionIdsInPaperChunked(targetPaperId, crossPaperIds)
                    if (collisions.isNotEmpty()) {
                        Logger.w(
                            "REPO",
                            "moveQuestionsToCategory: destination card collision for " +
                                "${collisions.size} id(s), keeping destination row(s): $collisions"
                        )
                    }
                    // INSERT OR IGNORE keeps the destination card as-is; the
                    // source (and any third-paper) card rows go away as before.
                    db.cardStateDao().rekeyToPaperChunked(crossPaperIds, targetPaperId)
                    db.cardStateDao().deleteOtherPapersChunked(crossPaperIds, targetPaperId)
                    // Non-colliding history follows its card. For a collision
                    // the destination card keeps only its own history — merging
                    // the source's reviews into it would invent a memory nobody
                    // earned — so the source rows are deleted instead. Both
                    // operations change a per-paper report, so both count.
                    val rekeyed = db.reviewLogDao()
                        .rekeyToPaperChunked(crossPaperIds - collisions, targetPaperId)
                    val deletedOnCollision = db.reviewLogDao()
                        .deleteOtherPapersChunked(collisions, targetPaperId)
                    reviewRowsChanged = rekeyed + deletedOnCollision
                    // Lifetime aggregates key on the question id alone; only
                    // their display paper/category need re-pointing so History
                    // groups the moved question under its new home. Collided
                    // ids are included: the row's counters belong to the kept
                    // destination card and must still name the destination.
                    val targetPaperTitle = db.paperDao().getById(targetPaperId)?.title.orEmpty()
                    val targetCategoryTitle = db.categoryDao().getById(targetCategoryId)?.title.orEmpty()
                    db.questionStatsDao().rekeyToPaperChunked(
                        crossPaperIds, targetPaperId, targetPaperTitle, targetCategoryTitle
                    )
                }
            }
            // Re-placement is deliberately NOT done here: placeWithGroup (run
            // by the assign/save flows that land here) anchors within the
            // category and converges, while a whole-group reorder here would
            // shuffle unrelated rows of the target around the group.
        }
        return reviewRowsChanged
    }

    /**
     * Every question a move of [questionIds] would actually touch.
     *
     * A passage group occurs together, so selecting one member moves the whole
     * group ([moveQuestionsToCategory]); the move dialog needs that set to
     * count what it is about to do instead of counting only the ticked rows
     * (question_actions_audit.md QA-02).
     */
    suspend fun moveGroupIds(questionIds: Collection<String>): Set<String> {
        if (questionIds.isEmpty()) return emptySet()
        val rows = db.questionDao().getIdCategoryPassageByIdsChunked(questionIds.toList())
        val ids = LinkedHashSet(rows.map { it.id })
        rows.mapNotNull { it.passageId }.distinct().forEach { passageId ->
            ids += db.passageDao().memberIds(passageId)
        }
        return ids
    }

    /** Deep-copies questions into another category (appended after siblings). */
    suspend fun copyQuestionsToCategory(questionIds: Collection<String>, targetCategoryId: String) {
        // One transaction: a partial copy must not leave half the selection behind.
        db.withTransaction {
            // Every copy id contains "-copy", so one probe scan returns exactly
            // the ids a generated candidate can collide with, in place of all
            // question ids in the database; ids minted below join the same set.
            val existing = db.questionDao().getIdsLike(COPY_ID_PROBE).toMutableSet()
            val clones = getQuestionsByIds(questionIds.toList()).map { q ->
                val newId = com.mcqapp.domain.BulkOps.copyId(existing, q.id)
                existing.add(newId)
                // A clone keeping its membership across categories is an
                // out-of-place member: the group rules then either fight it or
                // an ownership break strands the target's questions. The
                // membership survives only a same-category copy; a
                // cross-category clone starts unassigned
                // (consolidated_bugs.md C2).
                val passageId = q.passageId?.takeIf { pid ->
                    db.passageDao().getById(pid)?.categoryId == targetCategoryId
                }
                q.copy(id = newId, categoryId = targetCategoryId, passageId = passageId)
            }
            // Minting ids first and writing them in one pass replaces a
            // getQuestion/saveQuestion round-trip per clone: the ids are known
            // fresh, so nothing has to be read back or deleted before writing.
            insertCopies(clones)
            // A same-category clone joins its group's tail instead of leaving
            // a second run outside it (consolidated_bugs.md C2).
            clones.filter { it.passageId != null }.forEach { placeWithGroup(it.id) }
            Logger.i("REPO", "copyQuestionsToCategory(${clones.size} ids -> $targetCategoryId)")
        }
    }

    /** Bulk-sets marks/difficulty/tags on questions; null fields are kept. */
    suspend fun bulkUpdateQuestions(
        questionIds: Collection<String>,
        marks: Double?,
        difficulty: Difficulty?,
        tags: List<String>?
    ) {
        // One transaction: a partial bulk edit must not apply to half the selection.
        db.withTransaction { writeBulkFields(questionIds, marks, difficulty, tags) }
    }

    /**
     * The write behind [bulkUpdateQuestions], split out so a caller that already
     * owns a transaction (see [addTagToQuestions]) can reuse the exact same tag
     * pair and column semantics instead of nesting transactions.
     */
    private suspend fun writeBulkFields(
        questionIds: Collection<String>,
        marks: Double?,
        difficulty: Difficulty?,
        tags: List<String>?
    ) {
        // One COALESCE update per chunk replaces a getQuestion/saveQuestion
        // round-trip per question; null binds keep the column, matching the
        // null fields are kept contract. The tags pair travels together:
        // the folded bind is the same CSV Kotlin-lowercased, so a bulk edit
        // to a differently-cased or non-ASCII tag cannot leave the folded
        // twin stale (see MIGRATION_17_18's contract).
        // The CSV and the index are both cut from the ONE normalised list:
        // writing the caller's raw list had stored "Java,java" in the CSV
        // while the index collapsed it to a single row, so the two disagreed
        // about how many tags the question has.
        val labels = tags?.let { TagNormalizer.fromList(it) }
        // One rule: the canonical CSV of the same normalised list, which is
        // what the index rows below are built from.
        val tagsCsv = tags?.let { TagNormalizer.toCsv(it) }
        if (labels != null) {
            db.questionTagDao().deleteByQuestionsChunked(questionIds)
            if (labels.isNotEmpty()) {
                db.questionTagDao().insertIgnore(
                    questionIds.toList().flatMap { id ->
                        labels.map { QuestionTagEntity(id, it.tag, it.folded) }
                    }
                )
            }
        }
        val count = db.questionDao().updateBulkFieldsChunked(
            questionIds,
            marks,
            difficulty?.label,
            tagsCsv,
            tagsCsv?.lowercase()
        )
        Logger.i("REPO", "bulkUpdateQuestions($count ids)")
    }

    /**
     * Adds [tag] to every one of [questionIds] in ONE transaction, keeping each
     * question's existing tags. `bulkUpdateQuestions` replaces the whole tag
     * list, so tagging a pool used to be one write (and one transaction) per
     * question: a crash half-way left the pool half-tagged, and a large "my
     * mistakes" set paid a transaction per row.
     */
    suspend fun addTagToQuestions(questionIds: Collection<String>, tag: String): Int {
        val wanted = questionIds.distinct()
        if (wanted.isEmpty() || tag.isBlank()) return 0
        var changed = 0
        db.withTransaction {
            // One read for the whole set; the merge is per question because the
            // existing tag lists differ.
            val questions = getQuestionsByIds(wanted)
            val foldedTag = TagNormalizer.fold(tag)
            for (question in questions) {
                // Identity is the folded spelling: adding `java` to a row that
                // already carries `Java` used to pass the exact `in` check and
                // append it, storing the CSV "Java,java" with one index row.
                if (question.tags.any { TagNormalizer.fold(it) == foldedTag }) continue
                writeBulkFields(listOf(question.id), null, null, question.tags + tag)
                changed++
            }
        }
        Logger.i("REPO", "addTagToQuestions($changed of ${wanted.size} ids, tag=$tag)")
        return changed
    }

    /**
     * Bulk-edit marks/difficulty and append [tags] to every selected question in
     * ONE transaction. Existing tags are preserved and duplicates are ignored by
     * folded identity (including duplicates within [tags]).
     */
    suspend fun bulkEditAddTags(
        questionIds: Collection<String>,
        marks: Double?,
        difficulty: Difficulty?,
        tags: List<String>
    ): Int {
        val wanted = questionIds.distinct()
        val toAdd = tags.map { it.trim() }.filter { it.isNotBlank() }
        if (wanted.isEmpty()) return 0
        var changed = 0
        db.withTransaction {
            val questions = getQuestionsByIds(wanted)
            for (question in questions) {
                val existingFolded = question.tags.map { TagNormalizer.fold(it) }.toMutableSet()
                val merged = question.tags.toMutableList()
                var tagsChanged = false
                for (tag in toAdd) {
                    if (!existingFolded.add(TagNormalizer.fold(tag))) continue
                    merged += tag
                    tagsChanged = true
                }
                // Apply marks/difficulty always when requested; only touch tags when
                // at least one new tag was actually added.
                val hasFieldChange = marks != null || difficulty != null
                if (!tagsChanged && !hasFieldChange) continue
                writeBulkFields(
                    listOf(question.id),
                    marks,
                    difficulty,
                    if (tagsChanged) merged else null
                )
                changed++
            }
        }
        Logger.i("REPO", "bulkEditAddTags($changed of ${wanted.size} ids, tags=${toAdd.size})")
        return changed
    }

    /** Swaps the positions of two same-category questions. */
    suspend fun swapQuestionOrder(firstId: String, secondId: String): Boolean {
        // One transaction: the two position writes are a single swap, so a
        // crash must not commit the first without the second.
        return db.withTransaction {
            val a = db.questionDao().getById(firstId) ?: return@withTransaction false
            val b = db.questionDao().getById(secondId) ?: return@withTransaction false
            if (a.categoryId != b.categoryId) return@withTransaction false
            db.questionDao().updateSortOrder(a.id, b.sortOrder)
            db.questionDao().updateSortOrder(b.id, a.sortOrder)
            Logger.i("REPO", "swapQuestionOrder(${a.id} <-> ${b.id})")
            true
        }
    }

    /**
     * Rewrites one category's question order to [orderedIds], position by
     * position. The Browse block moves hand over the full new order computed
     * by [com.mcqapp.domain.PassageReorder]; plain two-row swaps keep using
     * [swapQuestionOrder], which never touches the other rows.
     */
    suspend fun renumberQuestions(categoryId: String, orderedIds: List<String>): Boolean {
        if (orderedIds.isEmpty()) return false
        return db.withTransaction {
            val rows = db.questionDao().getOrderByCategory(categoryId).associateBy { it.id }
            if (orderedIds.any { it !in rows } || rows.size != orderedIds.size) {
                Logger.w("REPO", "renumberQuestions($categoryId): id set mismatch, refusing")
                return@withTransaction false
            }
            orderedIds.forEachIndexed { index, id ->
                if (rows.getValue(id).sortOrder != index) {
                    db.questionDao().updateSortOrder(id, index)
                }
            }
            Logger.i("REPO", "renumberQuestions($categoryId): ${orderedIds.size} positions")
            true
        }
    }

    /**
     * Moves [questionId] to sit immediately after [anchorId] in their shared
     * category, renumbering the category so the order stays dense. The
     * category-wide rewrite is a few hundred rows at most — question banks —
     * and keeps every other position meaningful.
     */
    internal suspend fun moveAfterAnchor(questionId: String, anchorId: String): Boolean =
        db.moveAfterAnchor(questionId, anchorId)

    /**
     * Keeps a passage group's members in the passage's category (a group can
     * only occur together when its members share one): a member saved into a
     * passage that lives elsewhere is moved over before being placed with
     * the group. No-op when the categories already match.
     *
     * Returns the number of review rows re-keyed when the move crosses a paper
     * boundary.
     */
    internal suspend fun enforcePassageCategory(questionId: String, passageId: String): Int {
        val passage = db.passageDao().getById(passageId) ?: return 0
        val member = db.questionDao().getById(questionId) ?: return 0
        if (member.categoryId != passage.categoryId) {
            return moveQuestionsToCategory(setOf(questionId), passage.categoryId)
        }
        return 0
    }

    /**
     * Keeps a passage group contiguous when it grows: the member is placed
     * right after the last member of its passage **in the same category**.
     * A passage's first member, or one whose category holds no others,
     * stays where it is. No-op for already-contiguous imports.
     */
    suspend fun placeWithGroup(questionId: String) {
        val anchor = db.placeWithGroup(questionId) ?: return
        Logger.i("REPO", "placeWithGroup($questionId after $anchor)")
    }

    private companion object {
        /**
         * Session rows read per keyset page. An ordinary category is one page
         * (a thousand questions); a category a million rows deep pages
         * through without rescanning.
         */
        const val ORDER_PAGE = 2000
    }
}

/**
 * Everything a delete removes, captured before the write so Undo can put it
 * back. Schedules, review history, lifetime statistics and bookmarks are kept
 * verbatim — a restored card resumes where the learner left it — and every
 * member of a deleted passage group is included by virtue of being in the
 * deleted id set (its membership rides in [questions].passageId).
 */
internal data class DeletedQuestionSnapshot(
    val questions: List<QuestionEntity>,
    val options: List<OptionEntity>,
    val answers: List<CorrectAnswerEntity>,
    val tags: Map<String, List<String>>,
    val cardStates: List<CardStateEntity>,
    val reviewLogs: List<ReviewLogEntity>,
    val stats: List<QuestionStatsEntity>,
    val bookmarks: List<BookmarkEntity>
) {
    val size: Int get() = questions.size
}

/** Reads the full delete snapshot before a destructive write, off the caller's thread. */
internal suspend fun AppDatabase.snapshotQuestions(ids: Collection<String>): DeletedQuestionSnapshot {
    if (ids.isEmpty()) return DeletedQuestionSnapshot(emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList())
    val present = questionDao().getByIdsChunked(ids.toList())
    if (present.isEmpty()) return DeletedQuestionSnapshot(emptyList(), emptyList(), emptyList(), emptyMap(), emptyList(), emptyList(), emptyList(), emptyList())
    val live = present.map { it.id }
    return DeletedQuestionSnapshot(
        questions = present,
        options = optionDao().getForQuestionsChunked(live),
        answers = correctAnswerDao().getForQuestionsChunked(live),
        tags = questionTagDao().tagsForQuestionsChunked(live),
        cardStates = cardStateDao().getForQuestionsChunked(live),
        reviewLogs = reviewLogDao().getByQuestionsChunked(live),
        stats = questionStatsDao().getByQuestionsChunked(live),
        bookmarks = bookmarkDao().getForQuestionsChunked(live)
    )
}

/**
 * Restores a delete snapshot in one transaction. A question that was
 * re-created after the delete (an import, or a second Undo) is left alone:
 * every dependent row is guarded by the same presence check, so a later write
 * can never be clobbered by an older Undo. Returns how many questions were
 * actually restored.
 */
internal suspend fun AppDatabase.restoreQuestions(snapshot: DeletedQuestionSnapshot): Int {
    if (snapshot.questions.isEmpty()) return 0
    return withTransaction {
        val existing = questionDao().getExistingIdsChunked(snapshot.questions.map { it.id }).toHashSet()
        val missing = snapshot.questions.filterNot { it.id in existing }
        if (missing.isEmpty()) return@withTransaction 0
        val ids = missing.map { it.id }.toHashSet()
        questionDao().upsertAll(missing)
        optionDao().upsertAll(snapshot.options.filter { it.questionId in ids })
        correctAnswerDao().upsertAll(snapshot.answers.filter { it.questionId in ids })
        cardStateDao().upsertAll(snapshot.cardStates.filter { it.questionId in ids })
        if (snapshot.reviewLogs.isNotEmpty()) {
            reviewLogDao().insertAll(snapshot.reviewLogs.filter { it.questionId in ids })
        }
        if (snapshot.stats.isNotEmpty()) {
            questionStatsDao().insertAll(snapshot.stats.filter { it.questionId in ids })
        }
        snapshot.tags.forEach { (id, tags) ->
            if (id in ids) questionTagDao().replaceQuestionTags(id, tags)
        }
        bookmarkDao().addAllChunked(snapshot.bookmarks.filter { it.questionId in ids })
        Logger.i("REPO", "restoreQuestions: restored ${missing.size} question(s)")
        missing.size
    }
}

/** A set of questions with the same content hash and the same element-level fingerprint. */
data class DuplicateGroup(
    val contentHash: String,
    val questionIds: List<String>
)

/**
 * Groups exact duplicates in two phases: the stored `contentHash` narrows the
 * candidates in one (chunked) query, then [com.mcqapp.data.io.CardContent]'s
 * element-level fingerprint confirms them — a stale or colliding hash can put
 * two different questions in the same bucket, and only the second phase decides.
 * Input rows are passed in so the grouping itself is a pure, JVM-testable seam.
 */
internal fun groupDuplicates(
    hashes: List<com.mcqapp.data.local.QuestionHashRow>,
    fingerprints: Map<String, String>
): List<DuplicateGroup> =
    hashes.groupBy({ it.contentHash }, { it.questionId })
        .filter { it.value.size > 1 }
        .flatMap { (hash, ids) ->
            ids.groupBy { fingerprints[it] ?: it }
                .filter { it.value.size > 1 }
                .map { DuplicateGroup(hash, it.value) }
        }
        .sortedBy { it.questionIds.firstOrNull() }

/** Reads every question's stored hash; callers group the result. */
internal suspend fun AppDatabase.allQuestionHashes(): List<com.mcqapp.data.local.QuestionHashRow> =
    questionDao().getContentHashesByIdsChunked(questionDao().getAllIds())

/** The element-level fingerprint of one stored question (blocks, options, key, passage, back). */
internal suspend fun AppDatabase.contentFingerprint(questionId: String): String? {
    val entity = questionDao().getById(questionId) ?: return null
    val options = optionDao().getByQuestion(questionId)
    val correct = correctAnswerDao().getCorrectIds(questionId).toSet()
    return com.mcqapp.data.io.CardContent.of(entity, options, correct)
}

/** Finds exact duplicate groups across the whole library. */
internal suspend fun McqRepository.findDuplicateGroups(): List<DuplicateGroup> {
    val db = db()
    val hashes = db.allQuestionHashes()
    val candidates = hashes.groupBy({ it.contentHash }, { it.questionId })
        .filter { it.value.size > 1 }
        .values.flatten().distinct()
    val fingerprints = candidates.associateWith { id -> db.contentFingerprint(id) ?: id }
    return groupDuplicates(hashes, fingerprints)
}

/**
 * Merges duplicates into the chosen card: its study schedule and memory are
 * left untouched, and same-paper review history from the removed copies is
 * appended to it (a copy in another paper keeps its own provenance and is not
 * folded in). The copies themselves are then deleted through the normal path.
 */
internal suspend fun McqRepository.mergeDuplicates(
    keepId: String,
    duplicateIds: Collection<String>
): Int {
    if (duplicateIds.isEmpty()) return 0
    val db = db()
    val keep = db.questionDao().getById(keepId) ?: return 0
    val keepPaper = db.categoryDao().getById(keep.categoryId)?.paperId ?: return 0
    db.withTransaction {
        val logs = db.reviewLogDao().getByQuestionsChunked(duplicateIds)
            .filter { it.paperId == keepPaper }
        if (logs.isNotEmpty()) {
            db.reviewLogDao().insertAll(logs.map { it.copy(id = 0, questionId = keepId) })
        }
    }
    deleteQuestions(duplicateIds)
    return duplicateIds.size
}
