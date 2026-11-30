package com.mcqapp

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.ui.browse.BrowseViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * G08 — an Undo snackbar must restore the deletion it described. The old
 * ViewModel held one mutable `lastDeleted` slot, so after two quick deletes an
 * Undo on the first message restored the second, and the restore produced no
 * feedback. Each delete now hands its own token to the message's action.
 *
 * Robolectric needs the real SQLite driver, so this runs on CI (x86_64).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BrowseUndoTokenTest {

    private val app: McqApplication
        get() = ApplicationProvider.getApplicationContext<McqApplication>()

    @Before
    fun startClean(): Unit = runBlocking {
        runCatching { app.repository.deletePaper("p1") }
    }

    @After
    fun cleanup(): Unit = runBlocking {
        runCatching { app.repository.deletePaper("p1") }
    }

    /** Pumps the main looper until [condition] holds, for Main.immediate work. */
    private fun pumpUntil(condition: () -> Boolean) {
        val looper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition() && System.currentTimeMillis() < deadline) {
            looper.runToEndOfTasks()
            Thread.sleep(20)
        }
        assertTrue("condition never became true", condition())
    }

    private suspend fun seed(id: String) {
        app.repository.ensurePaperAndCategory("p1", "Paper", "c1", "Category")
        app.repository.db().questionDao().upsert(
            QuestionEntity(
                id = id, categoryId = "c1", text = id,
                searchText = id, searchTextFolded = id, tagsFolded = ""
            )
        )
    }

    private fun exists(id: String): Boolean = runBlocking {
        app.repository.db().questionDao().getById(id) != null
    }

    /** Mirrors the screen: delete, then capture the token in the snackbar. */
    private fun deleteAndCapture(viewModel: BrowseViewModel, id: String): Long {
        var count = -1
        var token = -1L
        viewModel.deleteQuestionsWithUndo(setOf(id)) { deleted, undoToken ->
            count = deleted
            token = undoToken
        }
        pumpUntil { count >= 0 }
        assertEquals("the delete must report one row", 1, count)
        return token
    }

    @Test
    fun undoOfTheFirstMessageRestoresThatDeleteAndReportsIt() = runBlocking {
        seed("qA")
        seed("qB")
        val viewModel = BrowseViewModel(app, "p1")

        val tokenA = deleteAndCapture(viewModel, "qA")
        val tokenB = deleteAndCapture(viewModel, "qB")
        assertNotEquals("two deletes must carry two tokens", tokenA, tokenB)
        pumpUntil { !exists("qA") && !exists("qB") }

        // Tapping Undo on the *first* snackbar: its captured token is A's.
        var restored = -1
        viewModel.undoDelete(tokenA) { restored = it }
        pumpUntil { restored >= 0 }

        assertEquals("the result callback must report the restore", 1, restored)
        assertTrue("A must come back", exists("qA"))
        assertNull("B must stay deleted", app.repository.db().questionDao().getById("qB"))
        // The result callback is what the screen turns into a user-facing
        // message; its copy must be resolvable in the current locale.
        val feedback = app.resources.getQuantityString(
            R.plurals.browse_bulk_restored, restored, restored
        )
        assertTrue("result copy must be user-facing: $feedback", feedback.isNotBlank())

        // Tapping the same stale Undo again is refused, and B is still deleted.
        var stale = -1
        viewModel.undoDelete(tokenA) { stale = it }
        pumpUntil { stale >= 0 }
        assertEquals("a consumed token must be refused", 0, stale)
        assertTrue("A stays restored after a stale tap", exists("qA"))
        assertNull("B must not be touched by a stale tap", app.repository.db().questionDao().getById("qB"))

        // The still-live second snackbar can undo its own deletion.
        var restoredB = -1
        viewModel.undoDelete(tokenB) { restoredB = it }
        pumpUntil { restoredB >= 0 }
        assertEquals(1, restoredB)
        assertNotNull(app.repository.db().questionDao().getById("qB"))
    }

    @Test
    fun bulkDeleteCarriesOneTokenForTheWholeSelection() = runBlocking {
        seed("qA")
        seed("qB")
        val viewModel = BrowseViewModel(app, "p1")

        var count = -1
        var token = -1L
        viewModel.deleteQuestionsWithUndo(setOf("qA", "qB")) { deleted, undoToken ->
            count = deleted
            token = undoToken
        }
        pumpUntil { count >= 0 }
        assertEquals(2, count)
        pumpUntil { !exists("qA") && !exists("qB") }

        var restored = -1
        viewModel.undoDelete(token) { restored = it }
        pumpUntil { restored >= 0 }
        assertEquals(2, restored)
        assertTrue(exists("qA"))
        assertTrue(exists("qB"))
    }
}
