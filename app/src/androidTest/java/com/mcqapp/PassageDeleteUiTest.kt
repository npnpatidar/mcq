package com.mcqapp

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Passage
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.editor.PassagesScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * G17: a passage with no questions must ask before it is deleted, because the
 * delete is permanent (no Undo). Cancel keeps it; Confirm removes it. A passage
 * that still has members keeps the old refusal and is never deleted here.
 */
@RunWith(AndroidJUnit4::class)
class PassageDeleteUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository
        get() = (ApplicationProvider.getApplicationContext() as McqApplication).repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "PDEL Paper", CATEGORY, "PDEL Cat")
        repository.savePassage(Passage(id = EMPTY_ID, categoryId = CATEGORY, title = EMPTY_TITLE))
        repository.savePassage(Passage(id = MEMBERS_ID, categoryId = CATEGORY, title = MEMBERS_TITLE))
        repository.saveQuestion(
            Question(
                id = QUESTION,
                categoryId = CATEGORY,
                text = "PDEL question",
                options = listOf(
                    QuestionOption("$QUESTION-a", "Alpha"),
                    QuestionOption("$QUESTION-b", "Beta")
                ),
                correctOptionIds = setOf("$QUESTION-a")
            )
        )
        repository.assignQuestionsToPassage(listOf(QUESTION), MEMBERS_ID)
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(PAPER)
    }

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun confirmMessage(title: String): String =
        (ApplicationProvider.getApplicationContext() as android.content.Context)
            .getString(R.string.passage_delete_confirm_message, title)

    private fun openEmptyPassageDelete() {
        compose.setContent { PassagesScreen(repository, rememberNavController()) }
        waitFor(EMPTY_TITLE)
        compose.onNodeWithTag("passage-delete-$EMPTY_ID").performClick()
        waitFor(confirmMessage(EMPTY_TITLE))
    }

    @Test
    fun emptyPassageDeleteAsksFirstAndCancelKeepsIt() = runBlocking {
        openEmptyPassageDelete()

        // The dialog names the passage and says the delete is permanent.
        compose.onNodeWithText(confirmMessage(EMPTY_TITLE), substring = true).assertExists()
        compose.onNodeWithTag("passage-delete-cancel").performClick()
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(confirmMessage(EMPTY_TITLE), substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
        assertNotNull(
            "Cancel must leave the empty passage intact",
            repository.getPassage(EMPTY_ID)
        )
    }

    @Test
    fun emptyPassageDeleteConfirmRemovesItPermanently() = runBlocking {
        openEmptyPassageDelete()

        compose.onNodeWithTag("passage-delete-confirm").performClick()
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(EMPTY_TITLE, substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
        assertNull("Confirm must delete the passage for good", repository.getPassage(EMPTY_ID))
        // There is no Undo affordance to promise a reversal.
        assertEquals(
            "No Undo action may be offered for a permanent delete",
            0,
            compose.onAllNodesWithText("Undo", substring = true).fetchSemanticsNodes().size
        )
    }

    @Test
    fun passageWithMembersStillShowsRefusalAndIsNotDeleted() = runBlocking {
        compose.setContent { PassagesScreen(repository, rememberNavController()) }
        waitFor(MEMBERS_TITLE)
        compose.onNodeWithTag("passage-delete-$MEMBERS_ID").performClick()

        val warning = (ApplicationProvider.getApplicationContext() as android.content.Context)
            .getString(R.string.passage_has_members_warning, 1)
        waitFor(warning)
        compose.onNodeWithText(warning, substring = true).assertExists()
        assertNotNull(
            "A passage with members must not be deleted",
            repository.getPassage(MEMBERS_ID)
        )
        assertEquals(1, repository.passageMemberCount(MEMBERS_ID))
    }

    companion object {
        const val PAPER = "pdel-p"
        const val CATEGORY = "pdel-c"
        const val EMPTY_ID = "pdel-empty"
        const val MEMBERS_ID = "pdel-members"
        const val QUESTION = "pdel-q"
        const val EMPTY_TITLE = "PDEL Empty Passage"
        const val MEMBERS_TITLE = "PDEL Passage With Members"
    }
}
