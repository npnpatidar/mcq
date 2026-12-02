package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.TagNormalizer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Tags screen's all-papers census has no paper argument: these guards pin
 * the two properties that make it safe — one count per question even when its
 * CSV wrote several spellings of one folded tag, and a breakdown that sums
 * back to the census total. Robolectric needs real SQLite, so this class runs
 * on x86_64 CI only; the pure-JVM route guards run on every host.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagCensusTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = McqRepository(db, context)
        runBlocking {
            db.paperDao().insertIgnore(PaperEntity(id = "p1", title = "First Paper"))
            db.paperDao().insertIgnore(PaperEntity(id = "p2", title = "Second Paper"))
            db.paperDao().insertIgnore(PaperEntity(id = "p3", title = "Tagless Paper"))
            listOf(
                CategoryEntity(id = "c1", paperId = "p1", title = "One", sortOrder = 0),
                CategoryEntity(id = "c2", paperId = "p1", title = "Two", sortOrder = 1),
                CategoryEntity(id = "c3", paperId = "p2", title = "Three", sortOrder = 0),
                CategoryEntity(id = "c4", paperId = "p3", title = "Four", sortOrder = 0)
            ).forEach { db.categoryDao().upsert(it) }
        }
    }

    @After
    fun tearDown() = db.close()

    private fun mcq(id: String, categoryId: String, tags: List<String>) = Question(
        id = id,
        categoryId = categoryId,
        text = "Question $id",
        options = listOf(QuestionOption("$id-a", "A"), QuestionOption("$id-b", "B")),
        correctOptionIds = setOf("$id-a"),
        tags = tags
    )

    private fun card(id: String, categoryId: String, tags: List<String>) = Question(
        id = id,
        categoryId = categoryId,
        text = "Front $id",
        options = emptyList(),
        correctOptionIds = emptySet(),
        explanation = "Back $id",
        tags = tags
    )

    private suspend fun seed() {
        // Five spellings of one identity must count five QUESTIONS, not five
        // tag rows: q1's CSV repeats "Algebra" twice in different case.
        repository.saveQuestion(mcq("q1", "c1", listOf("Algebra", " ALGEBRA ", "algebra")))
        repository.saveQuestion(mcq("q2", "c1", listOf("algebra", "Biology")))
        repository.saveQuestion(mcq("q3", "c2", listOf("Algebra")))
        repository.saveQuestion(mcq("q4", "c3", listOf(" algebra ", "Chemistry")))
        // A flashcard is still a tagged question, though tests exclude it.
        repository.saveQuestion(card("q5", "c3", listOf("Algebra")))
        repository.saveQuestion(mcq("q6", "c3", listOf("Zeta")))
        // p3 has a category and a paper but no tags at all.
        repository.saveQuestion(mcq("q7", "c4", emptyList()))
    }

    @Test
    fun theCensusCountsEachQuestionOnceAndMergesFoldedVariants() = runBlocking {
        seed()
        val rows = repository.allPapersTagCensus()
        assertEquals(
            listOf("algebra" to 5, "biology" to 1, "chemistry" to 1, "zeta" to 1),
            rows.map { it.tagFolded to it.count }
        )
        // The authored display spelling is stable and is not the folded key.
        assertEquals("Algebra", rows.first { it.tagFolded == "algebra" }.tag)
        assertEquals("algebra", TagNormalizer.fold(" ALGEBRA "))
    }

    @Test
    fun theCensusIsOrderedByCountThenFoldedIdentity() = runBlocking {
        seed()
        val rows = repository.allPapersTagCensus()
        val keys = rows.map { it.tagFolded }
        assertEquals(listOf("algebra", "biology", "chemistry", "zeta"), keys)
        assertEquals(listOf(5, 1, 1, 1), rows.map { it.count })
        // A total order is defined even for ties, so paging never reshuffles.
        assertEquals(keys.drop(1).sorted(), keys.drop(1))
    }

    @Test
    fun thePaperBreakdownSumsToTheCensusTotalAndIgnoresTaglessPapers() = runBlocking {
        seed()
        val total = repository.allPapersTagCensus().first { it.tagFolded == "algebra" }.count
        assertEquals(
            listOf(
                TagPaperCount("p1", "First Paper", 3, 3),
                TagPaperCount("p2", "Second Paper", 2, 1)
            ),
            repository.tagBreakdownByPaper("algebra")
        )
        assertEquals(total, repository.tagBreakdownByPaper("algebra").sumOf { it.count })
        assertTrue("a tagless paper must not appear", repository.tagBreakdownByPaper("algebra").none { it.paperId == "p3" })

        // The breakdown takes the census's folded identity verbatim; a raw
        // spelling is not a second lookup key.
        assertEquals(5, repository.tagBreakdownByPaper("algebra").sumOf { it.count })
        assertTrue(repository.tagBreakdownByPaper("Algebra").isEmpty())
        assertTrue(repository.tagBreakdownByPaper("does-not-exist").isEmpty())
    }

    @Test
    fun theBreakdownSeparatesTestableMcqsFromFlashcardsInTheSameTag() = runBlocking {
        seed()
        val rows = repository.tagBreakdownByPaper("algebra")
        // p2's algebra questions are q4 (MCQ) and q5 (flashcard): the census
        // total is both, but Test may sample only the MCQ.
        assertEquals(2, rows.first { it.paperId == "p2" }.count)
        assertEquals(1, rows.first { it.paperId == "p2" }.mcqCount)
        assertEquals(3, rows.first { it.paperId == "p1" }.mcqCount)
        assertEquals(4, rows.sumOf { it.mcqCount })
    }
}
