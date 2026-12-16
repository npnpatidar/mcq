package com.mcqapp

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveBy
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.compose.ui.test.click
import androidx.compose.ui.test.cancel
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Browse's two ways to reach a numbered question fast (runs on the CI
 * emulator): the go-to-question dialog for an exact jump, and the draggable
 * scrollbar thumb for scrubbing. Both fail on the pre-feature tree — there
 * is no entry point, no dialog and no thumb. The seeded paper is small (an
 * emulator cannot hold a million rows); the million-row mapping math is
 * pinned by BrowseJumpScrollbarMathTest on the JVM.
 */
@RunWith(AndroidJUnit4::class)
class BrowseJumpScrollbarUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Jump Scrollbar", CATEGORY, "Only Cat")
        for (i in 1..COUNT) {
            repository.saveQuestion(
                Question(
                    id = "$PAPER-q$i",
                    categoryId = CATEGORY,
                    elements = listOf(ContentElement.TextElement("JumpItem $i")),
                    options = listOf(QuestionOption("a", "A$i"), QuestionOption("b", "B$i")),
                    correctOptionIds = setOf("a")
                )
            )
        }
        repository.ensurePaperAndCategory(SMALL_PAPER, "UITest Jump Small", SMALL_CATEGORY, "Only Cat")
        for (i in 1..SMALL_COUNT) {
            repository.saveQuestion(
                Question(
                    id = "$SMALL_PAPER-q$i",
                    categoryId = SMALL_CATEGORY,
                    elements = listOf(ContentElement.TextElement("SmallItem $i")),
                    options = listOf(QuestionOption("a", "A$i"), QuestionOption("b", "B$i")),
                    correctOptionIds = setOf("a")
                )
            )
        }
        repository.ensurePaperAndCategory(EMPTY_PAPER, "UITest Jump Empty", EMPTY_CATEGORY, "Only Cat")
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(PAPER)
        repository.deletePaper(SMALL_PAPER)
        repository.deletePaper(EMPTY_PAPER)
    }

    private fun open(paperId: String = PAPER) {
        compose.setContent {
            BrowseScreen(
                repository = repository,
                paperId = paperId,
                navController = rememberNavController()
            )
        }
    }

    private fun awaitRow(text: String) {
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The row and the top bar are separate recompositions: the go-to action
        // only appears once itemCount > 0, which may be one frame behind the
        // row that woke the wait.
        compose.waitForIdle()
    }

    @Test
    fun goToDialogJumpsToAFarNumberedQuestion() {
        open()
        awaitRow("JumpItem 1")

        compose.onNodeWithTag(GO_TO_TAG).assertIsDisplayed().performClick()
        compose.onNodeWithTag(GO_TO_INPUT_TAG).assertIsDisplayed()
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsNotEnabled()
        compose.onNodeWithText(app.getString(R.string.browse_go_to_question_range, COUNT))
            .assertIsDisplayed()

        compose.onNodeWithTag(GO_TO_INPUT_TAG).performTextReplacement(FAR.toString())
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsEnabled().performClick()

        awaitRow("JumpItem $FAR")
        compose.waitForIdle()
        compose.onNodeWithText("JumpItem $FAR", substring = true).assertIsDisplayed()
        // The row displays its own number, dropped below the pinned header.
        compose.onNodeWithText("$FAR.").assertIsDisplayed()
    }

    @Test
    fun goToDialogRefusesBlankZeroAndOverRangeWithoutMoving() {
        open()
        awaitRow("JumpItem 1")
        compose.onNodeWithTag(GO_TO_TAG).performClick()

        val invalid = app.getString(R.string.browse_go_to_question_invalid, COUNT)
        val input = compose.onNodeWithTag(GO_TO_INPUT_TAG)

        // Blank: nothing to confirm yet, and no error noise.
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsNotEnabled()
        // Zero is below the first question.
        input.performTextReplacement("0")
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsNotEnabled()
        compose.onNodeWithText(invalid).assertIsDisplayed()
        // Past the last question of the current results.
        input.performTextReplacement((COUNT + 1).toString())
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsNotEnabled()
        compose.onNodeWithText(invalid).assertIsDisplayed()
        // Not a number at all.
        input.performTextReplacement("abc")
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsNotEnabled()
        compose.onNodeWithText(invalid).assertIsDisplayed()
        // A digit string far wider than an Int: still just invalid.
        input.performTextReplacement("9999999999")
        compose.onNodeWithTag(GO_TO_CONFIRM_TAG).assertIsNotEnabled()

        input.performTextClearance()
        // Cancel out; the list must still be showing the first row.
        compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("JumpItem 1", substring = true).assertIsDisplayed()
    }

    @Test
    fun scrollbarThumbIsShownAndADragDownLandsNearTheMiddle() {
        open()
        awaitRow("JumpItem 1")
        compose.onNodeWithTag(THUMB_TAG).assertIsDisplayed()
        // Nothing is being dragged yet, so no bubble. A cleared bubble is not
        // in the merged tree, so both queries read the unmerged one.
        compose.onNodeWithTag(BUBBLE_TAG, useUnmergedTree = true).assertDoesNotExist()

        val listBounds = compose.onNodeWithTag("browse-list").fetchSemanticsNode().boundsInRoot
        val thumbBounds = compose.onNodeWithTag(THUMB_TAG).fetchSemanticsNode().boundsInRoot
        val dragDy = (listBounds.height - thumbBounds.height) / 2f
        assertTrue("the drag must have room to travel", dragDy > 0f)

        // Hold the drag halfway down (finger still down) and read the
        // bubble: it must name a question near the middle of the paper. The
        // gesture is split in two on purpose — the thumb node has moved when
        // the second half runs, so the release must not reuse old coordinates.
        compose.onNodeWithTag(THUMB_TAG).performTouchInput {
            down(center)
            moveBy(Offset(0f, dragDy), delayMillis = 300)
        }
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithTag(BUBBLE_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val bubbleText = compose.onNodeWithTag(BUBBLE_TAG, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text].first().text
        val bubbleNumber = bubbleText.removePrefix("#").toIntOrNull()
        assertTrue(
            "bubble must show a question number near the middle, was: $bubbleText",
            bubbleNumber != null && bubbleNumber in MIDDLE_RANGE
        )
        // Same node, merged tree: the bubble is cleared out of it, so a
        // TalkBack reader never hears a transient duplicate of the thumb's
        // own description while the finger moves.
        assertTrue(
            "the bubble must stay out of the merged semantics tree",
            compose.onAllNodesWithTag(BUBBLE_TAG).fetchSemanticsNodes().isEmpty()
        )

        // Release at the pointer's current position. up() takes only a pointer
        // id (no position argument in Compose ui-test 1.12.1), so it lifts
        // where the finger is now — not at the old centre plus dragDy, which
        // would overshoot because the thumb moved with the finger.
        compose.onNodeWithTag(THUMB_TAG).performTouchInput { up() }
        // Exact landing: the question the bubble showed at release is the one
        // now first-visible (the row's own number label is "N.").
        val landed = bubbleNumber!!
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithText("JumpItem $landed", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithText("$landed.").assertIsDisplayed()
        compose.onNodeWithText("1.").assertDoesNotExist()
        compose.onNodeWithTag(BUBBLE_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun scrollbarThumbIsHiddenWhenEveryQuestionFits() {
        open(SMALL_PAPER)
        awaitRow("SmallItem 1")
        compose.waitForIdle()
        compose.onNodeWithTag(THUMB_TAG).assertDoesNotExist()
    }

    /**
     * The entry point itself is hidden while the current results are empty, so
     * the top bar never offers a jump into nothing. (A regression pin: on the
     * pre-feature tree there was no action to hide, so only the other tests
     * prove the feature's presence.)
     */
    @Test
    fun goToActionIsAbsentWhileThePaperHasNoQuestions() {
        open(EMPTY_PAPER)
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithText(app.getString(R.string.no_questions_in_this_paper))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(GO_TO_TAG).assertDoesNotExist()
    }

    @Test
    fun bubbleUpdatesDuringDragAndReleaseLandsExactlyThere() {
        open()
        awaitRow("JumpItem 1")

        val listBounds = compose.onNodeWithTag("browse-list").fetchSemanticsNode().boundsInRoot
        val thumbBounds = compose.onNodeWithTag(THUMB_TAG).fetchSemanticsNode().boundsInRoot
        val dragDy = (listBounds.height - thumbBounds.height) / 2f
        val smallStep = dragDy / 4f

        compose.onNodeWithTag(THUMB_TAG).performTouchInput {
            down(center)
            moveBy(Offset(0f, smallStep), delayMillis = 200)
        }
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithTag(BUBBLE_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        val firstBubble = compose.onNodeWithTag(BUBBLE_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].first().text
            .removePrefix("#").toInt()

        // Move further down while still holding; the bubble must follow.
        compose.onNodeWithTag(THUMB_TAG).performTouchInput {
            moveBy(Offset(0f, smallStep * 2f), delayMillis = 200)
        }
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            val text = compose.onAllNodesWithTag(BUBBLE_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().firstOrNull()
                ?.config?.getOrElse(SemanticsProperties.Text) { emptyList() }
                ?.firstOrNull()?.text ?: return@waitUntil false
            val n = text.removePrefix("#").toIntOrNull() ?: return@waitUntil false
            n > firstBubble
        }
        val secondBubble = compose.onNodeWithTag(BUBBLE_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.Text].first().text
            .removePrefix("#").toInt()
        assertTrue("bubble must move down ($firstBubble -> $secondBubble)", secondBubble > firstBubble)

        compose.onNodeWithTag(THUMB_TAG).performTouchInput { up() }
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithText("$secondBubble.", substring = false)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        // Exact landing: the last bubble value is the first-visible question.
        compose.onNodeWithText("$secondBubble.").assertIsDisplayed()
        // Exactly one jump on release: the landed row stays put (no drift).
        repeat(3) { compose.waitForIdle() }
        compose.onNodeWithText("$secondBubble.").assertIsDisplayed()
        compose.onNodeWithText("1.").assertDoesNotExist()
    }

    @Test
    fun dragCancelLeavesTheListWhereItWas() {
        open()
        awaitRow("JumpItem 1")

        val listBounds = compose.onNodeWithTag("browse-list").fetchSemanticsNode().boundsInRoot
        val thumbBounds = compose.onNodeWithTag(THUMB_TAG).fetchSemanticsNode().boundsInRoot
        val dragDy = (listBounds.height - thumbBounds.height) / 2f

        compose.onNodeWithTag(THUMB_TAG).performTouchInput {
            down(center)
            moveBy(Offset(0f, dragDy), delayMillis = 300)
        }
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithTag(BUBBLE_TAG, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        // Abort the drag (system gesture / cancellation) instead of lifting.
        compose.onNodeWithTag(THUMB_TAG).performTouchInput { cancel() }
        compose.waitForIdle()

        // No jump happened and no bubble remains.
        compose.onNodeWithText("JumpItem 1", substring = true).assertIsDisplayed()
        compose.onNodeWithText("1.").assertIsDisplayed()
        compose.onNodeWithTag(BUBBLE_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun scrollbarOverlaysEndMarginWithoutExtraStrip() {
        open()
        awaitRow("JumpItem 1")
        val thumbBounds = compose.onNodeWithTag(THUMB_TAG).fetchSemanticsNode().boundsInRoot
        val listBounds = compose.onNodeWithTag("browse-list").fetchSemanticsNode().boundsInRoot
        val rowBounds = compose.onNodeWithTag("browse-row-$PAPER-q1")
            .fetchSemanticsNode().boundsInRoot
        val normalEndPaddingPx = with(compose.density) { 16.dp.toPx() }
        val thumbWidthPx = with(compose.density) { 14.dp.toPx() }
        val oldStripPx = with(compose.density) { 48.dp.toPx() }
        // Tolerance: 2 px. dp->px rounding can shift a laid-out edge by 1 px on
        // non-integer densities; 2 px is tight enough to catch a 48dp reserved
        // strip regression (32dp difference) while staying stable across densities.
        val pxTolerance = 2f

        // No extra reserved strip: the row ends at the normal 16dp list padding,
        // not 48dp inward. This is the owner-reported regression ("shifted to left").
        val expectedRowRight = listBounds.right - normalEndPaddingPx
        assertTrue(
            "row right ${rowBounds.right} must be ${normalEndPaddingPx}px (16dp) from list right " +
                "${listBounds.right} (expected $expectedRowRight, tolerance ${pxTolerance}px); " +
                "a 48dp reserved strip would place it at ${listBounds.right - oldStripPx}",
            abs(rowBounds.right - expectedRowRight) <= pxTolerance
        )
        assertTrue(
            "row right ${rowBounds.right} must not be pushed in by a 48dp reserved strip " +
                "(list right ${listBounds.right})",
            rowBounds.right >= listBounds.right - oldStripPx + 10f
        )

        // The pill is a 14dp overlay at the screen edge, inside the natural margin.
        assertTrue(
            "thumb width expected ${thumbWidthPx}px (14dp), was ${thumbBounds.width} (tolerance ${pxTolerance}px)",
            abs(thumbBounds.width - thumbWidthPx) <= pxTolerance
        )
        assertTrue(
            "thumb right ${thumbBounds.right} should align with list right ${listBounds.right} (tolerance ${pxTolerance}px)",
            abs(thumbBounds.right - listBounds.right) <= pxTolerance
        )
    }

    @Test
    fun scrollbarDoesNotSwallowRowActionButtons() {
        open()
        awaitRow("JumpItem 1")
        compose.onNodeWithTag(THUMB_TAG).assertIsDisplayed()

        // A real touch (not semantics performClick) so hit testing is exercised.
        // The action row can be wider than a narrow card (six 48dp buttons plus
        // spacing), so the delete button may sit past the visible edge when the
        // horizontalScroll row is at offset 0. Bring it fully into view first;
        // performScrollTo() moves the scrollable row (semantics), the tap below
        // is a real touch, so hit-testing through the overlay/strip is still what
        // is proven. The delete button is the target (not a more-visible sibling)
        // to keep the assertion literal: a row action tap reaches the row.
        val deleteTag = "browse-delete-$PAPER-q1"
        compose.onNodeWithTag(deleteTag).performScrollTo()
        compose.onNodeWithTag(deleteTag).assertIsDisplayed()
        compose.onNodeWithTag(deleteTag).performTouchInput { click() }
        compose.waitUntil(JUMP_TIMEOUT_MS) {
            compose.onAllNodesWithText(app.getString(R.string.cancel))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // The delete confirmation dialog opened, proving the tap reached the row action.
        compose.onNodeWithText(app.getString(R.string.delete)).assertIsDisplayed()
        // Leave no dialog behind so a later test in the same class is not blocked.
        compose.onNodeWithText(app.getString(R.string.cancel)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.delete)).assertDoesNotExist()
    }

    private companion object {
        const val PAPER = "uitest-jump-paper"
        const val CATEGORY = "uitest-jump-c"
        const val COUNT = 200

        /** Past the first page (120), inside the paging jump threshold. */
        const val FAR = 150

        const val SMALL_PAPER = "uitest-jump-small-paper"
        const val SMALL_CATEGORY = "uitest-jump-small-c"
        // One question plus the sticky controls header: the thumb hides when
        // the pinned header plus this one row fit the viewport (total items <=
        // visible items). A normal emulator viewport fits them; this is the
        // smallest scrollable-by-count case, not a density-independent guarantee.
        const val SMALL_COUNT = 1

        const val EMPTY_PAPER = "uitest-jump-empty-paper"
        const val EMPTY_CATEGORY = "uitest-jump-empty-c"

        const val GO_TO_TAG = "browse-go-to-question"
        const val GO_TO_INPUT_TAG = "browse-go-to-input"
        const val GO_TO_CONFIRM_TAG = "browse-go-to-confirm"
        const val THUMB_TAG = "browse-scrollbar-thumb"
        const val BUBBLE_TAG = "browse-scrollbar-bubble"

        const val JUMP_TIMEOUT_MS = 60_000L

        /** Halfway down a 200-question list, with viewport slack both ways. */
        val MIDDLE_RANGE = 85..115
    }
}
