package com.mcqapp

import androidx.activity.ComponentActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.CategoryNode
import com.mcqapp.domain.Paper
import com.mcqapp.ui.editor.EditorSession
import com.mcqapp.ui.library.PaperCard
import com.mcqapp.ui.navigation.editorRoute
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicReference

/**
 * A non-empty paper's Add is one labelled tap on the card, not a trip through
 * the category ⋮ menu. The harness drives the real PaperCard inside a NavHost,
 * so the assertion covers the category handed to the existing onAddQuestion
 * callback and the editor route it opens. The empty-paper button and every
 * category-menu entry must stay where they were (CI/emulator only).
 */
@RunWith(AndroidJUnit4::class)
class PaperCardAddQuestionUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication

    private lateinit var navController: NavController

    private companion object {
        const val PAPER = "ui-add-question-paper"
        const val FIRST = "ui-add-question-c1"
        const val SECOND = "ui-add-question-c2"
        const val EDITOR_DEST = "editor-dest"
    }

    private fun paper(): Paper = Paper(
        id = PAPER,
        title = "Add Question Paper",
        categories = listOf(
            CategoryNode(FIRST, PAPER, "First", null, questionCount = 2),
            CategoryNode(SECOND, PAPER, "Second", null, questionCount = 1)
        )
    )

    /**
     * The editor destination is a stub: this test owns navigation, not the
     * editor form. It records the route's arguments so a wrong category or
     * paper is visible as a text mismatch rather than a silent no-op.
     */
    private fun setCard(
        onAddQuestion: (String) -> Unit,
        onAddFirstQuestion: () -> Unit
    ) {
        val card = paper()
        compose.setContent {
            MaterialTheme {
                val nav = rememberNavController().also { navController = it }
                NavHost(
                    nav,
                    startDestination = "library",
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None }
                ) {
                    composable("library") {
                        PaperCard(
                            paper = card,
                            onStart = {},
                            onBrowse = {},
                            onExport = {},
                            onDelete = {},
                            onAddCategory = {},
                            onEditQuestion = { _, _ -> },
                            onAddQuestion = onAddQuestion,
                            onAddFirstQuestion = onAddFirstQuestion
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

    @Test
    fun nonEmptyPaperAddButtonOpensEditorForFirstCategory() {
        // Captured so a mis-wired callback cannot pass by navigating somewhere.
        val picked = AtomicReference<String?>(null)
        setCard(
            onAddQuestion = { categoryId ->
                picked.set(categoryId)
                EditorSession.clear()
                navController.navigate(editorRoute("", PAPER, categoryId))
            },
            onAddFirstQuestion = { picked.set("FALLBACK") }
        )

        compose.onNodeWithTag("paper-add-question-$PAPER")
            .assertIsDisplayed()
            .assertContentDescriptionEquals(app.getString(R.string.add_question))
        // The empty-paper button is untouched but must not double up here.
        compose.onNodeWithTag("paper-add-first-question-$PAPER").assertDoesNotExist()

        compose.onNodeWithTag("paper-add-question-$PAPER").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(EDITOR_DEST).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(FIRST, picked.get())
        compose.onNodeWithTag(EDITOR_DEST).assertTextEquals(
            "EDITOR_DEST paper=$PAPER category=$FIRST question=''"
        )
    }

    /** The category-specific add stays in the ⋮ menu; no entry was removed. */
    @Test
    fun categoryMenuAddStillUsesItsOwnCategory() {
        val picked = AtomicReference<String?>(null)
        setCard(onAddQuestion = { picked.set(it) }, onAddFirstQuestion = { picked.set("FALLBACK") })

        compose.onNodeWithTag("paper-manage-$PAPER").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("cat-actions-$SECOND").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("cat-actions-$SECOND").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("cat-add-question-$SECOND").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("cat-add-question-$SECOND").assertIsDisplayed().performClick()
        assertEquals(SECOND, picked.get())
    }
}
