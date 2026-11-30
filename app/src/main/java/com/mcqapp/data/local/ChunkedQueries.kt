package com.mcqapp.data.local

import com.mcqapp.domain.TagNormalizer

/**
 * SQLite caps the number of bind variables in one statement at 999 on the
 * versions shipped up to API 30 (it only rose to 32766 later), and this app
 * supports API 26. The codebase explicitly handles 25k-question files, so an
 * `IN (:ids)` query with more ids than the limit fails with "too many SQL
 * variables" on older devices.
 *
 * These wrappers chunk the id list and concatenate the results. The DAO methods
 * stay as they are; callers use these instead so no query can grow unbounded.
 *
 * [MAX_BIND_VARS] and [chunks] are `internal` because `StudyStore` chunks a
 * scope it built itself; there is deliberately one budget, not a second copy.
 */
internal const val MAX_BIND_VARS = 500

/**
 * Splits an id list into bind-safe chunks in order; an empty list makes no
 * chunk at all. A chunk of 500 ids plus the query's three scalars binds 503,
 * well under the 999-variable ceiling.
 */
internal fun <T> List<T>.chunks(): List<List<T>> =
    if (isEmpty()) emptyList() else chunked(MAX_BIND_VARS)

suspend fun OptionDao.getForQuestionsChunked(questionIds: List<String>): List<OptionEntity> =
    questionIds.chunks().flatMap { getForQuestions(it) }

suspend fun CorrectAnswerDao.getForQuestionsChunked(questionIds: List<String>): List<CorrectAnswerEntity> =
    questionIds.chunks().flatMap { getForQuestions(it) }

suspend fun CorrectAnswerDao.getQuestionIdsWithKeysChunked(questionIds: List<String>): Set<String> =
    questionIds.chunks().flatMap { getQuestionIdsWithKeys(it) }.toHashSet()

suspend fun QuestionDao.getByIdsChunked(ids: List<String>): List<QuestionEntity> =
    ids.chunks().flatMap { getByIds(it) }

/**
 * Selected ids in the canonical browse order, chunked. Each chunk sorts itself;
 * the concatenation is re-sorted globally by the same keys so a selection that
 * spans more than one bind chunk still exports in the order the list shows.
 */
suspend fun QuestionDao.getOrderedIdsByIdsChunked(ids: Collection<String>): List<String> =
    ids.toList().chunks()
        .flatMap { getOrderedIdsByIds(it) }
        .sortedWith(
            compareBy<SelectedOrderRow> { it.categorySortOrder }
                .thenBy { it.categoryTitle }
                .thenBy { it.questionSortOrder }
                .thenBy { it.rowId }
        )
        .map { it.id }

suspend fun ReviewLogDao.getByQuestionsChunked(ids: Collection<String>): List<ReviewLogEntity> =
    ids.toList().chunks().flatMap { getByQuestions(it) }

suspend fun QuestionStatsDao.getByQuestionsChunked(ids: Collection<String>): List<QuestionStatsEntity> =
    ids.toList().chunks().flatMap { getByQuestions(it) }

suspend fun BookmarkDao.getForQuestionsChunked(ids: Collection<String>): List<BookmarkEntity> =
    ids.toList().chunks().flatMap { getForQuestions(it) }

suspend fun BookmarkDao.addAllChunked(rows: Collection<BookmarkEntity>) {
    rows.toList().chunks().forEach { addAll(it) }
}

suspend fun QuestionDao.getByCategoriesChunked(categoryIds: List<String>): List<QuestionEntity> =
    categoryIds.chunks().flatMap { getByCategories(it) }

suspend fun QuestionDao.getRefsByCategoriesChunked(categoryIds: List<String>): List<QuestionRef> =
    categoryIds.chunks().flatMap { getRefsByCategories(it) }

suspend fun QuestionDao.getSessionRefsByIdsChunked(ids: List<String>): List<SessionRef> =
    ids.chunks().flatMap { getSessionRefsByIds(it) }

suspend fun QuestionDao.getSignalRowsByCategoriesChunked(
    categoryIds: List<String>
): List<QuestionSignalRow> =
    categoryIds.chunks().flatMap { getSignalRowsByCategories(it) }

suspend fun QuestionStatsDao.getCountersByIdsChunked(ids: List<String>): List<QuestionCounterRow> =
    ids.chunks().flatMap { getCountersByIds(it) }

suspend fun CardStateDao.getSignalsByPaperChunked(
    paperId: String,
    ids: List<String>
): List<CardSignalRow> =
    ids.chunks().flatMap { getSignalsByPaper(paperId, it) }

suspend fun ReviewLogDao.getGuessCountsByIdsChunked(ids: List<String>): List<GuessCountRow> =
    ids.chunks().flatMap { getGuessCountsByIds(it) }

suspend fun QuestionDao.getContentHashesByIdsChunked(ids: List<String>): List<QuestionHashRow> =
    ids.chunks().flatMap { getContentHashesByIds(it) }

suspend fun AttemptDao.getTestedBeforeIdsChunked(
    questionIds: List<String>,
    beforeFinishedAt: Long,
    attemptId: Long
): Set<String> =
    questionIds.chunks()
        .flatMap { getTestedBeforeIds(it, beforeFinishedAt, attemptId) }
        .toHashSet()

suspend fun AttemptDao.getPriorStandingsChunked(
    questionIds: List<String>,
    beforeFinishedAt: Long,
    attemptId: Long
): List<StandingRow> =
    questionIds.chunks().flatMap { getPriorStandings(it, beforeFinishedAt, attemptId) }

/** Chunks are disjoint categories, so the per-chunk counts sum exactly. */
suspend fun AttemptDao.countTestedInCategoriesBeforeChunked(
    categoryIds: List<String>,
    beforeFinishedAt: Long,
    attemptId: Long
): Int =
    categoryIds.distinct().chunks()
        .sumOf { countTestedInCategoriesBefore(it, beforeFinishedAt, attemptId) }

suspend fun AttemptDao.countMistakesInCategoriesBeforeChunked(
    categoryIds: List<String>,
    beforeFinishedAt: Long,
    attemptId: Long
): Int =
    categoryIds.distinct().chunks()
        .sumOf { countMistakesInCategoriesBefore(it, beforeFinishedAt, attemptId) }

suspend fun QuestionDao.countUngradedForCategoriesChunked(categoryIds: List<String>): Int =
    categoryIds.chunks().sumOf { countUngradedForCategories(it) }

suspend fun QuestionDao.countInCategoriesChunked(categoryIds: List<String>): Int =
    categoryIds.chunks().sumOf { countInCategories(it) }

/**
 * Per-category counts for one paper's categories. The chunks are disjoint, so
 * concatenating them keeps every category's count whole — no summing needed.
 */
suspend fun QuestionDao.getCategoryCountsForChunked(
    categoryIds: List<String>
): List<CategoryCountEntity> =
    categoryIds.chunks().flatMap { getCategoryCountsFor(it) }

suspend fun QuestionDao.getHashInputsByCategoriesChunked(
    categoryIds: List<String>
): List<QuestionIdHash> =
    categoryIds.chunks().flatMap { getHashInputsByCategories(it) }

suspend fun QuestionDao.getRefsByIdsChunked(ids: List<String>): List<QuestionRef> =
    ids.chunks().flatMap { getRefsByIds(it) }

suspend fun QuestionDao.getMatchesByContentHashesChunked(
    hashes: Collection<String>
): List<ContentHashMatch> =
    hashes.toList().chunks().flatMap { getMatchesByContentHashes(it) }

suspend fun QuestionDao.getExistingIdsChunked(ids: Collection<String>): List<String> =
    ids.toList().chunks().flatMap { getExistingIds(it) }

suspend fun QuestionDao.getTagsByIdsChunked(ids: List<String>): Map<String, String> =
    ids.chunks().flatMap { getTagsByIds(it) }.associate { it.id to it.tags }

suspend fun QuestionDao.getCategoryTitlesByIdsChunked(ids: List<String>): Map<String, String> =
    ids.chunks().flatMap { getCategoryTitlesByIds(it) }.associate { it.questionId to it.title }

suspend fun QuestionTagDao.tagsForQuestionsChunked(ids: List<String>): Map<String, List<String>> =
    ids.chunks().flatMap { tagsForQuestions(it) }
        .groupBy({ it.questionId }, { it.tag })

suspend fun BookmarkDao.removeAllChunked(questionIds: Collection<String>) {
    questionIds.toList().chunks().forEach { removeAll(it) }
}

suspend fun BookmarkDao.countForQuestionsChunked(questionIds: Collection<String>): Int =
    questionIds.toList().chunks().sumOf { countForQuestions(it) }

suspend fun CategoryDao.getByIdsChunked(ids: List<String>): List<CategoryEntity> =
    ids.chunks().flatMap { getByIds(it) }

suspend fun PassageDao.getByIdsChunked(ids: List<String>): List<PassageEntity> =
    ids.chunks().flatMap { getByIds(it) }

suspend fun CardStateDao.getForQuestionsChunked(ids: List<String>): List<CardStateEntity> =
    ids.chunks().flatMap { getForQuestions(it) }

suspend fun PaperDao.getByIdsChunked(ids: List<String>): List<PaperEntity> =
    ids.chunks().flatMap { getByIds(it) }

suspend fun QuestionDao.getIdCategoriesByIdsChunked(ids: List<String>): List<QuestionCategoryRow> =
    ids.chunks().flatMap { getIdCategoriesByIds(it) }

suspend fun QuestionDao.getIdCategoryPassageByIdsChunked(ids: List<String>): List<QuestionMoveRow> =
    ids.chunks().flatMap { getIdCategoryPassageByIds(it) }

/**
 * The scope's mistakes in one global order. Each chunk's rows are sorted, and
 * the concatenation is re-sorted by the same recency keys, because category
 * chunks are disjoint but not time-ordered.
 */
suspend fun AttemptDao.getMistakeOrderRowsInScopeChunked(
    paperId: String,
    scopeIds: List<String>
): List<MistakeOrderRow> =
    scopeIds.distinct()
        .chunks()
        .flatMap { getMistakeOrderRowsInScope(paperId, it) }
        .sortedWith(
            compareByDescending<MistakeOrderRow> { it.finishedAt }
                .thenByDescending { it.rowId }
        )

/** The scope's mistake count, summed over disjoint chunks. */
suspend fun AttemptDao.countMistakesInScopeChunked(
    paperId: String,
    scopeIds: List<String>
): Int =
    scopeIds.distinct().chunks().sumOf { countMistakesInScope(paperId, it) }

suspend fun QuestionDao.updateCategoryChunked(ids: Collection<String>, categoryId: String): Int =
    ids.toList().chunks().sumOf { updateCategory(it, categoryId) }

suspend fun QuestionDao.updateBulkFieldsChunked(
    ids: Collection<String>,
    marks: Double?,
    difficulty: String?,
    tags: String?,
    tagsFolded: String?
): Int =
    ids.toList().chunks().sumOf { updateBulkFields(it, marks, difficulty, tags, tagsFolded) }

suspend fun CardStateDao.deleteByQuestionsChunked(questionIds: Collection<String>) {
    questionIds.toList().chunks().forEach { deleteByQuestions(it) }
}

/** Which of [questionIds] already have a card in [paperId] (a move collision). */
suspend fun CardStateDao.existingQuestionIdsInPaperChunked(
    paperId: String,
    questionIds: Collection<String>
): Set<String> =
    questionIds.toList().chunks().flatMap { existingQuestionIdsInPaper(paperId, it) }.toSet()

suspend fun CardStateDao.rekeyToPaperChunked(
    questionIds: Collection<String>,
    targetPaperId: String
) {
    questionIds.toList().chunks().forEach { rekeyToPaper(it, targetPaperId) }
}

suspend fun CardStateDao.deleteOtherPapersChunked(
    questionIds: Collection<String>,
    targetPaperId: String
) {
    questionIds.toList().chunks().forEach { deleteOtherPapers(it, targetPaperId) }
}

/** Deletes in bind-safe chunks and returns the total number of rows removed. */
suspend fun ReviewLogDao.deleteByQuestionsChunked(questionIds: Collection<String>): Int =
    questionIds.toList().chunks().sumOf { deleteByQuestions(it) }

/** Re-keys in bind-safe chunks and returns how many history rows changed paper. */
suspend fun ReviewLogDao.rekeyToPaperChunked(
    questionIds: Collection<String>,
    targetPaperId: String
): Int =
    questionIds.toList().chunks().sumOf { rekeyToPaper(it, targetPaperId) }

/** Deletes in bind-safe chunks source-paper history of collided move ids. */
suspend fun ReviewLogDao.deleteOtherPapersChunked(
    questionIds: Collection<String>,
    targetPaperId: String
): Int =
    questionIds.toList().chunks().sumOf { deleteOtherPapers(it, targetPaperId) }

suspend fun QuestionStatsDao.rekeyToPaperChunked(
    questionIds: Collection<String>,
    paperId: String,
    paperTitle: String,
    categoryTitle: String
) {
    questionIds.toList().chunks().forEach {
        rekeyToPaper(it, paperId, paperTitle, categoryTitle)
    }
}

/**
 * Rewrites one question's exact-tag rows from its tag list (phase 3).
 *
 * Every writer that stores a `tags` CSV calls this with the same list, so
 * [com.mcqapp.domain.TagNormalizer] deduplicates and folds exactly as the
 * migration backfilled: the index can never disagree with the CSV.
 */
suspend fun QuestionTagDao.replaceQuestionTags(questionId: String, tags: Collection<String>) {
    deleteByQuestions(listOf(questionId))
    val rows = TagNormalizer.fromList(tags)
        .map { QuestionTagEntity(questionId, it.tag, it.folded) }
    if (rows.isNotEmpty()) insertIgnore(rows)
}

suspend fun QuestionTagDao.deleteByQuestionsChunked(questionIds: Collection<String>) {
    questionIds.toList().chunks().forEach { deleteByQuestions(it as List<String>) }
}

/**
 * Sums all five [StudyPopulation] fields across the chunks of a category scope.
 * The chunks are disjoint categories, so the sums are the paper-wide counts
 * restricted to the scope; `fresh` is still derived by the caller from
 * `questions - (storedRows - newish)`.
 */
internal suspend fun CardStateDao.countsForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>,
    now: Long
): StudyPopulation =
    categoryIds.chunks().fold(StudyPopulation(0, 0, 0, 0, 0)) { total, chunk ->
        val part = countsForCategories(paperId, chunk, now)
        StudyPopulation(
            learning = total.learning + part.learning,
            due = total.due + part.due,
            leeches = total.leeches + part.leeches,
            newish = total.newish + part.newish,
            storedRows = total.storedRows + part.storedRows
        )
    }

/** Every stale schedule in the scope; chunks are disjoint, so this is a union. */
internal suspend fun CardStateDao.staleForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>
): List<QuestionIdHash> =
    categoryIds.chunks().flatMap { staleForCategories(paperId, it) }

/**
 * The scope's due schedules, concatenated in chunk order. One chunk is the
 * paper-wide authored order restricted to the scope; a larger scope is that
 * order split at chunk boundaries, which differs only where a boundary splits
 * categories that interleave by `(sortOrder, title)`.
 */
internal suspend fun CardStateDao.dueForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>,
    now: Long
): List<CardStateEntity> =
    categoryIds.chunks().flatMap { dueForCategories(paperId, it, now) }

/**
 * Every due review row of the scope, concatenated. The caller ranks the whole
 * set itself (`Study.bestReview`), so no chunk boundary can discard the real
 * winner.
 */
internal suspend fun CardStateDao.dueReviewsForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>,
    now: Long
): List<CardStateEntity> =
    categoryIds.chunks().flatMap { dueReviewsForCategories(paperId, it, now) }

/**
 * The first due learning card in serving order: the first row of the first
 * non-empty chunk. Exact by definition of that order, not an approximation.
 */
internal suspend fun CardStateDao.firstDueLearningForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>,
    now: Long
): CardStateEntity? =
    categoryIds.chunks().firstNotNullOfOrNull { firstDueLearningForCategories(paperId, it, now) }

/** The scope's question count, summed over disjoint chunks. */
internal suspend fun QuestionDao.countForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>
): Int =
    categoryIds.chunks().sumOf { countForCategories(paperId, it) }

/** The scope's testable (multiple-choice) count, summed over disjoint chunks. */
internal suspend fun QuestionDao.countTestableForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>
): Int =
    categoryIds.chunks().sumOf { countTestableForCategories(paperId, it) }

/**
 * The smallest block in a whole paper (section 9.6). A standalone question is
 * a block of one; with none, it is the smallest passage's member count.
 */
internal suspend fun QuestionDao.minBlockSizeForPaper(paperId: String): Int {
    val row = minBlockRowForPaper(paperId)
    return if (row.standalone > 0) 1 else row.minPassage ?: 1
}

/**
 * The smallest block in a category scope. Chunks are disjoint, but a passage
 * whose members span chunks is split by this read, so the result can only be
 * smaller than the true block — a conservative pre-check that may miss a
 * refusal, never invent one. The session's sampler remains authoritative.
 */
internal suspend fun QuestionDao.minBlockSizeForCategoriesChunked(
    categoryIds: List<String>
): Int {
    var smallest = Int.MAX_VALUE
    for (chunk in categoryIds.chunks()) {
        val row = minBlockRowForCategories(chunk)
        val chunkMin = when {
            row.standalone > 0 -> 1
            row.minPassage != null -> row.minPassage
            else -> Int.MAX_VALUE
        }
        if (chunkMin < smallest) smallest = chunkMin
    }
    return if (smallest == Int.MAX_VALUE) 1 else smallest
}

/** The first new question in serving order: the first found chunk's first row. */
internal suspend fun QuestionDao.firstNewQuestionForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>,
    now: Long
): String? =
    categoryIds.chunks().firstNotNullOfOrNull { firstNewQuestionForCategories(paperId, it, now) }

/** The scope's new questions, concatenated in chunk order (same caveat as [dueForCategoriesChunked]). */
internal suspend fun QuestionDao.newQuestionsForCategoriesChunked(
    paperId: String,
    categoryIds: List<String>,
    now: Long
): List<String> =
    categoryIds.chunks().flatMap { newQuestionsForCategories(paperId, it, now) }

/**
 * Escapes [prefix] for a `LIKE :pattern ESCAPE '\\'` query so `%`, `_` and the
 * escape character itself match literally, then appends the wildcard: the
 * query returns exactly the ids that start with [prefix].
 */
fun likePrefixPattern(prefix: String): String =
    prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"

/**
 * Matches every id containing "-copy" — the substring all generated copy ids
 * share (`q1-copy`, `q1-copy-2`, …, via BulkOps.copyId), so these are the only
 * existing ids a copy candidate can collide with. One scan with this pattern
 * replaces materializing every id in the table; extra `-copy`-shaped ids it
 * returns merely over-block, which the full-table id set it replaces did too.
 */
const val COPY_ID_PROBE = "%-copy%"

/**
 * The scope's distinct tags with their counts, summed over disjoint category
 * chunks. Each chunk is a subset of the scope, so a tag's count adds; the
 * merged list is re-sorted by the single-query keys (`count DESC, tagFolded`)
 * because chunk order is not count order.
 */
internal suspend fun QuestionTagDao.tagCountsChunked(
    paperId: String,
    categoryIds: List<String>
): List<TagCount> {
    if (categoryIds.isEmpty()) return tagCounts(paperId, scopeAll = 1, categoryIds = emptyList())
    return categoryIds.chunks()
        .flatMap { tagCounts(paperId, scopeAll = 0, categoryIds = it) }
        .groupBy { it.tagFolded }
        .map { (folded, rows) ->
            TagCount(rows.first().tag, folded, rows.sumOf { it.count })
        }
        .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.tagFolded })
}

/** Study's card-inclusive twin of [tagCountsChunked]; same merge, same order. */
internal suspend fun QuestionTagDao.studyTagCountsChunked(
    paperId: String,
    categoryIds: List<String>
): List<TagCount> {
    if (categoryIds.isEmpty()) return studyTagCounts(paperId, scopeAll = 1, categoryIds = emptyList())
    return categoryIds.chunks()
        .flatMap { studyTagCounts(paperId, scopeAll = 0, categoryIds = it) }
        .groupBy { it.tagFolded }
        .map { (folded, rows) ->
            TagCount(rows.first().tag, folded, rows.sumOf { it.count })
        }
        .sortedWith(compareByDescending<TagCount> { it.count }.thenBy { it.tagFolded })
}

/**
 * The scope's questions carrying a tag, concatenated over disjoint chunks.
 * Both callers turn the result into a set (the custom pool), so chunk order
 * is not observable.
 */
internal suspend fun QuestionTagDao.questionIdsForTagChunked(
    paperId: String,
    categoryIds: List<String>,
    tagFolded: String
): List<String> =
    if (categoryIds.isEmpty()) {
        questionIdsForTag(paperId, scopeAll = 1, categoryIds = emptyList(), tagFolded = tagFolded)
    } else {
        categoryIds.chunks().flatMap {
            questionIdsForTag(paperId, scopeAll = 0, categoryIds = it, tagFolded = tagFolded)
        }
    }

/** Study's card-inclusive twin of [questionIdsForTagChunked]. */
internal suspend fun QuestionTagDao.studyQuestionIdsForTagChunked(
    paperId: String,
    categoryIds: List<String>,
    tagFolded: String
): List<String> =
    if (categoryIds.isEmpty()) {
        studyQuestionIdsForTag(paperId, scopeAll = 1, categoryIds = emptyList(), tagFolded = tagFolded)
    } else {
        categoryIds.chunks().flatMap {
            studyQuestionIdsForTag(paperId, scopeAll = 0, categoryIds = it, tagFolded = tagFolded)
        }
    }

/**
 * The scope's bookmarked ids, concatenated over disjoint chunks. Both callers
 * turn the result into a set, so the recency order is not observable.
 */
internal suspend fun QuestionTagDao.bookmarkedIdsInScopeChunked(
    paperId: String,
    categoryIds: List<String>
): List<String> =
    if (categoryIds.isEmpty()) {
        bookmarkedIdsInScope(paperId, scopeAll = 1, categoryIds = emptyList())
    } else {
        categoryIds.chunks().flatMap { bookmarkedIdsInScope(paperId, scopeAll = 0, categoryIds = it) }
    }

/** Study's card-inclusive twin of [bookmarkedIdsInScopeChunked]. */
internal suspend fun QuestionTagDao.studyBookmarkedIdsInScopeChunked(
    paperId: String,
    categoryIds: List<String>
): List<String> =
    if (categoryIds.isEmpty()) {
        studyBookmarkedIdsInScope(paperId, scopeAll = 1, categoryIds = emptyList())
    } else {
        categoryIds.chunks().flatMap {
            studyBookmarkedIdsInScope(paperId, scopeAll = 0, categoryIds = it)
        }
    }

/**
 * The scope's raw bookmarked count (flashcards included), summed over disjoint
 * chunks. Copy only: it separates an empty pool from an all-flashcard one.
 */
internal suspend fun QuestionTagDao.bookmarkedCountInScopeChunked(
    paperId: String,
    categoryIds: List<String>
): Int =
    if (categoryIds.isEmpty()) {
        bookmarkedCountInScope(paperId, scopeAll = 1, categoryIds = emptyList())
    } else {
        categoryIds.chunks().sumOf { bookmarkedCountInScope(paperId, scopeAll = 0, categoryIds = it) }
    }

/** Study's card-inclusive twin of [bookmarkedCountInScopeChunked]. */
internal suspend fun QuestionTagDao.studyBookmarkedCountInScopeChunked(
    paperId: String,
    categoryIds: List<String>
): Int =
    if (categoryIds.isEmpty()) {
        studyBookmarkedCountInScope(paperId, scopeAll = 1, categoryIds = emptyList())
    } else {
        categoryIds.chunks().sumOf {
            studyBookmarkedCountInScope(paperId, scopeAll = 0, categoryIds = it)
        }
    }

/**
 * The scope's raw questions carrying a tag (flashcards included), summed over
 * disjoint chunks. Copy only, like [bookmarkedCountInScopeChunked].
 */
internal suspend fun QuestionTagDao.questionCountForTagChunked(
    paperId: String,
    categoryIds: List<String>,
    tagFolded: String
): Int =
    if (categoryIds.isEmpty()) {
        questionCountForTag(paperId, scopeAll = 1, categoryIds = emptyList(), tagFolded = tagFolded)
    } else {
        categoryIds.chunks().sumOf {
            questionCountForTag(paperId, scopeAll = 0, categoryIds = it, tagFolded = tagFolded)
        }
    }

/** Every timed sample of the scope; per-question grouping happens in Kotlin. */
internal suspend fun QuestionTagDao.dwellSamplesInScopeChunked(
    paperId: String,
    categoryIds: List<String>
): List<DwellSample> =
    if (categoryIds.isEmpty()) {
        dwellSamplesInScope(paperId, scopeAll = 1, categoryIds = emptyList())
    } else {
        categoryIds.chunks().flatMap { dwellSamplesInScope(paperId, scopeAll = 0, categoryIds = it) }
    }
