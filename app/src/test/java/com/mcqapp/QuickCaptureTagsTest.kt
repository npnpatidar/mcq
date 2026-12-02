package com.mcqapp

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.repository.McqRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Quick capture's tag field is the same CSV the editor, the CSV readers and
 * every tag query parse back into a list. `listOf(tag.trim())` treated the
 * whole field as one label, so "a, b" was stored as a single tag — its
 * identity the literal string "a, b" — while the CSV reader split it back
 * into two and the index held one row. The write must go through the shared
 * parser.
 *
 * Of the three cases below, only the comma-separated one fails on the old
 * behaviour (CSV "a, b" with one index row); the blank-field and single-tag
 * cases guard what the shared parser must NOT do — invent a blank tag, or
 * change a field that was already one tag.
 *
 * Robolectric opens a real SQLite database, so this runs on x86_64 CI only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class QuickCaptureTagsTest {

    private lateinit var repository: McqRepository

    @Before
    fun setup() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>() as McqApplication
        repository = app.repository
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper("p1")
    }

    /** Pumps the main looper until [condition] holds; the write is async. */
    private fun pumpUntil(condition: () -> Boolean) {
        val looper = android.os.Looper.getMainLooper()
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            shadowOf(looper).runToEndOfTasks()
            Thread.sleep(20)
        }
    }

    /**
     * Saves one snippet and waits for its row, returning the stored `tags` CSV
     * beside the exact-tag index's labels. Those are the two surfaces that
     * disagreed: the CSV reader splits on commas, the index does not.
     */
    private fun capture(tag: String): Pair<String, List<String>> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = com.mcqapp.ui.library.LibraryViewModel(app)
        vm.saveQuickCapture(
            paperId = "p1",
            paperTitle = "Paper",
            categoryId = "c1",
            categoryTitle = "Cat",
            front = "What is 2 + 2?",
            back = "4",
            tag = tag
        )
        var row: QuestionEntity? = null
        pumpUntil {
            row = runBlocking {
                repository.db().questionDao()
                    .getByIdsChunked(repository.getQuestionsForPaper("p1").map { it.id })
                    .singleOrNull()
            }
            row != null
        }
        assertTrue("the captured question never landed", row != null)
        val stored = row!!
        return stored.tags to runBlocking {
            repository.db().questionTagDao().tagsForQuestions(listOf(stored.id)).map { it.tag }
        }
    }

    @Test
    fun aCommaSeparatedTagFieldIsStoredAsTwoTags() = runBlocking {
        val (csv, indexed) = capture("a, b")

        assertEquals("a,b", csv)
        assertEquals(listOf("a", "b"), indexed)
    }

    @Test
    fun aBlankTagFieldTagsNothing() = runBlocking {
        val (csv, indexed) = capture("   ")

        assertEquals("", csv)
        assertTrue("a whitespace field must not become one blank tag", indexed.isEmpty())
    }

    @Test
    fun aSingleTagFieldStaysOneTag() = runBlocking {
        val (csv, indexed) = capture("polity")

        assertEquals("polity", csv)
        assertEquals(listOf("polity"), indexed)
    }
}
