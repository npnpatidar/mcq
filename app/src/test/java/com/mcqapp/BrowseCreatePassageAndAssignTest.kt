package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * G26: creating a passage from the Browse assign picker must create it in the
 * single shared category and assign the selection. Multi-category selections
 * must not create a passage.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BrowseCreatePassageAndAssignTest {

    private lateinit var app: McqApplication
    private lateinit var viewModel: BrowseViewModel

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        val repo = app.repository
        repo.ensurePaperAndCategory("p1", "Paper 1", "c1", "Cat 1")
        // ensurePaperAndCategory REPLACE-upserts the paper row, which cascades
        // away its categories; a second p1 category must be inserted directly.
        app.repository.db().categoryDao().upsert(CategoryEntity(id = "c2", paperId = "p1", title = "Cat 2"))
        repo.saveQuestion(q("q1", "c1"))
        repo.saveQuestion(q("q2", "c1"))
        repo.saveQuestion(q("q3", "c2"))
        viewModel = BrowseViewModel(app, "p1")
        shadowOf(Looper.getMainLooper()).idle()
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

    private fun q(id: String, categoryId: String) = Question(
        id = id,
        categoryId = categoryId,
        text = "Q $id",
        options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
        correctOptionIds = setOf("a")
    )

    @Test
    fun createsPassageAndAssignsWhenSelectionSharesOneCategory() {
        var ok: Boolean? = null
        viewModel.createPassageAndAssign("My passage", setOf("q1", "q2")) { ok = it }

        val looper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 10_000
        while (ok == null && System.currentTimeMillis() < deadline) {
            looper.idle()
            Thread.sleep(10)
        }
        assertTrue("callback not invoked", ok == true)

        val q1 = runBlocking { app.repository.getQuestion("q1") }!!
        val q2 = runBlocking { app.repository.getQuestion("q2") }!!
        assertEquals(q1.passageId, q2.passageId)
        val passage = runBlocking { app.repository.getPassage(q1.passageId!!) }!!
        assertEquals("c1", passage.categoryId)
        assertEquals("My passage", passage.title)
    }

    @Test
    fun refusesWhenSelectionSpansMultipleCategories() {
        var ok: Boolean? = null
        viewModel.createPassageAndAssign("Nope", setOf("q1", "q3")) { ok = it }

        val looper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 10_000
        while (ok == null && System.currentTimeMillis() < deadline) {
            looper.idle()
            Thread.sleep(10)
        }
        assertFalse("multi-category selection must not create/assign", ok == true)
        assertNull(runBlocking { app.repository.getQuestion("q1") }!!.passageId)
        assertNull(runBlocking { app.repository.getQuestion("q3") }!!.passageId)
        val all = runBlocking { app.repository.getPassagesForPaper("p1") }
        assertTrue("no passage should be created", all.isEmpty())
    }
}
