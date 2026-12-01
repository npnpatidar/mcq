package com.mcqapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.repository.SuspendStore
import com.mcqapp.data.repository.SuspendedCard
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.study.SuspendedCardsDialog
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The hidden-cards dialog, as the learner meets it.
 *
 * It used to be one long row per card with the word "Suspended" repeated down
 * the list, a text "Unsuspend" button that ate half of every row, and no way
 * to remove a question that should never have been in the bank. The list had
 * no height cap either: it grew with the paper, so a paper with a handful of
 * hidden cards stretched the popup out to the window's edge.
 *
 * The paper is seeded for real (real question ids, real suspension flags), and
 * the dialog is rendered over the cards the seed produced. The list is held in
 * local state so an action that removes a card is visible in the list, which
 * is what the screen's reload does behind it.
 */
@RunWith(AndroidJUnit4::class)
class SuspendedCardsDialogUiTest {

    @get:Rule
    val compose = createComposeRule()

    // Locale-proof copy assertions: resolve the same resources the dialog
    // renders instead of pinning English text.
    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    private val paperId = "ui-suspended-cards"
    private val categoryId = "$paperId-cat"

    // A crashed earlier run must not leave rows behind for the next one.
    @Before
    fun clearPaper() = runBlocking {
        repository.deletePaper(paperId)
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(paperId)
    }

    private fun question(
        id: String,
        text: String = "Hidden question ${id.substringAfterLast('-')}?"
    ) = Question(
        id = id,
        categoryId = categoryId,
        text = text,
        options = listOf(QuestionOption("$id-a", "Alpha"), QuestionOption("$id-b", "Beta")),
        correctOptionIds = setOf("$id-a")
    )

    /**
     * A paper with [suspended] suspended cards and one buried card. The buried
     * card is there so the status mark has two states to tell apart: it is
     * buried without ever being suspended.
     */
    private fun seed(suspended: Int): List<SuspendedCard> = runBlocking {
        repository.ensurePaperAndCategory(paperId, "UISuspended Paper", categoryId, "Cat")
        val store = SuspendStore(AppDatabase.get(app.applicationContext))
        repeat(suspended) { index ->
            val id = "$paperId-q$index"
            repository.saveQuestion(question(id))
            store.suspend(paperId, id)
        }
        val buriedId = "$paperId-buried"
        repository.saveQuestion(question(buriedId))
        store.bury(paperId, buriedId, System.currentTimeMillis() + 86_400_000L)
        store.suspendedCards(paperId, System.currentTimeMillis())
    }

    /**
     * The name the dialog's TalkBack descriptions use: the stem capped at 40
     * characters plus an ellipsis, or the app's fallback when it is blank.
     */
    private fun spokenNameFor(text: String): String {
        val trimmed = text.trim()
        val shortened = if (trimmed.length > 40) trimmed.take(40) + "…" else trimmed
        return shortened.ifBlank { app.getString(R.string.delete_question_fallback_name) }
    }

    /** The name the delete confirmation uses: the editor's 80-character cap. */
    private fun confirmNameFor(text: String): String {
        val trimmed = text.trim()
        val shortened = if (trimmed.length > 80) trimmed.take(80) + "…" else trimmed
        return shortened.ifBlank { app.getString(R.string.delete_question_fallback_name) }
    }

    /** The dialog over [cards], with the list kept in local state. */
    private fun setDialog(cards: List<SuspendedCard>, errorMessage: String? = null) {
        compose.setContent {
            var current by remember { mutableStateOf(cards) }
            MaterialTheme {
                SuspendedCardsDialog(
                    cards = current,
                    onUnsuspend = { id -> current = current.filterNot { it.questionId == id } },
                    onDelete = { id -> current = current.filterNot { it.questionId == id } },
                    onDismiss = {},
                    errorMessage = errorMessage
                )
            }
        }
        compose.waitForIdle()
    }

    /** Scrolls a row into the viewport before it is asserted on. */
    private fun scrollToRow(questionId: String) {
        compose.onNodeWithTag("study-suspended-list")
            .performScrollToNode(hasTestTag("study-suspended-row-" + questionId))
        compose.waitForIdle()
    }

    /**
     * One icon's drawn bounds. Read from the unmerged tree because a clickable
     * node reports its min-touch-expanded bounds — 48 dp however small its
     * layout box — so the action buttons cannot tell the old row from the new
     * one. An icon is not clickable, so its bounds are the glyph itself.
     */
    private fun iconBounds(contentDescription: String): Rect =
        compose.onNodeWithContentDescription(contentDescription, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot

    private fun dp(px: Float) = with(compose.density) { px.toDp() }

    /** Waits for a matcher to leave the tree (a dismissed dialog, a removed row). */
    private fun waitForGone(matcher: SemanticsMatcher) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()
        }
    }

    /**
     * The list has to scroll: a paper with many hidden cards used to stretch
     * the popup, because the list grew with the paper instead of being bounded.
     */
    @Test
    fun theListScrollsInsteadOfGrowingTheDialog() {
        val cards = seed(suspended = 12)
        assertEquals(13, cards.size)
        setDialog(cards)
        compose.onNodeWithText(app.getString(R.string.suspend_dialog_title), substring = false)
            .assertIsDisplayed()

        // The list has its own ceiling (280 dp in the dialog), so the popup
        // stays a popup. The slack below leaves density rounding alone.
        val list = compose.onNodeWithTag("study-suspended-list").fetchSemanticsNode()
        val listHeight = with(compose.density) { list.size.height.toDp() }
        assertTrue(
            "the list must stay bounded, but it was $listHeight",
            listHeight <= 320.dp
        )

        // The tail is not on screen yet: it is only reachable by scrolling.
        val last = cards.last()
        compose.onNodeWithTag("study-suspended-row-" + last.questionId).assertDoesNotExist()

        scrollToRow(last.questionId)
        compose.onNodeWithTag("study-suspended-row-" + last.questionId).assertIsDisplayed()
    }

    /**
     * The status is a mark beside the question, not the word "Suspended"
     * repeated down the list, and every mark names its own card so TalkBack
     * can tell the rows apart. Asserted one row at a time: at a large font
     * scale not every row is composed at once.
     */
    @Test
    fun everyRowsStatusNamesItsOwnCard() {
        val cards = seed(suspended = 3)
        setDialog(cards)

        cards.forEach { card ->
            scrollToRow(card.questionId)
            val description = app.getString(
                if (card.suspended) R.string.suspend_status_suspended
                else R.string.suspend_status_buried,
                spokenNameFor(card.text)
            )
            compose.onNodeWithContentDescription(description).assertIsDisplayed()
            // The row shows the question, not a status word: nothing else is
            // rendered for the state but the icon's description.
            compose.onNodeWithTag("study-suspended-row-" + card.questionId)
                .assertTextEquals(card.text)
        }

        // The descriptions really are per card, not one repeated label.
        val descriptions = cards.map {
            app.getString(
                if (it.suspended) R.string.suspend_status_suspended
                else R.string.suspend_status_buried,
                spokenNameFor(it.text)
            )
        }
        assertEquals(
            "each row's status description must name its own card",
            descriptions.size,
            descriptions.toSet().size
        )
    }

    /**
     * The row's three marks are evenly spaced and both actions draw Material's
     * 24 dp glyph. The old row drew 20 dp glyphs in buttons that reserved 48 dp
     * of layout, so the restore↔delete gap was 28 dp, the status↔restore gap
     * 15 dp, and the delete glyph sat 14 dp from the row's edge. The 20 dp
     * widths and the 28 dp gap fail the old layout outright; sizes allow ±1 dp
     * for density rounding, so the 15→16 dp gap guards the new row rather than
     * proving the old one wrong on its own.
     */
    @Test
    fun theRowIconsAreEvenlySpacedAtTheMaterialGlyphSize() {
        val cards = seed(suspended = 1)
        setDialog(cards)
        val card = cards.first { it.suspended }
        scrollToRow(card.questionId)

        val name = spokenNameFor(card.text)
        val status = iconBounds(app.getString(R.string.suspend_status_suspended, name))
        val restore = iconBounds(app.getString(R.string.suspend_dialog_unsuspend, name))
        val delete = iconBounds(app.getString(R.string.suspend_row_delete, name))

        // HEAD: 20 dp wide.
        assertEquals("restore glyph was ${dp(restore.width)}", 24f, dp(restore.width).value, 1f)
        assertEquals("delete glyph was ${dp(delete.width)}", 24f, dp(delete.width).value, 1f)
        // HEAD: 28 dp between the restore and delete glyphs.
        assertEquals(
            "restore→delete gap was ${dp(delete.left - restore.right)}",
            16f,
            dp(delete.left - restore.right).value,
            1f
        )
        // HEAD: 15 dp between the status mark and the restore glyph.
        assertEquals(
            "status→restore gap was ${dp(restore.left - status.right)}",
            16f,
            dp(restore.left - status.right).value,
            1f
        )
    }

    /** Unsuspend is an icon that names its card, and it puts the card back. */
    @Test
    fun unsuspendIsAnIconAndPutsTheCardBack() {
        val cards = seed(suspended = 2)
        setDialog(cards)
        val target = cards.first()

        compose.onNode(
            hasTestTag("study-suspended-unsuspend-" + target.questionId) and
                hasContentDescription(
                    app.getString(R.string.suspend_dialog_unsuspend, spokenNameFor(target.text))
                )
        ).assertIsDisplayed().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("study-suspended-row-" + target.questionId).assertDoesNotExist()
        compose.onNodeWithTag("study-suspended-row-" + cards[1].questionId).assertIsDisplayed()
    }

    /**
     * Deleting takes the question, its schedule and its review history with
     * it, so it asks first: cancelling keeps the card, confirming removes it.
     * The confirmation uses the app's delete-question copy, so it names the
     * card and lists everything that goes with it.
     */
    @Test
    fun deletingAsksFirstAndThenRemovesTheCard() {
        val cards = seed(suspended = 2)
        setDialog(cards)
        val target = cards.first()
        val spokenName = spokenNameFor(target.text)
        val cancel = app.getString(R.string.cancel)

        compose.onNode(
            hasTestTag("study-suspended-delete-" + target.questionId) and
                hasContentDescription(app.getString(R.string.suspend_row_delete, spokenName))
        ).assertIsDisplayed().performClick()
        compose.waitForIdle()

        // It asks before it deletes, and the body names the card.
        compose.onNodeWithText(app.getString(R.string.delete_question_title), substring = false)
            .assertIsDisplayed()
        val confirmBody = app.getString(R.string.delete_question_confirm, confirmNameFor(target.text))
        assertTrue(
            "the confirmation must name the card: $confirmBody",
            confirmBody.contains(target.text.trim().take(40))
        )
        compose.onNodeWithText(confirmBody, substring = false).assertIsDisplayed()

        // Cancelling closes the confirmation only; the card stays.
        compose.onNodeWithText(cancel, substring = false).performClick()
        compose.waitForIdle()
        waitForGone(hasText(cancel))
        compose.onNodeWithTag("study-suspended-row-" + target.questionId).assertIsDisplayed()

        // Confirming takes the card out of the list.
        compose.onNode(hasTestTag("study-suspended-delete-" + target.questionId)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(app.getString(R.string.delete), substring = false).performClick()
        compose.waitForIdle()
        waitForGone(hasText(app.getString(R.string.delete)))
        compose.onNodeWithTag("study-suspended-row-" + target.questionId).assertDoesNotExist()
    }

    /**
     * A failed delete happens behind the dialog, so its message has to be
     * shown in the dialog itself; the list stays, because nothing was removed.
     */
    @Test
    fun aFailedDeleteSaysSoInsideTheOpenDialog() {
        val cards = seed(suspended = 2)
        val message = app.getString(R.string.suspend_action_delete_failed)
        setDialog(cards, errorMessage = message)

        compose.onNodeWithTag("study-suspended-error").assertIsDisplayed()
        compose.onNodeWithText(message, substring = false).assertIsDisplayed()
        compose.onNodeWithTag("study-suspended-row-" + cards.first().questionId)
            .assertIsDisplayed()
    }

    /** Nothing failed, so the dialog carries no error line. */
    @Test
    fun noErrorLineWhileNothingHasFailed() {
        setDialog(seed(suspended = 2))

        compose.onNodeWithTag("study-suspended-error").assertDoesNotExist()
    }

    /**
     * A blank stem still renders and still names itself: the row uses the
     * app's existing "(blank text)" copy, and its descriptions use the
     * existing "this question" fallback rather than an empty name.
     */
    @Test
    fun aBlankCardUsesTheAppsBlankFallbacks() {
        val blankId = "$paperId-blank"
        val cards = runBlocking {
            repository.ensurePaperAndCategory(paperId, "UISuspended Paper", categoryId, "Cat")
            repository.saveQuestion(question(blankId).copy(elements = emptyList()))
            val store = SuspendStore(AppDatabase.get(app.applicationContext))
            store.suspend(paperId, blankId)
            store.suspendedCards(paperId, System.currentTimeMillis())
        }
        assertEquals(listOf(blankId), cards.map { it.questionId })
        setDialog(cards)

        compose.onNodeWithTag("study-suspended-row-" + blankId)
            .assertTextEquals(app.getString(R.string.r2_browse_blank_text))
        val fallbackName = app.getString(R.string.delete_question_fallback_name)
        compose.onNodeWithContentDescription(
            app.getString(R.string.suspend_status_suspended, fallbackName)
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            app.getString(R.string.suspend_dialog_unsuspend, fallbackName)
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            app.getString(R.string.suspend_row_delete, fallbackName)
        ).assertIsDisplayed()
    }

    /**
     * A long stem is capped twice: the confirmation names it at the editor's
     * 80 characters (so "This cannot be undone." stays on screen), and the
     * TalkBack descriptions use a 40-character name plus an ellipsis.
     */
    @Test
    fun aLongStemIsTruncatedForTheConfirmationAndForTalkBack() {
        val longId = "$paperId-long"
        val longText = "A deliberately long question stem that keeps going past the " +
            "confirmation's cap so the warning below it cannot be pushed out of view? " +
            "More stem follows here to make it longer still."
        assertTrue("the fixture must exceed both caps", longText.length > 80)
        val cards = runBlocking {
            repository.ensurePaperAndCategory(paperId, "UISuspended Paper", categoryId, "Cat")
            repository.saveQuestion(question(longId, text = longText))
            val store = SuspendStore(AppDatabase.get(app.applicationContext))
            store.suspend(paperId, longId)
            store.suspendedCards(paperId, System.currentTimeMillis())
        }
        assertEquals(listOf(longId), cards.map { it.questionId })
        setDialog(cards)

        // The row itself still shows the whole stem, ellipsised by layout.
        compose.onNodeWithTag("study-suspended-row-" + longId).assertTextEquals(longText)
        // The descriptions name it at 40 characters plus the ellipsis.
        val spokenName = longText.trim().take(40) + "…"
        compose.onNodeWithContentDescription(
            app.getString(R.string.suspend_row_delete, spokenName)
        ).assertIsDisplayed()
        compose.onNodeWithContentDescription(
            app.getString(R.string.suspend_status_suspended, spokenName)
        ).assertIsDisplayed()

        // The confirmation names it at the editor's 80-character cap.
        compose.onNodeWithTag("study-suspended-delete-" + longId).performClick()
        compose.waitForIdle()
        val confirmBody = app.getString(
            R.string.delete_question_confirm,
            longText.trim().take(80) + "…"
        )
        compose.onNodeWithText(confirmBody, substring = false).assertIsDisplayed()
    }
}
