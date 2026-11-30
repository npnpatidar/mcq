package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.ui.study.EmptyReason
import com.mcqapp.ui.study.StudyViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * G09: "save to study later" must feed FSRS. The Bookmarks study scope reuses
 * the id-based queue, so a saved card is served and graded exactly as it would
 * be in a whole-paper sitting, and unsaving it changes the pool.
 *
 * Robolectric + the real repository/database: like every DB-backed test this
 * runs on CI's x86_64 runners, not on the ARM64 host.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BookmarksStudySessionTest {

    private val app get() = ApplicationProvider.getApplicationContext<Context>() as McqApplication
    private val repository get() = app.repository

    @After
    fun tearDown() {
        AppDatabase::class.java
            .getDeclaredField("INSTANCE")
            .apply { isAccessible = true }
            .set(null, null)
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Runs the main looper until [condition] holds, or gives up. */
    private fun awaitCondition(condition: () -> Boolean): Boolean {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return true
            Thread.sleep(5)
        }
        return condition()
    }

    private fun question(id: String) = Question(
        id = id,
        categoryId = "c1",
        text = "Bookmark study question $id?",
        options = listOf(QuestionOption("$id-a", "A"), QuestionOption("$id-b", "B")),
        correctOptionIds = setOf("$id-a")
    )

    private suspend fun seed(vararg ids: String) {
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        ids.forEach { repository.saveQuestion(question(it)) }
    }

    @Test
    fun aBookmarkedCardIsServedAndGradedNormally() = runBlocking {
        seed("q1", "q2")
        repository.toggleBookmark("q1")

        val viewModel = StudyViewModel(app, "p1", bookmarks = true)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.current != null
        })
        assertEquals("q1", viewModel.state.value.current?.questionId)
        assertTrue(
            "a card that was not saved must never enter the bookmarks pool",
            awaitCondition { viewModel.state.value.current?.questionId != "q2" }
        )

        // Simplified grading from the answer — the exact path a whole-paper
        // sitting uses. The grade must write the card's real schedule and log.
        viewModel.toggleOption("q1-a")
        viewModel.check()
        assertTrue(viewModel.state.value.revealed)
        assertEquals(ReviewGrade.GOOD, viewModel.state.value.pendingGrade)
        viewModel.next()

        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.reviewed == 1
        })
        assertNotNull(repository.cardState("p1", "q1"))
        assertEquals(1, repository.db().reviewLogDao().historyForQuestion("q1").size)
    }

    @Test
    fun aBookmarkRemovedWhileTheSittingIsOpenLeavesThePool() = runBlocking {
        seed("q1", "q2")
        repository.toggleBookmark("q1")
        repository.toggleBookmark("q2")

        val viewModel = StudyViewModel(app, "p1", bookmarks = true)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.current != null
        })
        // Both saved cards are eligible; which one is served first depends on
        // the bookmark index's recency order, which is not the point here.
        val served = viewModel.state.value.current!!.questionId
        val unsaved = if (served == "q1") "q2" else "q1"

        // The live observer at :188/:539 must drop the other card from
        // membership even though the drill snapshot still holds it.
        repository.toggleBookmark(unsaved)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            unsaved !in viewModel.state.value.bookmarked
        })

        viewModel.toggleOption("$served-a")
        viewModel.check()
        viewModel.next()
        assertTrue(
            "state=${viewModel.state.value} — the unsaved card must not be served",
            awaitCondition {
                viewModel.state.value.finished && viewModel.state.value.current == null
            }
        )
        assertEquals(1, viewModel.state.value.reviewed)
        assertNull(viewModel.state.value.current)
    }

    @Test
    fun removingEveryBookmarkMakesTheEmptyStateNameTheBookmarksScope() = runBlocking {
        seed("q1")
        repository.toggleBookmark("q1")

        val viewModel = StudyViewModel(app, "p1", bookmarks = true)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.current?.questionId == "q1"
        })

        repository.toggleBookmark("q1")
        assertTrue(awaitCondition { viewModel.state.value.bookmarked.isEmpty() })
        viewModel.restart()

        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.finished && viewModel.state.value.current == null
        })
        assertEquals(EmptyReason.NoBookmarksInScope, viewModel.state.value.emptyReason)
    }
}
