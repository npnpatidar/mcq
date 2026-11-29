package com.mcqapp

import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.CategorySelection
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.ScopeKey
import com.mcqapp.domain.TestPlan
import com.mcqapp.domain.TestType
import com.mcqapp.domain.signals.Breadth
import com.mcqapp.domain.signals.TestSelector
import com.mcqapp.ui.library.LibraryViewModel
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The setup sheet calls `previewSelection` from Main. Its signal read and
 * selector run now happen on the ViewModel's [LibraryViewModel.previewDispatcher]
 * instead, without changing the preview it returns. This pins both halves: the
 * hand-off actually happens, and the value is the one the selector would have
 * produced on the caller thread before the move.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class PreviewSelectionDispatcherTest {

    private lateinit var app: McqApplication
    private lateinit var repository: McqRepository
    private lateinit var store: ViewModelStore
    private lateinit var vm: LibraryViewModel

    @get:Rule
    val watchdog = HangWatchdogRule(seconds = 120)

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        repository = app.repository
        repository.deletePaper(PAPER_ID)
        store = ViewModelStore()
        vm = LibraryViewModel(app)
        store.put("library", vm)
    }

    @After
    fun tearDown() = runBlocking {
        store.clear()
        repository.deletePaper(PAPER_ID)
    }

    /** Counts the single hand-off `withContext` makes, and runs the block inline. */
    private class RecordingDispatcher : CoroutineDispatcher() {
        var dispatches = 0
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatches++
            block.run()
        }
    }

    @Test
    fun previewSelectionDispatchesOffTheCallerAndKeepsItsOutput() = runBlocking {
        repository.ensurePaperAndCategory(PAPER_ID, "Paper", CATEGORY_ID, "Cat")
        (1..6).forEach {
            repository.saveQuestion(
                Question(
                    id = "q$it",
                    categoryId = CATEGORY_ID,
                    text = "Q$it",
                    options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                    correctOptionIds = setOf("a")
                )
            )
        }
        val paper = repository.getPaper(PAPER_ID)!!
        val dispatcher = RecordingDispatcher()
        vm.previewDispatcher = dispatcher

        val preview = vm.previewSelection(
            paper, listOf(CATEGORY_ID), TestType.BALANCED, 3, Breadth.MEDIUM
        )

        assertTrue("the preview body runs on the injected dispatcher", dispatcher.dispatches > 0)
        val scopeIds = CategorySelection.orderedIds(paper.categories, listOf(CATEGORY_ID))
        val plan = TestPlan(
            paperId = PAPER_ID,
            categoryIds = listOf(CATEGORY_ID),
            type = TestType.BALANCED,
            count = 3,
            scopeKey = ScopeKey.ofExpanded(scopeIds)
        )
        val signals = repository.getQuestionSignals(PAPER_ID, scopeIds)
        assertEquals(TestSelector.preview(plan, signals, Breadth.MEDIUM), preview)
    }

    private companion object {
        const val PAPER_ID = "preview-dispatcher-paper"
        const val CATEGORY_ID = "preview-dispatcher-cat"
    }
}
