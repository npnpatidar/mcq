package com.mcqapp

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.TagCount
import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.ui.tags.TagsCensus
import com.mcqapp.ui.tags.TagsViewModel
import kotlinx.coroutines.CompletableDeferred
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
 * Regression: a failed paper breakdown used to set the *global* census error
 * and leave the sheet open with an empty breakdown, so the sheet claimed "This
 * tag has no papers" while its error screen sat behind it — and Retry re-ran
 * the census, not the read that had failed. The reads are injected here, so no
 * SQLite is needed and this guard runs wherever Robolectric does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestMcqApplication::class)
class TagsSheetFailureTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val tag = TagCount("Algebra", "algebra", 3)
    private val row = TagPaperCount("p1", "Algebra Paper", 3, 3)

    private var failBreakdown = false
    private val requested = mutableListOf<String>()
    private lateinit var viewModel: TagsViewModel

    @Before
    fun setUp() {
        failBreakdown = false
        requested.clear()
        viewModel = newViewModel()
        idle()
    }

    @After
    fun tearDown() {
        viewModel.closeTag()
        idle()
    }

    private fun newViewModel(census: suspend () -> TagsCensus = { TagsCensus(true, listOf(tag)) }) =
        TagsViewModel(
            app,
            loadCensus = census,
            loadBreakdown = { folded ->
                requested += folded
                if (failBreakdown) throw IllegalStateException("simulated breakdown failure")
                listOf(row)
            },
            censusError = "Could not load tags",
            sheetLoadError = "Could not load this tag's papers"
        )

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun aFailedBreakdownKeepsTheTagShowsASheetErrorAndRetryReloadsThatTag() {
        failBreakdown = true
        viewModel.openTag(tag)
        idle()

        val failed = viewModel.state.value
        assertEquals("algebra", failed.selectedFolded)
        assertEquals("Algebra", failed.selectedLabel)
        assertEquals("Could not load this tag's papers", failed.sheetError)
        assertNull("a sheet failure must not overwrite the census error", failed.error)
        assertFalse(failed.breakdownLoading)
        assertTrue(failed.breakdown.isEmpty())
        // The UI reaches "no papers" only when the sheet has no error. The
        // regression is precisely this error being absent while rows are empty.
        assertNotNull("the sheet must report failure, not claim no papers", failed.sheetError)

        failBreakdown = false
        viewModel.retryBreakdown()
        idle()

        val retried = viewModel.state.value
        assertNull(retried.sheetError)
        assertFalse(retried.breakdownLoading)
        assertEquals(listOf(row), retried.breakdown)
        assertEquals("retry must re-read the stored tag", listOf("algebra", "algebra"), requested)
    }

    @Test
    fun aSheetErrorIsClearedByOpeningOrClosingTheSheetButNotByTyping() {
        failBreakdown = true
        viewModel.openTag(tag)
        idle()
        viewModel.onQuery("alg")
        assertEquals("alg", viewModel.state.value.query)
        assertNotNull(viewModel.state.value.sheetError)

        viewModel.closeTag()
        assertNull(viewModel.state.value.sheetError)
        assertNull(viewModel.state.value.selectedFolded)
        assertTrue(viewModel.state.value.breakdown.isEmpty())

        failBreakdown = false
        viewModel.openTag(tag)
        idle()
        assertNull(viewModel.state.value.sheetError)
        assertEquals(listOf(row), viewModel.state.value.breakdown)
    }

    @Test
    fun aQueryTypedWhileTheCensusLoadsSurvivesTheResult() {
        val gate = CompletableDeferred<Unit>()
        val vm = newViewModel(census = {
            gate.await()
            TagsCensus(true, listOf(tag))
        })
        vm.onQuery("alg")
        gate.complete(Unit)
        idle()

        assertEquals("alg", vm.state.value.query)
        assertEquals(listOf(tag), vm.state.value.tags)
        assertFalse(vm.state.value.loading)
    }
}
