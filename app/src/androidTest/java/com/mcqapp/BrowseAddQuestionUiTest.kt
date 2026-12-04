package com.mcqapp

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Browse's Add is a one-tap action in normal mode only, and it lands in a
 * deterministic category: the active category filter when there is one
 * (several are narrowed by id so the choice is stable), otherwise the paper's
 * first category. Selection mode keeps its full action set and no Add button.
 *
 * Runs on the CI emulator with a stub editor destination so the exact paper and
 * category on the pushed route can be asserted (device-only test).
 */
@RunWith(AndroidJUnit4::class)
class BrowseAddQuestionUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    private companion object {
        const val PAPER = "uitest-browse-add-question-paper"
        const val TITLE = "Browse Add Question Paper"
        const val FIRST = "uitest-browse-add-question-c1"
        const val EDITOR_DEST = "editor-dest"
    }

    private lateinit var secondCategoryId: String

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, TITLE, FIRST, "First Cat")
        secondCategoryId = repository.addCategory(PAPER, "Second Cat", null)
        for (categoryId in listOf(FIRST, secondCategoryId)) {
            val suffix = if (categoryId == FIRST) "A" else "B"
            repository.saveQuestion(
                Question(
                    id = "$PAPER-q$suffix",
                    categoryId = categoryId,
                    elements = listOf(ContentElement.TextElement("Question $suffix")),
                    options = listOf(
                        QuestionOption("a", "$suffix-a"),
                        QuestionOption("b", "$suffix-b")
                    ),
                    correctOptionIds = setOf("a")
                )
            )
        }
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(PAPER)
    }

    private fun host(initialCategoryIds: List<String> = emptyList()) {
        compose.setContent {
            MaterialTheme {
                val nav = rememberNavController()
                NavHost(
                    nav,
                    startDestination = "browse",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None }
                ) {
                    composable("browse") {
                        BrowseScreen(
                            repository = repository,
                            paperId = PAPER,
                            initialCategoryIds = initialCategoryIds,
                            navController = nav
                        )
                    }
                    composable(
                        route = "editor?questionId={questionId}&paperId={paperId}" +
                            "&categoryId={categoryId}&source={source}",
                        arguments = listOf(
                            navArgument("questionId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("paperId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("categoryId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("source") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        Text(
                            "EDITOR_DEST paper=${entry.arguments?.getString("paperId")}" +
                                " category=${entry.arguments?.getString("categoryId")}" +
                                " question='${entry.arguments?.getString("questionId")}'",
                            modifier = Modifier.testTag(EDITOR_DEST)
                        )
                    }
                }
            }
        }
    }

    private fun awaitEditor() {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(EDITOR_DEST).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun normalModeAddOpensEditorWithThePapersFirstCategory() {
        host()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("browse-title").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("browse-title").assertTextEquals(TITLE)
        // Icon-only by design: "labelled" here is the TalkBack label, which
        // keeps Duplicates and Select reachable at 320 dp.
        compose.onNodeWithTag("browse-add-question")
            .assertIsDisplayed()
            .assertContentDescriptionEquals(app.getString(R.string.add_question))

        compose.onNodeWithTag("browse-add-question").performClick()
        awaitEditor()
        compose.onNodeWithTag(EDITOR_DEST).assertTextEquals(
            "EDITOR_DEST paper=$PAPER category=$FIRST question=''"
        )
    }

    /** A single category filter wins over the paper's first category. */
    @Test
    fun addUsesTheActiveCategoryFilter() {
        host(initialCategoryIds = listOf(secondCategoryId))
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("B-a").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("browse-add-question").performClick()
        awaitEditor()
        compose.onNodeWithTag(EDITOR_DEST).assertTextEquals(
            "EDITOR_DEST paper=$PAPER category=$secondCategoryId question=''"
        )
    }

    /** A multi-category filter is not a single destination, so fall back to first. */
    @Test
    fun multiCategoryFilterFallsBackToThePapersFirstCategory() {
        host(initialCategoryIds = listOf(FIRST, secondCategoryId))
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("browse-add-question").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("browse-add-question").performClick()
        awaitEditor()
        compose.onNodeWithTag(EDITOR_DEST).assertTextEquals(
            "EDITOR_DEST paper=$PAPER category=$FIRST question=''"
        )
    }

    @Test
    fun selectionModeHasNoAddButtonAndKeepsItsActions() {
        host()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("browse-add-question").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(app.getString(R.string.select)).performClick()

        compose.onNodeWithTag("browse-select-overflow").assertIsDisplayed()
        compose.onNodeWithTag("browse-select-all").assertIsDisplayed()
        compose.onNodeWithTag("browse-add-question").assertDoesNotExist()
    }
}
