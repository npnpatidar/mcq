package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.data.repository.SuspendStore
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.ui.study.StudyViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Deleting a hidden card from the suspended list.
 *
 * The delete takes the whole card with it: the question, its schedule, its
 * review history and its lifetime aggregate. That is not a guarantee against
 * a ghost forever: a later attempt deletion can recompute `question_stats`
 * from the surviving `question_results` rows. The suspended list is re-read
 * in the same call, so the dialog and the header count agree with the bank.
 *
 * Failure cases use the same seam as [SessionLoadFailureTest]: `AppDatabase`
 * caches its instance in a process-wide `INSTANCE`, so the closed handle is
 * cleared after each test; otherwise it would poison every other test sharing
 * this JVM.
 *
 * Robolectric + the process-wide database; CI (x86_64) is authoritative.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class StudySuspendDeleteTest {

    private val app get() = ApplicationProvider.getApplicationContext<Context>() as McqApplication
    private val repository get() = app.repository

    @get:Rule
    val settingsReset = SettingsResetRule()

    @get:Rule
    val watchdog = HangWatchdogRule(seconds = 120)

    @Before
    fun clearPaper(): Unit = runBlocking {
        repository.deletePaper("p1")
    }

    @After
    fun cleanup() {
        // A failure test closes the process-wide handle, so "is it open?" is
        // not a usable guard: Room can report the database open while its
        // connection pool is already shut, and the delete then throws from
        // teardown. Drop the cached instance and clean through a handle that
        // was opened for this cleanup; the seeded paper id is shared with
        // other tests, so its rows must not leak.
        try {
            AppDatabase.restoreInstanceForTests(null)
            try {
                val fresh = AppDatabase.get(app)
                try {
                    runBlocking { McqRepository(fresh, app).deletePaper("p1") }
                } finally {
                    fresh.close()
                }
            } catch (e: Exception) {
                // Reopening can fail if the file is still recovering; teardown
                // must never fail a test, so a cleanup that cannot run is let
                // go (the rows die with this test's database directory).
            }
        } finally {
            try {
                AppDatabase.restoreInstanceForTests(null)
            } finally {
                shadowOf(Looper.getMainLooper()).idle()
            }
        }
    }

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
        text = "Question $id?",
        options = listOf(QuestionOption("$id-a", "A"), QuestionOption("$id-b", "B")),
        correctOptionIds = setOf("$id-a")
    )

    private suspend fun seed() {
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        repository.saveQuestion(question("q1"))
        repository.saveQuestion(question("q2"))
    }

    private fun db(): AppDatabase = AppDatabase.get(app.applicationContext)

    /**
     * A ViewModel whose first load has settled. Its load also writes
     * `suspendedCount`, so a test that read the count while it lagged could
     * see a snapshot from before its own fixtures.
     */
    private fun loadedViewModel(): StudyViewModel {
        val vm = StudyViewModel(app, "p1")
        assertTrue(
            "the initial session load must finish before the count is read",
            awaitCondition { !vm.state.value.loading }
        )
        return vm
    }

    /**
     * The delete path: the hidden question and everything that belonged to it
     * are gone, and the suspended list follows.
     */
    @Test
    fun deletingASuspendedCardTakesItsScheduleAndHistoryWithIt() {
        runBlocking { seed() }
        // A real study review and a real test result, so the card owns a
        // schedule, a review_log row and a lifetime aggregate before the
        // delete. Those are the rows that used to outlive a deleted question.
        runBlocking {
            repository.recordStudyReview("p1", "q1", ReviewGrade.GOOD)
            repository.saveAttempt(
                paperId = "p1",
                paperTitle = "Paper",
                questions = repository.getQuestionsForPaper("p1"),
                selections = mapOf("q1" to setOf("q1-a")),
                negativeMarking = 0.0,
                durationSeconds = 10,
                finishedAt = System.currentTimeMillis()
            )
        }
        // The card is hidden from Study, so the only way back to it is the
        // suspended dialog.
        runBlocking { SuspendStore(AppDatabase.get(app)).suspend("p1", "q1") }
        assertNotNull("the card has a schedule", runBlocking { repository.cardState("p1", "q1") })
        assertTrue(
            "the card has a review row",
            runBlocking { db().reviewLogDao().getByQuestions(listOf("q1")) }.isNotEmpty()
        )
        assertNotNull(
            "the card has a lifetime aggregate",
            runBlocking { db().questionStatsDao().get("q1") }
        )

        val vm = loadedViewModel()
        vm.openSuspendedDialog()
        assertTrue(awaitCondition {
            vm.state.value.showSuspendedDialog &&
                vm.state.value.suspendedCards.map { it.questionId } == listOf("q1")
        })
        assertEquals(1, vm.state.value.suspendedCount)

        vm.deleteSuspendedQuestion("q1")

        // The list and the header count follow the delete.
        assertTrue(awaitCondition { vm.state.value.suspendedCards.isEmpty() })
        assertEquals(0, vm.state.value.suspendedCount)
        assertNull("no delete error was reported", vm.state.value.cardActionError)

        // The question itself is gone, with everything that belonged to it.
        assertNull("the question is gone", runBlocking { repository.getQuestion("q1") })
        assertNull("the schedule is gone", runBlocking { repository.cardState("p1", "q1") })
        assertTrue(
            "the review history is gone",
            runBlocking { db().reviewLogDao().getByQuestions(listOf("q1")) }.isEmpty()
        )
        assertNull(
            "the lifetime aggregate is gone",
            runBlocking { db().questionStatsDao().get("q1") }
        )
    }

    /**
     * A delete that cannot be written says so, keeps the row in the list and
     * keeps the card's count, instead of the dialog silently dropping a card
     * that is still in the bank.
     */
    @Test
    fun aFailedDeleteReportsItselfAndKeepsTheCard() {
        runBlocking { seed() }
        runBlocking { SuspendStore(AppDatabase.get(app)).suspend("p1", "q1") }
        val vm = loadedViewModel()
        vm.openSuspendedDialog()
        assertTrue(awaitCondition {
            vm.state.value.suspendedCards.map { it.questionId } == listOf("q1")
        })
        val rowsBefore = vm.state.value.suspendedCards
        val countBefore = vm.state.value.suspendedCount

        // The write fails the way a full or locked disk does: the database
        // handle is closed underneath the ViewModel.
        app.repository.db().close()
        vm.deleteSuspendedQuestion("q1")

        assertTrue(
            "a failed delete must report itself",
            awaitCondition { vm.state.value.cardActionError != null }
        )
        assertEquals(
            app.getString(R.string.suspend_action_delete_failed),
            vm.state.value.cardActionError
        )
        assertEquals("the row must stay in the list", rowsBefore, vm.state.value.suspendedCards)
        assertEquals("the count must not move", countBefore, vm.state.value.suspendedCount)

        // The question is untouched: a fresh handle on the same file still
        // finds it. (The closed handle cannot answer, which is the point.)
        AppDatabase.restoreInstanceForTests(null)
        val reopened = McqRepository(AppDatabase.get(app), app)
        try {
            assertNotNull(
                "a failed delete must not remove the question",
                runBlocking { reopened.getQuestion("q1") }
            )
        } finally {
            reopened.db().close()
        }
    }

    /**
     * A card-action error is one-shot: the next action starts by clearing it,
     * so a stale failure cannot sit next to a later success. The error here is
     * produced without closing the database, by a suspend write whose pull
     * fails afterwards.
     */
    @Test
    fun aLaterActionClearsAnEarlierCardActionError() {
        runBlocking { seed() }
        val vm = loadedViewModel()
        assertTrue(awaitCondition { vm.state.value.question != null })
        val questionId = vm.state.value.question!!.id

        // The suspend write lands, but the pull that follows it fails, which
        // is the real path that leaves `cardActionError` behind.
        vm.failPullForTests = true
        vm.suspendCurrent()
        assertTrue(awaitCondition {
            vm.state.value.cardActionError != null &&
                !vm.state.value.cardActionInProgress &&
                !vm.state.value.grading
        })
        assertEquals(
            app.getString(R.string.suspend_action_failed),
            vm.state.value.cardActionError
        )

        // A later action that succeeds must clear it.
        vm.unsuspend(questionId)

        assertTrue(
            "a later successful action must clear the earlier error",
            awaitCondition { vm.state.value.cardActionError == null }
        )
        assertNull(vm.state.value.cardActionError)
    }

    /**
     * Deleting the card on screen: after a suspend write whose pull failed,
     * `current` still points at the now-hidden card. The delete must drop it
     * and pull instead of leaving the deleted question on screen.
     */
    @Test
    fun deletingTheCardOnScreenRemovesItFromTheSessionToo() {
        runBlocking { seed() }
        val vm = loadedViewModel()
        // The seed's study order is q1 then q2; pin it so the recovery
        // assertion below has one surviving card to expect.
        assertTrue(awaitCondition { vm.state.value.current?.questionId == "q1" })
        val questionId = "q1"

        vm.failPullForTests = true
        vm.suspendCurrent()
        assertTrue(awaitCondition {
            vm.state.value.cardActionError != null && !vm.state.value.cardActionInProgress
        })
        // The failed pull left the hidden card on screen.
        assertEquals(questionId, vm.state.value.current?.questionId)

        vm.openSuspendedDialog()
        assertTrue(awaitCondition {
            vm.state.value.suspendedCards.map { it.questionId } == listOf(questionId)
        })

        vm.deleteSuspendedQuestion(questionId)

        // Recovery, not just removal: the session pulls the surviving card.
        assertTrue(
            "the session must recover onto the surviving card",
            awaitCondition { vm.state.value.current?.questionId == "q2" }
        )
        assertEquals("q2", vm.state.value.current?.questionId)
        assertEquals("q2", vm.state.value.question?.id)
        assertTrue(
            "the list must follow the delete",
            awaitCondition { vm.state.value.suspendedCards.isEmpty() }
        )
        assertEquals(0, vm.state.value.suspendedCount)
        assertNull("the deleted question is gone", runBlocking { repository.getQuestion(questionId) })
        assertNull("a successful delete reports no load error", vm.state.value.loadError)
    }

    /**
     * Opening the hidden-cards dialog clears a card-action failure left by a
     * suspend/bury on the screen behind it, so the modal never opens showing
     * a message about an action it does not contain.
     */
    @Test
    fun openingTheHiddenCardsDialogClearsAnEarlierCardActionError() {
        runBlocking { seed() }
        val vm = loadedViewModel()
        assertTrue(awaitCondition { vm.state.value.question != null })
        val questionId = vm.state.value.question!!.id

        vm.failPullForTests = true
        vm.suspendCurrent()
        assertTrue(awaitCondition {
            vm.state.value.cardActionError != null && !vm.state.value.cardActionInProgress
        })
        assertEquals(
            app.getString(R.string.suspend_action_failed),
            vm.state.value.cardActionError
        )

        vm.openSuspendedDialog()

        assertTrue(
            "the dialog must open",
            awaitCondition { vm.state.value.showSuspendedDialog }
        )
        assertNull(
            "a dialog-scoped error must not open with a stale action failure",
            vm.state.value.cardActionError
        )
        // The row is there, so the clear came from the open, not an empty read.
        assertEquals(listOf(questionId), vm.state.value.suspendedCards.map { it.questionId })
    }

    /**
     * When the delete wins but the defensive pull that replaces the card on
     * screen fails, the session reports it through `loadError`. That is the
     * state the error screen's Retry has to clear: a successful retry must
     * leave no error behind and serve a card again.
     */
    @Test
    fun aFailedReplacementPullIsClearedByRetry() {
        runBlocking { seed() }
        val vm = loadedViewModel()
        assertTrue(awaitCondition { vm.state.value.current?.questionId == "q1" })
        val questionId = "q1"

        // The narrow path: the suspend write lands, the pull after it fails,
        // so the hidden card is still the current one.
        vm.failPullForTests = true
        vm.suspendCurrent()
        assertTrue(awaitCondition {
            vm.state.value.cardActionError != null && !vm.state.value.cardActionInProgress
        })
        assertEquals(questionId, vm.state.value.current?.questionId)

        // The delete succeeds, but the replacement pull fails too.
        vm.failPullForTests = true
        vm.deleteSuspendedQuestion(questionId)
        assertTrue(
            "a failed replacement pull must reach the error screen",
            awaitCondition { vm.state.value.loadError != null }
        )
        assertEquals(
            app.getString(R.string.study_next_card_failed),
            vm.state.value.loadError
        )
        assertNull(
            "the delete itself must have succeeded",
            runBlocking { repository.getQuestion(questionId) }
        )

        // Retry, as the error screen offers it.
        vm.failPullForTests = false
        vm.retry()

        assertTrue("retry must finish the load", awaitCondition { !vm.state.value.loading })
        assertNull("a successful retry must clear the load error", vm.state.value.loadError)
        assertTrue(
            "retry must serve a card again",
            awaitCondition { vm.state.value.current?.questionId == "q2" }
        )
    }
}
