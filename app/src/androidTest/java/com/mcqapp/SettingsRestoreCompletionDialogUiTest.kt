package com.mcqapp

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.ui.common.COMPLETION_DIALOG_SCRIM_TAG
import com.mcqapp.ui.common.COMPLETION_DIALOG_TITLE_TAG
import com.mcqapp.ui.common.COMPLETION_DIALOG_VIEWPORT_TAG
import com.mcqapp.ui.common.COMPLETION_OK_TAG
import com.mcqapp.ui.common.CompletionAction
import com.mcqapp.ui.common.testTag
import com.mcqapp.ui.settings.RestoreReportDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The restore report used the same clipped AlertDialog `dismissButton` column
 * as the import report. It now shares the bounded host, so this pins the same
 * small-screen contract for both the named-paper and empty-backup cases.
 */
@RunWith(AndroidJUnit4::class)
class SettingsRestoreCompletionDialogUiTest {

    @get:Rule
    val compose = createComposeRule()

    // Locale-resolved copy: never assert an English literal.
    private val app get() = ApplicationProvider.getApplicationContext<McqApplication>()

    private val longReport = buildString { repeat(24) { append("Restored item $it on this line.\n") } }

    private fun setDialog(
        paperId: String?,
        onDismiss: () -> Unit = {},
        onStudy: (String) -> Unit = {},
        onTest: (String) -> Unit = {},
        onOpenPaper: (String) -> Unit = {},
        onOpenLibrary: () -> Unit = {}
    ) {
        compose.setContent {
            MaterialTheme {
                RestoreReportDialog(
                    report = longReport,
                    paperId = paperId,
                    onDismiss = onDismiss,
                    onStudy = onStudy,
                    onTest = onTest,
                    onOpenPaper = onOpenPaper,
                    onOpenLibrary = onOpenLibrary,
                    modifier = Modifier.requiredSize(320.dp, 480.dp)
                )
            }
        }
        compose.waitForIdle()
    }

    private fun viewport(): DpRect = compose.onNodeWithTag(COMPLETION_DIALOG_VIEWPORT_TAG)
        .getUnclippedBoundsInRoot()

    private fun assertInside(tag: String, viewport: DpRect) {
        val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        assertTrue(
            "$tag must sit inside the restore dialog viewport " +
                "(bounds=$bounds, viewport=$viewport)",
            bounds.top >= viewport.top && bounds.bottom <= viewport.bottom &&
                bounds.left >= viewport.left && bounds.right <= viewport.right
        )
    }

    @Test
    fun namedPaperOffersEveryActionInsideTheViewport() {
        setDialog(paperId = "p1")
        val viewport = viewport()

        compose.onNodeWithTag(COMPLETION_DIALOG_TITLE_TAG)
            .assertIsDisplayed()
            .assertTextEquals(app.getString(R.string.restore_backup))
        (listOf(CompletionAction.STUDY, CompletionAction.TEST, CompletionAction.OPEN_PAPER)
            .map { it.testTag() } + CompletionAction.OPEN_LIBRARY.testTag() + COMPLETION_OK_TAG)
            .forEach { tag ->
                compose.onNodeWithTag(tag).assertIsDisplayed()
                assertInside(tag, viewport)
            }
    }

    @Test
    fun emptyBackupOffersOnlyOpenLibraryAndOk() {
        setDialog(paperId = null)
        val viewport = viewport()

        compose.onNodeWithTag("import-open-library").assertIsDisplayed()
        compose.onNodeWithTag(COMPLETION_OK_TAG).assertIsDisplayed()
        assertInside("import-open-library", viewport)
        assertInside(COMPLETION_OK_TAG, viewport)
        listOf("import-study-now", "import-take-test", "import-open-paper").forEach { tag ->
            compose.onNodeWithTag(tag).assertDoesNotExist()
        }
    }

    /**
     * The full-screen dialog window has no platform-detected dim area, so the
     * scrim behind the card must reproduce the old AlertDialog's outside tap.
     */
    @Test
    fun tappingOutsideTheCardDismissesTheRestoreReport() {
        var dismissCalls = 0
        setDialog(paperId = "p1", onDismiss = { dismissCalls++ })

        // Top-left corner of the 320x480 viewport, far from the centred card.
        compose.onNodeWithTag(COMPLETION_DIALOG_SCRIM_TAG)
            .performTouchInput { click(Offset(8f, 8f)) }

        assertEquals(1, dismissCalls)
    }

    @Test
    fun dismissAndFollowUpCallbacksStillRun() {
        var dismissCalls = 0
        var opened = ""
        setDialog(
            paperId = "p1",
            onDismiss = { dismissCalls++ },
            onOpenPaper = { opened = it }
        )

        compose.onNodeWithTag(COMPLETION_OK_TAG).performClick()
        compose.onNodeWithTag("import-open-paper").performClick()

        assertEquals(1, dismissCalls)
        assertEquals("p1", opened)
    }
}
