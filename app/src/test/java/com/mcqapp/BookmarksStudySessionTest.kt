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

    private fun question(id: String, categoryId: String = "c1") = Question(
        id = id,
        categoryId = categoryId,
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

    @Test
    fun scopedPoolResolutionCannotNarrowTheGlobalBookmarksField() = runBlocking {
        // q1/q2 are bookmarked in paper A, q3 in paper B. The header icon reads
        // [StudyUiState.bookmarked], which must stay global even though this
        // sitting's drill is only the paper-A pool.
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        repository.ensurePaperAndCategory("p2", "Other", "c2", "Cat")
        repository.saveQuestion(question("q1"))
        repository.saveQuestion(question("q2"))
        repository.saveQuestion(question("q3", categoryId = "c2"))
        repository.toggleBookmark("q1")
        repository.toggleBookmark("q2")
        repository.toggleBookmark("q3")

        val viewModel = StudyViewModel(app, "p1", bookmarks = true)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.current != null
        })
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.bookmarked == setOf("q1", "q2", "q3")
        })

        // Land one grade so the restart below has a real state to transition
        // from: `reviewed` drops 1 -> 0 only once that restart has actually run
        // (restart is async on the IO session scope).
        val first = viewModel.state.value.current!!.questionId
        viewModel.toggleOption("$first-a")
        viewModel.check()
        viewModel.next()
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.reviewed == 1
        })

        // "Study again" re-resolves the scoped pool. The old code wrote that
        // pool back into [StudyUiState.bookmarked], dropping q3; the field must
        // survive a fresh resolution. Wait for the 1 -> 0 reset before reading
        // the field, so the assertion is synchronised with the IO restart.
        viewModel.restart()
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.reviewed == 0 && viewModel.state.value.current != null
        })
        assertEquals(setOf("q1", "q2", "q3"), viewModel.state.value.bookmarked)

        // A bookmark removed mid-sitting is still skipped by the live filter.
        val served = viewModel.state.value.current!!.questionId
        val removed = if (served == "q1") "q2" else "q1"
        repository.toggleBookmark(removed)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            removed !in viewModel.state.value.bookmarked
        })
        viewModel.toggleOption("$served-a")
        viewModel.check()
        viewModel.next()
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.finished && viewModel.state.value.current == null
        })
        assertEquals(1, viewModel.state.value.reviewed)

        // Emptying the in-scope pool keeps the bookmarks empty reason, while the
        // field still holds the paper-B id instead of the paper-scoped pool.
        // `reviewed` is 1 here, so waiting for it to reset AND the empty reason
        // to appear is a genuine post-restart transition; the stale state left
        // by the grade above already has finished/current in the expected shape.
        repository.toggleBookmark(served)
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.bookmarked == setOf("q3")
        })
        viewModel.restart()
        assertTrue("state=${viewModel.state.value}", awaitCondition {
            viewModel.state.value.reviewed == 0 &&
                viewModel.state.value.finished &&
                viewModel.state.value.current == null &&
                viewModel.state.value.emptyReason == EmptyReason.NoBookmarksInScope
        })
        assertEquals(EmptyReason.NoBookmarksInScope, viewModel.state.value.emptyReason)
        assertEquals(setOf("q3"), viewModel.state.value.bookmarked)
    }
}
