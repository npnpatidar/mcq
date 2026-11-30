package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.TestSnapshot
import com.mcqapp.ui.test.TestViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/**
 * G03: Save & exit is the non-submitting way out of a live Test.
 *
 * It must write exactly the resume snapshot an ordinary answer writes, hold
 * navigation until that write lands (so a DataStore edit is never cancelled),
 * and leave no attempt behind. The snapshot itself already had a resume path;
 * these tests pin the new exit's use of it without changing that path.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class TestSessionSaveAndExitTest {

    private lateinit var app: McqApplication

    @get:Rule
    val watchdog = HangWatchdogRule(seconds = 90)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        TestViewModel.beforeProgressSaveForTest = null
        TestViewModel.failProgressSaveForTest = null
    }

    @After
    fun tearDown() {
        TestViewModel.beforeProgressSaveForTest = null
        TestViewModel.failProgressSaveForTest = null
        try {
            clearProgressWithoutBlockingMain()
            AppDatabase::class.java
                .getDeclaredField("INSTANCE")
                .apply { isAccessible = true }
                .set(null, null)
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** DataStore dispatches onto the main looper; pump it rather than block it. */
    private fun clearProgressWithoutBlockingMain() {
        val done = CompletableDeferred<Unit>()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.clearTestProgress()
            } finally {
                done.complete(Unit)
            }
        }
        repeat(600) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done.isCompleted) return
            Thread.sleep(5)
        }
        assertTrue("clearTestProgress() never completed", done.isCompleted)
    }

    private fun awaitCondition(condition: () -> Boolean): Boolean {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return true
            Thread.sleep(5)
        }
        return condition()
    }

    private fun seed(count: Int) = runBlocking {
        app.repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        repeat(count) { i ->
            app.repository.saveQuestion(
                Question(
                    id = "q$i",
                    categoryId = "c1",
                    elements = listOf(ContentElement.TextElement("Q q$i")),
                    options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                    correctOptionIds = setOf("a")
                )
            )
        }
    }

    private fun header(): TestSnapshot? = runBlocking { app.repository.loadTestSnapshot() }

    private fun answerRows() = runBlocking {
        app.repository.db().testProgressDao().getForPaper("p1")
    }

    private fun attempts() = runBlocking {
        app.repository.db().attemptDao().getByPaper("p1").size
    }

    /**
     * The header written by Save & exit is the same document the ordinary
     * autosave writes, with only the write-time fields moved forward. No attempt
     * row may appear and the answer rows must stay exactly where they were.
     */
    @Test
    fun saveAndExitWritesTheOrdinarySnapshotAndNoAttempt() {
        seed(4)
        val vm = TestViewModel(app, "p1", listOf("c1"))
        assertTrue(awaitCondition { vm.state.value.current?.id == "q0" })

        vm.toggleOption("a")
        // Pausing banks dwell and performs an ordinary progress write. With the
        // clock stopped, a later exit cannot add a dwell segment of its own.
        vm.toggleDwellPause()
        assertTrue("the ordinary save never landed", awaitCondition { header() != null })
        val ordinary = header()!!
        val ordinaryRows = answerRows().map { it.questionId to it.selection }

        val exited = CompletableDeferred<Unit>()
        vm.saveAndExit { exited.complete(Unit) }
        assertTrue("the exit never wrote its snapshot", awaitCondition { exited.isCompleted })

        val after = header()!!
        // `savedAt` and untimed `elapsedSeconds` are the only fields that can
        // move between two writes of the same sitting; everything else — scope,
        // seeds, index, countdown, session shape — must be byte-for-byte the
        // same document an ordinary change would have written.
        assertEquals(
            ordinary.copy(savedAt = 0, elapsedSeconds = 0),
            after.copy(savedAt = 0, elapsedSeconds = 0)
        )
        assertEquals(ordinaryRows, answerRows().map { it.questionId to it.selection })
        assertEquals(0, attempts())
        assertFalse(vm.state.value.submitted)
        assertTrue("Save & exit must not create an attempt", vm.state.value.attemptId == null)
        assertTrue(vm.state.value.exiting)
    }

    /**
     * A progress write already in flight when Save & exit is tapped must finish
     * first. The exit joins rather than cancels it (a cancelled DataStore edit
     * poisons the process-wide write actor), refuses a second tap, and calls
     * back only after the final header is durable.
     */
    @Test
    fun saveAndExitWaitsForAnInFlightProgressWriteAndRefusesASecondTap() {
        seed(4)
        val vm = TestViewModel(app, "p1", listOf("c1"))
        assertTrue(awaitCondition { vm.state.value.current?.id == "q0" })

        val gateEntered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val writes = AtomicInteger()
        TestViewModel.beforeProgressSaveForTest = {
            if (writes.incrementAndGet() == 1) {
                gateEntered.complete(Unit)
                gate.await()
            }
        }

        vm.toggleOption("a")
        assertTrue("the first progress write never started", awaitCondition { gateEntered.isCompleted })

        var exitCalls = 0
        val exited = CompletableDeferred<Unit>()
        vm.saveAndExit {
            exitCalls++
            exited.complete(Unit)
        }
        vm.saveAndExit {
            exitCalls++
            exited.complete(Unit)
        }

        repeat(20) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        assertFalse("the exit popped before the in-flight write landed", exited.isCompleted)
        assertEquals(1, writes.get())

        gate.complete(Unit)
        assertTrue("the exit never completed", awaitCondition { exited.isCompleted })
        assertEquals(1, exitCalls)
        assertEquals(2, writes.get())
        assertEquals("p1", header()?.paperId)
        assertEquals(listOf("q0"), answerRows().map { it.questionId })
        assertEquals(0, attempts())
    }

    /**
     * A failed snapshot write must not strand the learner: the screen stays on
     * Test (no pop), `exiting` is cleared so every mutator works again, the
     * clocks resume, and the inline retry can take the same exit path again.
     */
    @Test
    fun failedExitStaysOnTestAndCanBeRetried() {
        seed(4)
        val vm = TestViewModel(app, "p1", listOf("c1"))
        assertTrue(awaitCondition { vm.state.value.current?.id == "q0" })

        vm.toggleOption("a")
        assertTrue("the ordinary save never landed", awaitCondition { header() != null })
        val before = header()!!

        var exits = 0
        TestViewModel.failProgressSaveForTest = { true }
        vm.saveAndExit { exits++ }

        assertTrue(
            "a failed write must keep the screen and unlock it",
            awaitCondition { vm.state.value.saveExitError != null && !vm.state.value.exiting }
        )
        assertEquals(0, exits)
        assertEquals(before, header())
        assertEquals(0, attempts())
        assertFalse(vm.state.value.submitted)
        assertTrue("the clocks must resume after a failed exit", vm.state.value.dwellActive)

        TestViewModel.failProgressSaveForTest = null
        // The learner is not stuck: answering still works after the failure.
        vm.toggleOption("b")
        assertEquals(setOf("b"), vm.state.value.selections["q0"])

        vm.dismissSaveExitError()
        vm.saveAndExit { exits++ }
        assertTrue("the retry never completed", awaitCondition { exits == 1 })
        assertTrue("the retry must still leave without submitting", vm.state.value.exiting)
        assertTrue("the retry must clear the error", vm.state.value.saveExitError == null)
        assertEquals(0, attempts())
    }
}
