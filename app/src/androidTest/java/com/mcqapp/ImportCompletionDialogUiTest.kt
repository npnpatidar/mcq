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
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.data.io.ImportNote
import com.mcqapp.data.io.ImportReport
import com.mcqapp.ui.common.COMPLETION_DIALOG_SCRIM_TAG
import com.mcqapp.ui.common.COMPLETION_DIALOG_TITLE_TAG
import com.mcqapp.ui.common.COMPLETION_DIALOG_VIEWPORT_TAG
import com.mcqapp.ui.common.COMPLETION_OK_TAG
import com.mcqapp.ui.common.CompletionAction
import com.mcqapp.ui.common.testTag
import com.mcqapp.ui.importscreen.IMPORT_REPORT_ANKI_NOTES_TAG
import com.mcqapp.ui.importscreen.IMPORT_REPORT_NOTICE_TAG
import com.mcqapp.ui.importscreen.ImportCompletionDialog
import com.mcqapp.ui.importscreen.ImportReportLineKind
import com.mcqapp.ui.importscreen.importReportLineTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The reported defect: after an import, "Import complete" showed the report and
 * OK, but the follow-up buttons were drawn below the screen. The old layout put
 * a Column of TextButtons in AlertDialog's `dismissButton` slot — a bottom row
 * with no height bound — so a long report pushed them out of the window.
 *
 * This test renders the extracted [ImportCompletionDialog] in a fixed 320x480
 * viewport (a narrow phone) and pins the important part of the contract: every
 * action, including OK, is entirely inside the viewport with no scrolling, for
 * both a common three-line report and the longest possible one. It cannot even
 * compile against the old layout (there was no composable to render); if the
 * buttons are ever returned to an unbounded AlertDialog slot, the bounds
 * assertions below fail instead.
 *
 * Instrumentation only: CI runs this on x86_64, the ARM64 host cannot.
 */
@RunWith(AndroidJUnit4::class)
class ImportCompletionDialogUiTest {

    @get:Rule
    val compose = createComposeRule()

    // Locale-resolved copy: the app's language choice must not make the title
    // assertion fail on a translated build.
    private val app get() = ApplicationProvider.getApplicationContext<McqApplication>()

    private val shortReport = ImportReport(
        newPapers = 1,
        updatedPapers = 0,
        newQuestions = 2,
        updatedQuestions = 1,
        duplicateQuestions = 0
    )

    /** Every counted line plus Anki notes and the progress-skipped notice. */
    private val maximalReport = ImportReport(
        newPapers = 1,
        updatedPapers = 2,
        newQuestions = 3,
        updatedQuestions = 4,
        duplicateQuestions = 5,
        answersRefreshed = 6,
        restoredSchedules = 7,
        restoredBookmarks = 8,
        restoredAttempts = 9,
        droppedAnkiStems = 10,
        recallConverted = 11,
        schedulesReset = 12,
        rowsSkipped = 13,
        // Only the missing-media note here: an AnkiDroppedCards note would
        // deliberately suppress the DROPPED_ANKI_STEMS line (the note already
        // says it), and this test wants every line tag present at once.
        importNotes = listOf(ImportNote.AnkiMissingMedia(3)),
        progressRestoreSkipped = true
    )

    private fun setDialog(
        report: ImportReport,
        paperId: String? = "p1",
        onStudy: (String) -> Unit = {},
        onTest: (String) -> Unit = {},
        onOpenPaper: (String) -> Unit = {},
        onOpenLibrary: () -> Unit = {},
        onOk: () -> Unit = {}
    ) {
        compose.setContent {
            MaterialTheme {
                ImportCompletionDialog(
                    report = report,
                    paperId = paperId,
                    onStudy = onStudy,
                    onTest = onTest,
                    onOpenPaper = onOpenPaper,
                    onOpenLibrary = onOpenLibrary,
                    onOk = onOk,
                    // A small phone, independent of the test device's screen.
                    modifier = Modifier.requiredSize(320.dp, 480.dp)
                )
            }
        }
        compose.waitForIdle()
    }

    /** With a named paper the action set is study/test/open paper only. */
    private val paperActionTags: List<String> =
        listOf(CompletionAction.STUDY, CompletionAction.TEST, CompletionAction.OPEN_PAPER)
            .map { it.testTag() }

    private fun viewport(): DpRect = compose.onNodeWithTag(COMPLETION_DIALOG_VIEWPORT_TAG)
        .getUnclippedBoundsInRoot()

    private fun assertInside(tag: String, viewport: DpRect) {
        val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        assertTrue(
            "$tag must sit inside the dialog viewport " +
                "(bounds=$bounds, viewport=$viewport)",
            bounds.top >= viewport.top && bounds.bottom <= viewport.bottom &&
                bounds.left >= viewport.left && bounds.right <= viewport.right
        )
    }

    /** Positive: the common report leaves every follow-up action on screen. */
    @Test
    fun everyActionIsVisibleWithoutScrollingAt320Dp() {
        setDialog(shortReport)
        val viewport = viewport()

        compose.onNodeWithTag(COMPLETION_DIALOG_TITLE_TAG)
            .assertIsDisplayed()
            .assertTextEquals(app.getString(R.string.import_complete))
        compose.onNodeWithTag(importReportLineTag(ImportReportLineKind.NEW_PAPERS)).assertIsDisplayed()
        compose.onNodeWithTag(importReportLineTag(ImportReportLineKind.NEW_QUESTIONS)).assertIsDisplayed()
        compose.onNodeWithTag(importReportLineTag(ImportReportLineKind.UPDATED_QUESTIONS)).assertIsDisplayed()

        (paperActionTags + COMPLETION_OK_TAG).forEach { tag ->
            compose.onNodeWithTag(tag).assertIsDisplayed()
            assertInside(tag, viewport)
        }
        assertTrue(
            "the fixed viewport must really be 320dp wide",
            (viewport.right - viewport.left).value <= 320f + 1f
        )
    }

    /**
     * Positive/regression: the longest report keeps all of its lines (scrolling
     * inside the bounded slot) while every action and OK stay visible.
     */
    @Test
    fun maximalReportKeepsEveryLineAndEveryActionInsideTheViewport() {
        setDialog(maximalReport)
        val viewport = viewport()

        (paperActionTags + COMPLETION_OK_TAG).forEach { tag ->
            compose.onNodeWithTag(tag).assertIsDisplayed()
            assertInside(tag, viewport)
        }

        ImportReportLineKind.entries.forEach { kind ->
            val tag = importReportLineTag(kind)
            compose.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            val bounds = compose.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue(
                "$tag must be reachable inside the bounded report area " +
                    "(bounds=$bounds, viewport=$viewport)",
                bounds.top >= viewport.top && bounds.bottom <= viewport.bottom
            )
        }
        compose.onNodeWithTag(IMPORT_REPORT_ANKI_NOTES_TAG).performScrollTo().assertIsDisplayed()
        assertInside(IMPORT_REPORT_ANKI_NOTES_TAG, viewport)
        compose.onNodeWithTag(IMPORT_REPORT_NOTICE_TAG).performScrollTo().assertIsDisplayed()
        assertInside(IMPORT_REPORT_NOTICE_TAG, viewport)
    }

    /**
     * The import report deliberately kept the old AlertDialog's no-op dismiss.
     * Its scrim tap must not consume the result or navigate anywhere: those are
     * the only observable effects a dismissal could have on this screen.
     */
    @Test
    fun tappingTheScrimNeverTriggersAnImportDismissOrNavigation() {
        var calls = 0
        setDialog(
            report = shortReport,
            onStudy = { calls++ },
            onTest = { calls++ },
            onOpenPaper = { calls++ },
            onOpenLibrary = { calls++ },
            onOk = { calls++ }
        )

        // Top-left corner of the 320x480 viewport, outside the centred card.
        compose.onNodeWithTag(COMPLETION_DIALOG_SCRIM_TAG)
            .performTouchInput { click(Offset(8f, 8f)) }

        assertEquals(0, calls)
    }

    /** Every tag survives the new layout and is still tappable on a small screen. */
    @Test
    fun allFollowUpActionsAndOkInvokeTheirOwnCallback() {
        var studied = ""
        var tested = ""
        var opened = ""
        var okCalls = 0
        setDialog(
            report = shortReport,
            onStudy = { studied = it },
            onTest = { tested = it },
            onOpenPaper = { opened = it },
            onOk = { okCalls++ }
        )

        compose.onNodeWithTag("import-study-now").performClick()
        compose.onNodeWithTag("import-take-test").performClick()
        compose.onNodeWithTag("import-open-paper").performClick()
        compose.onNodeWithTag(COMPLETION_OK_TAG).performClick()

        assertEquals("p1", studied)
        assertEquals("p1", tested)
        assertEquals("p1", opened)
        assertEquals(1, okCalls)
    }

    /** An import with no identifiable paper offers only Open library. */
    @Test
    fun anUnidentifiablePaperOffersOnlyOpenLibrary() {
        var libraryCalls = 0
        setDialog(
            report = shortReport,
            paperId = null,
            onOpenLibrary = { libraryCalls++ }
        )

        compose.onNodeWithTag("import-open-library")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, libraryCalls)
        paperActionTags.forEach { tag ->
            compose.onNodeWithTag(tag).assertDoesNotExist()
        }
    }
}
