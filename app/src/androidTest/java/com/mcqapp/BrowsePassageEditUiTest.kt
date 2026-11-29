package com.mcqapp

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import com.mcqapp.ui.editor.PassagesScreen
import com.mcqapp.ui.navigation.browseRoute
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Browse's passage header has a direct edit action that opens the passage
 * editor for that passage, through the real navigation route. Runs on the CI
 * emulator; the local ARM64 host cannot run instrumentation.
 */
@RunWith(AndroidJUnit4::class)
class BrowsePassageEditUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository
        get() = (ApplicationProvider.getApplicationContext() as McqApplication).repository

    private lateinit var passageId: String

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Passage Edit", CATEGORY, "Only Cat")
        passageId = repository.savePassage(
            Passage(
                id = "",
                categoryId = CATEGORY,
                title = PASSAGE_TITLE,
                elements = listOf(ContentElement.TextElement("Shared passage context"))
            )
        )
        repository.saveQuestion(
            Question(
                id = "$PAPER-q1",
                categoryId = CATEGORY,
                elements = listOf(ContentElement.TextElement("Member question")),
                options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                correctOptionIds = setOf("a"),
                passageId = passageId
            )
        )
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(PAPER)
    }

    private fun waitForEditAction() {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("browse-edit-passage-$passageId")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTitleField() {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("passage-title-field")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun browsePassageHeaderOpensTheRealPassageEditor() {
        compose.setContent {
            val navController = rememberNavController()
            NavHost(
                navController = navController,
                startDestination = browseRoute(PAPER)
            ) {
                composable(
                    route = "browse/{paperId}?focus={focus}&categories={categories}",
                    arguments = listOf(
                        navArgument("paperId") { type = NavType.StringType },
                        navArgument("focus") { type = NavType.StringType; defaultValue = "" },
                        navArgument("categories") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    BrowseScreen(
                        repository = repository,
                        paperId = entry.arguments?.getString("paperId").orEmpty(),
                        navController = navController
                    )
                }
                composable(
                    route = "passages?editId={editId}",
                    arguments = listOf(
                        navArgument("editId") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    PassagesScreen(
                        repository = repository,
                        navController = navController,
                        editPassageId = entry.arguments?.getString("editId").orEmpty()
                    )
                }
            }
        }

        waitForEditAction()
        compose.onNodeWithTag("browse-edit-passage-$passageId").performClick()
        waitForTitleField()
        compose.onNodeWithTag("passage-title-field").assert(hasText(PASSAGE_TITLE))

        // Save and close: the consumed marker must not reopen the editor when
        // the list recomposes or idles after the write.
        compose.onNodeWithTag("passage-title-field").performTextReplacement(SAVED_TITLE)
        compose.onNodeWithTag("passage-editor-save").performClick()
        compose.waitUntil(60_000) {
            runBlocking { repository.getPassage(passageId)?.title } == SAVED_TITLE
        }
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("passage-title-field")
                .fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        compose.onNodeWithTag("passage-title-field").assertDoesNotExist()
    }

    @Test
    fun aDirectEditIdOpensThatPassage() {
        compose.setContent {
            PassagesScreen(
                repository = repository,
                navController = rememberNavController(),
                editPassageId = passageId
            )
        }
        waitForTitleField()
        compose.onNodeWithTag("passage-title-field").assert(hasText(PASSAGE_TITLE))
    }

    @Test
    fun aBlankEditIdLeavesTheEditorClosed() {
        compose.setContent {
            PassagesScreen(
                repository = repository,
                navController = rememberNavController(),
                editPassageId = ""
            )
        }
        compose.waitForIdle()
        compose.onNodeWithTag("passage-title-field").assertDoesNotExist()
    }

    @Test
    fun anUnknownEditIdLeavesTheEditorClosed() {
        compose.setContent {
            PassagesScreen(
                repository = repository,
                navController = rememberNavController(),
                editPassageId = "missing-id"
            )
        }
        compose.waitForIdle()
        compose.onNodeWithTag("passage-title-field").assertDoesNotExist()
    }

    private companion object {
        const val PAPER = "uitest-passage-edit-paper"
        const val CATEGORY = "uitest-passage-edit-c"
        const val PASSAGE_TITLE = "UITest Passage Header"
        const val SAVED_TITLE = "Saved from Browse"
    }
}
