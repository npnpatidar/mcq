package com.mcqapp.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.MapColumn
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.paging.PagingSource
import com.mcqapp.domain.CardStateKind
import com.mcqapp.domain.TestType
import kotlinx.coroutines.flow.Flow
@Dao
interface PaperDao {
    @Query("SELECT * FROM papers ORDER BY sortOrder ASC, createdAt DESC")
    fun observeAll(): Flow<List<PaperEntity>>

    /**
     * Papers in the library's display order. Backup restore applies
     * `paperCreated` by id, so the order change is invisible there.
     */
    @Query("SELECT * FROM papers ORDER BY sortOrder ASC, createdAt DESC")
    suspend fun getAll(): List<PaperEntity>

    /** The top slot, so an insert can take `min - 1` and appear first. */
    @Query("SELECT MIN(sortOrder) FROM papers")
    suspend fun minSortOrder(): Long?

    @Query("UPDATE papers SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Long)

    @Query("SELECT * FROM papers WHERE id = :id")
    suspend fun getById(id: String): PaperEntity?

    @Query("SELECT * FROM papers WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<PaperEntity>

    /** Ids matching a LIKE pattern (see [likePrefixPattern] in ChunkedQueries). */
    @Query("SELECT id FROM papers WHERE id LIKE :pattern ESCAPE '\\'")
    suspend fun getIdsLike(pattern: String): List<String>

    @Query("SELECT * FROM papers WHERE title = :title ORDER BY createdAt ASC LIMIT 1")
    suspend fun getByTitle(title: String): PaperEntity?

    /**
     * The import's title match. Two papers can share a title (this bug used to
     * create such twins), so prefer the one that already holds questions: a
     * re-import belongs with the real deck, not with an empty shell left
     * beside it. Falls back to the oldest of the empty ones.
     */
    @Query(
        "SELECT * FROM papers AS p WHERE p.title = :title " +
            "ORDER BY (SELECT COUNT(*) FROM questions q " +
            "INNER JOIN categories c ON q.categoryId = c.id " +
            "WHERE c.paperId = p.id) = 0 ASC, p.createdAt ASC LIMIT 1"
    )
    suspend fun getByTitleForImport(title: String): PaperEntity?

    // Papers have NO INSERT-OR-REPLACE upsert — REPLACE deletes the row and
    // fires the foreign-key cascades over every category, question, schedule
    // and attempt under it (renameCategory was rebuilt with targeted updates
    // for exactly this reason). Writes go through IGNORE + updateFields
    // (upsertPaperKeepingChildren); a paper row is deleted only by
    // deletePaper, whose cascade is intended and transactional.

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(paper: PaperEntity)

    @Query("UPDATE papers SET title = :title, description = :description, durationMinutes = :durationMinutes, negativeMarking = :negativeMarking WHERE id = :id")
    suspend fun updateFields(id: String, title: String, description: String, durationMinutes: Int, negativeMarking: Double)

    /**
     * The import case of an empty hand-made paper being filled: the content
     * comes from the file, but the exam settings the user typed (duration,
     * negative marking) must survive.
     */
    @Query("UPDATE papers SET title = :title, description = :description WHERE id = :id")
    suspend fun updateTitleAndDescription(id: String, title: String, description: String)

    /** Backup restore: creation time rides outside the import format. */
    @Query("UPDATE papers SET createdAt = :createdAt WHERE id = :id")
    suspend fun updateCreatedAt(id: String, createdAt: Long)

    @Query("DELETE FROM papers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE paperId = :paperId ORDER BY sortOrder, title")
    suspend fun getByPaper(paperId: String): List<CategoryEntity>

    @Query("SELECT * FROM categories")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<CategoryEntity>

    /**
     * The rowids of the given category ids, for the browse filter's bound
     * numeric CSV: a categoryId is an arbitrary imported string, so the
     * INSTR match runs on rowids — a number cannot contain the comma
     * separator (see [QuestionDao.pagingRefsByCategories]).
     */
    @Query("SELECT rowid FROM categories WHERE id IN (:ids)")
    suspend fun rowIdsByIds(ids: List<String>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(category: CategoryEntity)

    /**
     * The re-ensure update: IDENTITY columns only (paperId, title).
     * parentId and sortOrder belong to the category's own editor calls —
     * writing a category with REPLACE (or a full updateFields) from the
     * ensure path used to zero sortOrder and clear parentId on an existing
     * row, and REPLACE is worse: it DELETES the row, and the foreign-key
     * cascade takes its questions, options, answers and schedules.
     */
    @Query("UPDATE categories SET paperId = :paperId, title = :title WHERE id = :id")
    suspend fun updateIdentity(id: String, paperId: String, title: String)

    @Query("UPDATE categories SET paperId = :paperId, title = :title, parentId = :parentId, sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateFields(id: String, paperId: String, title: String, parentId: String?, sortOrder: Int)

    @Query("UPDATE categories SET parentId = :parentId WHERE id = :id")
    suspend fun updateParent(id: String, parentId: String?)

    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    /**
     * Moves every direct child of [fromParentId] to [toParentId]. Used when a
     * category is deleted: `categories` has no self-referencing foreign key on
     * `parentId`, so deleting a parent would otherwise leave its descendants
     * pointing at a row that no longer exists.
     */
    @Query("UPDATE categories SET parentId = :toParentId WHERE parentId = :fromParentId")
    suspend fun reparentChildren(fromParentId: String, toParentId: String?)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)
}

/** Slim id + category pair for bulk moves, without loading full question rows. */
data class QuestionCategoryRow(
    val id: String,
    val categoryId: String
)

/** The bulk move's row: membership travels with it, so a passage group moves
 *  whole (consolidated_bugs.md C1). */
data class QuestionMoveRow(
    val id: String,
    val categoryId: String,
    val passageId: String?
)

/**
 * A card row plus its physical `rowid`. The projection exists so the
 * statistics load can keyset-page cards in exactly `getAll()`'s order — the
 * order the overview's tie-broken lists already see — without reading the
 * whole 250k-row table in one go.
 */
data class CardStateRow(
    @Embedded val state: CardStateEntity,
    val rowid: Long
)

/**
 * One card hidden from Study, for the unsuspend route. Carries a plain-text
 * preview so the dialog can show *which* card it is without decoding the
 * question's elements JSON, and both flags so it can say why the card is away.
 */
data class SuspendedCardRow(
    val questionId: String,
    val text: String,
    val suspended: Boolean,
    val buriedUntil: Long?
)

/**
 * One selected question's canonical browse position, returned by
 * [QuestionDao.getOrderedIdsByIds] so a bulk export can order a whole selection
 * in one (chunked) query instead of one position query per id.
 */
data class SelectedOrderRow(
    val id: String,
    val categorySortOrder: Int,
    val categoryTitle: String,
    val questionSortOrder: Int,
    val rowId: Long
)

/** Scheduling input for a question: its id and stored content hash only. */
data class QuestionIdHash(
    val id: String,
    val contentHash: String
)

/**
 * One question's position inside its category: only what a reorder needs to
 * validate and renumber. Selecting the whole row would read the stem, image
 * and explanation JSON of every row of the category — megabytes per thousand.
 */
data class QuestionOrderRow(
    val id: String,
    val sortOrder: Int
)

/**
 * One question row with the cursor column the export walk orders it by.
 * `questions` orders by `(sortOrder, rowid)`, and only `rowid` is not already
 * on [QuestionEntity]. Named `rowid` so Room maps it the same way
 * [CardStateRow] does.
 */
data class QuestionPageRow(
    @Embedded val question: QuestionEntity,
    val rowid: Long
)

/**
 * One card's key and the first review-log rowid at or after the rebuild
 * cursor. The FSRS-7 rebuild pages *cards* rather than rows, so a card's whole
 * history is always replayed in one pass even when its rows straddle pages.
 */
data class ReviewCardPageRow(
    val paperId: String,
    val questionId: String,
    val firstRowId: Long
)

@Dao
interface PassageDao {
    @Query("SELECT * FROM passages WHERE id = :id")
    suspend fun getById(id: String): PassageEntity?

    @Query("SELECT * FROM passages WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<PassageEntity>

    @Query("SELECT * FROM passages WHERE categoryId = :categoryId ORDER BY sortOrder, rowid")
    suspend fun getByCategory(categoryId: String): List<PassageEntity>

    // sortOrder, rowid: the reorder arrows renumber sortOrder, and the
    // management list never read it — an edit's REPLACE rowid bounce also
    // moved rows to the end of the list (consolidated_bugs.md C3).
    @Query("SELECT * FROM passages ORDER BY sortOrder, rowid")
    suspend fun getAll(): List<PassageEntity>

    @Query("SELECT * FROM passages ORDER BY sortOrder, rowid")
    fun observeAll(): Flow<List<PassageEntity>>

    /** One-row probe: fires on any passage write without loading the table. */
    @Query("SELECT id FROM passages LIMIT 1")
    fun observeAnyPassage(): Flow<String?>

    /** How many questions still point at the passage, for the delete guard. */
    @Query("SELECT COUNT(*) FROM questions WHERE passageId = :passageId")
    suspend fun memberCount(passageId: String): Int

    /** Member count per passage in one grouped read, for the list screen. */
    @Query("SELECT passageId, COUNT(*) AS cnt FROM questions WHERE passageId IS NOT NULL GROUP BY passageId")
    suspend fun memberCountsByPassage(): Map<
        @MapColumn(columnName = "passageId") String,
        @MapColumn(columnName = "cnt") Int
        >

    /**
     * Which questions still point at [passageId], for reassignment and
     * reparenting. Ordered so sequential placement after a move preserves the
     * group's category order deterministically, not by rowid accident.
     */
    @Query("SELECT id FROM questions WHERE passageId = :passageId ORDER BY sortOrder, rowid")
    suspend fun memberIds(passageId: String): List<String>

    /** A question's membership; queried only inside saveQuestion's transaction. */
    @Query("UPDATE questions SET passageId = :passageId WHERE id = :questionId")
    suspend fun assignToMember(questionId: String, passageId: String?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(passage: PassageEntity)

    /** A passage group moves whole: the bulk member move re-homes the row. */
    @Query("UPDATE passages SET categoryId = :categoryId WHERE id = :id")
    suspend fun updateCategory(id: String, categoryId: String)

    @Query("SELECT MAX(sortOrder) FROM passages WHERE categoryId = :categoryId")
    suspend fun getMaxSortOrder(categoryId: String): Int?

    @Query("UPDATE passages SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    @Query("DELETE FROM passages WHERE id = :id")
    suspend fun deleteById(id: String)
}
@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions WHERE categoryId = :categoryId ORDER BY sortOrder, rowid")
    suspend fun getByCategory(categoryId: String): List<QuestionEntity>

    /**
     * A category's positions only (`id`, `sortOrder`), in display order — what
     * a block reorder validates and renumbers against. The whole-row
     * [getByCategory] was selected just to read these two fields, dragging the
     * stem, image and explanation JSON of every row of the category along.
     */
    @Query("SELECT id, sortOrder FROM questions WHERE categoryId = :categoryId ORDER BY sortOrder, rowid")
    suspend fun getOrderByCategory(categoryId: String): List<QuestionOrderRow>

    /** A question's category id without reading its content. */
    @Query("SELECT categoryId FROM questions WHERE id = :id")
    suspend fun getCategoryIdById(id: String): String?

    @Query(
        "SELECT questions.* FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.categoryId IN (:categoryIds) " +
            // Same (sortOrder, title) order as CategoryDao.getByPaper, so the
            // category grouping here matches the drawer's tree order (and
            // getQuestionsForPaper, which feeds it the ids in that order).
            // The (sortOrder, title) pair is what makes the grouping total:
            // addCategory assigns the next slot, but title stays as the
            // defensive tiebreak for any residual equal sortOrders (legacy
            // data), reproducing getByPaper's order. Within a category, the
            // question's own (sortOrder, rowid) keeps its internal order.
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun getByCategories(categoryIds: List<String>): List<QuestionEntity>

    /**
     * One keyset page of a category's full rows — the reader the export walk
     * uses. A document has to read every question it prints, but it never has
     * to hold more than the page it is writing, so this mirrors
     * [pageSessionRefsByCategory] for the rows that carry content. OFFSET
     * would rescan from the top of a category a million rows deep.
     */
    @Query(
        "SELECT *, rowid FROM questions WHERE categoryId = :categoryId " +
            "AND (sortOrder > :afterSortOrder " +
            "  OR (sortOrder = :afterSortOrder AND rowid > :afterRowId)) " +
            "ORDER BY sortOrder, rowid LIMIT :limit"
    )
    suspend fun pageByCategory(
        categoryId: String,
        afterSortOrder: Int,
        afterRowId: Long,
        limit: Int
    ): List<QuestionPageRow>

    /** How many questions the given categories hold together, for an export's
     * header count. Chunked at the call site: a paper may hold 1000 of them. */
    @Query("SELECT COUNT(*) FROM questions WHERE categoryId IN (:categoryIds)")
    suspend fun countInCategories(categoryIds: List<String>): Int

    /**
     * One keyset page of bookmarked questions, newest bookmark first. The cursor
     * is the last row's (bookmark.createdAt, questionId), exactly as
     * [pageBookmarkedQuestionsForTitle] keys a title group: a bookmark toggled
     * anywhere AHEAD of the cursor no longer shifts every following page, the way
     * `LIMIT/OFFSET` did (a toggle removed one row ahead of the window and the
     * next page either duplicated or silently skipped its first slot).
     * [afterQuestionId] is null for the initial load. Only requested pages carry
     * the full question content, so a "bookmark everything" bank no longer loads
     * every bookmarked question at once.
     */
    @Query(
        "SELECT questions.*, bookmarks.createdAt AS bookmarkCreatedAt " +
            "FROM questions " +
            "INNER JOIN bookmarks ON bookmarks.questionId = questions.id " +
            "WHERE :afterQuestionId IS NULL OR " +
            "  bookmarks.createdAt < :afterCreatedAt OR " +
            "  (bookmarks.createdAt = :afterCreatedAt AND bookmarks.questionId < :afterQuestionId) " +
            "ORDER BY bookmarks.createdAt DESC, bookmarks.questionId DESC LIMIT :limit"
    )
    suspend fun pageBookmarkedQuestions(
        afterCreatedAt: Long,
        afterQuestionId: String?,
        limit: Int
    ): List<BookmarkedQuestionRow>

    /**
     * The distinct paper titles the bookmarked questions came from, sorted, for
     * the bookmark export's category headings. A bookmark whose question or
     * paper no longer resolves folds into "Other", exactly as the in-memory
     * builder did.
     */
    @Query(
        "SELECT DISTINCT COALESCE(papers.title, 'Other') AS title " +
            "FROM bookmarks " +
            "INNER JOIN questions ON questions.id = bookmarks.questionId " +
            "LEFT JOIN categories ON categories.id = questions.categoryId " +
            "LEFT JOIN papers ON papers.id = categories.paperId " +
            "ORDER BY title"
    )
    suspend fun getBookmarkedPaperTitles(): List<String>

    /** How many bookmarks still resolve to a question; dangling ids are dropped. */
    @Query(
        "SELECT COUNT(*) FROM bookmarks " +
            "INNER JOIN questions ON questions.id = bookmarks.questionId"
    )
    suspend fun countBookmarkedQuestions(): Int

    /**
     * Which passages the bookmarked questions are members of — the export
     * walks bookmark pages but a passage-member question's text ("as per the
     * passage above…") is unreadable without its passage, so the bookmark
     * stream loads these the same way a paper export loads its categories'.
     */
    @Query(
        "SELECT DISTINCT questions.passageId FROM questions " +
            "INNER JOIN bookmarks ON bookmarks.questionId = questions.id " +
            "WHERE questions.passageId IS NOT NULL"
    )
    suspend fun getPassageIdsOfBookmarkedQuestions(): List<String>

    /**
     * One keyset page of a title group's bookmarked questions, most recently
     * bookmarked first. [afterQuestionId] is null for the first page; the
     * `(createdAt, questionId)` key is then passed back for the next one, so a
     * title group is never materialised whole and only one page of content is
     * decoded at a time.
     */
    @Query(
        "SELECT questions.*, bookmarks.createdAt AS bookmarkCreatedAt " +
            "FROM questions " +
            "INNER JOIN bookmarks ON bookmarks.questionId = questions.id " +
            "LEFT JOIN categories ON categories.id = questions.categoryId " +
            "LEFT JOIN papers ON papers.id = categories.paperId " +
            "WHERE COALESCE(papers.title, 'Other') = :title " +
            "AND (:afterQuestionId IS NULL OR bookmarks.createdAt < :afterCreatedAt " +
            "OR (bookmarks.createdAt = :afterCreatedAt AND bookmarks.questionId < :afterQuestionId)) " +
            "ORDER BY bookmarks.createdAt DESC, bookmarks.questionId DESC LIMIT :limit"
    )
    suspend fun pageBookmarkedQuestionsForTitle(
        title: String,
        afterCreatedAt: Long,
        afterQuestionId: String?,
        limit: Int
    ): List<BookmarkedQuestionRow>

    /**
     * What a list row needs and nothing more: identity and order, the content
     * hash, a flattened preview of the stem, and the answer-key count — never
     * elements, image or options. Lists that order a paper (study pools, test
     * sessions, the browse list) work off these; the question body is fetched
     * by id for the one row on screen, so a 169k-question paper never
     * materialises its full rows anywhere.
     *
     * The preview is `searchText`, the flattened visible text — the `text`
     * column holds elements JSON, which is for the row reader, not for a row
     * preview (a passage's member list rendered it verbatim).
     *
     * Same (sortOrder, title) order as [getByCategories].
     */
    @Query(
        "SELECT questions.id, questions.categoryId, questions.passageId, " +
            "questions.contentHash, questions.searchText AS text, questions.explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            "0 AS matchKind " +
            "FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.categoryId IN (:categoryIds) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun getRefsByCategories(categoryIds: List<String>): List<QuestionRef>

    /**
     * A session's rows, ids and passage membership only, one keyset page at a
     * time.
     *
     * A test session walks its order by index and resolves the one question on
     * screen by id, so nothing else about a row is ever read. The full ref
     * query below also materialises the stem preview and the explanation
     * elements JSON per row: ~61 MB of strings for a million questions on the
     * synthetic bank, and an explanation can hold an inline data-URI image, so
     * kilobytes per row on a real one — all of it for fields no session code
     * reads. [SessionRefRow] carries the id, the passage, and the two cursor
     * columns, so a session order is built without ever holding the rows.
     *
     * A category's rows are ordered `(sortOrder, rowid)`, exactly as
     * [getRefsByCategoryOrdered] orders them, and a whole paper concatenates
     * its categories in `(sortOrder, title)` — the order the join this
     * replaced used, so the streaming build reproduces it. The keyset
     * predicate walks a category without an OFFSET, which would rescan from
     * the top on every page of a category a million rows deep;
     * `Int.MIN_VALUE`/`Long.MIN_VALUE` is below every stored value, so the
     * same statement serves the first page.
     *
     * **This is the test path only.** A flashcard (a question with no
     * options) is study-only, so it must never enter a test order; the
     * `EXISTS` keeps it out here rather than in the sampler. Study reads its
     * own pools and is unaffected.
     */
    @Query(
        "SELECT id, passageId, sortOrder, rowid AS rowId FROM questions " +
            "WHERE categoryId = :categoryId " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id) " +
            "AND (sortOrder > :afterSortOrder " +
            "  OR (sortOrder = :afterSortOrder AND rowid > :afterRowId)) " +
            "ORDER BY sortOrder, rowid LIMIT :limit"
    )
    suspend fun pageSessionRefsByCategory(
        categoryId: String,
        afterSortOrder: Int,
        afterRowId: Long,
        limit: Int
    ): List<SessionRefRow>

    /**
     * The same slim rows for a known id list, in its own order — a
     * mistakes-only session orders by history, not by category.
     */
    @Query("SELECT id, passageId FROM questions WHERE id IN (:ids)")
    suspend fun getSessionRefsByIds(ids: List<String>): List<SessionRef>

    /**
     * The identity columns a signal calculation needs for one scope: id,
     * category, category title, content hash and the authored difficulty. No
     * stem, options or explanation, so a large scope stays a light scan.
     *
     * Flashcards are study-only, so a question with no options is left out:
     * a signal selector is a test path and must never rank one.
     */
    @Query(
        "SELECT q.id AS questionId, q.passageId AS passageId, " +
            "q.categoryId AS categoryId, " +
            "c.title AS categoryTitle, q.contentHash AS contentHash, " +
            "q.difficulty AS difficulty FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE q.categoryId IN (:categoryIds) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id)"
    )
    suspend fun getSignalRowsByCategories(categoryIds: List<String>): List<QuestionSignalRow>

    /** [getSignalRowsByCategories] for a whole paper; flashcards are excluded the same way. */
    @Query(
        "SELECT q.id AS questionId, q.passageId AS passageId, " +
            "q.categoryId AS categoryId, " +
            "c.title AS categoryTitle, q.contentHash AS contentHash, " +
            "q.difficulty AS difficulty FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id)"
    )
    suspend fun getSignalRowsForPaper(paperId: String): List<QuestionSignalRow>

    /** The current content hash of a known set of questions. */
    @Query("SELECT id AS questionId, contentHash AS contentHash FROM questions WHERE id IN (:ids)")
    suspend fun getContentHashesByIds(ids: List<String>): List<QuestionHashRow>

    /**
     * Scheduling inputs only: id and stored content hash, in the same
     * (sortOrder, title) order as [getRefsByCategories]. Studies read these
     * to resolve card states; no stem, explanation or correlated answer-key
     * count is materialised for a 169k-question paper.
     */
    @Query(
        "SELECT questions.id AS id, questions.contentHash AS contentHash FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.categoryId IN (:categoryIds) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun getHashInputsByCategories(categoryIds: List<String>): List<QuestionIdHash>

    /** One question's stored content hash; null when the question exists not. */
    @Query("SELECT contentHash FROM questions WHERE id = :id")
    suspend fun getHashById(id: String): String?

    /** How many questions the paper has, nested categories included. */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId"
    )
    suspend fun countForPaper(paperId: String): Int

    /**
     * [countForPaper] restricted to an explicit category selection. The
     * predicate rides on the existing `WHERE`, before any `ORDER BY`/`LIMIT`;
     * nothing else in the annotation changed. The paper is still pinned by id
     * so a stale id from another paper cannot inflate the count.
     */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND questions.categoryId IN (:categoryIds)"
    )
    suspend fun countForCategories(paperId: String, categoryIds: List<String>): Int

    /**
     * How many of the paper's questions a **test** can serve: a flashcard (a
     * question with no options) is study-only, so it is excluded here. This is
     * the setup sheet's pool and the sampler's supply, never the library
     * badge, which keeps the raw [countForPaper] figure.
     */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id)"
    )
    suspend fun countTestableForPaper(paperId: String): Int

    /**
     * [countTestableForPaper] over an explicit category selection. The paper is
     * pinned by id, so a stale id from another paper cannot inflate the count.
     */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND questions.categoryId IN (:categoryIds) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id)"
    )
    suspend fun countTestableForCategories(paperId: String, categoryIds: List<String>): Int

    /**
     * Per-category **testable** counts for one paper: the same row type
     * [categoryCountsForPaper] returns, but flashcards are left out. The
     * blueprint section pools read this so every shown pool is a supply a test
     * can actually draw from.
     */
    @Query(
        "SELECT questions.categoryId AS categoryId, COUNT(*) AS cnt FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id) " +
            "GROUP BY questions.categoryId"
    )
    suspend fun categoryTestableCountsForPaper(paperId: String): List<CategoryCountEntity>

    /**
     * The smallest passage block of a whole paper, plus whether any standalone
     * question exists. A standalone question is a block of one, so a non-zero
     * [MinBlockRow.standalone] makes the answer 1; otherwise it is the
     * smallest per-passage member count (or null when the paper has no
     * passages). The setup sheet's sampler pre-check reads this (section 9.6).
     *
     * Flashcards are study-only: they are not block members for a test, so a
     * passage that holds only flashcards contributes no block, and a passage
     * of two multiple-choice questions and one flashcard is a block of two.
     */
    @Query(
        "SELECT (SELECT MIN(cnt) FROM (" +
            "SELECT COUNT(*) AS cnt FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND questions.passageId IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id) " +
            "GROUP BY questions.passageId)) AS minPassage, " +
            "(SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND questions.passageId IS NULL " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id)) AS standalone"
    )
    suspend fun minBlockRowForPaper(paperId: String): MinBlockRow

    /** [minBlockRowForPaper] over an explicit category selection; flashcards are excluded. */
    @Query(
        "SELECT (SELECT MIN(cnt) FROM (" +
            "SELECT COUNT(*) AS cnt FROM questions " +
            "WHERE questions.categoryId IN (:categoryIds) " +
            "AND questions.passageId IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id) " +
            "GROUP BY questions.passageId)) AS minPassage, " +
            "(SELECT COUNT(*) FROM questions " +
            "WHERE questions.categoryId IN (:categoryIds) " +
            "AND questions.passageId IS NULL " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id)) AS standalone"
    )
    suspend fun minBlockRowForCategories(categoryIds: List<String>): MinBlockRow

    /**
     * How many of the paper's questions have no answer key — excluded from
     * scoring entirely. One aggregate query, so the submit summary of a
     * million-question paper does not count a million ids in Kotlin.
     *
     * A flashcard has no answer key by design and is never tested, so it must
     * not trip the blocking "no answer key" dialog: only multiple-choice
     * questions are counted.
     */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id) " +
            "AND NOT EXISTS (SELECT 1 FROM correct_answers ca " +
            "WHERE ca.questionId = questions.id)"
    )
    suspend fun countUngradedForPaper(paperId: String): Int

    /** [countUngradedForPaper] over an explicit category selection; flashcards are excluded. */
    @Query(
        "SELECT COUNT(*) FROM questions WHERE categoryId IN (:categoryIds) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id) " +
            "AND NOT EXISTS (SELECT 1 FROM correct_answers ca " +
            "WHERE ca.questionId = questions.id)"
    )
    suspend fun countUngradedForCategories(categoryIds: List<String>): Int

    /**
     * The first question of the paper a session would serve as *new*, in the
     * authored order [getHashInputsByCategories] uses.
     *
     * A question is new in the three cases [Study.pools] treats as fresh: it
     * has no schedule at all, its schedule is still new (no reps, no due
     * date), or its schedule's content hash no longer matches the question's —
     * an edited question is scheduled from scratch, which makes it new again.
     *
     * The session serves new cards one at a time, so the pull reads the first
     * of them; a paper of a million questions must not be materialised to hand
     * over one card.
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "LEFT JOIN card_state ON card_state.questionId = questions.id " +
            "  AND card_state.paperId = categories.paperId " +
            "WHERE categories.paperId = :paperId " +
            "AND (card_state.questionId IS NULL " +
            "  OR (card_state.reps = 0 AND card_state.dueAt = 0) " +
            "  OR card_state.contentHash != questions.contentHash) " +
            // Suspended/buried cards sit out Study only. Test-mode sampling
            // deliberately keeps reading the unfiltered question pools — the
            // owner asked for a Study exclusion, not a Test one.
            "AND (card_state.suspended IS NULL OR card_state.suspended = 0) " +
            "AND (card_state.buriedUntil IS NULL OR card_state.buriedUntil <= :now) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid LIMIT 1"
    )
    suspend fun firstNewQuestionForPaper(paperId: String, now: Long): String?

    /**
     * [firstNewQuestionForPaper] restricted to an explicit category selection.
     * The scope is one extra predicate on the `WHERE`, before the `ORDER BY`;
     * the `LEFT JOIN` stays paper-scoped, so an edit in another paper still
     * cannot be mistaken for a reset here.
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "LEFT JOIN card_state ON card_state.questionId = questions.id " +
            "  AND card_state.paperId = categories.paperId " +
            "WHERE categories.paperId = :paperId " +
            "AND questions.categoryId IN (:categoryIds) " +
            "AND (card_state.questionId IS NULL " +
            "  OR (card_state.reps = 0 AND card_state.dueAt = 0) " +
            "  OR card_state.contentHash != questions.contentHash) " +
            "AND (card_state.suspended IS NULL OR card_state.suspended = 0) " +
            "AND (card_state.buriedUntil IS NULL OR card_state.buriedUntil <= :now) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid LIMIT 1"
    )
    suspend fun firstNewQuestionForCategories(
        paperId: String,
        categoryIds: List<String>,
        now: Long
    ): String?

    /**
     * Every question of the paper a session would serve as new, in authored
     * order — the full study queue's fresh pool. Linear in the paper by
     * definition; the pull uses [firstNewQuestionForPaper] instead.
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "LEFT JOIN card_state ON card_state.questionId = questions.id " +
            "  AND card_state.paperId = categories.paperId " +
            "WHERE categories.paperId = :paperId " +
            "AND (card_state.questionId IS NULL " +
            "  OR (card_state.reps = 0 AND card_state.dueAt = 0) " +
            "  OR card_state.contentHash != questions.contentHash) " +
            "AND (card_state.suspended IS NULL OR card_state.suspended = 0) " +
            "AND (card_state.buriedUntil IS NULL OR card_state.buriedUntil <= :now) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun newQuestionsForPaper(paperId: String, now: Long): List<String>

    /**
     * [newQuestionsForPaper] restricted to an explicit category selection: the
     * same authored order, with the scope as one predicate on the `WHERE` line
     * before the `ORDER BY`. Chunked by the caller when the scope is large.
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "LEFT JOIN card_state ON card_state.questionId = questions.id " +
            "  AND card_state.paperId = categories.paperId " +
            "WHERE categories.paperId = :paperId " +
            "AND questions.categoryId IN (:categoryIds) " +
            "AND (card_state.questionId IS NULL " +
            "  OR (card_state.reps = 0 AND card_state.dueAt = 0) " +
            "  OR card_state.contentHash != questions.contentHash) " +
            "AND (card_state.suspended IS NULL OR card_state.suspended = 0) " +
            "AND (card_state.buriedUntil IS NULL OR card_state.buriedUntil <= :now) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun newQuestionsForCategories(
        paperId: String,
        categoryIds: List<String>,
        now: Long
    ): List<String>

    /** Observation variant of [getRefsByCategories]: list surfaces re-emit. */
    @Query(
        "SELECT questions.id, questions.categoryId, questions.passageId, " +
            "questions.contentHash, questions.searchText AS text, questions.explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            "0 AS matchKind " +
            "FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.categoryId IN (:categoryIds) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    fun observeRefsByCategories(categoryIds: List<String>): kotlinx.coroutines.flow.Flow<List<QuestionRef>>

    /**
     * Browse's list, one window at a time, in the same
     * `(categories.sortOrder, categories.title, questions.sortOrder, rowid)`
     * order as [getRefsByCategories]. Filters are expressed as SQL predicates
     * so a 250k-question paper never materialises its full ref set:
     *
     * - the paper is named by id and joined through `categories`, not by an
     *   `IN` list of its category ids: 1000 categories would be 1000 bind
     *   variables, and SQLite (3.28 and older, i.e. Android 11 and below)
     *   allows 999 in one statement.
     * - `query` is pre-escaped for `LIKE ... ESCAPE '\'`; an empty string
     *   disables the term clauses (`:query = ''`). It matches the
     *   Kotlin-folded `questions.searchTextFolded` — the folded visible text
     *   — so the predicate never scans the elements JSON, never rescans
     *   markup, and folds every letter the way the in-memory
     *   `searchableText` filter does (SQLite's `LIKE` folds A-Z only, which
     *   vetoed a `CAFÉ` row against a `café` query). It also matches the
     *   folded `questions.tags` (`tagsFolded`) and each option's own folded
     *   `searchText`, the same three fields the global search reads and the
     *   UI promises ("Search text, tags, options"). A question is also found
     *   through its passage's own folded text (the same
     *   `passages.searchTextFolded` the search queries match on), as a
     *   subquery rather than a list of matching passage ids, and through its
     *   `backTextFolded` — the back, which is a card's answer just as much as
     *   an MCQ's explanation, so the list finds a card by what it teaches.
     * - `noAnswer` means "multiple choice with no answer key": a flashcard is
     *   a zero-option question and legitimately has no key, so the `EXISTS
     *   options` arm keeps cards out of that list instead of filling it with
     *   every card in the paper.
     * - `noExplanation` tests the *serialized* explanation against the shapes
     *   the app writes: the editor stores `[]` for an unanswered explanation
     *   and both importers store `[{"type":"text","content":""}]` when the
     *   file carried no explanation text, so the column is never `''`.
     *   Comparing the flattened text would mean decoding the elements JSON per
     *   row, which SQL cannot do here.
     * - `categoryFilterRowIdCsv` is the SELECTED CATEGORIES' rowids as
     *   `,id,id,…` matched with `INSTR` against `categories.rowid`, so a whole
     *   subtree of categories costs one bind variable instead of one per
     *   category. Rowids, not the ids themselves: ids are arbitrary imported
     *   strings, and a literal `a,b` in an id made the INSTR needle-or-CSV
     *   splits a lie (a selection of {a, b} matched the row whose id was
     *   `a,b`; selecting `a,b` alone leaked its neighbour `a`). A rowid is a
     *   number, so it can never contain the separating comma. The `Int`
     *   filter flags are 0/1 for reuse of one statement.
     */
    @Query(
        "SELECT questions.id, questions.categoryId, questions.passageId, " +
            "questions.contentHash, questions.searchText AS text, questions.explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            // Where the term matched, computed by SQL over the SAME ticked
            // predicates in priority order: question text, a correct option,
            // any option, the back, a tag, the passage. Every arm is guarded
            // by its own flag, so an unticked field can neither match nor win
            // the label; `ELSE 0` is the defensive "nothing matched", which a
            // non-blank query cannot reach. This is match priority, NOT the
            // chip display order (where All options precedes Correct option).
            "CASE " +
            // A blank query must not label anything: with `:query = ''` the
            // LIKE becomes `'%%'`, which is true of every non-null string, so
            // an unguarded first arm would stamp every row of an unfiltered
            // list as a question-text hit. Guarded here, in the SQL, rather
            // than at the call site so every reader of the column gets it.
            "WHEN :query = '' THEN 0 " +
            "WHEN (:matchQuestionText = 1 " +
            "AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 1 " +
            // Correct option BEFORE any option: a question whose correct
            // option carries the term also matching a distractor is still an
            // answer-key hit, and that is the more useful signal. The key table
            // is keyed by (questionId, optionId): option ids are reused across
            // questions, so joining on the id alone would borrow another
            // question's answer key. Every correct-option predicate below
            // carries both halves of that key.
            "WHEN (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 2 " +
            "WHEN (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 3 " +
            "WHEN (:matchBack = 1 " +
            "AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 4 " +
            "WHEN (:matchTags = 1 " +
            "AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 5 " +
            "WHEN (:matchPassage = 1 AND questions.passageId IN " +
            "(SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 6 " +
            "ELSE 0 END AS matchKind " +
            "FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            // One 0/1 flag per searchable field, bound as separate
            // parameters, so one statement serves every ticked combination and
            // all six on reproduces the old un-parameterised predicate exactly.
            // Each OR arm only ever tests a ticked field; `:query = ''` still
            // disables every term clause, so a blank query is unchanged.
            "AND (:query = '' " +
            "OR (:matchQuestionText = 1 AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchTags = 1 AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchPassage = 1 AND questions.passageId IN (SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\'))) " +
            "AND (" +
            "(:noAnswer = 0 AND :noExplanation = 0 AND :uncategorized = 0) " +
            "OR (:noAnswer = 1 AND (NOT EXISTS " +
            "(SELECT 1 FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id))) " +
            "OR (:noExplanation = 1 AND (questions.explanation IS NULL " +
            "OR TRIM(questions.explanation) IN " +
            "('', '[]', '[{\"type\":\"text\",\"content\":\"\"}]'))) " +
            "OR (:uncategorized = 1 AND (questions.categoryId = '' " +
            "OR categories.title = 'Uncategorized'))" +
            ") " +
            "AND (:categoryFilter = 0 OR " +
            "INSTR(:categoryFilterRowIdCsv, ',' || CAST(categories.rowid AS TEXT) || ',') > 0) " +
            // Exact folded tag identity, NOT a LIKE on the CSV: `java` must
            // never match `javascript`. This is a SECOND axis over the whole
            // result set, independent of the search term; the index's
            // (tagFolded, questionId) arm answers the EXISTS without scanning
            // the paper, and an empty folded tag keeps the old behaviour.
            // All five browse statements carry the identical predicate, so
            // page, count, Select all and the editor cursor cannot disagree.
            "AND (:tagCount = 0 OR (" +
            "(:tagMatchAnd = 0 AND EXISTS (SELECT 1 FROM question_tags qt WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0)) " +
            "OR (:tagMatchAnd = 1 AND (SELECT COUNT(DISTINCT qt.tagFolded) FROM question_tags qt " +
            "WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0) = :tagCount))) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    fun pagingRefsByCategories(
        paperId: String,
        query: String,
        noAnswer: Int,
        noExplanation: Int,
        uncategorized: Int,
        categoryFilter: Int,
        categoryFilterRowIdCsv: String,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int,
        tagFoldedCsv: String,
        tagMatchAnd: Int,
        tagCount: Int
    ): PagingSource<Int, QuestionRef>

    /**
     * One category's reorder order: its questions' ids and passage ids, in
     * `(sortOrder, rowid)` order. That is all
     * [com.mcqapp.domain.PassageReorder] reads, and a category is not bounded
     * in a paper: selecting the stem preview and the explanation elements JSON
     * here materialised a whole large category's content — an explanation can
     * hold an inline data-URI image — just to move one row.
     *
     * The remaining [QuestionRef] fields are selected as constants, so the
     * result type stays the one the reorder math already takes while the
     * columns themselves are never read. `optionCount = 0` is one of those
     * constants: this projection is reorder math, not a row, so nothing renders
     * its Flashcard label from here.
     */
    @Query(
        "SELECT id, categoryId, passageId, '' AS contentHash, '' AS text, " +
            "'' AS explanation, 0 AS answerKeyCount, 0 AS optionCount, 0 AS matchKind FROM questions " +
            "WHERE categoryId = :categoryId ORDER BY sortOrder, rowid"
    )
    suspend fun getRefsByCategoryOrdered(categoryId: String): List<QuestionRef>

    /**
     * The distinct passages this category's questions refer to. Export needs
     * membership, not the members, and it used to read a whole slim ref list
     * per category just to take the passage ids off it.
     */
    @Query(
        "SELECT DISTINCT passageId FROM questions " +
            "WHERE categoryId = :categoryId AND passageId IS NOT NULL"
    )
    suspend fun getPassageIdsByCategory(categoryId: String): List<String>

    @Query(
        "SELECT id FROM questions WHERE categoryId = :categoryId " +
            "ORDER BY sortOrder, rowid LIMIT 1"
    )
    suspend fun getFirstRefIdByCategory(categoryId: String): String?

    @Query(
        "SELECT id FROM questions WHERE categoryId = :categoryId " +
            "ORDER BY sortOrder DESC, rowid DESC LIMIT 1"
    )
    suspend fun getLastRefIdByCategory(categoryId: String): String?

    /**
     * The passage's first member, for the Browse row that carries its header.
     * The order is the display order itself — categories first (sortOrder,
     * title), then the questions — not the bare question order: a group whose
     * members do not share one category (the very state the group rules
     * exist to heal) otherwise draws its header on a later row than the one
     * Browse shows first (consolidated_bugs.md C5).
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.passageId = :passageId " +
            "ORDER BY categories.sortOrder, categories.title, questions.sortOrder, questions.rowid " +
            "LIMIT 1"
    )
    suspend fun getFirstRefIdByPassage(passageId: String): String?

    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.categoryId IN (:categoryIds)"
    )
    suspend fun countRefsByCategories(categoryIds: List<String>): Int

    @Query(
        "SELECT questions.id, questions.categoryId, questions.passageId, " +
            "questions.contentHash, questions.searchText AS text, questions.explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            "0 AS matchKind " +
            "FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.passageId = :passageId " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun getRefsByPassageOrdered(passageId: String): List<QuestionRef>

    /**
     * A passage's member rows, one page at a time. Same projection and order
     * as [getRefsByPassageOrdered] so the list is stable across pages.
     */
    @Query(
        "SELECT questions.id, questions.categoryId, questions.passageId, " +
            "questions.contentHash, questions.searchText AS text, questions.explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            "0 AS matchKind " +
            "FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.passageId = :passageId " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    fun pagingRefsByPassage(passageId: String): PagingSource<Int, QuestionRef>

    /** The passage's member ids in list order, for the editor's Prev/Next queue. */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.passageId = :passageId " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun getMemberIdsByPassage(passageId: String): List<String>

    /**
     * The same browse filter set, but only its size. The editor's "N of M"
     * reads this instead of materialising 250k ids just to count them.
     */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            // One 0/1 flag per searchable field, bound as separate
            // parameters, so one statement serves every ticked combination and
            // all six on reproduces the old un-parameterised predicate exactly.
            // Each OR arm only ever tests a ticked field; `:query = ''` still
            // disables every term clause, so a blank query is unchanged.
            "AND (:query = '' " +
            "OR (:matchQuestionText = 1 AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchTags = 1 AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchPassage = 1 AND questions.passageId IN (SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\'))) " +
            "AND (" +
            "(:noAnswer = 0 AND :noExplanation = 0 AND :uncategorized = 0) " +
            "OR (:noAnswer = 1 AND (NOT EXISTS " +
            "(SELECT 1 FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id))) " +
            "OR (:noExplanation = 1 AND (questions.explanation IS NULL " +
            "OR TRIM(questions.explanation) IN " +
            "('', '[]', '[{\"type\":\"text\",\"content\":\"\"}]'))) " +
            "OR (:uncategorized = 1 AND (questions.categoryId = '' " +
            "OR categories.title = 'Uncategorized'))" +
            ") " +
            "AND (:categoryFilter = 0 OR " +
            "INSTR(:categoryFilterRowIdCsv, ',' || CAST(categories.rowid AS TEXT) || ',') > 0) " +
            // Exact folded tag identity, NOT a LIKE on the CSV: `java` must
            // never match `javascript`. This is a SECOND axis over the whole
            // result set, independent of the search term; the index's
            // (tagFolded, questionId) arm answers the EXISTS without scanning
            // the paper, and an empty folded tag keeps the old behaviour.
            // All five browse statements carry the identical predicate, so
            // page, count, Select all and the editor cursor cannot disagree.
            "AND (:tagCount = 0 OR (" +
            "(:tagMatchAnd = 0 AND EXISTS (SELECT 1 FROM question_tags qt WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0)) " +
            "OR (:tagMatchAnd = 1 AND (SELECT COUNT(DISTINCT qt.tagFolded) FROM question_tags qt " +
            "WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0) = :tagCount)))"
    )
    suspend fun countBrowseIds(
        paperId: String,
        query: String,
        noAnswer: Int,
        noExplanation: Int,
        uncategorized: Int,
        categoryFilter: Int,
        categoryFilterRowIdCsv: String,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int,
        tagFoldedCsv: String,
        tagMatchAnd: Int,
        tagCount: Int
    ): Int

    /**
     * The id at one position in the browse order, so the editor's Prev/Next
     * can fetch a neighbour without the full filtered list. `OFFSET` walks the
     * ordered index, which is bounded memory even where it is not the fastest
     * read — the alternative was holding every id.
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            // One 0/1 flag per searchable field, bound as separate
            // parameters, so one statement serves every ticked combination and
            // all six on reproduces the old un-parameterised predicate exactly.
            // Each OR arm only ever tests a ticked field; `:query = ''` still
            // disables every term clause, so a blank query is unchanged.
            "AND (:query = '' " +
            "OR (:matchQuestionText = 1 AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchTags = 1 AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchPassage = 1 AND questions.passageId IN (SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\'))) " +
            "AND (" +
            "(:noAnswer = 0 AND :noExplanation = 0 AND :uncategorized = 0) " +
            "OR (:noAnswer = 1 AND (NOT EXISTS " +
            "(SELECT 1 FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id))) " +
            "OR (:noExplanation = 1 AND (questions.explanation IS NULL " +
            "OR TRIM(questions.explanation) IN " +
            "('', '[]', '[{\"type\":\"text\",\"content\":\"\"}]'))) " +
            "OR (:uncategorized = 1 AND (questions.categoryId = '' " +
            "OR categories.title = 'Uncategorized'))" +
            ") " +
            "AND (:categoryFilter = 0 OR " +
            "INSTR(:categoryFilterRowIdCsv, ',' || CAST(categories.rowid AS TEXT) || ',') > 0) " +
            // Exact folded tag identity, NOT a LIKE on the CSV: `java` must
            // never match `javascript`. This is a SECOND axis over the whole
            // result set, independent of the search term; the index's
            // (tagFolded, questionId) arm answers the EXISTS without scanning
            // the paper, and an empty folded tag keeps the old behaviour.
            // All five browse statements carry the identical predicate, so
            // page, count, Select all and the editor cursor cannot disagree.
            "AND (:tagCount = 0 OR (" +
            "(:tagMatchAnd = 0 AND EXISTS (SELECT 1 FROM question_tags qt WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0)) " +
            "OR (:tagMatchAnd = 1 AND (SELECT COUNT(DISTINCT qt.tagFolded) FROM question_tags qt " +
            "WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0) = :tagCount))) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid LIMIT 1 OFFSET :offset"
    )
    suspend fun browseIdAtIndex(
        offset: Int,
        paperId: String,
        query: String,
        noAnswer: Int,
        noExplanation: Int,
        uncategorized: Int,
        categoryFilter: Int,
        categoryFilterRowIdCsv: String,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int,
        tagFoldedCsv: String,
        tagMatchAnd: Int,
        tagCount: Int
    ): String?

    /**
     * Every in-scope id in browse order, for the selection bar's Select all.
     * Same WHERE and ORDER BY as [pagingRefsByCategories]: the ids a user gets
     * are exactly the rows the list shows, in the same order. Id-only, so the
     * cost is one column per row rather than the paged projection with its
     * per-row answer-key count.
     */
    @Query(
        "SELECT questions.id FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId " +
            // One 0/1 flag per searchable field, bound as separate
            // parameters, so one statement serves every ticked combination and
            // all six on reproduces the old un-parameterised predicate exactly.
            // Each OR arm only ever tests a ticked field; `:query = ''` still
            // disables every term clause, so a blank query is unchanged.
            "AND (:query = '' " +
            "OR (:matchQuestionText = 1 AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchTags = 1 AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchPassage = 1 AND questions.passageId IN (SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\'))) " +
            "AND (" +
            "(:noAnswer = 0 AND :noExplanation = 0 AND :uncategorized = 0) " +
            "OR (:noAnswer = 1 AND (NOT EXISTS " +
            "(SELECT 1 FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id))) " +
            "OR (:noExplanation = 1 AND (questions.explanation IS NULL " +
            "OR TRIM(questions.explanation) IN " +
            "('', '[]', '[{\"type\":\"text\",\"content\":\"\"}]'))) " +
            "OR (:uncategorized = 1 AND (questions.categoryId = '' " +
            "OR categories.title = 'Uncategorized'))" +
            ") " +
            "AND (:categoryFilter = 0 OR " +
            "INSTR(:categoryFilterRowIdCsv, ',' || CAST(categories.rowid AS TEXT) || ',') > 0) " +
            // Exact folded tag identity, NOT a LIKE on the CSV: `java` must
            // never match `javascript`. This is a SECOND axis over the whole
            // result set, independent of the search term; the index's
            // (tagFolded, questionId) arm answers the EXISTS without scanning
            // the paper, and an empty folded tag keeps the old behaviour.
            // All five browse statements carry the identical predicate, so
            // page, count, Select all and the editor cursor cannot disagree.
            "AND (:tagCount = 0 OR (" +
            "(:tagMatchAnd = 0 AND EXISTS (SELECT 1 FROM question_tags qt WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0)) " +
            "OR (:tagMatchAnd = 1 AND (SELECT COUNT(DISTINCT qt.tagFolded) FROM question_tags qt " +
            "WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0) = :tagCount))) " +
            "ORDER BY categories.sortOrder, categories.title, " +
            "questions.sortOrder, questions.rowid"
    )
    suspend fun browseIdsByCategories(
        paperId: String,
        query: String,
        noAnswer: Int,
        noExplanation: Int,
        uncategorized: Int,
        categoryFilter: Int,
        categoryFilterRowIdCsv: String,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int,
        tagFoldedCsv: String,
        tagMatchAnd: Int,
        tagCount: Int
    ): List<String>

    /**
     * How many in-scope rows precede [anchorId] in the browse order: its index,
     * for the editor's "N of M". The row-value comparison is keyset, so it does
     * not walk the whole table.
     */
    @Query(
        "SELECT COUNT(*) FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "INNER JOIN questions anchor ON anchor.id = :anchorId " +
            "INNER JOIN categories anchorCategory ON anchorCategory.id = anchor.categoryId " +
            "WHERE categories.paperId = :paperId " +
            // One 0/1 flag per searchable field, bound as separate
            // parameters, so one statement serves every ticked combination and
            // all six on reproduces the old un-parameterised predicate exactly.
            // Each OR arm only ever tests a ticked field; `:query = ''` still
            // disables every term clause, so a blank query is unchanged.
            "AND (:query = '' " +
            "OR (:matchQuestionText = 1 AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchTags = 1 AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') " +
            "OR (:matchPassage = 1 AND questions.passageId IN (SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\'))) " +
            "AND (" +
            "(:noAnswer = 0 AND :noExplanation = 0 AND :uncategorized = 0) " +
            "OR (:noAnswer = 1 AND (NOT EXISTS " +
            "(SELECT 1 FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = questions.id))) " +
            "OR (:noExplanation = 1 AND (questions.explanation IS NULL " +
            "OR TRIM(questions.explanation) IN " +
            "('', '[]', '[{\"type\":\"text\",\"content\":\"\"}]'))) " +
            "OR (:uncategorized = 1 AND (questions.categoryId = '' " +
            "OR categories.title = 'Uncategorized'))" +
            ") " +
            "AND (:categoryFilter = 0 OR " +
            "INSTR(:categoryFilterRowIdCsv, ',' || CAST(categories.rowid AS TEXT) || ',') > 0) " +
            // Exact folded tag identity, NOT a LIKE on the CSV: `java` must
            // never match `javascript`. This is a SECOND axis over the whole
            // result set, independent of the search term; the index's
            // (tagFolded, questionId) arm answers the EXISTS without scanning
            // the paper, and an empty folded tag keeps the old behaviour.
            // All five browse statements carry the identical predicate, so
            // page, count, Select all and the editor cursor cannot disagree.
            "AND (:tagCount = 0 OR (" +
            "(:tagMatchAnd = 0 AND EXISTS (SELECT 1 FROM question_tags qt WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0)) " +
            "OR (:tagMatchAnd = 1 AND (SELECT COUNT(DISTINCT qt.tagFolded) FROM question_tags qt " +
            "WHERE qt.questionId = questions.id " +
            "AND INSTR(:tagFoldedCsv, ',' || qt.tagFolded || ',') > 0) = :tagCount))) " +
            "AND (categories.sortOrder, categories.title, questions.sortOrder, questions.rowid) " +
            "< (anchorCategory.sortOrder, anchorCategory.title, anchor.sortOrder, anchor.rowid)"
    )
    suspend fun browseIndexBefore(
        anchorId: String,
        paperId: String,
        query: String,
        noAnswer: Int,
        noExplanation: Int,
        uncategorized: Int,
        categoryFilter: Int,
        categoryFilterRowIdCsv: String,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int,
        tagFoldedCsv: String,
        tagMatchAnd: Int,
        tagCount: Int
    ): Int

    @Query(
        "SELECT id, categoryId, passageId, contentHash, searchText AS text, explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            "0 AS matchKind FROM questions WHERE id IN (:ids)"
    )
    suspend fun getRefsByIds(ids: List<String>): List<QuestionRef>

    @Query(
        "SELECT id, categoryId, passageId, contentHash, searchText AS text, explanation, " +
            "(SELECT COUNT(*) FROM correct_answers ca WHERE ca.questionId = questions.id) " +
            "AS answerKeyCount, " +
            "(SELECT COUNT(*) FROM options o WHERE o.questionId = questions.id) AS optionCount, " +
            "0 AS matchKind FROM questions WHERE id = :id"
    )
    suspend fun getRefById(id: String): QuestionRef?

    @Query("SELECT * FROM questions WHERE id = :id")
    fun observeById(id: String): Flow<QuestionEntity?>

    /** Every question id, column-narrow; collision probes need no body. */
    @Query("SELECT id FROM questions")
    suspend fun getAllIds(): List<String>

    /**
     * Selected ids in the same canonical order every browse/list surface uses
     * (`categories.sortOrder, categories.title, questions.sortOrder, rowid`).
     * One query replaces the old per-selected-id position lookups on the export
     * and share paths. Unknown ids drop out; callers chunk the id list.
     */
    @Query(
        "SELECT questions.id AS id, categories.sortOrder AS categorySortOrder, " +
            "categories.title AS categoryTitle, questions.sortOrder AS questionSortOrder, " +
            "questions.rowid AS rowId FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE questions.id IN (:ids) " +
            "ORDER BY categories.sortOrder, categories.title, questions.sortOrder, questions.rowid"
    )
    suspend fun getOrderedIdsByIds(ids: Collection<String>): List<SelectedOrderRow>

    /**
     * Which of [ids] already exists, id-only. The import preview used to load
     * every id in the database to answer this; probing only the ids it holds
     * keeps a large library off the heap while a bank is being parsed.
     */
    @Query("SELECT id FROM questions WHERE id IN (:ids)")
    suspend fun getExistingIds(ids: Collection<String>): List<String>

    /** Tags for a set of questions, for report export (no heavy columns). */
    @Query("SELECT id, tags FROM questions WHERE id IN (:ids)")
    suspend fun getTagsByIds(ids: List<String>): List<QuestionTagRow>

    /**
     * Current category titles for a set of reviewed questions, for the
     * all-papers category slice (plan §6.3). Bounded by the reviewed ids.
     */
    @Query(
        "SELECT q.id AS questionId, c.title AS title FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId WHERE q.id IN (:ids)"
    )
    suspend fun getCategoryTitlesByIds(ids: List<String>): List<QuestionCategoryTitleRow>

    /**
     * Per-paper question counts in one grouped read. The storage report used
     * to filter a fully materialised question list per paper.
     */
    @Query(
        "SELECT categories.paperId AS paperId, COUNT(*) AS cnt FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "GROUP BY categories.paperId"
    )
    suspend fun questionCountsByPaper(): Map<
        @MapColumn(columnName = "paperId") String,
        @MapColumn(columnName = "cnt") Int
        >

    /** Per-paper embedded question-image weight (base64 chars ≈ bytes), in SQL. */
    @Query(
        "SELECT categories.paperId AS paperId, " +
            "COALESCE(SUM(LENGTH(questions.image)), 0) + " +
            "COALESCE(SUM(LENGTH(questions.explanationImage)), 0) AS chars " +
            "FROM questions INNER JOIN categories ON questions.categoryId = categories.id " +
            "GROUP BY categories.paperId"
    )
    suspend fun questionImageCharsByPaper(): Map<
        @MapColumn(columnName = "paperId") String,
        @MapColumn(columnName = "chars") Long
        >

    /** Per-paper embedded option-image weight, in SQL. */
    @Query(
        "SELECT categories.paperId AS paperId, " +
            "COALESCE(SUM(LENGTH(options.image)), 0) AS chars " +
            "FROM options INNER JOIN questions ON options.questionId = questions.id " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "GROUP BY categories.paperId"
    )
    suspend fun optionImageCharsByPaper(): Map<
        @MapColumn(columnName = "paperId") String,
        @MapColumn(columnName = "chars") Long
        >

    /**
     * Per-category counts for the whole bank, for the library tree.
     *
     * This is the one aggregate left on a hot path, and it stays because the
     * library genuinely shows every paper at once: one covering-index scan
     * (~90 ms warm for a million questions) is cheaper than a query per paper,
     * and the index is already there for browse. Everything that only needed
     * the *trigger* watches [observeAnyQuestion] instead, and a single paper's
     * tree reads [getCategoryCountsFor].
     */
    @Query("SELECT categoryId, COUNT(*) as cnt FROM questions GROUP BY categoryId")
    fun observeCategoryCounts(): Flow<List<CategoryCountEntity>>

    /**
     * A one-row probe for flows that only need to know *that* a question was
     * written. It stands in for watching an aggregate: the `GROUP BY` above
     * re-scans every row on each write (a million-row paper paid it on every
     * editor save), while this reads one row — Room re-emits on any write to
     * the table either way.
     */
    @Query("SELECT id FROM questions LIMIT 1")
    fun observeAnyQuestion(): Flow<String?>

    @Query("SELECT COUNT(*) FROM questions")
    suspend fun countQuestions(): Int

    /** Questions in one paper, or the whole library when [paperId] is null. */
    @Query(
        "SELECT COUNT(*) FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE (:paperId IS NULL OR c.paperId = :paperId)"
    )
    suspend fun countQuestionsInScope(paperId: String?): Int

    /**
     * Questions with no valid memory state: no card, a new card or a stale
     * `contentHash`. This is the Unseen pool the practice-progress view shows.
     */
    @Query(
        "SELECT COUNT(*) FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE (:paperId IS NULL OR c.paperId = :paperId) " +
            "AND NOT EXISTS (SELECT 1 FROM card_state s WHERE s.questionId = q.id " +
            "AND s.contentHash = q.contentHash AND s.cardState != 'NEW')"
    )
    suspend fun countUnseenInScope(paperId: String?): Int

    /**
     * Row-based coverage per paper (plan §4.2): a question is studied when a
     * `card_state` row exists, not when its schedule says NEW. The grouped
     * query never materialises a question row; the bookmark join is a set
     * membership test on a unique key.
     */
    @Query(
        "SELECT p.id AS paperId, p.title AS label, " +
            "COUNT(q.id) AS questions, " +
            "COUNT(cs.questionId) AS studied, " +
            "COUNT(b.questionId) AS bookmarked " +
            "FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "INNER JOIN papers p ON p.id = c.paperId " +
            "LEFT JOIN card_state cs ON cs.paperId = p.id AND cs.questionId = q.id " +
            "LEFT JOIN bookmarks b ON b.questionId = q.id " +
            "WHERE (:paperId IS NULL OR c.paperId = :paperId) " +
            "GROUP BY p.id, p.title"
    )
    suspend fun getCoverageByPaper(paperId: String?): List<CoverageRow>

    /**
     * Per-category counts for one paper's categories.
     *
     * The whole-bank form of this query is a covering-index scan of a million
     * entries (~90 ms warm here, and it only grows), and a screen only ever
     * shows one paper's tree: reading a 100-question paper this way costs
     * microseconds instead. The category ids come from that paper's own rows,
     * so nothing outside it is counted.
     */
    @Query(
        "SELECT categoryId, COUNT(*) as cnt FROM questions " +
            "WHERE categoryId IN (:categoryIds) GROUP BY categoryId"
    )
    suspend fun getCategoryCountsFor(categoryIds: List<String>): List<CategoryCountEntity>

    /**
     * Per-category question counts for one whole paper: the same row type
     * [getCategoryCountsFor] returns, but keyed on `categories.paperId`, so a
     * big paper is one index key instead of a bind-variable list. Categories
     * with no questions are absent; the caller zero-fills.
     */
    @Query(
        "SELECT questions.categoryId AS categoryId, COUNT(*) AS cnt FROM questions " +
            "INNER JOIN categories ON questions.categoryId = categories.id " +
            "WHERE categories.paperId = :paperId GROUP BY questions.categoryId"
    )
    suspend fun categoryCountsForPaper(paperId: String): List<CategoryCountEntity>

    /** The stored question with this content, if any: a same-content match. */
    @Query("SELECT id FROM questions WHERE contentHash = :contentHash LIMIT 1")
    suspend fun getIdByContentHash(contentHash: String): String?

    /**
     * Every question sharing a hash, not just the first. A hash is blind to
     * tables and formulas, so two genuinely different questions can collide and
     * only a full content comparison tells them apart.
     */
    @Query("SELECT id FROM questions WHERE contentHash = :contentHash")
    suspend fun getIdsByContentHash(contentHash: String): List<String>

    /**
     * The same, for a whole import's worth of hashes at once. Resolving
     * collisions one question at a time cost three queries per colliding
     * question; a re-import of a large bank paid that thousands of times.
     */
    @Query("SELECT id, contentHash FROM questions WHERE contentHash IN (:hashes)")
    suspend fun getMatchesByContentHashes(hashes: Collection<String>): List<ContentHashMatch>

    /** Everything the content hash deliberately ignores. */
    @Query(
        "UPDATE questions SET explanation = :explanation, backText = :backText, " +
            "backTextFolded = :backTextFolded, marks = :marks, " +
            "difficulty = :difficulty, tags = :tags, tagsFolded = :tagsFolded, " +
            "image = :image, explanationImage = :explanationImage WHERE id = :id"
    )
    suspend fun updateNonHashedFields(
        id: String,
        explanation: String,
        /**
         * The refreshed back's [com.mcqapp.domain.searchableText] and its
         * Kotlin-folded twin, derived from the very explanation elements bound
         * above. The refresh rewrites `explanation`, so leaving these behind
         * kept stale answer text searchable — a corrected back was rendered
         * but never found.
         */
        backText: String,
        backTextFolded: String,
        marks: Double,
        difficulty: String,
        tags: String,
        /**
         * [tags] Kotlin-folded by the caller, the same string that is bound to
         * [tags]: the duplicate-refresh path rewrites `tags` without touching
         * the folded twin, so a re-imported `CAFÉ` tag left `tagsFolded` at the
         * previous value forever — `café` missed the row and `alpha` matched a
         * dead tag. Never folded in SQL; `lower()` is the bug's A–Z fold.
         */
        tagsFolded: String,
        image: String?,
        explanationImage: String?
    )

    /**
     * How many questions the paper holds, by the same join the paper's id list
     * used. The delete confirmation took `.size` of that list; a
     * million-question paper paid for the ids just to count them.
     */
    @Query(
        "SELECT COUNT(*) FROM questions INNER JOIN categories " +
            "ON questions.categoryId = categories.id WHERE categories.paperId = :paperId"
    )
    suspend fun countByPaper(paperId: String): Int

    @Query("SELECT * FROM questions WHERE id = :id")
    suspend fun getById(id: String): QuestionEntity?

    /**
     * The passage member with the highest position in [categoryId] other than
     * [excludeId] — the anchor a newly assigned member is placed after, so a
     * group stays contiguous when it grows.
     */
    @Query(
        "SELECT * FROM questions WHERE passageId = :passageId " +
            "AND categoryId = :categoryId AND id != :excludeId " +
            "ORDER BY sortOrder DESC, rowid DESC LIMIT 1"
    )
    suspend fun lastMemberInCategory(
        passageId: String,
        categoryId: String,
        excludeId: String
    ): QuestionEntity?

    /** All members of a passage, grouped by their own category order. */
    @Query(
        "SELECT * FROM questions WHERE passageId = :passageId " +
            "ORDER BY categoryId, sortOrder, rowid"
    )
    suspend fun getMembersByPassage(passageId: String): List<QuestionEntity>

    /**
     * What the import tail's stray fold actually reads: the members sorted
     * in exactly [getMembersByPassage]'s order, reduced to id + category.
     * The fold only compares each member's category and moves the strays'
     * ids, so loading every member's full row (stem, options JSON,
     * explanation) materialised a shared-context passage's whole membership
     * for nothing — tens of thousands of full rows per passage on big banks.
     */
    @Query(
        "SELECT id, categoryId FROM questions WHERE passageId = :passageId " +
            "ORDER BY categoryId, sortOrder, rowid"
    )
    suspend fun getMemberCategoriesByPassage(passageId: String): List<QuestionCategoryRow>

    @Query("SELECT * FROM questions WHERE id IN (:ids)")
    suspend fun getByIds(ids: List<String>): List<QuestionEntity>

    /** Ids matching a LIKE pattern (see [likePrefixPattern] in ChunkedQueries). */
    @Query("SELECT id FROM questions WHERE id LIKE :pattern ESCAPE '\\'")
    suspend fun getIdsLike(pattern: String): List<String>

    /** Which of [ids] exist, and under which category — nothing else is loaded. */
    @Query("SELECT id, categoryId FROM questions WHERE id IN (:ids)")
    suspend fun getIdCategoriesByIds(ids: List<String>): List<QuestionCategoryRow>

    /** id, category and passage for the bulk move: a passage group moves
     *  whole (consolidated_bugs.md C1). */
    @Query("SELECT id, categoryId, passageId FROM questions WHERE id IN (:ids)")
    suspend fun getIdCategoryPassageByIds(ids: List<String>): List<QuestionMoveRow>

    /**
     * The first page of one paper's questions and their categories, for the
     * scoped statistics grouping. Only the selected paper is read: the whole
     * table would be one entry per question in the bank, which is the
     * whole-bank structure the statistics screen exists to avoid. Order is
     * irrelevant to that map, so paging on `id` lets the primary-key index
     * serve the scan while the categories join scopes it to the paper.
     *
     * The first page is its own query rather than a sentinel `afterId`, because
     * no `String` is smaller than every question id in SQLite's ordering short
     * of the empty string, and an empty id is legal (if pathological) input.
     */
    @Query(
        "SELECT q.id, q.categoryId FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId ORDER BY q.id LIMIT :limit"
    )
    suspend fun pageIdCategoriesFirst(paperId: String, limit: Int): List<QuestionCategoryRow>

    /** One subsequent keyset page; see [pageIdCategoriesFirst]. */
    @Query(
        "SELECT q.id, q.categoryId FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId AND q.id > :afterId ORDER BY q.id LIMIT :limit"
    )
    suspend fun pageIdCategoriesAfter(
        paperId: String,
        afterId: String,
        limit: Int
    ): List<QuestionCategoryRow>

    @Query("UPDATE questions SET categoryId = :categoryId WHERE id IN (:ids)")
    suspend fun updateCategory(ids: List<String>, categoryId: String): Int

    /**
     * Bulk edits marks/difficulty/tags in one statement; a null bind keeps the
     * column's current value, matching the per-question coalescing the caller
     * used to do in Kotlin over a full delete-and-reinsert per question.
     *
     * `tags` and `tagsFolded` are one pair: a non-null [tagsFolded] is the
     * Kotlin lowercase of [tags] (never SQL `lower()`), folded by the caller,
     * and a null pair keeps both columns — so a bulk edit to `CAFÉ` cannot
     * leave the folded twin at its previous value.
     */
    @Query(
        "UPDATE questions SET marks = COALESCE(:marks, marks), " +
            "difficulty = COALESCE(:difficulty, difficulty), " +
            "tags = COALESCE(:tags, tags), " +
            "tagsFolded = COALESCE(:tagsFolded, tagsFolded) WHERE id IN (:ids)"
    )
    suspend fun updateBulkFields(
        ids: List<String>,
        marks: Double?,
        difficulty: String?,
        tags: String?,
        tagsFolded: String?
    ): Int

    @Query("SELECT MAX(sortOrder) FROM questions WHERE categoryId = :categoryId")
    suspend fun getMaxSortOrder(categoryId: String): Int?

    @Query("UPDATE questions SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: String, sortOrder: Int)

    /**
     * `:fragment` is the longest single word of the query; `:query` is the whole
     * thing. Either may match, so a phrase split by a table cell or a formula
     * still reaches the in-memory filter that understands it. Both LIKEs run
     * against the Kotlin-folded columns — `questions.searchTextFolded`,
     * `tagsFolded`, each option's folded `searchText` — against a
     * Kotlin-lowercased bind, not the elements JSON, so the prefilter scans
     * plain text instead of markup for every row *and* folds every letter
     * the way the in-memory authority does. The
     * passage UNION keeps scope QUESTION consistent with [searchIncludingOptions]
     * and the in-memory filter: a question whose only match is in its passage's
     * text must not be dropped by the prefilter here while the filter accepts it
     * elsewhere.
     *
     * `backTextFolded` is the back (a card's answer, an MCQ's explanation). A
     * card's answer is searchable in scope QUESTION/ALL but never in OPTIONS,
     * so only this query and [searchIncludingOptions] read it — the prefilter
     * must not veto a back-only hit that [com.mcqapp.domain.QuestionSearch.filter]
     * accepts, and must not feed OPTIONS candidates the filter would reject.
     */
    @Query(
        "SELECT q.*, " +
 "CASE " +
            "WHEN :query = '' THEN 0 " +
            "WHEN (:matchQuestionText = 1 " +
            "AND q.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 1 " +
            // Correct option first: see the note on the browse CASE.
            "WHEN (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = q.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 2 " +
            "WHEN (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = q.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 3 " +
            "WHEN (:matchBack = 1 " +
            "AND q.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 4 " +
            "WHEN (:matchTags = 1 " +
            "AND q.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 5 " +
            "WHEN (:matchPassage = 1 AND q.passageId IN " +
            "(SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 6 " +
            "ELSE 0 END AS matchKind " +
            "FROM (SELECT DISTINCT questions.*, questions.rowid AS qrowid FROM questions " +
            "WHERE (:matchQuestionText = 1 AND (questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR questions.searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchTags = 1 AND (questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR questions.tagsFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND (questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR questions.backTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "UNION SELECT questions.*, questions.rowid FROM questions " +
            "WHERE :matchPassage = 1 AND passageId IN " +
            "(SELECT id FROM passages WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) q " +
            "ORDER BY q.qrowid DESC LIMIT :limit OFFSET :offset"
    )
    suspend fun search(
        query: String,
        fragment: String,
        limit: Int,
        offset: Int,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int
    ): List<QuestionSearchRow>

    @Query(
        "SELECT q.*, " +
 "CASE " +
            "WHEN :query = '' THEN 0 " +
            "WHEN (:matchQuestionText = 1 " +
            "AND q.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 1 " +
            // Correct option first: see the note on the browse CASE.
            "WHEN (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = q.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 2 " +
            "WHEN (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = q.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 3 " +
            "WHEN (:matchBack = 1 " +
            "AND q.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 4 " +
            "WHEN (:matchTags = 1 " +
            "AND q.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 5 " +
            "WHEN (:matchPassage = 1 AND q.passageId IN " +
            "(SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 6 " +
            "ELSE 0 END AS matchKind " +
            "FROM (SELECT DISTINCT questions.*, questions.rowid AS qrowid FROM questions LEFT JOIN options " +
            "ON options.questionId = questions.id " +
            "WHERE (:matchQuestionText = 1 AND (questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR questions.searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchTags = 1 AND (questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR questions.tagsFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchOptions = 1 AND (options.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR options.searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 " +
            "AND EXISTS (SELECT 1 FROM correct_answers ca " +
            "WHERE ca.optionId = options.id AND ca.questionId = options.questionId) " +
            "AND (options.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR options.searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchBack = 1 AND (questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR questions.backTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "UNION SELECT questions.*, questions.rowid FROM questions " +
            "WHERE :matchPassage = 1 AND passageId IN " +
            "(SELECT id FROM passages WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) q " +
            "ORDER BY q.qrowid DESC LIMIT :limit OFFSET :offset"
    )
    suspend fun searchIncludingOptions(
        query: String,
        fragment: String,
        limit: Int,
        offset: Int,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int
    ): List<QuestionSearchRow>

    /**
     * The OPTIONS scope's prefilter: option texts only. The union query above
     * walks every text/tag/passage candidate the in-memory authority then
     * rejects — a common word matching many stems but no option parsed the
     * whole candidate set to end at "no matches" (consolidated_bugs.md B2).
     * The filter remains the authority; this only bounds its input.
     *
     * Deliberately no `backTextFolded` branch: OPTIONS is options-only, so a
     * back-only hit is not a hit here at all. Adding it would overfetch every
     * row whose explanation matches and then drop it in the filter, which is
     * the exact widening B2 removed.
     */
    @Query(
        "SELECT DISTINCT questions.*, questions.rowid AS qrowid, " +
 "CASE " +
            "WHEN :query = '' THEN 0 " +
            "WHEN (:matchQuestionText = 1 " +
            "AND questions.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 1 " +
            // Correct option first: see the note on the browse CASE.
            "WHEN (:matchCorrectOption = 1 AND EXISTS (SELECT 1 FROM options o " +
            "INNER JOIN correct_answers ca ON ca.optionId = o.id AND ca.questionId = o.questionId " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 2 " +
            "WHEN (:matchOptions = 1 AND EXISTS (SELECT 1 FROM options o " +
            "WHERE o.questionId = questions.id " +
            "AND o.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 3 " +
            "WHEN (:matchBack = 1 " +
            "AND questions.backTextFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 4 " +
            "WHEN (:matchTags = 1 " +
            "AND questions.tagsFolded LIKE '%' || :query || '%' ESCAPE '\\') THEN 5 " +
            "WHEN (:matchPassage = 1 AND questions.passageId IN " +
            "(SELECT id FROM passages " +
            "WHERE searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\')) THEN 6 " +
            "ELSE 0 END AS matchKind " +
            "FROM questions " +
            "LEFT JOIN options ON options.questionId = questions.id " +
            "WHERE (:matchOptions = 1 AND (options.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR options.searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "OR (:matchCorrectOption = 1 " +
            "AND EXISTS (SELECT 1 FROM correct_answers ca " +
            "WHERE ca.optionId = options.id AND ca.questionId = options.questionId) " +
            "AND (options.searchTextFolded LIKE '%' || :query || '%' ESCAPE '\\' " +
            "OR options.searchTextFolded LIKE '%' || :fragment || '%' ESCAPE '\\')) " +
            "ORDER BY qrowid DESC LIMIT :limit OFFSET :offset"
    )
    suspend fun searchOptionsOnly(
        query: String,
        fragment: String,
        limit: Int,
        offset: Int,
        matchQuestionText: Int,
        matchOptions: Int,
        matchCorrectOption: Int,
        matchBack: Int,
        matchTags: Int,
        matchPassage: Int
    ): List<QuestionSearchRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(question: QuestionEntity)

    @Query("UPDATE questions SET contentHash = :contentHash WHERE id = :questionId")
    suspend fun updateContentHash(questionId: String, contentHash: String)

    /** Whole-selection insert; callers use it for minted-fresh copy ids. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(questions: List<QuestionEntity>)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface OptionDao {
    @Query("SELECT * FROM options WHERE questionId = :questionId ORDER BY sortOrder, rowid")
    suspend fun getByQuestion(questionId: String): List<OptionEntity>

    @Query("SELECT * FROM options WHERE questionId IN (:questionIds) ORDER BY sortOrder, rowid")
    suspend fun getForQuestions(questionIds: List<String>): List<OptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(options: List<OptionEntity>)

    @Query("DELETE FROM options WHERE questionId = :questionId")
    suspend fun deleteByQuestion(questionId: String)
}

@Dao
interface CorrectAnswerDao {
    @Query("SELECT optionId FROM correct_answers WHERE questionId = :questionId")
    suspend fun getCorrectIds(questionId: String): List<String>

    @Query("SELECT * FROM correct_answers WHERE questionId IN (:questionIds)")
    suspend fun getForQuestions(questionIds: List<String>): List<CorrectAnswerEntity>

    @Query("SELECT DISTINCT questionId FROM correct_answers WHERE questionId IN (:questionIds)")
    suspend fun getQuestionIdsWithKeys(questionIds: List<String>): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(answers: List<CorrectAnswerEntity>)

    @Query("DELETE FROM correct_answers WHERE questionId = :questionId")
    suspend fun deleteByQuestion(questionId: String)
}

/**
 * A paper's schedules, counted in SQL by [CardStateDao.countsForPaper].
 * `newish` is the row side of the fresh pool: rows the session would serve as
 * new; `storedRows` counts the paper's rows so the caller can subtract them
 * from the paper's question count to get the questions with no schedule yet.
 */
data class StudyPopulation(
    val learning: Int,
    val due: Int,
    val leeches: Int,
    val newish: Int,
    val storedRows: Int
)

/** One category's own scheduling sums, as returned by [CardStateDao.categoryPopulations]. */
data class CategoryPopulation(
    val categoryId: String,
    val learning: Int,
    val due: Int,
    val leeches: Int,
    val newish: Int,
    val storedRows: Int
)

@Dao
interface CardStateDao {
    @Query("SELECT * FROM card_state WHERE paperId = :paperId")
    suspend fun getByPaper(paperId: String): List<CardStateEntity>

    @Query("SELECT * FROM card_state")
    suspend fun getAll(): List<CardStateEntity>

    /**
     * One keyset page of every card in physical (`rowid`) order — the order
     * [getAll] returns and the order the statistics breakdowns tie-break on.
     * Keyset on `rowid` keeps that order identical while bounding the transient
     * list, and unlike `LIMIT`/`OFFSET` it stays linear over 250k cards.
     */
    @Query("SELECT *, rowid FROM card_state WHERE rowid > :afterRowId ORDER BY rowid LIMIT :limit")
    suspend fun pageAfterRowId(afterRowId: Long, limit: Int): List<CardStateRow>

    @Query("SELECT COUNT(*) FROM card_state")
    suspend fun countAll(): Int

    /** Leeches in one paper, or the whole library when [paperId] is null. */
    @Query(
        "SELECT COUNT(*) FROM card_state " +
            "WHERE (:paperId IS NULL OR paperId = :paperId) AND leech = 1"
    )
    suspend fun countLeechesInScope(paperId: String?): Int

    /**
     * Cards due now with a valid memory state. A new card is not "at risk";
     * it has no memory estimate to lose.
     */
    @Query(
        "SELECT COUNT(*) FROM card_state " +
            "WHERE (:paperId IS NULL OR paperId = :paperId) " +
            "AND dueAt <= :now AND cardState != 'NEW' AND stability > 0 " +
            "AND suspended = 0 AND (buriedUntil IS NULL OR buriedUntil <= :now)"
    )
    suspend fun countAtRisk(paperId: String?, now: Long): Int

    @Query("SELECT * FROM card_state WHERE paperId = :paperId AND questionId = :questionId")
    suspend fun get(paperId: String, questionId: String): CardStateEntity?

    // --- Suspend / bury (v30) ---------------------------------------------
    // These flags are card state, not grades: no review_log row is written
    // and no scheduling field moves. Every write is scoped by paper because a
    // question reused in two papers is scheduled independently.

    @Query(
        "UPDATE card_state SET suspended = 1 WHERE paperId = :paperId " +
            "AND questionId = :questionId"
    )
    suspend fun setSuspended(paperId: String, questionId: String): Int

    @Query(
        "UPDATE card_state SET buriedUntil = :until WHERE paperId = :paperId " +
            "AND questionId = :questionId"
    )
    suspend fun setBuriedUntil(paperId: String, questionId: String, until: Long): Int

    /** One action clears both: the learner asked for the card back in the pool. */
    @Query(
        "UPDATE card_state SET suspended = 0, buriedUntil = NULL " +
            "WHERE paperId = :paperId AND questionId = :questionId"
    )
    suspend fun clearSuspension(paperId: String, questionId: String): Int

    /**
     * Cards currently hidden from Study: explicitly suspended, or buried until
     * a boundary still in the future. Used only by the unsuspend route — Study
     * pulls never read it, so a suspended card cannot be served by accident.
     */
    @Query(
        "SELECT q.id AS questionId, q.searchText AS text, " +
            "cs.suspended AS suspended, cs.buriedUntil AS buriedUntil " +
            "FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND (cs.suspended = 1 OR (cs.buriedUntil IS NOT NULL AND cs.buriedUntil > :now)) " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid"
    )
    suspend fun suspendedCards(paperId: String, now: Long): List<SuspendedCardRow>

    /**
     * Scheduling for a known set of questions — what an Anki export needs for
     * the notes it is about to write. Reading the paper's whole `card_state`
     * instead was every studied card the paper has: ~100 MB of entities at a
     * million.
     */
    @Query("SELECT * FROM card_state WHERE questionId IN (:ids)")
    suspend fun getForQuestions(ids: List<String>): List<CardStateEntity>

    /**
     * Question ids whose exported schedule rows belong to more than one paper.
     *
     * The plain JSON export writes one `(paperId, questionId)` entry per row
     * and, beside it, a bare question-id alias that readers written before
     * format version 2 still understand. An id under two papers must not get
     * that alias: an older reader looks up the bare id only, so the alias
     * would apply one paper's schedule to both. Only rows the export actually
     * writes are considered — including flag-only rows for a hidden new card —
     * so an untouched row in another paper cannot suppress an alias that would
     * be unambiguous.
     */
    @Query(
        "SELECT questionId FROM card_state " +
            "WHERE reps > 0 OR dueAt > 0 OR suspended = 1 OR buriedUntil IS NOT NULL " +
            "GROUP BY questionId HAVING COUNT(DISTINCT paperId) > 1"
    )
    suspend fun ambiguousScheduleQuestionIds(): List<String>

    /**
     * The scheduling fields the signal calculation needs, without the rest of
     * the entity. The caller compares [contentHash] with the question's current
     * hash to invalidate a stale memory estimate.
     */
    @Query(
        "SELECT questionId, intervalDays, difficulty, stability, stabilityFast, reviewCount, " +
            "lapses, leech, dueAt, lastReviewedAt, contentHash, cardState " +
            "FROM card_state WHERE paperId = :paperId AND questionId IN (:ids)"
    )
    suspend fun getSignalsByPaper(paperId: String, ids: List<String>): List<CardSignalRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: CardStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<CardStateEntity>)

    /**
     * The FSRS-7 rebuild's only write. Compare-and-set on `lastReviewedAt`:
     * [lastReviewedAt] is the **last review in the replayed history**, so a
     * review that committed after those rows were read advanced the row's
     * timestamp and the predicate misses — the live review wins. Nothing but
     * the three memory numbers is touched: due dates, intervals and counters
     * keep the schedule the learner already sees.
     *
     * @return 1 when the row was rebuilt, 0 when a newer review owns it.
     */
    @Query(
        "UPDATE card_state SET stability = :stability, stabilityFast = :stabilityFast, " +
            "difficulty = :difficulty " +
            "WHERE paperId = :paperId AND questionId = :questionId " +
            "AND lastReviewedAt = :lastReviewedAt"
    )
    suspend fun rebuildMemoryIfUnchanged(
        paperId: String,
        questionId: String,
        lastReviewedAt: Long,
        stability: Double,
        stabilityFast: Double,
        difficulty: Double
    ): Int

    /**
     * Cards with memory but no fast trace get `Sf = S` once the log replay has
     * finished. This is the only place the fallback is written down, and it is
     * the same rule the scheduler applies at read time.
     *
     * @return how many rows were filled.
     */
    @Query(
        "UPDATE card_state SET stabilityFast = stability " +
            "WHERE stability > 0 AND stabilityFast = 0"
    )
    suspend fun fillMissingFastStability(): Int

    /**
     * The one-shot repair for rows written while [com.mcqapp.data.repository.StudyStore]
     * still dropped the fast trace on save. The authoritative value is the
     * latest review-log row's `stabilityFastAfter`; a card whose log carries no
     * fast trace at all (a genuine legacy/imported row) is left at zero, which
     * the scheduler still reads as "unknown".
     *
     * A concurrent review writes `stabilityFast > 0` in the same transaction
     * as its log row, so the `stabilityFast = 0` predicate either sees the
     * whole review or none of it — the repair cannot clobber it.
     *
     * @return how many rows were repaired.
     */
    @Query(
        "UPDATE card_state SET stabilityFast = (" +
            "SELECT rl.stabilityFastAfter FROM review_log rl " +
            "WHERE rl.paperId = card_state.paperId AND rl.questionId = card_state.questionId " +
            "AND rl.stabilityFastAfter IS NOT NULL AND rl.stabilityFastAfter > 0 " +
            "ORDER BY rl.reviewedAt DESC, rl.id DESC LIMIT 1) " +
            "WHERE stabilityFast = 0 AND stability > 0 AND EXISTS (" +
            "SELECT 1 FROM review_log rl " +
            "WHERE rl.paperId = card_state.paperId AND rl.questionId = card_state.questionId " +
            "AND rl.stabilityFastAfter IS NOT NULL AND rl.stabilityFastAfter > 0)"
    )
    suspend fun repairFastStabilityFromLog(): Int

    @Query("DELETE FROM card_state WHERE questionId = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    @Query("DELETE FROM card_state WHERE questionId IN (:questionIds)")
    suspend fun deleteByQuestions(questionIds: List<String>)

    /**
     * Question ids that already have a card in [paperId]. Used by a cross-paper
     * move to spot a collision: the destination card must win, the displaced
     * source row is dropped, and the collision is logged.
     */
    @Query(
        "SELECT questionId FROM card_state WHERE paperId = :paperId " +
            "AND questionId IN (:questionIds)"
    )
    suspend fun existingQuestionIdsInPaper(
        paperId: String,
        questionIds: Collection<String>
    ): List<String>

    /**
     * Re-keys every card of [questionIds] to [targetPaperId], copying the whole
     * memory state unchanged. A card already at the destination wins: `IGNORE`
     * keeps it rather than overwriting the one the learner last studied there.
     * The displaced source rows are removed separately by [deleteOtherPapers].
     */
    @Query(
        "INSERT OR IGNORE INTO card_state " +
            "(paperId, questionId, ease, intervalDays, dueAt, reps, lapses, leech, " +
            "lastReviewedAt, contentHash, difficulty, stability, stabilityFast, " +
            "cardState, reviewCount, suspended, buriedUntil) " +
            "SELECT :targetPaperId, questionId, ease, intervalDays, dueAt, reps, lapses, " +
            "leech, lastReviewedAt, contentHash, difficulty, stability, stabilityFast, " +
            "cardState, reviewCount, suspended, buriedUntil FROM card_state " +
            "WHERE questionId IN (:questionIds) AND paperId != :targetPaperId"
    )
    suspend fun rekeyToPaper(questionIds: Collection<String>, targetPaperId: String)

    /**
     * Drops the displaced rows of a cross-paper move, keeping the cards now at
     * [targetPaperId]. Runs after [rekeyToPaper] so a re-keyed row's source (and
     * any stale row in a third paper) is gone while the destination copy stays.
     */
    @Query(
        "DELETE FROM card_state WHERE questionId IN (:questionIds) " +
            "AND paperId != :targetPaperId"
    )
    suspend fun deleteOtherPapers(questionIds: Collection<String>, targetPaperId: String)

    /**
     * Drops every card whose question lives in one category, resolved as a
     * subquery: a category can hold a million questions, and the relation is a
     * join, so the ids are never listed. Must run before the category (and its
     * cascade) is deleted; the FK here points at the paper, not the question.
     */
    @Query(
        "DELETE FROM card_state WHERE questionId IN " +
            "(SELECT id FROM questions WHERE categoryId = :categoryId)"
    )
    suspend fun deleteAllForCategory(categoryId: String): Int

    /**
     * Drops every SM-2 card for a paper. The foreign key already cascades, but
     * deleting explicitly keeps the intent visible and does not depend on the
     * foreign-key pragma being enabled.
     */
    @Query("DELETE FROM card_state WHERE paperId = :paperId")
    suspend fun deleteByPaper(paperId: String)

    @Query("SELECT COUNT(*) FROM card_state WHERE paperId = :paperId")
    suspend fun countByPaper(paperId: String): Int

    /**
     * A paper's schedules counted by pool, without resolving a card state per
     * question. The predicates are [Study.pools]': a card is new while it has
     * no schedule, its schedule is still new (no reps, no due date), or its
     * stored hash no longer matches its question — an edited question is
     * scheduled from scratch, so counting it as due first would advertise a
     * card the pull then resets. A due leech is a leech and never also due,
     * the way [StudyEligibility] splits them. The join through questions drops
     * a schedule whose question is gone, so a deleted question stops counting.
     *
     * `paperId` is the index key here; the categories join only proves the
     * question still belongs to the paper. A paper with no rows yields one
     * all-zero row (the COALESCEs keep the sums from coming back null).
     *
     * Suspended and actively buried rows are left out of every bucket, but
     * [StudyPopulation.storedRows] still counts them: the caller's
     * `fresh = questions - storedRows + newish` then excludes them from the
     * new count too, without a second query or a drifting question count.
     */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash " +
            "  AND cs.cardState IN ('LEARNING','RELEARNING') AND cs.leech = 0 " +
            "  THEN 1 ELSE 0 END), 0) AS learning, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash " +
            "  AND cs.cardState NOT IN ('LEARNING','RELEARNING') AND cs.leech = 0 " +
            "  THEN 1 ELSE 0 END), 0) AS due, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash AND cs.leech = 1 " +
            "  THEN 1 ELSE 0 END), 0) AS leeches, " +
            "COALESCE(SUM(CASE WHEN ((cs.reps = 0 AND cs.dueAt = 0) " +
            "  OR cs.contentHash != q.contentHash) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  THEN 1 ELSE 0 END), 0) AS newish, " +
            "COUNT(*) AS storedRows " +
            "FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId"
    )
    suspend fun countsForPaper(paperId: String, now: Long): StudyPopulation

    /**
     * [countsForPaper] restricted to an explicit category selection: the same
     * five [StudyPopulation] fields, with the scope as one predicate inserted
     * on the `WHERE` line. Nothing else in the annotation changed. Chunks are
     * disjoint, so the caller sums the fields.
     */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash " +
            "  AND cs.cardState IN ('LEARNING','RELEARNING') AND cs.leech = 0 " +
            "  THEN 1 ELSE 0 END), 0) AS learning, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash " +
            "  AND cs.cardState NOT IN ('LEARNING','RELEARNING') AND cs.leech = 0 " +
            "  THEN 1 ELSE 0 END), 0) AS due, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash AND cs.leech = 1 " +
            "  THEN 1 ELSE 0 END), 0) AS leeches, " +
            "COALESCE(SUM(CASE WHEN ((cs.reps = 0 AND cs.dueAt = 0) " +
            "  OR cs.contentHash != q.contentHash) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  THEN 1 ELSE 0 END), 0) AS newish, " +
            "COUNT(*) AS storedRows " +
            "FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND q.categoryId IN (:categoryIds)"
    )
    suspend fun countsForCategories(
        paperId: String,
        categoryIds: List<String>,
        now: Long
    ): StudyPopulation

    /**
     * [countsForPaper] grouped by category: the same five expressions, with
     * `q.categoryId` as the first column and a `GROUP BY` for it. There is no
     * category-id list — the paper terms scope the read, so a paper is one
     * index key and there is no bind-limit question and no chunking. A
     * category with no schedule rows is **absent**, not zero; the caller
     * defaults it, the way [QuestionDao.getCategoryCountsFor] behaves.
     */
    @Query(
        "SELECT q.categoryId AS categoryId, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash " +
            "  AND cs.cardState IN ('LEARNING','RELEARNING') AND cs.leech = 0 " +
            "  THEN 1 ELSE 0 END), 0) AS learning, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash " +
            "  AND cs.cardState NOT IN ('LEARNING','RELEARNING') AND cs.leech = 0 " +
            "  THEN 1 ELSE 0 END), 0) AS due, " +
            "COALESCE(SUM(CASE WHEN cs.dueAt <= :now " +
            "  AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  AND cs.contentHash = q.contentHash AND cs.leech = 1 " +
            "  THEN 1 ELSE 0 END), 0) AS leeches, " +
            "COALESCE(SUM(CASE WHEN ((cs.reps = 0 AND cs.dueAt = 0) " +
            "  OR cs.contentHash != q.contentHash) " +
            "  AND cs.suspended = 0 " +
            "  AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "  THEN 1 ELSE 0 END), 0) AS newish, " +
            "COUNT(*) AS storedRows " +
            "FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "GROUP BY q.categoryId"
    )
    suspend fun categoryPopulations(paperId: String, now: Long): List<CategoryPopulation>

    /**
     * The paper's schedules whose stored hash no longer matches their
     * question, with the hash it should hold. Bounded by how many questions
     * were edited, which is why persisting the reset is affordable — it is the
     * *unseen* questions that must not be seeded, one row per question of the
     * paper.
     */
    @Query(
        "SELECT q.id AS id, q.contentHash AS contentHash FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND cs.contentHash != q.contentHash"
    )
    suspend fun staleForPaper(paperId: String): List<QuestionIdHash>

    /**
     * [staleForPaper] restricted to an explicit category selection: the scope
     * is one predicate inserted after the paper term on the `WHERE`, with no
     * `ORDER BY`/`LIMIT` to trap it.
     */
    @Query(
        "SELECT q.id AS id, q.contentHash AS contentHash FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND q.categoryId IN (:categoryIds) " +
            "AND cs.contentHash != q.contentHash"
    )
    suspend fun staleForCategories(
        paperId: String,
        categoryIds: List<String>
    ): List<QuestionIdHash>

    /**
     * The paper's schedules that are due now and still describe their
     * question's current text, in authored order — the learning and review
     * pools' source once a paper is too large to hold as a model. Rows whose
     * hash no longer matches are left out on purpose: they are new again, and
     * the new-question query serves them.
     */
    @Query(
        "SELECT cs.* FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND cs.dueAt <= :now AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "AND cs.suspended = 0 " +
            "AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "AND cs.contentHash = q.contentHash " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid"
    )
    suspend fun dueForPaper(paperId: String, now: Long): List<CardStateEntity>

    /**
     * [dueForPaper] restricted to an explicit category selection. The scope is
     * one predicate inserted on the `WHERE` line; the `ORDER BY` below it is
     * byte-identical to the paper-wide query.
     */
    @Query(
        "SELECT cs.* FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND q.categoryId IN (:categoryIds) " +
            "AND cs.dueAt <= :now AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "AND cs.suspended = 0 " +
            "AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "AND cs.contentHash = q.contentHash " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid"
    )
    suspend fun dueForCategories(
        paperId: String,
        categoryIds: List<String>,
        now: Long
    ): List<CardStateEntity>

    /**
     * The first due learning card in authored order — the head of `Study.pools`'
     * learning pool. `Study.pickNext` only ever reads the first learning card,
     * so the pull reads it with `LIMIT 1` rather than resolving every due
     * schedule; a paper with a large due backlog must not be materialised to
     * serve one card.
     */
    @Query(
        "SELECT cs.* FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND cs.dueAt <= :now AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "AND cs.suspended = 0 " +
            "AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "AND cs.contentHash = q.contentHash " +
            "AND cs.cardState IN ('LEARNING','RELEARNING') " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid LIMIT 1"
    )
    suspend fun firstDueLearningForPaper(paperId: String, now: Long): CardStateEntity?

    /**
     * [firstDueLearningForPaper] restricted to an explicit category selection.
     * The scope predicate sits on the `WHERE` line; the `LIMIT 1` therefore
     * limits the scoped rows, never part of the predicate's expression.
     */
    @Query(
        "SELECT cs.* FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND q.categoryId IN (:categoryIds) " +
            "AND cs.dueAt <= :now AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "AND cs.suspended = 0 " +
            "AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "AND cs.contentHash = q.contentHash " +
            "AND cs.cardState IN ('LEARNING','RELEARNING') " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid LIMIT 1"
    )
    suspend fun firstDueLearningForCategories(
        paperId: String,
        categoryIds: List<String>,
        now: Long
    ): CardStateEntity?

    /**
     * The paper's due review candidates, in authored order.
     *
     * SQL deliberately does **not** rank these: FSRS-7 retention is the
     * difficulty-modulated mixture of the fast and slow traces, so the FSRS-6
     * `elapsed / stability` ordering can pick a card that is not the
     * lowest-retention one. The caller ranks with `Study.bestReview`, the same
     * comparator as the pool. A due leech is an ordinary review here, exactly
     * as in `Study.pools`; the leech drill filters them separately.
     */
    @Query(
        "SELECT cs.* FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND cs.dueAt <= :now AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "AND cs.suspended = 0 " +
            "AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "AND cs.contentHash = q.contentHash " +
            "AND cs.cardState NOT IN ('LEARNING','RELEARNING') " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid"
    )
    suspend fun dueReviewsForPaper(paperId: String, now: Long): List<CardStateEntity>

    /**
     * [dueReviewsForPaper] restricted to an explicit category selection. The
     * caller concatenates the chunks and ranks the whole set, so a chunk
     * boundary cannot hide the true winner.
     */
    @Query(
        "SELECT cs.* FROM card_state cs " +
            "INNER JOIN questions q ON q.id = cs.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE cs.paperId = :paperId AND c.paperId = :paperId " +
            "AND q.categoryId IN (:categoryIds) " +
            "AND cs.dueAt <= :now AND NOT (cs.reps = 0 AND cs.dueAt = 0) " +
            "AND cs.suspended = 0 " +
            "AND (cs.buriedUntil IS NULL OR cs.buriedUntil <= :now) " +
            "AND cs.contentHash = q.contentHash " +
            "AND cs.cardState NOT IN ('LEARNING','RELEARNING') " +
            "ORDER BY c.sortOrder, c.title, q.sortOrder, q.rowid"
    )
    suspend fun dueReviewsForCategories(
        paperId: String,
        categoryIds: List<String>,
        now: Long
    ): List<CardStateEntity>
}

/**
 * The in-progress test session's answers, one row per question reached. See
 * [TestProgressEntity]: the session's header (seeds, scope, index, timers) stays
 * in the resume snapshot, while what was answered is written here a row at a
 * time so one answer costs one small upsert.
 */
@Dao
interface TestProgressDao {
    /**
     * Writes the questions that just changed — one row each, no read first.
     * The whole change set of one action is one or two rows, never the sitting.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rows: List<TestProgressEntity>)

    /** Every answer of a saved session, for the resume offer. */
    @Query("SELECT * FROM test_progress WHERE paperId = :paperId")
    suspend fun getForPaper(paperId: String): List<TestProgressEntity>

    @Query("DELETE FROM test_progress WHERE paperId = :paperId")
    suspend fun deleteForPaper(paperId: String)
}

@Dao
interface ReviewLogDao {
    /** Appends one graded review; a row is never updated once written. */
    @Insert
    suspend fun insert(log: ReviewLogEntity): Long

    /** Backup restore: rows carry their original ids. */
    @Insert
    suspend fun insertAll(logs: List<ReviewLogEntity>)

    @Query("SELECT * FROM review_log ORDER BY id ASC")
    suspend fun getAll(): List<ReviewLogEntity>

    /**
     * Every review row belonging to [questionIds], in append order. Used by
     * delete-undo snapshots so a restored card keeps its whole history, not a
     * rebuilt approximation of it. Callers chunk the id list.
     */
    @Query("SELECT * FROM review_log WHERE questionId IN (:questionIds) ORDER BY id ASC")
    suspend fun getByQuestions(questionIds: Collection<String>): List<ReviewLogEntity>

    /**
     * One keyset page of the whole log in append order, for the statistics
     * screen's streaming replay (`FsrsReplay.Stream`). Paging by `id` (the
     * autoincrement primary key, so also each card's chronological order) means
     * a million-row log is never held as entities: only the enriched rows that
     * survive the pass, plus one page, are live at a time.
     */
    @Query("SELECT * FROM review_log WHERE id > :afterId ORDER BY id LIMIT :limit")
    suspend fun pageAfterId(afterId: Long, limit: Int): List<ReviewLogEntity>

    /**
     * One keyset page of distinct cards in first-row order: each card's
     * **global** minimum `review_log` id, above [afterRowId]. The cursor is the
     * last returned [ReviewCardPageRow.firstRowId].
     *
     * `HAVING MIN(id) > :afterRowId` is load-bearing. Filtering rows with a
     * `WHERE id > :afterRowId` before the `GROUP BY` re-emits a card on every
     * later page that happens to own a row above the cursor — the optimizer
     * then trains on duplicate cards and the rebuild replays one twice. A
     * card's history must also arrive whole: replaying half of it writes a
     * wrong memory state.
     *
     * Both the FSRS-7 rebuild and the optimizer page cards by the composite
     * identity `(paperId, questionId)`.
     */
    @Query(
        "SELECT paperId, questionId, MIN(id) AS firstRowId FROM review_log " +
            "GROUP BY paperId, questionId HAVING MIN(id) > :afterRowId " +
            "ORDER BY firstRowId LIMIT :limit"
    )
    suspend fun pageCardKeysAfterRowId(
        afterRowId: Long,
        limit: Int
    ): List<ReviewCardPageRow>

    /**
     * Every row of [questionIds], each question's rows oldest first — the order
     * a per-card training history needs. The `(questionId, reviewedAt)` index
     * serves the ordering; `id` only breaks exact-timestamp ties.
     */
    @Query(
        "SELECT * FROM review_log WHERE questionId IN (:questionIds) " +
            "ORDER BY questionId ASC, reviewedAt ASC, id ASC"
    )
    suspend fun rowsForQuestions(questionIds: Collection<String>): List<ReviewLogEntity>

    /** One question's review history, oldest first. */
    @Query("SELECT * FROM review_log WHERE questionId = :questionId ORDER BY reviewedAt ASC, id ASC")
    suspend fun historyForQuestion(questionId: String): List<ReviewLogEntity>

    /**
     * One card's review history, scoped to the paper whose card was opened.
     * The same question can carry independent histories in two papers, so the
     * question-only read cannot back the statistics drill-down sheet.
     */
    @Query(
        "SELECT * FROM review_log WHERE paperId = :paperId AND questionId = :questionId " +
            "ORDER BY reviewedAt ASC, id ASC"
    )
    suspend fun historyForCard(paperId: String, questionId: String): List<ReviewLogEntity>

    /**
     * Guess evidence for a known set of questions. Only rows with a non-null
     * `wasGuess` count as observations; a pre-v19 row genuinely has no flag and
     * must not be treated as a non-guess.
     */
    @Query(
        "SELECT questionId, COUNT(CASE WHEN wasGuess = 1 THEN 1 END) AS guesses, " +
            "COUNT(wasGuess) AS flags FROM review_log " +
            "WHERE questionId IN (:ids) AND wasGuess IS NOT NULL " +
            "GROUP BY questionId"
    )
    suspend fun getGuessCountsByIds(ids: List<String>): List<GuessCountRow>

    /** How many reviews a paper has logged. */
    @Query("SELECT COUNT(*) FROM review_log WHERE paperId = :paperId")
    suspend fun countByPaper(paperId: String): Int

    /**
     * How many reviews exist across every paper, observed: the optimizer's
     * unlock gauge, so the settings button lights up as history accumulates
     * without the screen polling.
     */
    @Query("SELECT COUNT(*) FROM review_log")
    fun observeCount(): Flow<Int>

    /** The one-shot form of [observeCount]: the backup manifest's review count. */
    @Query("SELECT COUNT(*) FROM review_log")
    suspend fun countAll(): Int

    /** How many distinct cards (paper, question) the log describes. */
    @Query("SELECT COUNT(*) FROM (SELECT 1 FROM review_log GROUP BY paperId, questionId)")
    suspend fun countCards(): Int

    /**
     * Reviews of one card since [since] — the study day's exposure count for
     * that card, which bounds the relearn delay (`FsrsScheduler`
     * `MAX_EXPOSURES_PER_STUDY_DAY`). Read from the log rather than a counter
     * column so it needs no schema of its own and survives a process kill.
     * `(paperId, questionId, reviewedAt)` is indexed for it.
     */
    @Query(
        "SELECT COUNT(*) FROM review_log WHERE paperId = :paperId " +
            "AND questionId = :questionId AND reviewedAt >= :since"
    )
    suspend fun countForCardSince(paperId: String, questionId: String, since: Long): Int

    /**
     * Removes one question's logged reviews. The log is immutable per review,
     * but it is not a graveyard: deleting a question or bulk-deleting drops its
     * schedule and its history in the same transaction, so the log never
     * outlives a card that is gone. A cross-paper move is different — see
     * [rekeyToPaper] — it keeps the history and only changes the owning paper,
     * unless a destination card collides: that card and its own history win and
     * the source's history is dropped (see [deleteOtherPapers]).
     */
    @Query("DELETE FROM review_log WHERE questionId = :questionId")
    suspend fun deleteByQuestion(questionId: String)

    /** The bulk form of [deleteByQuestion]; the caller keeps ids chunked. */
    @Query("DELETE FROM review_log WHERE questionId IN (:questionIds)")
    suspend fun deleteByQuestions(questionIds: Collection<String>): Int

    /**
     * Re-keys the owning paper of [questionIds]' history to [targetPaperId].
     * The one deliberate exception to the log's immutability: only `paperId`
     * changes on a cross-paper move, never a review's content — rating,
     * timestamp and memory traces are carried over verbatim. The destination
     * paper then honestly reports reviews that happened while the question
     * lived in another paper.
     *
     * @return how many rows were re-keyed.
     */
    @Query(
        "UPDATE review_log SET paperId = :targetPaperId " +
            "WHERE questionId IN (:questionIds) AND paperId != :targetPaperId"
    )
    suspend fun rekeyToPaper(questionIds: Collection<String>, targetPaperId: String): Int

    /**
     * Drops the source-paper history of questions whose card collided on a
     * cross-paper move. The destination already has its own card and history;
     * grafting the source's reviews onto it would fabricate a merged memory, so
     * those rows are deleted instead of re-keyed ([rekeyToPaper] covers the ids
     * without a collision). The destination's own rows are untouched.
     *
     * @return how many rows were deleted.
     */
    @Query(
        "DELETE FROM review_log WHERE questionId IN (:questionIds) " +
            "AND paperId != :targetPaperId"
    )
    suspend fun deleteOtherPapers(questionIds: Collection<String>, targetPaperId: String): Int

    /**
     * Drops the history of every question in one category, resolved as a
     * subquery so the ids are never listed. Must run before the category (and
     * its cascade) is deleted; the FK here points at the paper, not the
     * question, so the question cascade cannot reach the log.
     */    @Query("DELETE FROM review_log WHERE questionId IN " +
            "(SELECT id FROM questions WHERE categoryId = :categoryId)"
    )
    suspend fun deleteAllForCategory(categoryId: String): Int
}

/**
 * The cut points' audit trail (v28). Written by
 * [com.mcqapp.data.repository.GradingRulesStore], read by the calibration
 * report so an epoch can start where the cuts last moved.
 */
@Dao
interface GradingRulesDao {
    @Insert
    suspend fun insertVersion(version: GradingVersionEntity): Long

    /** Backup restore: rows carry their original ids. */
    @Insert
    suspend fun insertVersions(versions: List<GradingVersionEntity>)

    @Query("SELECT * FROM grading_versions ORDER BY id ASC")
    suspend fun allVersions(): List<GradingVersionEntity>

    @Query("SELECT * FROM grading_versions WHERE id = :id")
    suspend fun version(id: Long): GradingVersionEntity?

    @Query("SELECT MAX(id) FROM grading_versions")
    suspend fun maxVersionId(): Long?
}

/** One row per study sitting; written at the end of the sitting. */
@Dao
interface StudySessionDao {
    @Insert
    suspend fun insert(session: StudySessionEntity): Long

    /** Backup restore: rows carry their original ids. */
    @Insert
    suspend fun insertAll(sessions: List<StudySessionEntity>)

    @Query("SELECT * FROM study_sessions ORDER BY id ASC")
    suspend fun getAll(): List<StudySessionEntity>
}

@Dao
interface BookmarkDao {
    @Query("SELECT questionId FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<String>>

    @Query("SELECT questionId FROM bookmarks ORDER BY createdAt DESC")
    suspend fun getAll(): List<String>

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun countAll(): Int

    /**
     * One keyset page of bookmark ids, in primary-key order. The export used to
     * read the whole table into a list and then encode that list into a single
     * JSON String — two whole-bank allocations for a payload whose order does
     * not matter (re-import restores a set). Keyset order keeps one page live.
     */
    @Query("SELECT questionId FROM bookmarks WHERE questionId > :afterId ORDER BY questionId LIMIT :limit")
    suspend fun pageIdsAfter(afterId: String, limit: Int): List<String>

    /**
     * How many bookmarks there are, re-read only when the table changes. The
     * bookmarks screen wants the *number* (and a signal that the set changed),
     * never the ids: reading those back to count them would materialise a
     * million strings on every bookmark.
     */
    @Query("SELECT COUNT(*) FROM bookmarks")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(bookmark: BookmarkEntity)

    /** Bulk restore of snapshotted bookmarks (undo of a bulk removal). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addAll(rows: List<BookmarkEntity>)

    /** Bookmark rows for a set of questions, for delete-undo snapshots. */
    @Query("SELECT * FROM bookmarks WHERE questionId IN (:questionIds)")
    suspend fun getForQuestions(questionIds: Collection<String>): List<BookmarkEntity>

    @Query("DELETE FROM bookmarks WHERE questionId = :questionId")
    suspend fun remove(questionId: String)

    @Query("DELETE FROM bookmarks WHERE questionId IN (:questionIds)")
    suspend fun removeAll(questionIds: Collection<String>)

    /** How many of [questionIds] are bookmarked, for the delete confirmation. */
    @Query("SELECT COUNT(*) FROM bookmarks WHERE questionId IN (:questionIds)")
    suspend fun countForQuestions(questionIds: Collection<String>): Int

    /**
     * The bookmarks whose question belongs to [paperId]. Deleting a paper used
     * to read every question id of the paper and chunk them through
     * `removeAllChunked`; the relation is a join away, so a million-question
     * paper never materialises its ids. Must run before the paper's cascade,
     * while its questions still exist.
     */
    @Query(
        "DELETE FROM bookmarks WHERE questionId IN (" +
            "SELECT questions.id FROM questions INNER JOIN categories " +
            "ON questions.categoryId = categories.id WHERE categories.paperId = :paperId)"
    )
    suspend fun removeAllByPaper(paperId: String)

    /** The count form of [removeAllByPaper], for the delete confirmation. */
    @Query(
        "SELECT COUNT(*) FROM bookmarks WHERE questionId IN (" +
            "SELECT questions.id FROM questions INNER JOIN categories " +
            "ON questions.categoryId = categories.id WHERE categories.paperId = :paperId)"
    )
    suspend fun countByPaper(paperId: String): Int

    /**
     * The same one level down: the bookmarks whose question sits in
     * [categoryId]. Deleting a category cascades only its own questions, so the
     * paper-wide form cannot serve it.
     */
    @Query(
        "DELETE FROM bookmarks WHERE questionId IN (" +
            "SELECT id FROM questions WHERE categoryId = :categoryId)"
    )
    suspend fun removeAllByCategory(categoryId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE questionId = :questionId)")
    suspend fun isBookmarked(questionId: String): Boolean
}

/** One distinct tag with how many questions in the request's scope carry it. */
data class TagCount(
    val tag: String,
    val tagFolded: String,
    val count: Int
)

/**
 * One paper's share of an all-papers tag census, with its display title.
 *
 * [count] is all tagged questions (flashcards included, like the census).
 * [mcqCount] is the subset with options — Test samples those only, so a row
 * with `mcqCount == 0` cannot start a test.
 */
data class TagPaperCount(
    val paperId: String,
    val paperTitle: String,
    val count: Int,
    val mcqCount: Int
)

/**
 * Reads over the exact-tag index (`question_tags`, phase 3).
 *
 * Scope is the ticked categories (or the whole paper when [scopeAll] is
 * set), never an expanded id list: the index has no paper or category column
 * of its own, so every read joins through `questions` and `categories`.
 * Equality on `tagFolded` is the whole point — a tag `java` never matches
 * `javascript`.
 */
@Dao
interface QuestionTagDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(rows: List<QuestionTagEntity>)

    @Query("DELETE FROM question_tags WHERE questionId IN (:questionIds)")
    suspend fun deleteByQuestions(questionIds: Collection<String>): Int

    /**
     * The exact tags of [questionIds], straight from the index — the retention
     * tag slice reads only the reviewed set (plan §6.2), never a LIKE scan.
     */
    @Query("SELECT questionId, tag FROM question_tags WHERE questionId IN (:questionIds)")
    suspend fun tagsForQuestions(questionIds: List<String>): List<QuestionTagNameRow>

    /**
     * The distinct tags of the scope, most used first. `MIN(tag)` keeps a
     * deterministic spelling when questions disagree only on case.
     *
     * Test path: a flashcard is study-only, so its tags do not make a Tag test
     * offer a pool the selector cannot serve.
     */
    @Query(
        "SELECT MIN(qt.tag) AS tag, qt.tagFolded AS tagFolded, COUNT(*) AS count " +
            "FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds)) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id) " +
            "GROUP BY qt.tagFolded ORDER BY count DESC, tagFolded"
    )
    suspend fun tagCounts(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): List<TagCount>

    /**
     * The distinct tags of the scope, flashcards **included** — the Study tag
     * picker's counts. Study serves zero-option cards, so a tag count that
     * drops them disagrees with [studyQuestionIdsForTag] and hides the only
     * pool the tag can produce. Test keeps [tagCounts], which excludes cards.
     */
    @Query(
        "SELECT MIN(qt.tag) AS tag, qt.tagFolded AS tagFolded, COUNT(*) AS count " +
            "FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds)) " +
            "GROUP BY qt.tagFolded ORDER BY count DESC, tagFolded"
    )
    suspend fun studyTagCounts(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): List<TagCount>

    /** The ids of the scope's multiple-choice questions carrying exactly [tagFolded]. */
    @Query(
        "SELECT q.id FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE qt.tagFolded = :tagFolded AND c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds)) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id) " +
            "ORDER BY q.sortOrder, q.rowid"
    )
    suspend fun questionIdsForTag(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>,
        tagFolded: String
    ): List<String>

    /**
     * The scope's question ids carrying exactly [tagFolded], flashcards
     * **included** — the Study tag scope's pool. The [questionIdsForTag]
     * `EXISTS(options)` filter is Test-only: a flashcard is study-only and is
     * the main card here, so dropping it would make a Study tag scope unable
     * to serve the questions its own picker counted.
     */
    @Query(
        "SELECT q.id FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE qt.tagFolded = :tagFolded AND c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds)) " +
            "ORDER BY q.sortOrder, q.rowid"
    )
    suspend fun studyQuestionIdsForTag(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>,
        tagFolded: String
    ): List<String>

    /**
     * The scope's bookmarked questions, most recently bookmarked first — the
     * Bookmarked test's pool (phase 3). A bookmarked flashcard is study-only
     * and is left out, so the pool is one a test can run.
     */
    @Query(
        "SELECT q.id FROM bookmarks b " +
            "INNER JOIN questions q ON q.id = b.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds)) " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id) " +
            "ORDER BY b.createdAt DESC, q.rowid"
    )
    suspend fun bookmarkedIdsInScope(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): List<String>

    /**
     * Card-inclusive twin of [bookmarkedIdsInScope] — the Study bookmarks
     * scope's pool. The `EXISTS(options)` filter above is Test-only: a bookmarked
     * flashcard is a normal study card, and dropping it would make "save to
     * study later" silently fail for exactly the cards most likely to be saved.
     * The Bookmarked practice test keeps using the filtered query.
     */
    @Query(
        "SELECT q.id FROM bookmarks b " +
            "INNER JOIN questions q ON q.id = b.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds)) " +
            "ORDER BY b.createdAt DESC, q.rowid"
    )
    suspend fun studyBookmarkedIdsInScope(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): List<String>

    /**
     * How many bookmarks the scope still resolves to, flashcards **included** —
     * the raw size of the Bookmarked pool before [bookmarkedIdsInScope] drops
     * the study-only ones. Copy only: the setup sheet uses it to tell an empty
     * pool from one whose bookmarks are all flashcards, both of which test
     * zero questions.
     */
    @Query(
        "SELECT COUNT(*) FROM bookmarks b " +
            "INNER JOIN questions q ON q.id = b.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds))"
    )
    suspend fun bookmarkedCountInScope(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): Int

    /**
     * The Study bookmarks scope's raw count, flashcards included. Same predicate
     * as [studyBookmarkedIdsInScope], so the chip's number and the pool always
     * describe the same set. Copy only.
     */
    @Query(
        "SELECT COUNT(*) FROM bookmarks b " +
            "INNER JOIN questions q ON q.id = b.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds))"
    )
    suspend fun studyBookmarkedCountInScope(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): Int

    /**
     * How many questions carry exactly [tagFolded], flashcards **included** —
     * the raw size of the Tag pool before [questionIdsForTag] drops the
     * study-only ones. Copy only, like [bookmarkedCountInScope].
     */
    @Query(
        "SELECT COUNT(*) FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE qt.tagFolded = :tagFolded AND c.paperId = :paperId " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds))"
    )
    suspend fun questionCountForTag(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>,
        tagFolded: String
    ): Int

    /**
     * The all-papers tag census: every distinct folded tag with its display
     * spelling and how many questions carry it anywhere in the library.
     *
     * `question_tags` has one row per `(questionId, tagFolded)` (its primary
     * key), so a plain [COUNT] would already give one per question; `DISTINCT`
     * is kept only so that promise survives a future index change that allowed
     * more than one spelling per identity. Flashcards are tagged questions and
     * count here, but this is **not** a card count a Study sitting will serve:
     * Study hides suspended and buried cards, while Test excludes flashcards.
     * `MIN(tag)` keeps one deterministic authored spelling across papers.
     */
    @Query(
        "SELECT MIN(qt.tag) AS tag, qt.tagFolded AS tagFolded, " +
            "COUNT(DISTINCT qt.questionId) AS count " +
            "FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "GROUP BY qt.tagFolded ORDER BY count DESC, tagFolded"
    )
    suspend fun allPapersTagCensus(): List<TagCount>

    /**
     * One folded tag's per-paper breakdown. The paper row is the selector for
     * the Tags screen's actions: every Study/Test/Browse route needs one paper
     * id, and this is where the learner chooses it instead of the app guessing.
     *
     * `COUNT(DISTINCT qt.questionId)` for the same reason as [allPapersTagCensus];
     * grouping by `c.paperId` sums back to that census total because each
     * question belongs to exactly one category and therefore one paper.
     * `mcqCount` applies Test's option filter to the same questions; it is a
     * separate number because the sheet disables Test when it is zero.
     */
    @Query(
        "SELECT c.paperId AS paperId, MIN(p.title) AS paperTitle, " +
            "COUNT(DISTINCT qt.questionId) AS count, " +
            "COUNT(DISTINCT CASE WHEN EXISTS(" +
            "SELECT 1 FROM options o WHERE o.questionId = qt.questionId" +
            ") THEN qt.questionId END) AS mcqCount " +
            "FROM question_tags qt " +
            "INNER JOIN questions q ON q.id = qt.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "INNER JOIN papers p ON p.id = c.paperId " +
            "WHERE qt.tagFolded = :tagFolded " +
            "GROUP BY c.paperId ORDER BY count DESC, c.paperId"
    )
    suspend fun tagBreakdownByPaper(tagFolded: String): List<TagPaperCount>

    /**
     * Every timed sample of the scope, one row per graded answer, for the
     * Slowest test's median dwell (phase 3). The median itself is computed
     * in Kotlin; the query only projects the samples.
     */
    @Query(
        "SELECT q.id AS questionId, qr.dwellSeconds AS dwellSeconds " +
            "FROM question_results qr " +
            "INNER JOIN questions q ON q.id = qr.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId AND qr.dwellSeconds > 0 " +
            "AND (:scopeAll = 1 OR q.categoryId IN (:categoryIds))"
    )
    suspend fun dwellSamplesInScope(
        paperId: String,
        scopeAll: Int,
        categoryIds: List<String>
    ): List<DwellSample>
}

/** One timed answer's dwell, for a median computation. */
data class DwellSample(val questionId: String, val dwellSeconds: Long)

@Dao
interface AttemptDao {
    @Insert
    suspend fun insertAttempt(attempt: AttemptEntity): Long

    @Insert
    suspend fun insertResults(results: List<QuestionResultEntity>)

    /**
     * Folds the streamed tallies into the header row after every batch is
     * written, so a multi-batch attempt reports the same counts as the
     * single-batch save.
     */
    @Query(
        "UPDATE attempts SET correctCount = :correct, wrongCount = :wrong, " +
            "skippedCount = :skipped, score = :score, maxScore = :maxScore WHERE id = :id"
    )
    suspend fun updateTally(
        id: Long,
        correct: Int,
        wrong: Int,
        skipped: Int,
        score: Double,
        maxScore: Double
    )

    @Query("SELECT * FROM attempts ORDER BY finishedAt DESC")
    fun observeAll(): Flow<List<AttemptEntity>>

    /** Attempts of one paper only, instead of filtering the whole table in Kotlin. */
    @Query("SELECT * FROM attempts WHERE paperId = :paperId ORDER BY finishedAt ASC")
    suspend fun getByPaper(paperId: String): List<AttemptEntity>

    /** Wall-clock finish of the paper's latest attempt, or null when it has none. */
    @Query("SELECT MAX(finishedAt) FROM attempts WHERE paperId = :paperId")
    suspend fun getLatestFinishedAt(paperId: String): Long?

    @Query("SELECT * FROM attempts WHERE id = :id")
    suspend fun getById(id: Long): AttemptEntity?

    /**
     * Stored test appearances per question in [paperId] (plan §10): how many
     * result rows included it across every stored attempt, answered or
     * skipped. Coverage's exposure mode prefers the least-tested questions; a
     * question no stored test included is absent and reads as zero exposure.
     */
    @Query(
        "SELECT r.questionId AS questionId, COUNT(*) AS count " +
            "FROM question_results r " +
            "INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE a.paperId = :paperId GROUP BY r.questionId"
    )
    suspend fun getExposureByPaper(paperId: String): List<QuestionExposureRow>

    /**
     * Each question's most recent graded result across every attempt, by
     * `attempts.finishedAt DESC, question_results.id DESC` (section 12.3).
     * Result ids alone are not recency: a merge import can write an older
     * attempt later with a larger id. Rows with no selection or no answer key
     * carry no evidence, so they are filtered in SQL — the mistake badges used
     * to pull every attempt and every result row (full option JSON included)
     * into memory instead of this single aggregate.
     */
    @Query(
        "SELECT r.questionId AS questionId, attempts.paperId AS paperId, " +
            "r.isCorrect AS isCorrect, attempts.finishedAt AS finishedAt, " +
            "r.id AS rowId " +
            "FROM question_results r " +
            "INNER JOIN attempts ON r.attemptId = attempts.id " +
            "WHERE r.selectedOptionIds != '' AND r.correctOptionIds != '' " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId " +
            "AND r2.selectedOptionIds != '' AND r2.correctOptionIds != '' " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1) " +
            "ORDER BY attempts.finishedAt DESC, r.id DESC"
    )
    suspend fun getLatestStandings(): List<LatestStanding>

    /**
     * Mistake counts per paper, counted in SQL. Same rule as
     * [getLatestStandings]: a question's most recent graded, answered row
     * decides, and only a wrong one is a mistake. The library badge used to
     * materialise every standing — one object per question ever graded, in
     * every paper — purely to group and size them in Kotlin. This returns at
     * most one row per paper (the bank has ~1000), on the hot path that
     * recomputes the badges after every finished test.
     *
     * A flashcard is study-only: a question converted from multiple choice
     * keeps its old result rows, but it is not a test pool, so it is not
     * counted. The setup sheet's whole-paper Mistakes pool reads this count.
     */
    @Query(
        "SELECT attempts.paperId AS paperId, COUNT(*) AS count " +
            "FROM question_results r " +
            "INNER JOIN attempts ON r.attemptId = attempts.id " +
            "WHERE r.isCorrect = 0 " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = r.questionId) " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId " +
            "AND r2.selectedOptionIds != '' AND r2.correctOptionIds != '' " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1) " +
            "GROUP BY attempts.paperId"
    )
    suspend fun countMistakesByPaper(): List<PaperMistakeCount>

    /**
     * One paper's ever-missed question ids, most recently missed first — the
     * same standing rule, scoped to the paper in SQL instead of filtering the
     * whole bank's standings in memory. Bounded by how much of this paper was
     * actually missed.
     *
     * A question converted to a flashcard keeps its old result rows, so the
     * option predicate is what keeps it out of the Mistakes order; study and
     * the mistake badge read other paths.
     */
    @Query(
        "SELECT r.questionId AS questionId FROM question_results r " +
            "INNER JOIN attempts ON r.attemptId = attempts.id " +
            "WHERE attempts.paperId = :paperId AND r.isCorrect = 0 " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = r.questionId) " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId " +
            "AND r2.selectedOptionIds != '' AND r2.correctOptionIds != '' " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1) " +
            "ORDER BY attempts.finishedAt DESC, r.id DESC"
    )
    suspend fun getMistakenQuestionIdsForPaper(paperId: String): List<String>

    /**
     * The same mistakes, restricted to [scopeIds] by the question's category,
     * with the recency keys needed to merge chunked scopes back into one
     * global order. The filter has to run in SQL: a session order holds
     * question ids only, so intersecting it with category ids in Kotlin would
     * drop every mistake. [ChunkedQueries] calls this per bind-safe chunk and
     * sorts the concatenation by `finishedAt DESC, rowId DESC`.
     *
     * Flashcards are excluded on the same option predicate as the paper-wide
     * read: a converted question's old wrong results must not serve it as a
     * mistake.
     */
    @Query(
        "SELECT r.questionId AS questionId, attempts.finishedAt AS finishedAt, " +
            "r.id AS rowId FROM question_results r " +
            "INNER JOIN attempts ON r.attemptId = attempts.id " +
            "INNER JOIN questions q ON q.id = r.questionId " +
            "WHERE attempts.paperId = :paperId AND q.categoryId IN (:scopeIds) " +
            "AND r.isCorrect = 0 " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id) " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId " +
            "AND r2.selectedOptionIds != '' AND r2.correctOptionIds != '' " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1) " +
            "ORDER BY attempts.finishedAt DESC, r.id DESC"
    )
    suspend fun getMistakeOrderRowsInScope(
        paperId: String,
        scopeIds: List<String>
    ): List<MistakeOrderRow>

    /**
     * Counts the mistakes inside a scoped selection. Uses the same standing
     * rule (latest graded, answered row per question) but restricts to the
     * given category ids. [ChunkedQueries] sums it over bind-safe chunks.
     * Flashcards are excluded like the paper-wide count.
     */
    @Query(
        "SELECT COUNT(DISTINCT r.questionId) FROM question_results r " +
            "INNER JOIN attempts ON r.attemptId = attempts.id " +
            "INNER JOIN questions q ON q.id = r.questionId " +
            "WHERE attempts.paperId = :paperId AND q.categoryId IN (:scopeIds) " +
            "AND r.isCorrect = 0 " +
            "AND EXISTS (SELECT 1 FROM options o WHERE o.questionId = q.id) " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId " +
            "AND r2.selectedOptionIds != '' AND r2.correctOptionIds != '' " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1)"
    )
    suspend fun countMistakesInScope(paperId: String, scopeIds: List<String>): Int

    @Query("SELECT * FROM question_results WHERE attemptId = :attemptId ORDER BY rowid")
    suspend fun getResults(attemptId: Long): List<QuestionResultEntity>

    /** One paged window of an attempt, ordered by insertion (`rowid`). */
    @Query(
        "SELECT * FROM question_results WHERE attemptId = :attemptId " +
            "AND id > :afterId ORDER BY rowid LIMIT :limit"
    )
    suspend fun getResultsAfter(
        attemptId: Long,
        afterId: Long,
        limit: Int
    ): List<QuestionResultEntity>

    @Query("SELECT * FROM question_results WHERE id IN (:ids)")
    suspend fun getResultsByIds(ids: List<Long>): List<QuestionResultEntity>

    /**
     * Filter-window scan: only the columns a chip filter needs, so paging a
     * rare filter never decodes every heavy element/option JSON in the attempt.
     */
    @Query(
        "SELECT id, questionId, isCorrect, correctOptionIds, selectedOptionIds, dwellSeconds " +
            "FROM question_results WHERE attemptId = :attemptId " +
            "AND id > :afterId ORDER BY rowid LIMIT :limit"
    )
    suspend fun scanResults(
        attemptId: Long,
        afterId: Long,
        limit: Int
    ): List<ResultScan>

    @Query(
        "SELECT COUNT(*) AS total, " +
            "COALESCE(SUM(CASE WHEN correctOptionIds = '' THEN 1 ELSE 0 END), 0) AS ungraded, " +
            "COALESCE(SUM(dwellSeconds), 0) AS totalDwell, " +
            "COALESCE(SUM(CASE WHEN dwellSeconds > 0 THEN 1 ELSE 0 END), 0) AS dwellCount " +
            "FROM question_results WHERE attemptId = :attemptId"
    )
    suspend fun getResultAggregates(attemptId: Long): ResultAggregates

    @Query(
        "SELECT categoryTitle AS title, " +
            "COALESCE(SUM(CASE WHEN correctOptionIds != '' AND isCorrect THEN 1 ELSE 0 END), 0) AS correct, " +
            "COALESCE(SUM(CASE WHEN correctOptionIds != '' THEN 1 ELSE 0 END), 0) AS graded " +
            "FROM question_results WHERE attemptId = :attemptId " +
            "GROUP BY categoryTitle ORDER BY categoryTitle"
    )
    suspend fun getResultCategoryBreakdown(attemptId: Long): List<CategoryBreakdownRow>

    /**
     * The Exam tab's category aggregate over a set of comparable attempts.
     * Grouping by the stored `categoryTitle` keeps every row as-of-attempt; the
     * `questions` join only resolves a current category for the Study link and
     * counts the rows whose question no longer exists. It is aggregate-only, so
     * the page never materialises every result row.
     */
    @Query(
        "SELECT r.categoryTitle AS title, COUNT(*) AS asked, " +
            "COALESCE(SUM(CASE WHEN r.correctOptionIds != '' " +
            "AND r.selectedOptionIds != '' AND r.isCorrect THEN 1 ELSE 0 END), 0) AS correct, " +
            "MIN(q.categoryId) AS currentCategoryId, " +
            "COALESCE(SUM(CASE WHEN q.id IS NULL THEN 1 ELSE 0 END), 0) AS unresolved " +
            "FROM question_results r LEFT JOIN questions q ON q.id = r.questionId " +
            "WHERE r.attemptId IN (:attemptIds) " +
            "GROUP BY r.categoryTitle ORDER BY r.categoryTitle"
    )
    suspend fun getExamCategoryTotals(attemptIds: List<Long>): List<ExamCategoryTotalRow>

    /** The Exam tab's measured dwell over a set of comparable attempts. */
    @Query(
        "SELECT COALESCE(SUM(dwellSeconds), 0) AS totalSeconds, " +
            "COALESCE(SUM(CASE WHEN dwellSeconds > 0 THEN 1 ELSE 0 END), 0) AS timedRows " +
            "FROM question_results WHERE attemptId IN (:attemptIds)"
    )
    suspend fun getExamDwellTotals(attemptIds: List<Long>): ExamDwellRow

    /**
     * The report's per-question evidence (section 11.14), without the heavy
     * element/option JSON: correctness, dwell, the stored as-of-attempt
     * category title and the question's current category for a Study link.
     * A deleted question still yields its row, with a null current id.
     *
     * A question moved to another PAPER since the attempt is "unresolved" too:
     * its current category belongs to the new paper, so the category join is
     * scoped to the attempt's paper and a cross-paper move yields a null id.
     * That keeps the report from offering a Study link into a foreign paper.
     */
    @Query(
        "SELECT r.questionId AS questionId, r.categoryTitle AS categoryTitle, " +
            "c.id AS currentCategoryId, r.dwellSeconds AS dwellSeconds, " +
            "r.isCorrect AS isCorrect, r.correctOptionIds AS correctOptionIds, " +
            "r.selectedOptionIds AS selectedOptionIds, r.optionsJson AS optionsJson, " +
            "q.passageId AS passageId " +
            "FROM question_results r LEFT JOIN questions q ON q.id = r.questionId " +
            "LEFT JOIN categories c ON c.id = q.categoryId AND c.paperId = :paperId " +
            "WHERE r.attemptId = :attemptId ORDER BY r.rowid"
    )
    suspend fun getReportRows(attemptId: Long, paperId: String): List<ReportRowEntity>

    /**
     * Attempts under the same comparability key (section 11.5), newest first.
     * The key is all six fields; [exclusionMode] keeps a Fresh sample from
     * being compared with a strict attempt. The tuple comparison on
     * `(finishedAt, id)` makes "older than this one" deterministic when two
     * attempts share a finish time.
     */
    @Query(
        "SELECT * FROM attempts WHERE paperId = :paperId AND id != :excludeId " +
            "AND testType = :testType AND scopeKey = :scopeKey " +
            "AND requestedCount = :requestedCount " +
            "AND samplingVersion = :samplingVersion AND exclusionMode = :exclusionMode " +
            "AND (finishedAt < :beforeFinishedAt " +
            "OR (finishedAt = :beforeFinishedAt AND id < :excludeId)) " +
            "ORDER BY finishedAt DESC, id DESC LIMIT :limit"
    )
    suspend fun getComparableAttempts(
        paperId: String,
        excludeId: Long,
        testType: String,
        scopeKey: String,
        requestedCount: Int,
        samplingVersion: Int,
        exclusionMode: String,
        beforeFinishedAt: Long,
        limit: Int
    ): List<AttemptEntity>

    /**
     * The questions among [questionIds] that an earlier attempt already asked
     * (section 11.10). "Earlier" is the same `(finishedAt, id)` order the
     * comparable and standing queries use.
     */
    @Query(
        "SELECT DISTINCT r.questionId FROM question_results r " +
            "INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE r.questionId IN (:questionIds) " +
            "AND (a.finishedAt < :beforeFinishedAt " +
            "OR (a.finishedAt = :beforeFinishedAt AND a.id < :attemptId))"
    )
    suspend fun getTestedBeforeIds(
        questionIds: List<String>,
        beforeFinishedAt: Long,
        attemptId: Long
    ): List<String>

    /**
     * Each question's latest graded, answered standing before this attempt
     * (section 11.10). This is the `finishedAt DESC, id DESC` rule, written as
     * a correlated subquery because the app supports SQLite 3.18 (no window
     * functions).
     */
    @Query(
        "SELECT r.questionId AS questionId, r.isCorrect AS isCorrect " +
            "FROM question_results r WHERE r.questionId IN (:questionIds) " +
            "AND r.attemptId = (" +
            "SELECT r2.attemptId FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId " +
            "AND r2.correctOptionIds != '' AND r2.selectedOptionIds != '' " +
            "AND (a2.finishedAt < :beforeFinishedAt " +
            "OR (a2.finishedAt = :beforeFinishedAt AND a2.id < :attemptId)) " +
            "ORDER BY a2.finishedAt DESC, a2.id DESC LIMIT 1)"
    )
    suspend fun getPriorStandings(
        questionIds: List<String>,
        beforeFinishedAt: Long,
        attemptId: Long
    ): List<StandingRow>

    /** Distinct questions in a whole paper tested before this attempt. */
    @Query(
        "SELECT COUNT(DISTINCT r.questionId) FROM question_results r " +
            "INNER JOIN questions q ON q.id = r.questionId " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE c.paperId = :paperId " +
            "AND (a.finishedAt < :beforeFinishedAt " +
            "OR (a.finishedAt = :beforeFinishedAt AND a.id < :attemptId))"
    )
    suspend fun countTestedInPaperBefore(
        paperId: String,
        beforeFinishedAt: Long,
        attemptId: Long
    ): Int

    /** [countTestedInPaperBefore] over a category scope. */
    @Query(
        "SELECT COUNT(DISTINCT r.questionId) FROM question_results r " +
            "INNER JOIN questions q ON q.id = r.questionId " +
            "INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE q.categoryId IN (:categoryIds) " +
            "AND (a.finishedAt < :beforeFinishedAt " +
            "OR (a.finishedAt = :beforeFinishedAt AND a.id < :attemptId))"
    )
    suspend fun countTestedInCategoriesBefore(
        categoryIds: List<String>,
        beforeFinishedAt: Long,
        attemptId: Long
    ): Int

    /** Questions in a whole paper whose latest standing before this attempt was wrong. */
    @Query(
        "SELECT COUNT(*) FROM questions q " +
            "INNER JOIN categories c ON c.id = q.categoryId " +
            "WHERE c.paperId = :paperId AND (" +
            "SELECT r.isCorrect FROM question_results r " +
            "WHERE r.questionId = q.id AND r.attemptId = (" +
            "SELECT r2.attemptId FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = q.id " +
            "AND r2.correctOptionIds != '' AND r2.selectedOptionIds != '' " +
            "AND (a2.finishedAt < :beforeFinishedAt " +
            "OR (a2.finishedAt = :beforeFinishedAt AND a2.id < :attemptId)) " +
            "ORDER BY a2.finishedAt DESC, a2.id DESC LIMIT 1) LIMIT 1) = 0"
    )
    suspend fun countMistakesInPaperBefore(
        paperId: String,
        beforeFinishedAt: Long,
        attemptId: Long
    ): Int

    /** [countMistakesInPaperBefore] over a category scope. */
    @Query(
        "SELECT COUNT(*) FROM questions q " +
            "WHERE q.categoryId IN (:categoryIds) AND (" +
            "SELECT r.isCorrect FROM question_results r " +
            "WHERE r.questionId = q.id AND r.attemptId = (" +
            "SELECT r2.attemptId FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = q.id " +
            "AND r2.correctOptionIds != '' AND r2.selectedOptionIds != '' " +
            "AND (a2.finishedAt < :beforeFinishedAt " +
            "OR (a2.finishedAt = :beforeFinishedAt AND a2.id < :attemptId)) " +
            "ORDER BY a2.finishedAt DESC, a2.id DESC LIMIT 1) LIMIT 1) = 0"
    )
    suspend fun countMistakesInCategoriesBefore(
        categoryIds: List<String>,
        beforeFinishedAt: Long,
        attemptId: Long
    ): Int

    /**
     * The last [limit] representative attempts that can seed repeat avoidance
     * (section 9.8): same paper, measurement family, canonical scope and
     * requested length, and a shown count that is at least the minimum. The
     * exclusion rule itself is deliberately not part of this key — a fresh
     * sample should still avoid questions asked in a strict attempt — while
     * practice and short attempts never count.
     */
    @Query(
        "SELECT * FROM attempts WHERE paperId = :paperId " +
            "AND testType IN (:testTypes) AND scopeKey = :scopeKey " +
            "AND requestedCount = :requestedCount " +
            "AND samplingVersion >= :samplingVersion " +
            "AND totalQuestions >= :minShown " +
            "ORDER BY finishedAt DESC, id DESC LIMIT :limit"
    )
    suspend fun getRecentComparableAttempts(
        paperId: String,
        testTypes: List<String>,
        scopeKey: String,
        requestedCount: Int,
        samplingVersion: Int,
        minShown: Int,
        limit: Int
    ): List<AttemptEntity>

    /** The questions a set of attempts presented, including skips. */
    @Query("SELECT DISTINCT questionId FROM question_results WHERE attemptId IN (:attemptIds)")
    suspend fun getResultQuestionIdsForAttempts(attemptIds: List<Long>): List<String>

    @Query("SELECT * FROM question_results ORDER BY rowid")
    suspend fun getAllResults(): List<QuestionResultEntity>

    @Query("SELECT * FROM attempts ORDER BY finishedAt ASC")
    suspend fun getAllAttempts(): List<AttemptEntity>

    @Query("SELECT COUNT(*) FROM attempts")
    suspend fun countAll(): Int

    @Query("DELETE FROM attempts WHERE id = :id")
    suspend fun deleteById(id: Long)

    /**
     * Drops a paper's whole history. question_results cascade from attempts,
     * so one statement clears both.
     */
    @Query("DELETE FROM attempts WHERE paperId = :paperId")
    suspend fun deleteByPaper(paperId: String)

    @Query("SELECT COUNT(*) FROM attempts WHERE paperId = :paperId")
    suspend fun countByPaper(paperId: String): Int
}

@Dao
interface QuestionStatsDao {

    /**
     * Folds one batch of a question's result rows into its lifetime counters.
     * `INSERT OR REPLACE ... SELECT` carries the previous totals forward in a
     * single statement, so it does not need SQLite's 3.24 UPSERT (the app's
     * minSdk 26 ships 3.18).
     */
    @Query(
        "INSERT OR REPLACE INTO question_stats " +
            "(questionId, paperId, paperTitle, categoryTitle, text, " +
            "totalAttempts, gradedCount, correctCount, wrongCount, skipCount, " +
            "ungradedCount, repCorrect, repWrong, repSkip, " +
            "lastResultIsCorrect, lastFinishedAt) " +
            "SELECT :questionId, :paperId, :paperTitle, :categoryTitle, :text, " +
            "COALESCE((SELECT totalAttempts FROM question_stats WHERE questionId = :questionId), 0) + :total, " +
            "COALESCE((SELECT gradedCount FROM question_stats WHERE questionId = :questionId), 0) + :graded, " +
            "COALESCE((SELECT correctCount FROM question_stats WHERE questionId = :questionId), 0) + :correct, " +
            "COALESCE((SELECT wrongCount FROM question_stats WHERE questionId = :questionId), 0) + :wrong, " +
            "COALESCE((SELECT skipCount FROM question_stats WHERE questionId = :questionId), 0) + :skip, " +
            "COALESCE((SELECT ungradedCount FROM question_stats WHERE questionId = :questionId), 0) + :ungraded, " +
            "COALESCE((SELECT repCorrect FROM question_stats WHERE questionId = :questionId), 0) + :repCorrect, " +
            "COALESCE((SELECT repWrong FROM question_stats WHERE questionId = :questionId), 0) + :repWrong, " +
            "COALESCE((SELECT repSkip FROM question_stats WHERE questionId = :questionId), 0) + :repSkip, " +
            // The last-standing pair follows `finishedAt DESC, id DESC` (section
            // 12.3), taking the latest GRADED, ANSWERED result — never the just
            // written row when that row is a skip or ungraded. The caller passes
            // the standing of this attempt's latest graded+answered row, or null
            // when this attempt has none; `>=` lets an equal-timestamp graded row
            // win the tie (new rows carry larger ids). With no stored row yet,
            // the standing falls back to "false / this attempt's finishedAt",
            // matching recomputeFromSurvivingResults. `-1` means "no stored row".
            "CASE WHEN :lastGradedFinishedAt IS NOT NULL AND :lastGradedFinishedAt >= COALESCE(" +
            "(SELECT lastFinishedAt FROM question_stats WHERE questionId = :questionId), -1) " +
            "THEN :lastGradedIsCorrect ELSE COALESCE(" +
            "(SELECT lastResultIsCorrect FROM question_stats WHERE questionId = :questionId), 0) END, " +
            "CASE WHEN :lastGradedFinishedAt IS NOT NULL AND :lastGradedFinishedAt >= COALESCE(" +
            "(SELECT lastFinishedAt FROM question_stats WHERE questionId = :questionId), -1) " +
            "THEN :lastGradedFinishedAt ELSE COALESCE(" +
            "(SELECT lastFinishedAt FROM question_stats WHERE questionId = :questionId), :finishedAt) END"
    )
    suspend fun bumpQuestionStats(
        questionId: String,
        paperId: String,
        paperTitle: String,
        categoryTitle: String,
        text: String,
        total: Int,
        graded: Int,
        correct: Int,
        wrong: Int,
        skip: Int,
        ungraded: Int,
        repCorrect: Int,
        repWrong: Int,
        repSkip: Int,
        finishedAt: Long,
        /** Standing of this write's latest graded+answered row; null if none. */
        lastGradedIsCorrect: Boolean,
        lastGradedFinishedAt: Long?
    )

    /**
     * The lifetime counters for a known set of questions, both the all-attempt
     * set and the representative subset. Missing rows are absent; the caller
     * gives them the neutral prior.
     */
    @Query(
        "SELECT questionId, correctCount AS correct, wrongCount AS wrong, " +
            "skipCount AS skip, repCorrect AS repCorrect, repWrong AS repWrong, " +
            "repSkip AS repSkip FROM question_stats WHERE questionId IN (:ids)"
    )
    suspend fun getCountersByIds(ids: List<String>): List<QuestionCounterRow>

    /** One question's stored aggregate, including its display paper/category. */
    @Query("SELECT * FROM question_stats WHERE questionId = :questionId")
    suspend fun get(questionId: String): QuestionStatsEntity?

    /** Aggregates for a delete-undo snapshot; callers chunk the id list. */
    @Query("SELECT * FROM question_stats WHERE questionId IN (:questionIds)")
    suspend fun getByQuestions(questionIds: Collection<String>): List<QuestionStatsEntity>

    /** Restores snapshotted aggregates verbatim, including their display fields. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<QuestionStatsEntity>)

    /**
     * Re-points [questionIds]' lifetime aggregates at the destination paper and
     * category. Only the display fields move: on a cross-paper move the
     * destination paper now includes the reviews those counters summarise, so
     * [paperId], [paperTitle] and [categoryTitle] must describe its new home.
     */
    @Query(
        "UPDATE question_stats SET paperId = :paperId, paperTitle = :paperTitle, " +
            "categoryTitle = :categoryTitle WHERE questionId IN (:questionIds)"
    )
    suspend fun rekeyToPaper(
        questionIds: Collection<String>,
        paperId: String,
        paperTitle: String,
        categoryTitle: String
    ): Int

    /**
     * Lifetime totals for the Exam tab's counter-source line, scoped to one
     * paper or every paper. The caller picks the representative or the
     * all-attempt columns according to the family it is showing.
     */
    @Query(
        "SELECT COALESCE(SUM(correctCount), 0) AS correct, " +
            "COALESCE(SUM(wrongCount), 0) AS wrong, " +
            "COALESCE(SUM(skipCount), 0) AS skip, " +
            "COALESCE(SUM(repCorrect), 0) AS repCorrect, " +
            "COALESCE(SUM(repWrong), 0) AS repWrong, " +
            "COALESCE(SUM(repSkip), 0) AS repSkip " +
            "FROM question_stats WHERE (:paperId IS NULL OR paperId = :paperId)"
    )
    suspend fun getExamCounterTotals(paperId: String?): ExamCounterTotalsRow

    /**
     * Hardest first: highest wrong rate, then most graded attempts, then text.
     * Identical ordering to the legacy in-memory [com.mcqapp.domain.QuestionStats.hardest].
     */
    @Query(
        "SELECT questionId, text, totalAttempts AS attempts, correctCount AS correct, " +
            "wrongCount AS wrong, skipCount AS skipped, ungradedCount AS ungraded " +
            "FROM question_stats WHERE gradedCount > 0 " +
            "ORDER BY (wrongCount * 1.0 / gradedCount) DESC, gradedCount DESC, text ASC " +
            "LIMIT :limit"
    )
    suspend fun getHardestQuestions(limit: Int): List<QuestionStatRow>

    /**
     * Weakest (paper, category) first: lowest rate, then most graded, then
     * titles. Identical ordering to the legacy in-memory
     * [com.mcqapp.domain.Mastery.weakest].
     */
    @Query(
        "SELECT paperId, paperTitle, categoryTitle, " +
            "SUM(correctCount) AS correct, SUM(gradedCount) AS graded " +
            "FROM question_stats GROUP BY paperId, categoryTitle " +
            "HAVING SUM(gradedCount) > 0 " +
            "ORDER BY (SUM(correctCount) * 1.0 / SUM(gradedCount)) ASC, " +
            "SUM(gradedCount) DESC, paperTitle ASC, categoryTitle ASC " +
            "LIMIT :limit"
    )
    suspend fun getWeakestCategories(limit: Int): List<CategoryMasteryRow>

    /**
     * Drops one question's lifetime aggregate. `question_stats` has no foreign
     * key to questions (the PK is the question id alone), so this is what every
     * delete site that sweeps `card_state` and `review_log` must call too — the
     * orphan-sweep work stopped at those tables. Unswept, the aggregate row
     * outlives its question: History's "Hardest questions" keeps listing it and
     * every backup carries it.
     */
    @Query("DELETE FROM question_stats WHERE questionId = :questionId")
    suspend fun deleteByQuestion(questionId: String): Int

    /**
     * One [getWeakestCategories] bucket per (paper, category): a deleted
     * paper's buckets would otherwise keep counting forever, so the paper's
     * question aggregates go with the paper. Resolves the paper's questions
     * as a subquery and must run inside the deleting transaction, before the
     * paper (and its cascade) is gone.
     */
    @Query(
        "DELETE FROM question_stats WHERE questionId IN " +
            "(SELECT id FROM questions WHERE categoryId IN " +
            "(SELECT id FROM categories WHERE paperId = :paperId))"
    )
    suspend fun deleteAllForPaper(paperId: String): Int

    /**
     * Drops the aggregates of every question in one category, resolved as a
     * subquery so the ids are never listed. Must run before the category (and
     * its cascade) is deleted, for the same reason as
     * [CardStateDao.deleteAllForCategory]: the row keys on the question id
     * alone, so the question cascade cannot reach it.
     */
    @Query(
        "DELETE FROM question_stats WHERE questionId IN " +
            "(SELECT id FROM questions WHERE categoryId = :categoryId)"
    )
    suspend fun deleteAllForCategory(categoryId: String): Int

    /**
     * Rebuilds the affected `question_stats` rows from the results that
     * survive [attemptId], which is still present when this runs (section
     * 12.3). Every aggregate excludes [attemptId]'s own results, so the result
     * equals a recompute after the delete while the affected ids are still
     * discoverable from the attempt.
     *
     * Runs in the caller's transaction together with
     * [deleteInertForAttempt] and the attempt delete. The last-standing pair
     * comes from the latest graded, answered result by
     * `finishedAt DESC, id DESC`; a skip-only (or ungraded-only) question
     * falls back to the latest surviving result's `finishedAt` and
     * `lastResultIsCorrect = false`.
     */
    @Query(
        "INSERT OR REPLACE INTO question_stats " +
            "(questionId, paperId, paperTitle, categoryTitle, text, " +
            "totalAttempts, gradedCount, correctCount, wrongCount, skipCount, " +
            "ungradedCount, repCorrect, repWrong, repSkip, lastResultIsCorrect, " +
            "lastFinishedAt) " +
            "SELECT r.questionId, a.paperId, a.title, r.categoryTitle, r.text, " +
            "c.total, c.graded, c.correct, c.wrong, c.skip, c.ungraded, " +
            "COALESCE(rep.repCorrect, 0), COALESCE(rep.repWrong, 0), " +
            "COALESCE(rep.repSkip, 0), COALESCE(lastGraded.isCorrect, 0), " +
            "COALESCE(lastGraded.finishedAt, lastAny.finishedAt) " +
            "FROM question_results r " +
            "INNER JOIN attempts a ON a.id = r.attemptId " +
            "INNER JOIN (" +
            "SELECT questionId, COUNT(*) AS total, " +
            "SUM(CASE WHEN correctOptionIds != '' THEN 1 ELSE 0 END) AS graded, " +
            "SUM(CASE WHEN correctOptionIds != '' AND selectedOptionIds != '' " +
            "AND isCorrect THEN 1 ELSE 0 END) AS correct, " +
            "SUM(CASE WHEN correctOptionIds != '' AND selectedOptionIds != '' " +
            "AND isCorrect = 0 THEN 1 ELSE 0 END) AS wrong, " +
            "SUM(CASE WHEN correctOptionIds != '' AND selectedOptionIds = '' " +
            "THEN 1 ELSE 0 END) AS skip, " +
            "SUM(CASE WHEN correctOptionIds = '' THEN 1 ELSE 0 END) AS ungraded, " +
            "MAX(rowid) AS maxRow FROM question_results " +
            "WHERE attemptId != :attemptId AND questionId IN " +
            "(SELECT questionId FROM question_results WHERE attemptId = :attemptId) " +
            "GROUP BY questionId" +
            ") c ON c.questionId = r.questionId AND r.rowid = c.maxRow " +
            "LEFT JOIN (" +
            "SELECT r.questionId, " +
            "SUM(CASE WHEN r.correctOptionIds != '' AND r.selectedOptionIds != '' " +
            "AND r.isCorrect THEN 1 ELSE 0 END) AS repCorrect, " +
            "SUM(CASE WHEN r.correctOptionIds != '' AND r.selectedOptionIds != '' " +
            "AND r.isCorrect = 0 THEN 1 ELSE 0 END) AS repWrong, " +
            "SUM(CASE WHEN r.correctOptionIds != '' AND r.selectedOptionIds = '' " +
            "THEN 1 ELSE 0 END) AS repSkip " +
            "FROM question_results r INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE r.attemptId != :attemptId AND r.questionId IN " +
            "(SELECT questionId FROM question_results WHERE attemptId = :attemptId) " +
            "AND a.testType IN ('RANDOM', 'BALANCED') AND a.samplingVersion >= 2 " +
            "GROUP BY r.questionId" +
            ") rep ON rep.questionId = r.questionId " +
            "LEFT JOIN (" +
            "SELECT r.questionId, r.isCorrect AS isCorrect, " +
            "a.finishedAt AS finishedAt " +
            "FROM question_results r INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE r.attemptId != :attemptId AND r.questionId IN " +
            "(SELECT questionId FROM question_results WHERE attemptId = :attemptId) " +
            "AND r.correctOptionIds != '' AND r.selectedOptionIds != '' " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId AND r2.attemptId != :attemptId " +
            "AND r2.correctOptionIds != '' AND r2.selectedOptionIds != '' " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1)" +
            ") lastGraded ON lastGraded.questionId = r.questionId " +
            "LEFT JOIN (" +
            "SELECT r.questionId, a.finishedAt AS finishedAt " +
            "FROM question_results r INNER JOIN attempts a ON a.id = r.attemptId " +
            "WHERE r.attemptId != :attemptId AND r.questionId IN " +
            "(SELECT questionId FROM question_results WHERE attemptId = :attemptId) " +
            "AND r.id = (SELECT r2.id FROM question_results r2 " +
            "INNER JOIN attempts a2 ON a2.id = r2.attemptId " +
            "WHERE r2.questionId = r.questionId AND r2.attemptId != :attemptId " +
            "ORDER BY a2.finishedAt DESC, r2.id DESC LIMIT 1)" +
            ") lastAny ON lastAny.questionId = r.questionId"
    )
    suspend fun recomputeFromSurvivingResults(attemptId: Long)

    /**
     * Drops the aggregate rows of [attemptId]'s questions that have no
     * surviving result. This is the "delete only when `totalAttempts == 0`"
     * rule: after [recomputeFromSurvivingResults] a row with no surviving
     * result would be all zeroes, so removing it keeps a skip-only row (which
     * still has a result) and removes the inert one. Must run before the
     * attempt delete, while its result rows still identify the questions.
     */
    @Query(
        "DELETE FROM question_stats WHERE questionId IN " +
            "(SELECT questionId FROM question_results WHERE attemptId = :attemptId) " +
            "AND NOT EXISTS (SELECT 1 FROM question_results r " +
            "WHERE r.questionId = question_stats.questionId " +
            "AND r.attemptId != :attemptId)"
    )
    suspend fun deleteInertForAttempt(attemptId: Long): Int
}

/**
 * Folds a batch of just-written result rows into [QuestionStatsDao], one
 * bump per distinct question. Call inside the same transaction as
 * `insertResults` so the aggregate can never drift from the rows.
 *
 * The `rep*` counters move only when [testType] is Random/Balanced and
 * [samplingVersion] is 2 or later (section 12.3); a practice, legacy or null
 * type still moves the all-attempt counters. The predicate comes from
 * [TestType.isRepresentative] so there is one definition of representative.
 */
suspend fun QuestionStatsDao.applyQuestionStats(
    paperId: String,
    paperTitle: String,
    finishedAt: Long,
    rows: List<QuestionResultEntity>,
    testType: String? = null,
    samplingVersion: Int = 1
) {
    if (rows.isEmpty()) return
    val representative =
        TestType.fromStorage(testType)?.isRepresentative == true && samplingVersion >= 2
    val grouped = LinkedHashMap<String, MutableList<QuestionResultEntity>>()
    for (row in rows) grouped.getOrPut(row.questionId) { mutableListOf() }.add(row)
    for ((questionId, list) in grouped) {
        var graded = 0
        var correct = 0
        var wrong = 0
        var skip = 0
        var ungraded = 0
        var repCorrect = 0
        var repWrong = 0
        var repSkip = 0
        for (row in list) {
            if (row.correctOptionIds.isEmpty()) {
                ungraded++
            } else {
                graded++
                when {
                    row.selectedOptionIds.isEmpty() -> {
                        skip++
                        if (representative) repSkip++
                    }
                    row.isCorrect -> {
                        correct++
                        if (representative) repCorrect++
                    }
                    else -> {
                        wrong++
                        if (representative) repWrong++
                    }
                }
            }
        }
        val last = list.last()
        // The latest graded+answered row of this attempt decides the standing;
        // a later skip/ungraded row does not. All rows in a group belong to the
        // one attempt, so they share its finishedAt. Null means "no graded
        // answer here", which leaves the previously stored standing in place —
        // exactly what a delete-recompute would do.
        val lastGraded = list.lastOrNull {
            it.correctOptionIds.isNotBlank() && it.selectedOptionIds.isNotBlank()
        }
        bumpQuestionStats(
            questionId = questionId,
            paperId = paperId,
            paperTitle = paperTitle,
            categoryTitle = last.categoryTitle,
            text = last.text,
            total = list.size,
            graded = graded,
            correct = correct,
            wrong = wrong,
            skip = skip,
            ungraded = ungraded,
            repCorrect = repCorrect,
            repWrong = repWrong,
            repSkip = repSkip,
            finishedAt = finishedAt,
            lastGradedIsCorrect = lastGraded?.isCorrect ?: false,
            lastGradedFinishedAt = lastGraded?.let { finishedAt }
        )
    }
}

/** One row of [QuestionStatsDao.getHardestQuestions]. */
data class QuestionStatRow(
    val questionId: String,
    val text: String,
    val attempts: Int,
    val correct: Int,
    val wrong: Int,
    val skipped: Int,
    val ungraded: Int
)

/** One row of [QuestionStatsDao.getWeakestCategories]. */
data class CategoryMasteryRow(
    val paperId: String,
    val paperTitle: String,
    val categoryTitle: String,
    val correct: Int,
    val graded: Int
)

/** One row of [QuestionDao.getMatchesByContentHashes]. */
data class ContentHashMatch(val id: String, val contentHash: String)

/** The chip-filter columns of one result row, without its content payload. */
data class ResultScan(
    val id: Long,
    val questionId: String,
    val isCorrect: Boolean,
    val correctOptionIds: String,
    val selectedOptionIds: String,
    val dwellSeconds: Long = 0
)

/**
 * One row of [AttemptDao.getReportRows]: the light projection the result
 * report computes from. [currentCategoryId] is null when the question was
 * deleted or moved out of the paper.
 */
data class ReportRowEntity(
    val questionId: String,
    val categoryTitle: String,
    val currentCategoryId: String?,
    val dwellSeconds: Long,
    val isCorrect: Boolean,
    val correctOptionIds: String,
    val selectedOptionIds: String,
    val optionsJson: String = "",
    val passageId: String? = null
)

/** One-row header aggregate for the results screen. */
data class ResultAggregates(
    val total: Int = 0,
    val ungraded: Int = 0,
    val totalDwell: Long = 0,
    val dwellCount: Int = 0
)

/** One category's graded tally in [AttemptDao.getResultCategoryBreakdown]. */
data class CategoryBreakdownRow(
    val title: String,
    val correct: Int,
    val graded: Int
)

/**
 * One as-of-attempt category row for the Exam tab. [currentCategoryId] is null
 * when no stored result in the group still resolves to a question;
 * [unresolved] counts the result rows whose question was deleted.
 */
data class ExamCategoryTotalRow(
    val title: String,
    val asked: Int,
    val correct: Int,
    val currentCategoryId: String?,
    val unresolved: Int
)

/** The Exam tab's dwell aggregate over one chunk of attempt ids. */
data class ExamDwellRow(
    val totalSeconds: Long,
    val timedRows: Int
)

/** One paper's row-based coverage in [QuestionDao.getCoverageByPaper]. */
data class CoverageRow(
    val paperId: String,
    val label: String,
    val questions: Int,
    val studied: Int,
    val bookmarked: Int
)

/**
 * Lifetime counters for the Exam tab's source line: the all-attempt set and
 * the representative subset side by side, so the caller labels which one it
 * reads instead of conflating them.
 */
data class ExamCounterTotalsRow(
    val correct: Int,
    val wrong: Int,
    val skip: Int,
    val repCorrect: Int,
    val repWrong: Int,
    val repSkip: Int
)

/**
 * The smallest passage block in a scope. [minPassage] is null when the scope
 * has no passages; [standalone] counts questions with no passage, each of
 * which is a block of one.
 */
data class MinBlockRow(
    val minPassage: Int? = null,
    val standalone: Int = 0
)

/**
 * The identity columns a signal calculation needs for one question. It never
 * carries the stem, options or explanation.
 */
data class QuestionSignalRow(
    val questionId: String,
    val passageId: String?,
    val categoryId: String,
    val categoryTitle: String,
    val contentHash: String,
    val difficulty: String
)

/** One question's current content hash, for stale-card validation. */
data class QuestionHashRow(
    val questionId: String,
    val contentHash: String
)

/** Question id and its comma-separated tags, for report export. */
data class QuestionTagRow(
    val id: String,
    val tags: String
)

/** One index tag of one question, for the retention tag slice (plan §6.2). */
data class QuestionTagNameRow(
    val questionId: String,
    val tag: String
)

/** A reviewed question's current category title (plan §6.3). */
data class QuestionCategoryTitleRow(
    val questionId: String,
    val title: String
)

/** One question's lifetime counters, all-attempt and representative. */
data class QuestionCounterRow(
    val questionId: String,
    val correct: Int,
    val wrong: Int,
    val skip: Int,
    val repCorrect: Int,
    val repWrong: Int,
    val repSkip: Int
)

/** The scheduling columns the signal calculation reads from `card_state`. */
data class CardSignalRow(
    val questionId: String,
    val intervalDays: Int,
    val difficulty: Double,
    val stability: Double,
    val stabilityFast: Double,
    val reviewCount: Int,
    val lapses: Int,
    val leech: Boolean,
    val dueAt: Long,
    val lastReviewedAt: Long,
    val contentHash: String,
    val cardState: CardStateKind
)

/** Guess counts for one question; [flags] is the non-null `wasGuess` sample. */
data class GuessCountRow(
    val questionId: String,
    val guesses: Int,
    val flags: Int
)

/**
 * A question's scheduling-and-list columns, with the flattened stem for
 * previews. Never carries elements, images or options, so a whole paper of
 * these is tens of megabytes rather than hundreds.
 */
data class QuestionRef(
    val id: String,
    val categoryId: String,
    val passageId: String? = null,
    val contentHash: String = "",
    /**
     * Flattened preview of the stem, for a list row. The ref queries select
     * `searchText`; the `text` column holds elements JSON and must not be
     * rendered as if it were a stem.
     */
    val text: String = "",
    val explanation: String = "",
    val answerKeyCount: Int = 0,
    /**
     * How many options the question has. Zero means a flashcard — a card has
     * no options by definition ([com.mcqapp.domain.isFlashcard]) — which is
     * what a list row's Flashcard label reads. A keyless multiple-choice
     * question also has `answerKeyCount == 0`, so the key count alone cannot
     * tell the two apart.
     *
     * Room requires the field on every projection, so each ref query selects
     * it (the reorder-only one as the constant 0, since nothing renders it
     * there); Browse gets its label from the full [Question] it loads per row.
     */
    val optionCount: Int = 0,
    /**
     * Which of the six searchable fields the term was found in, as the SQL
     * `CASE`'s value (see [MatchField]); zero
     * when the row is not a search result at all.
     *
     * The value is computed by the query, not inferred from the row's text, so
     * a hit found only through a wrong answer option or a passage is labelled
     * as exactly that. Every projection that is not the search path selects the
     * constant 0 — those rows have no term to match.
     */
    val matchKind: Int = 0
)

/**
 * One cross-paper search candidate: the full row plus where the term was found
 * in it, computed by the query's own `CASE` (see
 * [MatchField]).
 *
 * The match kind rides beside the row because the global-search DAO queries
 * stream `questions.*` — the in-memory filter needs the elements, options and
 * explanation to have the final say — and a sidecar column is the smallest way
 * to carry a per-row computed value without changing that stream's shape.
 */
data class QuestionSearchRow(
    @Embedded val question: QuestionEntity,
    val matchKind: Int
)

/**
 * One question of a test session as a reader hands it over: the id it is
 * resolved and answered by, and the passage it moves with. It deliberately
 * carries nothing else — a preview or explanation text on each row is tens to
 * hundreds of megabytes of strings that no session code reads. A session's
 * whole order is held as a [com.mcqapp.domain.SessionOrder] now; this is the
 * row shape for the readers that do materialise a list (mistakes, by id).
 */
data class SessionRef(
    val id: String,
    val passageId: String? = null
)

/**
 * One keyset page of a session's rows: the id, the passage it moves with, and
 * the `(sortOrder, rowid)` a caller passes back to read the next page. A
 * session order is built from these without ever holding the refs.
 */
data class SessionRefRow(
    val id: String,
    val passageId: String? = null,
    val sortOrder: Int = 0,
    val rowId: Long = 0
)

/**
 * One row of [AttemptDao.getLatestStandings]: a question's latest graded
 * standing. Recency is `finishedAt DESC, rowId DESC`, not the row id alone,
 * because a merge import can write an older attempt later.
 */
data class LatestStanding(
    val questionId: String,
    val paperId: String,
    val isCorrect: Boolean,
    val finishedAt: Long,
    val rowId: Long
)

/** One question's latest graded standing before an attempt (section 11.10). */
data class StandingRow(
    val questionId: String,
    val isCorrect: Boolean
)

/** One row of [AttemptDao.getExposureByPaper]: a question and its test count. */
data class QuestionExposureRow(
    val questionId: String,
    val count: Int
)

/** One row of [AttemptDao.countMistakesByPaper]: a paper and its mistake count. */
data class PaperMistakeCount(
    val paperId: String,
    val count: Int
)

/**
 * One row of [AttemptDao.getMistakeOrderRowsInScope]: a mistaken question and
 * the recency keys of its deciding result. Chunked scope queries concatenate
 * these and re-sort by `finishedAt DESC, rowId DESC` so the merged order is the
 * same as one unchunked query.
 */
data class MistakeOrderRow(
    val questionId: String,
    val finishedAt: Long,
    val rowId: Long
)

/**
 * One row of [QuestionDao.pageBookmarkedQuestionsForTitle]: a bookmarked
 * question and its bookmark's timestamp. The timestamp is the keyset the
 * bookmark export pages a title group by, so it travels beside the question.
 */
data class BookmarkedQuestionRow(
    @Embedded val question: QuestionEntity,
    val bookmarkCreatedAt: Long
)

/** One panel with its frozen size, without materialising the question ids. */
data class PanelWithCount(
    @Embedded val panel: PanelEntity,
    val questionCount: Int
)

/**
 * Fixed panels (phase 3): named, frozen question sets on one paper.
 *
 * A panel's rows are written once, in creation order, and never rewritten
 * behind the user's back. Deleting a question cascades its row out, so a
 * panel shrinks rather than substituting a stranger; the size query is how the
 * UI reports that.
 */
@Dao
interface PanelDao {
    @Insert
    suspend fun insertPanel(panel: PanelEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuestions(rows: List<PanelQuestionEntity>)

    @Query("SELECT * FROM panels WHERE paperId = :paperId ORDER BY createdAt, id")
    suspend fun panelsForPaper(paperId: String): List<PanelEntity>

    @Query("SELECT * FROM panels ORDER BY createdAt, id")
    suspend fun allPanels(): List<PanelEntity>

    @Query("SELECT * FROM panels WHERE id = :panelId")
    suspend fun panel(panelId: Long): PanelEntity?

    @Query("SELECT questionId FROM panel_questions WHERE panelId = :panelId ORDER BY position")
    suspend fun questionIds(panelId: Long): List<String>

    @Query(
        "SELECT panels.*, COUNT(panel_questions.questionId) AS questionCount " +
            "FROM panels LEFT JOIN panel_questions ON panels.id = panel_questions.panelId " +
            "WHERE panels.paperId = :paperId GROUP BY panels.id ORDER BY panels.createdAt, panels.id"
    )
    suspend fun panelsWithCountsForPaper(paperId: String): List<PanelWithCount>

    @Query(
        "SELECT panels.*, COUNT(panel_questions.questionId) AS questionCount " +
            "FROM panels LEFT JOIN panel_questions ON panels.id = panel_questions.panelId " +
            "GROUP BY panels.id ORDER BY panels.createdAt, panels.id"
    )
    suspend fun allPanelsWithCounts(): List<PanelWithCount>

    @Query("DELETE FROM panels WHERE id = :panelId")
    suspend fun deletePanel(panelId: Long)
}

/**
 * Exam blueprints (exam_blueprint §6.2): named, paper-scoped trees of
 * weighted sections. A blueprint is a rule over the paper's category tree,
 * not a frozen set: sections follow the live tree, so deleting a category
 * cascades its section (and, via the self-referencing parent pointer, its
 * whole blueprint subtree). The plain [sections] query is used by the
 * repository's tree build and by the backup; ordering inside the tree is
 * rebuilt in Kotlin by the paper's category sortOrder.
 */
@Dao
interface BlueprintDao {
    @Insert
    suspend fun insertBlueprint(row: BlueprintEntity): Long

    @Insert
    suspend fun insertSections(rows: List<BlueprintSectionEntity>): List<Long>

    @Query("DELETE FROM blueprint_sections WHERE id = :id")
    suspend fun deleteSection(id: Long)

    @Query("DELETE FROM blueprint_sections WHERE blueprintId = :id")
    suspend fun clearSections(id: Long)

    @Query("DELETE FROM blueprints WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM blueprints WHERE paperId = :paperId ORDER BY createdAt, id")
    suspend fun forPaper(paperId: String): List<BlueprintEntity>

    @Query("SELECT * FROM blueprints ORDER BY createdAt, id")
    suspend fun all(): List<BlueprintEntity>

    @Query("SELECT * FROM blueprint_sections WHERE blueprintId = :id ORDER BY categoryId")
    suspend fun sections(id: Long): List<BlueprintSectionEntity>

    @Query("SELECT * FROM blueprints WHERE id = :id")
    suspend fun getById(id: Long): BlueprintEntity?

    @Query("UPDATE blueprints SET name = :name WHERE id = :id")
    suspend fun updateName(id: Long, name: String)
}
