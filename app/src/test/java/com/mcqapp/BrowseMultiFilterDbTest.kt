package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.CorrectAnswerEntity
import com.mcqapp.data.local.OptionEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.MatchField
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowseMultiFilterDbTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = McqRepository(db, context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seed() {
        db.paperDao().insertIgnore(PaperEntity(id = "p1", title = "P1"))
        db.categoryDao().upsert(CategoryEntity(id = "c1", paperId = "p1", title = "Cat 1", sortOrder = 0))
        db.categoryDao().upsert(CategoryEntity(id = "c2", paperId = "p1", title = "Uncategorized", sortOrder = 1))

        // q1: has answer + explanation
        db.questionDao().upsert(
            QuestionEntity(
                id = "q1",
                categoryId = "c1",
                text = "Q1",
                searchText = "Q1",
                searchTextFolded = "q1",
                explanation = "exp",
                backText = "exp",
                backTextFolded = "exp",
                tagsFolded = "",
                sortOrder = 0
            )
        )
        db.optionDao().upsertAll(
            listOf(OptionEntity(id = "q1o1", questionId = "q1", text = "A", searchText = "A", searchTextFolded = "a", sortOrder = 0))
        )
        db.correctAnswerDao().upsertAll(listOf(CorrectAnswerEntity(questionId = "q1", optionId = "q1o1")))

        // q2: no answer (has options but no correct answer)
        db.questionDao().upsert(
            QuestionEntity(
                id = "q2",
                categoryId = "c1",
                text = "Q2",
                searchText = "Q2",
                searchTextFolded = "q2",
                explanation = "exp2",
                backText = "exp2",
                backTextFolded = "exp2",
                tagsFolded = "",
                sortOrder = 1
            )
        )
        db.optionDao().upsertAll(
            listOf(OptionEntity(id = "q2o1", questionId = "q2", text = "A", searchText = "A", searchTextFolded = "a", sortOrder = 0))
        )

        // q3: no explanation
        db.questionDao().upsert(
            QuestionEntity(
                id = "q3",
                categoryId = "c1",
                text = "Q3",
                searchText = "Q3",
                searchTextFolded = "q3",
                explanation = "",
                backText = "",
                backTextFolded = "",
                tagsFolded = "",
                sortOrder = 2
            )
        )
        db.optionDao().upsertAll(
            listOf(OptionEntity(id = "q3o1", questionId = "q3", text = "A", searchText = "A", searchTextFolded = "a", sortOrder = 0))
        )
        db.correctAnswerDao().upsertAll(listOf(CorrectAnswerEntity(questionId = "q3", optionId = "q3o1")))

        // q4: uncategorized category title
        db.questionDao().upsert(
            QuestionEntity(
                id = "q4",
                categoryId = "c2",
                text = "Q4",
                searchText = "Q4",
                searchTextFolded = "q4",
                explanation = "exp4",
                backText = "exp4",
                backTextFolded = "exp4",
                tagsFolded = "",
                sortOrder = 0
            )
        )
        db.optionDao().upsertAll(
            listOf(OptionEntity(id = "q4o1", questionId = "q4", text = "A", searchText = "A", searchTextFolded = "a", sortOrder = 0))
        )
        db.correctAnswerDao().upsertAll(listOf(CorrectAnswerEntity(questionId = "q4", optionId = "q4o1")))

        repository.addTagToQuestions(setOf("q1", "q2"), "math")
        repository.addTagToQuestions(setOf("q1", "q3"), "science")
        repository.addTagToQuestions(setOf("q4"), "history")
    }

    private fun browseIds(
        cardFilters: Set<BrowseListFilter> = emptySet(),
        tagFoldeds: Set<String> = emptySet(),
        tagMatchAnd: Boolean = false
    ): List<String> = runBlocking {
        val scope = McqRepository.BrowseScope.of(
            paperId = "p1",
            query = "",
            cardFilters = cardFilters,
            categoryFilterIds = null,
            matchFields = MatchField.All,
            tagFoldeds = tagFoldeds,
            tagMatchAnd = tagMatchAnd
        )
        repository.browseFilteredIds(scope)
    }

    @Test
    fun cardFiltersCombineAsOr() = runBlocking {
        seed()
        val ids = browseIds(cardFilters = setOf(BrowseListFilter.NO_ANSWER, BrowseListFilter.UNCATEGORIZED))
        assertEquals(listOf("q2", "q4"), ids.sorted())
    }

    @Test
    fun emptyCardFiltersReturnsAll() = runBlocking {
        seed()
        val ids = browseIds(cardFilters = emptySet())
        assertEquals(listOf("q1", "q2", "q3", "q4"), ids.sorted())
    }

    @Test
    fun multiTagOrMatchesAny() = runBlocking {
        seed()
        val ids = browseIds(tagFoldeds = setOf("math", "history"))
        assertEquals(listOf("q1", "q2", "q4"), ids.sorted())
    }

    @Test
    fun multiTagAndMatchesAll() = runBlocking {
        seed()
        val ids = browseIds(tagFoldeds = setOf("math", "science"), tagMatchAnd = true)
        assertEquals(listOf("q1"), ids)
    }

    @Test
    fun singleTagStillWorks() = runBlocking {
        seed()
        val ids = browseIds(tagFoldeds = setOf("science"))
        assertEquals(listOf("q1", "q3"), ids.sorted())
    }
}
