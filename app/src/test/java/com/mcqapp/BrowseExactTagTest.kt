package com.mcqapp

import android.content.Context
import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.repository.BrowseListFilter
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
 * The exact tag is a SECOND filter axis over the whole Browse result set, not
 * a LIKE on the search term's tag CSV. It narrows all five reads that describe
 * the list — page, count, Select all, id-at-index and anchor index — by the
 * same folded identity the `question_tags` index stores.
 *
 * Robolectric opens a real SQLite database, so this class runs on x86_64 CI
 * only; the pure-JVM snapshot/route guards live in BrowseTagFilterPersistenceTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowseExactTagTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repository = McqRepository(db, context)
        runBlocking {
            db.paperDao().insertIgnore(PaperEntity(id = "p1", title = "Paper"))
            db.categoryDao().upsert(CategoryEntity(id = "c1", paperId = "p1", title = "Alpha", sortOrder = 0))
            db.categoryDao().upsert(CategoryEntity(id = "c2", paperId = "p1", title = "Beta", sortOrder = 1))
        }
    }

    @After
    fun tearDown() = db.close()

    private fun save(id: String, categoryId: String, tags: List<String>) = runBlocking {
        repository.saveQuestion(
            Question(
                id = id,
                categoryId = categoryId,
                text = "Question $id",
                options = listOf(QuestionOption("a", "Option $id")),
                correctOptionIds = setOf("a"),
                tags = tags
            )
        )
    }

    private fun scope(
        query: String = "",
        filter: BrowseListFilter = BrowseListFilter.ALL,
        categoryFilterIds: Set<String>? = null,
        tag: String = ""
    ): McqRepository.BrowseScope = McqRepository.BrowseScope.of(
        paperId = "p1",
        query = query,
        filter = filter,
        categoryFilterIds = categoryFilterIds,
        tag = tag
    )

    private suspend fun pagedOrder(s: McqRepository.BrowseScope): List<String> =
        walkPaging(2, { repository.browseRefsSource(s, repository.browseCategoryRowIdCsv(s)) }) { key ->
            if (key == null) PagingSource.LoadParams.Refresh(null, 2, false)
            else PagingSource.LoadParams.Append(key, 2, false)
        }.map { it.id }

    @Test
    fun allFiveBrowseReadsAgreeOnTheExactTagScope() = runBlocking {
        save("q1", "c1", listOf("Algebra"))
        save("q2", "c1", listOf("algebra", "Geometry"))
        save("q3", "c2", listOf("Algebra"))
        save("q4", "c2", listOf("Trigonometry"))

        val s = scope(tag = " Algebra ")
        assertEquals("algebra", TagNormalizer.fold(" Algebra "))
        assertEquals(1, s.tagCount)
        assertEquals(",algebra,", s.tagFoldedCsv)
        assertEquals(0, s.tagMatchAnd)
        val expected = listOf("q1", "q2", "q3")
        assertEquals(expected, pagedOrder(s))
        assertEquals(expected, repository.browseFilteredIds(s))
        assertEquals(expected.size, repository.browseFilteredCount(s))
        expected.forEachIndexed { index, id ->
            assertEquals("id at $index", id, repository.browseFilteredIdAt(index, s))
            assertEquals("index of $id", index, repository.browseFilteredIndexOf(id, s))
        }
        assertEquals(null, repository.browseFilteredIdAt(expected.size, s))

        // A blank tag is not an empty tag: it disables the axis entirely.
        val all = scope()
        assertEquals(listOf("q1", "q2", "q3", "q4"), pagedOrder(all))
        assertEquals(listOf("q1", "q2", "q3", "q4"), repository.browseFilteredIds(all))
        assertEquals(4, repository.browseFilteredCount(all))

        // The chip's display spelling comes from the index's deterministic
        // MIN(tag), never from the folded identity used to filter.
        val count = repository.tagCountsForStudyScope("p1", emptyList())
            .first { it.tagFolded == "algebra" }
        assertEquals("Algebra", count.tag)
        assertEquals(3, count.count)
    }

    @Test
    fun foldedIdentityIsExactNotASubstringAndCombinesWithTheOtherAxes() = runBlocking {
        save("q-java", "c1", listOf("Java"))
        save("q-js", "c1", listOf("JavaScript"))
        save("q-cafe", "c2", listOf("CAFÉ"))
        save("q-java-2", "c2", listOf("java"))

        assertEquals(listOf("q-java", "q-java-2"), pagedOrder(scope(tag = "java")))
        assertEquals(listOf("q-cafe"), pagedOrder(scope(tag = " café ")))
        assertEquals(emptyList<String>(), repository.browseFilteredIds(scope(tag = "jav")))

        // The tag is independent of, and intersects, the other filter axes.
        assertEquals(
            listOf("q-java-2"),
            repository.browseFilteredIds(scope(categoryFilterIds = setOf("c2"), tag = "JAVA"))
        )
        assertEquals(
            listOf("q-cafe"),
            repository.browseFilteredIds(scope(query = "café", tag = "CAFÉ"))
        )
        assertEquals(
            listOf("q-js"),
            repository.browseFilteredIds(scope(filter = BrowseListFilter.ALL, tag = "javascript"))
        )
    }

    @Test
    fun addingATagToTheSelectionReportsChangedRowsAndIsFoldedIdempotent() = runBlocking {
        save("q1", "c1", listOf("Algebra"))
        save("q2", "c1", emptyList())
        save("q3", "c2", listOf("Geometry"))
        save("q4", "c2", emptyList())
        val selected = setOf("q1", "q2", "q3")

        val changed = repository.addTagToQuestions(selected, "Review")
        assertEquals("only the selected rows change", 3, changed)

        val again = repository.addTagToQuestions(selected, " review ")
        assertEquals("a folded twin of the same tag changes nothing", 0, again)

        val byTag = repository.browseFilteredIds(scope(tag = "REVIEW"))
        assertEquals(listOf("q1", "q2", "q3"), byTag)
        assertTrue("the unselected row was not tagged", "q4" !in byTag)
        val stored = repository.getQuestionsByIds(selected.toList()).associateBy { it.id }
        assertEquals(listOf("Algebra", "Review"), stored.getValue("q1").tags)
        assertEquals(listOf("Review"), stored.getValue("q2").tags)
        assertEquals(listOf("Geometry", "Review"), stored.getValue("q3").tags)
    }
}
