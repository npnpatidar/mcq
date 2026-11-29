package com.mcqapp

import com.mcqapp.ui.browse.BrowseUiState
import com.mcqapp.ui.browse.CategoryContext
import com.mcqapp.ui.browse.RowMoveState
import com.mcqapp.ui.browse.publishIfChanged
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The window loaders publish whole-state copies. A StateFlow drops an equal
 * value before notifying collectors, but the old code still built the copy and
 * ran the compare-and-set for every loader on every scroll. These hold the
 * shared gate to "no new state when the maps are equal by value, one when they
 * really change" — for both row moves and reorder contexts.
 *
 * Pure JVM: only state objects and a StateFlow, no database or Android classes.
 */
class BrowseWindowPublicationTest {

    private val move = RowMoveState(true, true, false, false)

    @Test
    fun equalRowMoveMapsEmitNoNewState() = runBlocking {
        val flow = MutableStateFlow(BrowseUiState(rowMoves = mapOf("q1" to move)))
        val seen = mutableListOf<BrowseUiState>()
        val collector = launch(Dispatchers.Unconfined) { flow.collect { seen.add(it) } }
        yield()
        try {
            assertEquals(1, seen.size)

            // A different map instance with the same contents: the old code
            // published this as a new state.
            assertFalse(flow.publishIfChanged(flow.value.copy(rowMoves = linkedMapOf("q1" to move.copy()))))
            yield()
            assertEquals(1, seen.size)

            val changed = mapOf("q1" to move.copy(canMoveDown = false))
            assertTrue(flow.publishIfChanged(flow.value.copy(rowMoves = changed)))
            yield()
            assertEquals(2, seen.size)
            assertEquals(changed, seen.last().rowMoves)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun equalContextsEmitNoNewState() = runBlocking {
        val refs = listOf(com.mcqapp.data.local.QuestionRef(id = "q1", categoryId = "c1"))
        val context = CategoryContext(refs, "q1", "q1")
        val flow = MutableStateFlow(BrowseUiState(categoryContexts = mapOf("c1" to context)))
        val seen = mutableListOf<BrowseUiState>()
        val collector = launch(Dispatchers.Unconfined) { flow.collect { seen.add(it) } }
        yield()
        try {
            val before = flow.value
            assertFalse(
                flow.publishIfChanged(
                    before.copy(categoryContexts = linkedMapOf("c1" to context.copy()))
                )
            )
            yield()
            assertEquals(1, seen.size)
            assertSame(before, seen.single())

            val changed = mapOf(
                "c1" to context.copy(
                    refs = refs + com.mcqapp.data.local.QuestionRef(id = "q2", categoryId = "c1")
                )
            )
            assertTrue(flow.publishIfChanged(flow.value.copy(categoryContexts = changed)))
            yield()
            assertEquals(2, seen.size)
            assertEquals(changed, seen.last().categoryContexts)
        } finally {
            collector.cancel()
        }
    }
}
