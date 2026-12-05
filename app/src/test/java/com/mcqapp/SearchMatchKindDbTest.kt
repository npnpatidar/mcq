package com.mcqapp

import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.local.QuestionRef
import com.mcqapp.data.local.QuestionSearchRow
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.MatchFieldFlags
import com.mcqapp.domain.QuestionSearch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import androidx.room.Room
import com.mcqapp.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.OptionEntity
import com.mcqapp.data.local.CorrectAnswerEntity
import com.mcqapp.data.local.PassageEntity

/**
 * The SQL half of the match-in filter: the query computes each row's match kind
 * over the SAME 0/1-flagged predicates it filters with, so a hit found only
 * through a wrong answer option, a tag, the back or the passage is labelled as
 * exactly that.
 *
 * Robolectric with a real SQLite database — CI (x86_64) is authoritative here;
 * the ARM64 hosts cannot open one.
 *
 * `@Config(sdk = [34])` is the suite's convention, not a requirement of this
 * class: Robolectric 4.14.1 ships SDKs only up to 35, while this module's
 * targetSdk is 36, and asking for 36 makes `stageRobolectricSdk` fail (it has
 * no such SDK to download). 34 is one level below the newest the runner knows,
 * so a future Robolectric that adds 36 can be adopted here first. Nothing in
 * these queries is API-level dependent, so 34 costs nothing. The application
 * is the module default (see robolectric.properties) and is named only to match
 * the rest of the suite.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class SearchMatchKindDbTest {

    private lateinit var db: AppDatabase

    private val allFlags = MatchFieldFlags()

    @Before
    fun createAndSeed() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        db.paperDao().insertIgnore(PaperEntity(id = PAPER, title = "Match Kind"))
        db.categoryDao().upsert(CategoryEntity(id = CAT, paperId = PAPER, title = "Cat"))
        seedRows()
    }

    @After
    fun close() {
        db.close()
    }

    /**
     * One question whose word appears in exactly one of the six places.
     * [optionIds] pins the ids when a test needs two questions to reuse one:
     * option ids are per-question (the importers' letter ids), not global.
     */
    private suspend fun question(
        id: String,
        stem: String = "PLAIN stem",
        options: List<String> = listOf("Alpha", "Beta"),
        correct: List<Int> = listOf(0),
        back: String = "",
        tags: String = "",
        passageId: String? = null,
        optionIds: List<String>? = null
    ) {
        db.questionDao().upsert(
            QuestionEntity(
                id = id,
                categoryId = CAT,
                passageId = passageId,
                text = """[{"type":"text","content":"$stem"}]""",
                searchText = stem,
                searchTextFolded = stem.lowercase(),
                explanation = if (back.isEmpty()) "[]" else """[{"type":"text","content":"$back"}]""",
                backText = back,
                backTextFolded = back.lowercase(),
                tags = tags,
                tagsFolded = tags.lowercase(),
                difficulty = "MEDIUM",
                marks = 1.0,
                contentHash = "hash-$id"
            )
        )
        val storedOptionIds = options.mapIndexed { i, text ->
            val optionId = optionIds?.get(i) ?: "opt-$id-$i"
            db.optionDao().upsertAll(
                listOf(
                    OptionEntity(
                        id = optionId,
                        questionId = id,
                        text = """[{"type":"text","content":"$text"}]""",
                        searchText = text,
                        searchTextFolded = text.lowercase(),
                        sortOrder = i
                    )
                )
            )
            optionId
        }
        db.correctAnswerDao().upsertAll(
            correct.map { CorrectAnswerEntity(id, storedOptionIds[it]) }
        )
    }

    /** The five places the word can sit, one question per place, plus the
     * priority case: one question that has it everywhere at once.
     */
    private suspend fun seedRows() {
        question("q-text", stem = "the tejaji story")
        question("q-wrong-option", options = listOf("Tejaji", "Beta"), correct = listOf(1))
        question("q-right-option", options = listOf("Tejaji", "Beta"), correct = listOf(0))
        question("q-back", back = "because tejaji rode")
        question("q-tags", tags = "tejaji")
        db.passageDao().upsert(
            PassageEntity(
                id = "passage-1",
                categoryId = CAT,
                title = "A passage",
                text = "tejaji is here",
                searchText = "tejaji is here",
                searchTextFolded = "tejaji is here",
                sortOrder = 0
            )
        )
        question("q-passage", passageId = "passage-1")
        question(
            "q-everywhere",
            stem = "tejaji everywhere",
            options = listOf("Tejaji", "Beta"),
            correct = listOf(0),
            back = "tejaji again",
            tags = "tejaji",
            passageId = "passage-1"
        )
    }

    /**
     * The match kinds through the ALL-scope prefilter.
     *
     * This MUST be `searchIncludingOptions`, not `search`: `search` is the
     * QUESTIONS scope, whose predicate deliberately never tests option texts
     * (see its KDoc), so a row whose only occurrence of the term is in an option
     * is not a candidate there at all — the query returns no row for it and the
     * assertion fails on a missing key rather than a wrong label.
     */
    private suspend fun kinds(flags: MatchFieldFlags = allFlags, term: String = "tejaji"): Map<String, Int> =
        db.questionDao()
            .searchIncludingOptions(
                term, term, 50, 0, flags.questionText, flags.options,
                flags.correctOption, flags.back, flags.tags, flags.passage
            )
            .associate { it.question.id to it.matchKind }

    /** The same rows through the QUESTIONS-scope prefilter: no options at all. */
    private suspend fun kindsWithoutOptions(flags: MatchFieldFlags = allFlags): Map<String, Int> =
        db.questionDao()
            .search("tejaji", "tejaji", 50, 0, flags.questionText, flags.options,
                flags.correctOption, flags.back, flags.tags, flags.passage)
            .associate { it.question.id to it.matchKind }

    @Test
    fun eachPlaceIsLabelledWithItsOwnKind() = runBlocking {
        val found = kinds()

        assertEquals(MatchField.QUESTION_TEXT.code, found["q-text"])
        assertEquals(MatchField.OPTIONS.code, found["q-wrong-option"])
        assertEquals(MatchField.CORRECT_OPTION.code, found["q-right-option"])
        assertEquals(MatchField.BACK.code, found["q-back"])
        assertEquals(MatchField.TAGS.code, found["q-tags"])
        assertEquals(MatchField.PASSAGE.code, found["q-passage"])
    }

    @Test
    fun theQuestionTextWinsWhenTheWordIsEverywhere() = runBlocking {
        // Priority order, not first-match-wins: a row that has the word in the
        // stem AND in an option AND in the back AND in a tag AND in the passage
        // is a question ABOUT the word, so the stem decides.
        assertEquals(MatchField.QUESTION_TEXT.code, kinds()["q-everywhere"])
    }

    @Test
    fun theWrongAnswerOptionIsLabelledAnOptionNotTheStem() = runBlocking {
        val row = db.questionDao()
            .searchIncludingOptions(
                "tejaji", "tejaji", 50, 0, allFlags.questionText, allFlags.options,
                allFlags.correctOption, allFlags.back, allFlags.tags, allFlags.passage
            )
            .single { it.question.id == "q-wrong-option" }

        assertEquals(MatchField.OPTIONS.code, row.matchKind)
        assertTrue("the stem really does not mention it", "tejaji" !in row.question.searchTextFolded)
    }

    @Test
    fun theCorrectOptionIsToldApartFromTheOtherOptions() = runBlocking {
        val found = kinds()

        assertEquals(MatchField.CORRECT_OPTION.code, found["q-right-option"])
        // The same word in a row's WRONG answer is still an option match.
        assertEquals(MatchField.OPTIONS.code, found["q-wrong-option"])
    }

    @Test
    fun untickingOptionsRemovesTheOptionOnlyHitButKeepsTheStemHit() = runBlocking {
        val flags = allFlags.copy(options = 0, correctOption = 0)
        val found = kinds(flags)

        assertTrue("the stem hit survives", found.containsKey("q-text"))
        assertEquals(MatchField.QUESTION_TEXT.code, found["q-text"])
        assertTrue("the option-only hit is gone", !found.containsKey("q-wrong-option"))
        assertTrue("the correct-option hit is gone", !found.containsKey("q-right-option"))
    }

    /**
     * The prefilter contract the scope chips are built on: the QUESTIONS-scope
     * statement never tests option texts, so an option-only row is absent from it
     * no matter which fields are ticked. Pinned so the scope derivation cannot
     * quietly widen the QUESTIONS prefilter back into an ALL one.
     */
    @Test
    fun theQuestionsScopePrefilterNeverTestsOptionTexts() = runBlocking {
        val found = kindsWithoutOptions()

        assertTrue("the stem hit survives", found.containsKey("q-text"))
        assertTrue(
            "an option-only row is not a QUESTIONS-scope candidate",
            !found.containsKey("q-wrong-option")
        )
        assertTrue(
            "nor is a correct-option-only row",
            !found.containsKey("q-right-option")
        )
    }

    @Test
    fun untickingOneFieldLeavesTheOtherFivesLabelling() = runBlocking {
        val flags = allFlags.copy(tags = 0)
        val found = kinds(flags)

        assertTrue("the tag hit is gone", !found.containsKey("q-tags"))
        assertEquals(MatchField.QUESTION_TEXT.code, found["q-text"])
        assertEquals(MatchField.BACK.code, found["q-back"])
        assertEquals(MatchField.PASSAGE.code, found["q-passage"])
    }

    @Test
    fun anEmptySelectionMatchesNothingRatherThanEverything() = runBlocking {
        val flags = MatchFieldFlags(0, 0, 0, 0, 0, 0)

        assertTrue(kinds(flags).isEmpty())
    }

    @Test
    fun aFlashcardHasNoOptionsSoCorrectOptionMatchesNothingOfItsOwn() = runBlocking {
        // A card's answer is its BACK, never a correct option: zero options means
        // the correct-option predicate has nothing to join, so the back carries it.
        db.questionDao().upsert(
            QuestionEntity(
                id = "card-1",
                categoryId = CAT,
                text = """[{"type":"text","content":"Who rode?"}]""",
                searchText = "Who rode?",
                searchTextFolded = "who rode?",
                explanation = """[{"type":"text","content":"tejaji rode"}]""",
                backText = "tejaji rode",
                backTextFolded = "tejaji rode",
                tags = "",
                tagsFolded = "",
                difficulty = "MEDIUM",
                marks = 1.0,
                contentHash = "hash-card-1"
            )
        )
        val found = kinds()

        assertEquals("the back, not an option", MatchField.BACK.code, found["card-1"])
    }

    /** Every row still carries its other columns beside the new one. */
    @Test
    fun theRowStillCarriesTheFieldsTheListRenders() = runBlocking {
        val rows: List<QuestionSearchRow> = db.questionDao()
            .searchIncludingOptions(
                "tejaji", "tejaji", 50, 0, allFlags.questionText, allFlags.options,
                allFlags.correctOption, allFlags.back, allFlags.tags, allFlags.passage)

        assertTrue(rows.isNotEmpty())
        val stemRow = rows.single { it.question.id == "q-text" }
        assertEquals(CAT, stemRow.question.categoryId)
        assertEquals("the tejaji story", stemRow.question.searchText)
        assertEquals("the tejaji story", stemRow.question.searchTextFolded)
        assertEquals(MatchField.QUESTION_TEXT.code, stemRow.matchKind)
        val backRow = rows.single { it.question.id == "q-back" }
        assertEquals("because tejaji rode", backRow.question.backText)
        assertEquals(MatchField.BACK.code, backRow.matchKind)
        // Ordering is unchanged: newest rowid first.
        val rowids = rows.map { it.question.id }
        assertTrue(rowids.contains("q-everywhere"))
    }

    // --- B1: a blank query must not label anything --------------------------

    /**
     * The regression guard for the false-label defect: `pagingRefsByCategories`
     * computed the CASE unconditionally, so with `:query = ''` the LIKE became
     * `'%%'` — true of every non-null string — and every row of an unfiltered
     * Browse list was stamped as a question-text hit. Opening a paper, or
     * clearing the search box, put a "matched here" pill on every card.
     *
     * Tested against the browse paging query specifically, because that is the
     * only path that renders rows with no query typed (the global Search screen
     * has nothing to show when the field is blank).
     */
    @Test
    fun aBlankQueryLabelsNothingInTheBrowseList() = runBlocking {
        val rows = browseRows(query = "")

        assertTrue("the seeded rows are all still listed", rows.isNotEmpty())
        assertTrue(
            "every row must come back with matchKind 0: got ${rows.associate { it.id to it.matchKind }}",
            rows.all { it.matchKind == 0 }
        )
    }

    @Test
    fun aBlankQueryStillListsEveryQuestionOfThePaper() = runBlocking {
        val rows = browseRows(query = "")

        // The list itself is unchanged by the guard: only the label is.
        assertEquals(
            setOf(
                "q-text", "q-wrong-option", "q-right-option", "q-back",
                "q-tags", "q-passage", "q-everywhere"
            ),
            rows.map { it.id }.toSet()
        )
    }

    // --- S4: a correct option outranks the other options -------------------

    @Test
    fun theCorrectOptionWinsWhenBothItAndADistractorCarryTheTerm() = runBlocking {
        // One question whose correct option AND whose wrong option both carry
        // the term. The answer-key signal is the more useful of the two, so it
        // must be the label — the distractor must not swallow it.
        question(
            "q-mixed-options",
            stem = "PLAIN stem",
            options = listOf("Tejaji", "Tejaji again"),
            correct = listOf(0)
        )

        val found = kinds()

        assertEquals(MatchField.CORRECT_OPTION.code, found["q-mixed-options"])
    }

    @Test
    fun theWrongOptionIsStillLabelledAnOptionWhenTheCorrectOneIsNot() = runBlocking {
        // The mirror of the mixed case, so the priority is not simply "correct
        // always wins": only the row that HAS a correct-option match ranks there.
        val found = kinds()

        assertEquals(MatchField.OPTIONS.code, found["q-wrong-option"])
    }

    @Test
    fun theQuestionTextStillOutranksBothOptionKinds() = runBlocking {
        // Priority, not field grouping: the stem beats a correct option.
        question(
            "q-text-and-correct",
            stem = "tejaji stem",
            options = listOf("Tejaji", "Beta"),
            correct = listOf(0)
        )

        assertEquals(MatchField.QUESTION_TEXT.code, kinds()["q-text-and-correct"])
    }

    // --- B2: the Browse projection carries the label ----------------------

    /**
     * The gap this closes: Browse renders `MatchField.of(question.matchKind)`
     * from `pagingRefsByCategories` — the projection the pager actually loads —
     * not from `searchIncludingOptions`. Every label above was pinned only
     * through the global-search statement, so the Browse list could have gone
     * back to stamping nothing while these tests stayed green. Assert the six
     * labels on the exact rows Browse renders, with a non-blank query.
     */
    @Test
    fun everyPlaceIsLabelledOnTheBrowseProjection() = runBlocking {
        val found = browseKinds()

        assertEquals(MatchField.QUESTION_TEXT.code, found["q-text"])
        assertEquals(MatchField.OPTIONS.code, found["q-wrong-option"])
        assertEquals(MatchField.CORRECT_OPTION.code, found["q-right-option"])
        assertEquals(MatchField.BACK.code, found["q-back"])
        assertEquals(MatchField.TAGS.code, found["q-tags"])
        assertEquals(MatchField.PASSAGE.code, found["q-passage"])
        assertEquals(MatchField.QUESTION_TEXT.code, found["q-everywhere"])
    }

    @Test
    fun theBrowseProjectionKeepsTheCorrectOptionAheadOfADistractor() = runBlocking {
        // The same standing decision as the search statement, asserted on the
        // projection Browse renders: a row whose correct option AND whose wrong
        // option both carry the term is an answer-key hit, so the distractor
        // must not swallow it.
        question(
            "q-mixed-options",
            stem = "PLAIN stem",
            options = listOf("Tejaji", "Tejaji again"),
            correct = listOf(0)
        )

        assertEquals(MatchField.CORRECT_OPTION.code, browseKinds()["q-mixed-options"])
    }

    @Test
    fun untickingOptionsNarrowsTheBrowseProjectionToTheNonOptionHits() = runBlocking {
        // Unticking the option-text fields is what Browse's filter promises:
        // the option-only and correct-option rows leave the list, the stem,
        // back, tag and passage rows stay, each with its own label.
        val flags = allFlags.copy(options = 0, correctOption = 0)
        val found = browseKinds(flags)

        assertTrue("the option-only hit is gone", !found.containsKey("q-wrong-option"))
        assertTrue("the correct-option hit is gone", !found.containsKey("q-right-option"))
        assertEquals(MatchField.QUESTION_TEXT.code, found["q-text"])
        assertEquals(MatchField.BACK.code, found["q-back"])
        assertEquals(MatchField.TAGS.code, found["q-tags"])
        assertEquals(MatchField.PASSAGE.code, found["q-passage"])
        assertEquals(MatchField.QUESTION_TEXT.code, found["q-everywhere"])
    }

    /**
     * One refresh page of the browse list, so the projection's `matchKind`
     * column can be read exactly as the list reads it. The source is loaded
     * directly rather than through a Pager: these tests want the column, not the
     * paging behaviour.
     */
    private suspend fun browseRows(query: String, flags: MatchFieldFlags = allFlags): List<QuestionRef> {
        val source = db.questionDao().pagingRefsByCategories(
            paperId = PAPER,
            query = QuestionSearch.escapeLike(query.trim().lowercase()),
            noAnswer = 0,
            noExplanation = 0,
            uncategorized = 0,
            categoryFilter = 0,
            categoryFilterRowIdCsv = ",",
            matchQuestionText = flags.questionText,
            matchOptions = flags.options,
            matchCorrectOption = flags.correctOption,
            matchBack = flags.back,
            matchTags = flags.tags,
            matchPassage = flags.passage,
            tagFoldedCsv = "",
            tagMatchAnd = 0,
            tagCount = 0
        )
        val result = source.load(
            androidx.paging.PagingSource.LoadParams.Refresh<Int>(null, 200, false)
        )
        return (result as? androidx.paging.PagingSource.LoadResult.Page)?.data.orEmpty()
    }

    /** The Browse projection's match kinds, keyed by question id. */
    private suspend fun browseKinds(
        flags: MatchFieldFlags = allFlags,
        query: String = "tejaji"
    ): Map<String, Int> = browseRows(query = query, flags = flags).associate { it.id to it.matchKind }

    // --- answer keys are (questionId, optionId), never optionId alone -------

    /**
     * The reported case, reduced to two rows of one paper: A's "Mayor" is a
     * distractor, B's answer key is the same option id but B's option text does
     * not contain the word. Joining `correct_answers` on the option id alone
     * borrows B's key and labels A as a correct-option hit.
     */
    private suspend fun seedReusedOptionId() {
        question(
            "q-reused-distractor",
            options = listOf("Mayor", "Beta"),
            correct = listOf(1),
            optionIds = listOf(SHARED_OPTION_ID, "opt-reused-distractor-1")
        )
        question(
            "q-reused-correct",
            options = listOf("Executive Officer", "Gamma"),
            correct = listOf(0),
            optionIds = listOf(SHARED_OPTION_ID, "opt-reused-correct-1")
        )
    }

    @Test
    fun aCorrectOptionOnlySearchCannotBorrowAnotherQuestionsKey() = runBlocking {
        seedReusedOptionId()
        val found = kinds(MatchFieldFlags.of(MatchField.CORRECT_OPTION), term = "mayor")

        assertTrue(
            "a distractor must not match on another question's key: $found",
            !found.containsKey("q-reused-distractor")
        )
        assertTrue(
            "no row may carry a non-correct label under a correct-only filter",
            found.values.all { it == MatchField.CORRECT_OPTION.code }
        )
    }

    @Test
    fun aReusedOptionIdIsLabelledAnOptionNotACorrectOptionInSearch() = runBlocking {
        seedReusedOptionId()

        assertEquals(
            "the only 'mayor' in A is a distractor",
            MatchField.OPTIONS.code, kinds(term = "mayor")["q-reused-distractor"]
        )
        assertEquals(
            "a real answer key keeps its own label",
            MatchField.CORRECT_OPTION.code, kinds()["q-right-option"]
        )
    }

    @Test
    fun anOptionsOnlyPrefilterCannotBorrowAnotherQuestionsKey() = runBlocking {
        seedReusedOptionId()
        val flags = MatchFieldFlags.of(MatchField.CORRECT_OPTION)

        // This prefilter has its own option-id-only correct-answer EXISTS,
        // separate from the CASE arm pinned by the tests above.
        val rows = db.questionDao().searchOptionsOnly(
            "mayor", "mayor", 50, 0, flags.questionText, flags.options,
            flags.correctOption, flags.back, flags.tags, flags.passage
        )

        assertTrue(
            "the reused id is not a key on the distractor's question",
            rows.none { it.question.id == "q-reused-distractor" }
        )
    }

    @Test
    fun aReusedOptionIdIsLabelledAnOptionOnTheBrowseProjection() = runBlocking {
        seedReusedOptionId()

        assertEquals(
            "Browse renders the same label as Search",
            MatchField.OPTIONS.code, browseKinds(query = "mayor")["q-reused-distractor"]
        )
        assertEquals(
            "a real answer key keeps its own label on Browse too",
            MatchField.CORRECT_OPTION.code, browseKinds()["q-right-option"]
        )
    }

    private data class BrowseIdPaths(
        val count: Int,
        val ids: List<String>,
        val firstId: String?,
        val indexOfFirst: Int
    )

    /** The count and the three id-only browse paths over the same filter. */
    private suspend fun browseIdPaths(
        query: String,
        flags: MatchFieldFlags = allFlags
    ): BrowseIdPaths {
        val q = QuestionSearch.escapeLike(query.trim().lowercase())
        val dao = db.questionDao()
        val count = dao.countBrowseIds(
            paperId = PAPER, query = q, noAnswer = 0, noExplanation = 0,
            uncategorized = 0, categoryFilter = 0, categoryFilterRowIdCsv = ",",
            matchQuestionText = flags.questionText, matchOptions = flags.options,
            matchCorrectOption = flags.correctOption, matchBack = flags.back,
            matchTags = flags.tags, matchPassage = flags.passage, tagFoldedCsv = "", tagMatchAnd = 0, tagCount = 0
        )
        val ids = dao.browseIdsByCategories(
            paperId = PAPER, query = q, noAnswer = 0, noExplanation = 0,
            uncategorized = 0, categoryFilter = 0, categoryFilterRowIdCsv = ",",
            matchQuestionText = flags.questionText, matchOptions = flags.options,
            matchCorrectOption = flags.correctOption, matchBack = flags.back,
            matchTags = flags.tags, matchPassage = flags.passage, tagFoldedCsv = "", tagMatchAnd = 0, tagCount = 0
        )
        val firstId = dao.browseIdAtIndex(
            offset = 0, paperId = PAPER, query = q, noAnswer = 0, noExplanation = 0,
            uncategorized = 0, categoryFilter = 0, categoryFilterRowIdCsv = ",",
            matchQuestionText = flags.questionText, matchOptions = flags.options,
            matchCorrectOption = flags.correctOption, matchBack = flags.back,
            matchTags = flags.tags, matchPassage = flags.passage, tagFoldedCsv = "", tagMatchAnd = 0, tagCount = 0
        )
        val indexOfFirst = if (firstId == null) -1 else dao.browseIndexBefore(
            anchorId = firstId, paperId = PAPER, query = q, noAnswer = 0, noExplanation = 0,
            uncategorized = 0, categoryFilter = 0, categoryFilterRowIdCsv = ",",
            matchQuestionText = flags.questionText, matchOptions = flags.options,
            matchCorrectOption = flags.correctOption, matchBack = flags.back,
            matchTags = flags.tags, matchPassage = flags.passage, tagFoldedCsv = "", tagMatchAnd = 0, tagCount = 0
        )
        return BrowseIdPaths(count, ids, firstId, indexOfFirst)
    }

    @Test
    fun theBrowseIdPathsTreatAReusedOptionIdAsAnOptionHit() = runBlocking {
        seedReusedOptionId()
        val paths = browseIdPaths("mayor")

        assertEquals(1, paths.count)
        assertEquals(listOf("q-reused-distractor"), paths.ids)
        assertEquals("q-reused-distractor", paths.firstId)
        assertEquals(0, paths.indexOfFirst)
    }

    @Test
    fun aCorrectOptionOnlyBrowseExcludesABorrowedKeyOnEveryIdPath() = runBlocking {
        seedReusedOptionId()
        val flags = MatchFieldFlags.of(MatchField.CORRECT_OPTION)

        assertTrue("the paged row is gone", browseRows("mayor", flags).isEmpty())
        val paths = browseIdPaths("mayor", flags)
        assertEquals(0, paths.count)
        assertTrue(paths.ids.isEmpty())
        assertNull(paths.firstId)
    }

    private companion object {
        const val PAPER = "match-kind-paper"
        const val CAT = "match-kind-cat"
        const val SHARED_OPTION_ID = "shared-option"
    }
}
