package com.mcqapp

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.ui.browse.BrowseViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * Regression: a failed "Add tag to selection" used to report the error dialog
 * *and* call back with 0, which Browse rendered as a success snackbar
 * ("Tag added to 0 of N selected questions") beside the error. A closed
 * database is a faithful way to make the repository write fail (the
 * `BrowseSelectAllFailureTest` precedent). The callback now receives null on
 * failure only; 0 remains a real "nothing needed changing" count.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class BrowseAddTagFailureTest {

    private lateinit var viewModel: BrowseViewModel
    private lateinit var app: McqApplication

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext<Context>() as McqApplication
        viewModel = BrowseViewModel(app, "p1")
        // Closed after construction: the ViewModel's initialisers subscribe to
        // DAO flows; the add-tag write must be the call that fails.
        app.repository.db().close()
    }

    @After
    fun tearDown() {
        // Cleared first, unconditionally: idling the looper while the database
        // is closed makes the ViewModel's flow collectors throw.
        try {
            AppDatabase::class.java
                .getDeclaredField("INSTANCE")
                .apply { isAccessible = true }
                .set(null, null)
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aFailedAddTagReportsErrorAndWithholdsTheSuccessCount() {
        var callbackCalled = false
        var count: Int? = -1
        viewModel.addTagToSelection(setOf("q1"), "Review") {
            callbackCalled = true
            count = it
        }

        val looper = shadowOf(Looper.getMainLooper())
        val deadline = System.currentTimeMillis() + 10_000
        while (!callbackCalled && System.currentTimeMillis() < deadline) {
            looper.idle()
            Thread.sleep(10)
        }
        assertTrue("the add-tag callback was never invoked", callbackCalled)

        val error = viewModel.error.value
        assertNotNull("a failed add-tag must surface an error", error)
        assertEquals(R.string.action_failed, error!!.titleRes)
        assertEquals(app.getString(R.string.browse_add_tag_failed), error.message)
        assertFalse(
            "raw exception detail must not reach the dialog: ${error.message}",
            error.message.contains("Exception", ignoreCase = true) ||
                error.message.contains("closed", ignoreCase = true)
        )
        // This is the regression: old code passed 0 here, which Browse turned
        // into a success snackbar next to the error dialog. Only the error may
        // be shown when the write failed.
        assertNull(
            "a failed write must pass null, not 0 which reads as success",
            count
        )
    }
}
