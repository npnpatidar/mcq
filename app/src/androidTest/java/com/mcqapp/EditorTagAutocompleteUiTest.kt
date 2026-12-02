package com.mcqapp

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.editor.EditorSession
import com.mcqapp.ui.editor.QuestionEditorScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The editor's "add a tag" field offers existing tags while typing. Runs on
 * the CI emulator with the real repository: the catalogue is read from the
 * same question_tags index the Tag Study scope uses.
 */
@RunWith(AndroidJUnit4::class)
class EditorTagAutocompleteUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository
        get() = (ApplicationProvider.getApplicationContext() as McqApplication).repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(
            "tagauto-paper", "TagAuto Paper", "tagauto-cat", "TagAuto Cat"
        )
        // The edited question starts untagged; the catalogue tag lives on a
        // different question in the same paper.
        listOf("tagauto-q1" to "Tag auto question?", "tagauto-q2" to "Catalogue question?")
            .forEach { (id, text) ->
                repository.saveQuestion(
                    Question(
                        id = id,
                        categoryId = "tagauto-cat",
                        text = text,
                        options = listOf(
                            QuestionOption("$id-a", "Alpha"),
                            QuestionOption("$id-b", "Beta")
                        ),
                        correctOptionIds = setOf("$id-a"),
                        tags = if (id == "tagauto-q2") listOf("Photosynthesis") else emptyList()
                    )
                )
            }
    }

    @After
    fun cleanup() = runBlocking {
        EditorSession.clear()
        repository.deletePaper("tagauto-paper")
    }

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForSuggestion(folded: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("tag-suggestion-$folded")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForChip(tag: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithContentDescription("Remove tag $tag")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun editableValue(): String =
        compose.onNodeWithTag("new-tag-field")
            .fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    @Test
    fun typingAPrefixSuggestsTheCatalogueTagAndPickingItAddsTheAuthoredSpelling() {
        EditorSession.start(listOf("tagauto-q1"), index = 0)
        compose.setContent {
            QuestionEditorScreen(
                repository = repository,
                questionId = "tagauto-q1",
                paperId = "tagauto-paper",
                categoryId = "tagauto-cat",
                navController = rememberNavController()
            )
        }
        waitFor("Tag auto question?")

        compose.onNodeWithTag("new-tag-field").performTextInput("photo")
        waitForSuggestion("photosynthesis")
        val suggestion = compose.onNodeWithTag("tag-suggestion-photosynthesis")
        val spoken = suggestion.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
            .joinToString(" ")
        assertTrue("TalkBack did not get the tag name: $spoken", spoken.contains("Photosynthesis"))
        assertTrue("TalkBack did not get the count: $spoken", spoken.contains("1"))

        suggestion.performClick()
        waitForChip("Photosynthesis")
        assertEquals("", editableValue())
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("tag-suggestion-photosynthesis")
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun anUnseenTagStillAddsThroughTheAddButton() {
        EditorSession.start(listOf("tagauto-q1"), index = 0)
        compose.setContent {
            QuestionEditorScreen(
                repository = repository,
                questionId = "tagauto-q1",
                paperId = "tagauto-paper",
                categoryId = "tagauto-cat",
                navController = rememberNavController()
            )
        }
        waitFor("Tag auto question?")

        compose.onNodeWithTag("new-tag-field").performTextInput("brandnewtag")
        compose.onNodeWithText("Add").assertIsEnabled()
        compose.onNodeWithText("Add").performClick()
        waitForChip("brandnewtag")
        assertEquals("", editableValue())
    }

    @Test
    fun aFoldedVariantOfAnAddedTagIsANoOpNotASecondChip() {
        EditorSession.start(listOf("tagauto-q1"), index = 0)
        compose.setContent {
            QuestionEditorScreen(
                repository = repository,
                questionId = "tagauto-q1",
                paperId = "tagauto-paper",
                categoryId = "tagauto-cat",
                navController = rememberNavController()
            )
        }
        waitFor("Tag auto question?")
        compose.onNodeWithTag("new-tag-field").performTextInput("photo")
        waitForSuggestion("photosynthesis")
        compose.onNodeWithTag("tag-suggestion-photosynthesis").performClick()
        waitForChip("Photosynthesis")

        compose.onNodeWithTag("new-tag-field").performTextInput("  PHOTOSYNTHESIS ")
        waitForSuggestion("photosynthesis")
        compose.onNodeWithTag("tag-suggestion-photosynthesis").performClick()
        compose.waitForIdle()
        // addTag's folded identity rule still decides: picking a variant of
        // an existing chip clears the draft but must not add a second chip.
        assertEquals(
            1,
            compose.onAllNodesWithContentDescription("Remove tag Photosynthesis")
                .fetchSemanticsNodes().size
        )
        assertEquals("", editableValue())
    }

    @Test
    fun pickingASuggestionCannotReopenStaleMatchesAfterTheDebounce() {
        EditorSession.start(listOf("tagauto-q1"), index = 0)
        compose.setContent {
            QuestionEditorScreen(
                repository = repository,
                questionId = "tagauto-q1",
                paperId = "tagauto-paper",
                categoryId = "tagauto-cat",
                navController = rememberNavController()
            )
        }
        waitFor("Tag auto question?")

        compose.onNodeWithTag("new-tag-field").performTextInput("photo")
        waitForSuggestion("photosynthesis")
        compose.onNodeWithTag("tag-suggestion-photosynthesis").performClick()

        // The pick clears the draft and its matches. Tapping the field right
        // afterwards — still inside the 150 ms debounce — must not bring back
        // the tag that was just picked.
        compose.onNodeWithTag("new-tag-field").performClick()
        assertTrue(
            "The dropdown reopened for a blank field",
            compose.onAllNodesWithTag("tag-suggestions-menu")
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "A picked tag came back as a stale suggestion",
            compose.onAllNodesWithTag("tag-suggestion-photosynthesis")
                .fetchSemanticsNodes().isEmpty()
        )

        // Let any pending read finish: it must neither republish the stale
        // matches nor expand the menu on its own. Wait past the 150 ms debounce
        // with a predicate that actually becomes true, so the harness cannot
        // time out on an impossible condition.
        val started = System.currentTimeMillis()
        compose.waitUntil(1_000) { System.currentTimeMillis() - started >= 450 }
        waitForChip("Photosynthesis")
        assertEquals("", editableValue())
        assertTrue(
            "A completed read reopened the menu",
            compose.onAllNodesWithTag("tag-suggestions-menu")
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "A stale suggestion survived the debounce",
            compose.onAllNodesWithTag("tag-suggestion-photosynthesis")
                .fetchSemanticsNodes().isEmpty()
        )
    }
}
