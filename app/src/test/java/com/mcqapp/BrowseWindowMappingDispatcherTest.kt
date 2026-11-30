package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.QuestionRef
import com.mcqapp.domain.Question
import com.mcqapp.ui.browse.BrowseViewModel
import com.mcqapp.ui.browse.CategoryContext
import com.mcqapp.ui.browse.RowMoveState
import kotlinx.coroutines.asCoroutineDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.Executors

/**
 * Regression: a window's Room queries suspended, but their continuations
 * resumed on Main, where the stem, every option and the explanation of every
 * row in the 24-40 card window were JSON-decoded. Recording the thread of the
 * whole content read (the same call that maps entities to [Question]) proves
 * the mapping is off Main, not just Room's own query.
 *
 * The dispatcher and the reader are constructor seams on [BrowseViewModel];
 * a single-thread executor is the recording dispatcher. The ViewModel's own
 * launch still goes through `viewModelScope` (Main), driven here by idling
 * Robolectric's main looper as `BrowseSelectAllFailureTest` does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BrowseWindowMappingDispatcherTest {

    private fun question() = Question(
        id = "q1",
        categoryId = "c1",
        elements = emptyList(),
        options = emptyList(),
        correctOptionIds = emptySet()
    )

    @Test
    fun theRichCardMappingRunsOnTheIoDispatcherNotMain() {
        val app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        var worker: Thread? = null
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "browse-window-mapping-recording").also { worker = it }
        }
        val io = executor.asCoroutineDispatcher()
        var mappedOn: Thread? = null
        val card = question()
        try {
            val viewModel = BrowseViewModel(
                app,
                "p",
                ioDispatcher = io,
                questionReader = { ids ->
                    // The production reader is repository.getQuestionsByIds,
                    // whose QuestionContentMapper.toDomainBulk does the JSON
                    // decode. Recording here covers read *and* mapping.
                    mappedOn = Thread.currentThread()
                    ids.map { card }
                }
            )

            viewModel.onVisibleRows(listOf(QuestionRef(id = "q1", categoryId = "c1")))
            repeat(200) {
                shadowOf(Looper.getMainLooper()).idle()
                if (mappedOn != null && viewModel.state.value.contentById.containsKey("q1")) {
                    return@repeat
                }
                Thread.sleep(5)
            }

            assertSame("the content read must run on the given dispatcher", worker, mappedOn)
            assertNotEquals("the content read must not run on the caller", Thread.currentThread(), mappedOn)
            assertNotEquals(
                "the content read must not run on Main",
                Looper.getMainLooper().thread,
                mappedOn
            )
            // Display parity: the very same card is published to the row.
            assertEquals(card, viewModel.state.value.contentById["q1"])
        } finally {
            executor.shutdown()
        }
    }

    /**
     * Pins the two gates from the real entry point, not just the helper they
     * call: an identical second window must leave the very same state instance
     * in place, and a context load that resolves to contexts that are already
     * published must not start the post-context row-move rebuild. Reverting
     * either loader to an ungated `_state.update { copy(...) }` or dropping the
     * condition around the second refresh fails this test.
     *
     * All three live-window reads that start for this window are faked, so no
     * database state or query timing is involved. Rows carry no passageId, so
     * the two passage loaders are not started.
     */
    @Test
    fun anIdenticalWindowDoesNotRepublishAndUnchangedContextsDoNotRebuild() {
        val app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        val executor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "browse-window-publication-recording")
        }
        val io = executor.asCoroutineDispatcher()
        var contextLoads = 0
        val context = CategoryContext(emptyList(), null, null)
        val q1 = QuestionRef(id = "q1", categoryId = "c1")
        val q2 = QuestionRef(id = "q2", categoryId = "c2")
        try {
            val viewModel = BrowseViewModel(
                app,
                "p",
                ioDispatcher = io,
                questionReader = { ids ->
                    ids.map { id ->
                        Question(
                            id = id, categoryId = "c", elements = emptyList(),
                            options = emptyList(), correctOptionIds = emptySet()
                        )
                    }
                },
                // Always the same contexts. The first load publishes them; the
                // third call's load (for c2) resolves to the very same map.
                contextReader = { _ -> contextLoads++; mapOf("c1" to context) },
                bookmarkReader = { emptySet() }
            )

            // Deltas, not absolutes: an init-time invalidation may bump the
            // stale-work generation, but the dedicated rebuild counter only
            // moves when refreshRowMoves actually starts a rebuild.
            val beforeFirst = viewModel.rowMovesRefreshCalls
            viewModel.onVisibleRows(listOf(q1))
            // The loads are async: a fixed pump could sample the initial,
            // empty state and make the identity check below compare against a
            // stale baseline. Wait for the published content and contexts,
            // then let the trailing row-move continuation land as well.
            pumpUntil {
                viewModel.state.value.contentById.containsKey("q1") &&
                    viewModel.state.value.categoryContexts.containsKey("c1")
            }
            assertEquals(1, contextLoads)
            val firstState = viewModel.state.value
            val firstBookmarks = viewModel.bookmarkedIds.value
            // Eager window refresh plus the one after contexts land.
            assertEquals(2L, viewModel.rowMovesRefreshCalls - beforeFirst)

            val beforeIdentical = viewModel.rowMovesRefreshCalls
            viewModel.onVisibleRows(listOf(q1))
            settle()
            assertSame(
                "an identical window must not publish a new state",
                firstState, viewModel.state.value
            )
            assertSame(
                "an identical window must not republish bookmarks",
                firstBookmarks, viewModel.bookmarkedIds.value
            )
            assertEquals(
                "only the eager refresh may start",
                1L, viewModel.rowMovesRefreshCalls - beforeIdentical
            )
            assertEquals("cached contexts must not be re-read", 1, contextLoads)

            val beforeChanged = viewModel.rowMovesRefreshCalls
            viewModel.onVisibleRows(listOf(q2))
            settle()
            assertEquals(2, contextLoads)
            assertEquals(
                "unchanged contexts must not start a post-context rebuild",
                1L, viewModel.rowMovesRefreshCalls - beforeChanged
            )
        } finally {
            executor.shutdown()
        }
    }

    /** Let the fake IO readers and their Main continuations finish. */
    private fun settle() {
        repeat(30) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
    }

    /**
     * Pump until [condition] actually holds instead of guessing how long the
     * IO readers and their Main continuations take. Once it holds, a few more
     * idles let any trailing refresh publication land before the caller
     * samples the state.
     */
    private fun pumpUntil(condition: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) {
                repeat(5) {
                    shadowOf(Looper.getMainLooper()).idle()
                    Thread.sleep(5)
                }
                return
            }
            Thread.sleep(5)
        }
        check(condition()) { "timed out waiting for the window loads to publish" }
    }

    /**
     * The two refreshes of one window (at its boundary and after its contexts
     * land) used to copy the whole state even when the move map was identical.
     * The second publication must be a no-op; a genuinely changed map must
     * still publish.
     */
    @Test
    fun anUnchangedRowMoveMapDoesNotRepublishButAChangedOneDoes() {
        val app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        val viewModel = BrowseViewModel(app, "p")
        val move = RowMoveState(
            canMoveUp = true, canMoveDown = true,
            passageCanMoveUp = false, passageCanMoveDown = false
        )

        viewModel.publishRowMoves(mapOf("q1" to move))
        val first = viewModel.state.value
        assertEquals(mapOf("q1" to move), first.rowMoves)

        // A fresh but equal map: the old code copied the state and notified
        // collectors, recomposing every visible rich row for nothing.
        viewModel.publishRowMoves(linkedMapOf("q1" to move.copy()))
        assertSame("an equal move map must not publish a new state", first, viewModel.state.value)

        val changed = mapOf("q1" to move.copy(canMoveDown = false))
        viewModel.publishRowMoves(changed)
        val second = viewModel.state.value
        assertNotSame("a changed move map must publish", first, second)
        assertEquals(changed, second.rowMoves)
        assertFalse(second.rowMoves.getValue("q1").canMoveDown)
        assertTrue(second.rowMoves.getValue("q1").canMoveUp)
    }
}
