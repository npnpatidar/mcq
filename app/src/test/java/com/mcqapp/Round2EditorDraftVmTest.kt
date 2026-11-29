package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.ui.editor.PassagesViewModel
import com.mcqapp.ui.editor.passageContentChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Round-2 E1 at the ViewModel level: raising the cross-paper warning unmounts
 * the edit dialog, whose old `remember` fields were destroyed. Cancel must
 * reopen with the exact title/body/category the user typed. Robolectric/SQLite
 * only runs on x86_64 CI; the pure store test covers the same seam everywhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class Round2EditorDraftVmTest {

    private lateinit var app: McqApplication

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        runBlocking {
            app.repository.ensurePaperAndCategory("r2-p1", "R2 Paper 1", "r2-c1", "R2 Cat 1")
            app.repository.ensurePaperAndCategory("r2-p2", "R2 Paper 2", "r2-c2", "R2 Cat 2")
        }
    }

    @After
    fun tearDown() {
        try {
            AppDatabase::class.java
                .getDeclaredField("INSTANCE")
                .apply { isAccessible = true }
                .set(null, null)
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun awaitCondition(condition: () -> Boolean): Boolean {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return true
            Thread.sleep(5)
        }
        return condition()
    }

    @Test
    fun cancelThenReopenKeepsTheTypedDraft() = runBlocking {
        val pid = app.repository.savePassage(
            Passage(
                id = "",
                categoryId = "r2-c1",
                title = "Stored title",
                elements = listOf(ContentElement.TextElement("Stored body"))
            )
        )
        app.repository.saveQuestion(
            Question(
                id = "r2-q1",
                categoryId = "r2-c1",
                elements = listOf(ContentElement.TextElement("Q")),
                options = listOf(
                    QuestionOption("r2-q1-a", "A"),
                    QuestionOption("r2-q1-b", "B")
                ),
                correctOptionIds = setOf("r2-q1-a"),
                passageId = pid
            )
        )
        val vm = PassagesViewModel(app)
        vm.openForm(app.repository.getPassage(pid))
        vm.setFormTitle("Typed title")
        vm.updateFormBlock(0, ContentElement.TextElement("Typed body"))
        vm.setFormCategory("r2-c2")

        // Save raises the cross-paper warning and unmounts the dialog.
        vm.stageSave(Passage(pid, "r2-c2", "Typed title"), "r2-p1", "r2-p2")
        assertTrue(awaitCondition { vm.pendingCrossPaperSave.value?.id == pid })
        assertEquals("Typed title", vm.form.value?.title)

        // Cross-paper Cancel clears only the warning; the form must survive so
        // the remounted dialog shows the exact edits.
        vm.cancelPending()
        assertEquals(null, vm.pendingCrossPaperSave.value)
        val reopened = vm.form.value!!
        assertEquals("Typed title", reopened.title)
        assertEquals(listOf(ContentElement.TextElement("Typed body")), reopened.elements)
        assertEquals("r2-c2", reopened.categoryId)
        assertEquals("r2-c1", runBlocking { app.repository.getPassage(pid) }?.categoryId)
    }

    @Test
    fun theFormReadsTheMemberCountFreshAndGatesTheResetNotice() = runBlocking {
        val pid = app.repository.savePassage(
            Passage(
                id = "",
                categoryId = "r2-c1",
                title = "Counted",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )
        // The screen's cached counts load while the passage is still empty.
        val vm = PassagesViewModel(app)
        assertTrue(awaitCondition {
            vm.state.value.papers.isNotEmpty() &&
                (vm.state.value.memberCounts[pid] ?: 0) == 0
        })

        // Membership is added off-screen; only the question table is written,
        // so the cached count stays stale at zero by design.
        app.repository.saveQuestion(
            Question(
                id = "r2-count-q1",
                categoryId = "r2-c1",
                elements = listOf(ContentElement.TextElement("Q")),
                options = listOf(
                    QuestionOption("r2-count-a", "A"),
                    QuestionOption("r2-count-b", "B")
                ),
                correctOptionIds = setOf("r2-count-a"),
                passageId = pid
            )
        )
        assertTrue("the list's cached count is still stale", awaitCondition {
            (vm.state.value.memberCounts[pid] ?: 0) == 0
        })

        // Opening the form must read the member count fresh.
        vm.openForm(app.repository.getPassage(pid))
        assertTrue(awaitCondition { vm.formMemberCount.value == 1 })

        // A category-only edit is dirty (it asks on close) but is not a
        // content change: the notice must stay off.
        vm.setFormCategory("r2-c2")
        assertFalse(passageContentChanged(vm.form.value!!))
        // A body edit is what resets member schedules, so it turns it on.
        vm.updateFormBlock(0, ContentElement.TextElement("Changed body"))
        assertTrue(passageContentChanged(vm.form.value!!))

        vm.openForm(null)
        assertEquals("a new form has no members", 0, vm.formMemberCount.value)
    }

    @Test
    fun aSuccessfulSamePaperSaveClosesTheFormAndEmitsCompletion() = runBlocking {
        val pid = app.repository.savePassage(
            Passage(
                id = "",
                categoryId = "r2-c1",
                title = "Self close",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )
        val vm = PassagesViewModel(app)
        vm.openForm(app.repository.getPassage(pid))
        vm.setFormTitle("Saved title")
        val completions = CopyOnWriteArrayList<Unit>()
        val collector = CoroutineScope(Dispatchers.Unconfined).launch {
            vm.saveCompleted.collect { completions.add(it) }
        }

        vm.stageSave(vm.form.value!!.toPassage("r2-c1"), "r2-p1", "r2-p1")

        assertTrue(awaitCondition {
            vm.form.value == null &&
                runBlocking { app.repository.getPassage(pid) }?.title == "Saved title"
        })
        assertEquals("one completed write", 1, completions.size)
        collector.cancel()
    }

    @Test
    fun aConfirmedCrossPaperSaveClosesTheFormToo() = runBlocking {
        val pid = app.repository.savePassage(
            Passage(
                id = "",
                categoryId = "r2-c1",
                title = "Move me",
                elements = listOf(ContentElement.TextElement("Body"))
            )
        )
        app.repository.saveQuestion(
            Question(
                id = "r2-confirm-q1",
                categoryId = "r2-c1",
                elements = listOf(ContentElement.TextElement("Q")),
                options = listOf(
                    QuestionOption("r2-confirm-a", "A"),
                    QuestionOption("r2-confirm-b", "B")
                ),
                correctOptionIds = setOf("r2-confirm-a"),
                passageId = pid
            )
        )
        val vm = PassagesViewModel(app)
        vm.openForm(app.repository.getPassage(pid))
        val completions = CopyOnWriteArrayList<Unit>()
        val collector = CoroutineScope(Dispatchers.Unconfined).launch {
            vm.saveCompleted.collect { completions.add(it) }
        }

        vm.stageSave(vm.form.value!!.toPassage("r2-c2"), "r2-p1", "r2-p2")
        assertTrue(awaitCondition { vm.pendingCrossPaperSave.value?.id == pid })
        vm.confirmPending()

        assertTrue(awaitCondition {
            vm.form.value == null &&
                runBlocking { app.repository.getPassage(pid) }?.categoryId == "r2-c2"
        })
        assertEquals("one completed write", 1, completions.size)
        collector.cancel()
    }

    @Test
    fun aNoOpFormSaveKeepsTheMemberScheduleAndElements() = runBlocking {
        val elements = listOf(ContentElement.TextElement("Unchanged body"))
        val pid = app.repository.savePassage(
            Passage(
                id = "",
                categoryId = "r2-c1",
                title = "No-op passage",
                elements = elements
            )
        )
        val qid = "r2-noop-q1"
        app.repository.saveQuestion(
            Question(
                id = qid,
                categoryId = "r2-c1",
                elements = listOf(ContentElement.TextElement("Q")),
                options = listOf(
                    QuestionOption("r2-noop-a", "A"),
                    QuestionOption("r2-noop-b", "B")
                ),
                correctOptionIds = setOf("r2-noop-a"),
                passageId = pid
            )
        )
        app.repository.recordStudyReview("r2-p1", qid, ReviewGrade.GOOD, now = 1000L)
        val before = app.repository.cardState("r2-p1", qid)!!
        assertTrue(before.reps > 0)

        val vm = PassagesViewModel(app)
        vm.openForm(app.repository.getPassage(pid))
        // The real editor path: Save with no edits builds the passage from the
        // untouched form and stages it for the same paper.
        vm.stageSave(vm.form.value!!.toPassage("r2-c1"), "r2-p1", "r2-p1")
        assertTrue(awaitCondition { vm.form.value == null })

        val after = app.repository.cardState("r2-p1", qid)
            ?: error("a no-op save must not delete the member schedule")
        assertEquals(before.reps, after.reps)
        assertEquals(before.stability, after.stability, 0.0)
        val stored = app.repository.getPassage(pid)!!
        assertEquals("the untouched body is written back verbatim", elements, stored.elements)
    }
}
