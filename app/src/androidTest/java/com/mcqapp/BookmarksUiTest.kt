package com.mcqapp

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.common.PagingErrorRow
import com.mcqapp.ui.history.BookmarksScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Bookmarks has no emulator tests. These pin the share dialog, the delete-last
 * empty state, the Browse focus deep link, the top bar's icon-only Study and
 * Select actions and the shared paging refresh-error retry UI. CI-only: the
 * real repository opens SQLite (x86_64 emulator).
 */
@RunWith(AndroidJUnit4::class)
class BookmarksUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    private fun question(id: String, text: String) = Question(
        id = id,
        categoryId = CAT,
        text = text,
        options = listOf(QuestionOption("$id-a", "Alpha"), QuestionOption("$id-b", "Beta")),
        correctOptionIds = setOf("$id-a")
    )

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, TITLE, CAT, "UITest Bookmark Cat")
        repository.saveQuestion(question("uibook-q1", "UIBOOK focused question?"))
        repository.toggleBookmark("uibook-q1")
    }

    @After
    fun cleanup() = runBlocking { repository.deletePaper(PAPER) }

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForAction(label: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openScreen() {
        compose.setContent {
            BookmarksScreen(repository = repository, navController = rememberNavController())
        }
    }

    /** The share button and the format dialog are the entry to save / share. */
    @Test
    fun exportButtonOpensTheFormatDialogWithSaveAndShare() {
        openScreen()
        waitFor("UIBOOK focused question?")
        waitForAction(app.getString(R.string.export_bookmarks))

        compose.onNodeWithContentDescription(app.getString(R.string.export_bookmarks)).performClick()

        waitFor("Export 1 bookmarked question")
        compose.onNodeWithText("Export 1 bookmarked question").assertIsDisplayed()
        // A format row and both commit actions are wired into the dialog.
        compose.onNodeWithText("JSON (images inline)").assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.share_save)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.share_share)).assertIsDisplayed()
    }

    /**
     * Removing the last bookmark must reveal the empty state, not crash.
     * The count Flow can still report a row while the pager is already empty,
     * so the top bar must not index the paged list in that window and must
     * withhold the Study action when there is no paper left to study.
     */
    @Test
    fun deletingTheLastBookmarkShowsTheEmptyState() {
        openScreen()
        waitFor("UIBOOK focused question?")
        waitForAction(app.getString(R.string.remove_bookmark))
        // The action exists while the row is present (it names that row's
        // paper). Icon-only now, so it is addressed by its tag and pinned to
        // the Study string it still speaks for TalkBack.
        compose.onNodeWithTag("bookmarks-study")
            .assertContentDescriptionEquals(app.getString(R.string.bookmarks_study))

        compose.onNodeWithContentDescription(app.getString(R.string.remove_bookmark)).performClick()

        waitFor(app.getString(R.string.no_bookmarked_questions))
        compose.onNodeWithText(app.getString(R.string.no_bookmarked_questions)).assertIsDisplayed()
        assertTrue(
            "the removed row must be gone",
            compose.onAllNodesWithText("UIBOOK focused question?", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
        // No paged item means no paper to study: the action must be gone, and
        // the screen must have survived the empty-list recomposition.
        assertTrue(
            "no Study action when the bookmark list is empty",
            compose.onAllNodesWithTag("bookmarks-study")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    /**
     * A bookmark opens Browse focused on that question, not the editor. A stub
     * destination reads the route arguments so the test fails if the paper or
     * focus id is dropped.
     */
    @Test
    fun tappingABookmarkNavigatesToBrowseFocusedOnThatQuestion() {
        compose.setContent {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "bookmarks") {
                composable("bookmarks") {
                    BookmarksScreen(repository = repository, navController = nav)
                }
                composable(
                    route = "browse/{paperId}?focus={focus}&categories={categories}",
                    arguments = listOf(
                        androidx.navigation.navArgument("paperId") {
                            type = androidx.navigation.NavType.StringType
                        },
                        androidx.navigation.navArgument("focus") {
                            type = androidx.navigation.NavType.StringType
                            defaultValue = ""
                        },
                        androidx.navigation.navArgument("categories") {
                            type = androidx.navigation.NavType.StringType
                            defaultValue = ""
                        }
                    )
                ) { entry ->
                    val paperId = entry.arguments?.getString("paperId")
                    val focus = entry.arguments?.getString("focus")
                    Text("BROWSE_DEST $paperId focus=$focus")
                }
            }
        }
        waitFor("UIBOOK focused question?")
        compose.onNodeWithText("UIBOOK focused question?").performClick()

        waitFor("BROWSE_DEST")
        compose.onNodeWithText("BROWSE_DEST $PAPER focus=uibook-q1").assertIsDisplayed()
    }

    /**
     * G09: a saved question can be studied, not just opened in Browse. The
     * route must carry the bookmarks flag and the paper, so the Study screen
     * resolves the saved pool against that paper's schedules.
     */
    @Test
    fun studyBookmarksStartsAScopedStudyRoute() {
        compose.setContent {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "bookmarks") {
                composable("bookmarks") {
                    BookmarksScreen(repository = repository, navController = nav)
                }
                composable(
                    route = "study/{paperId}?categories={categories}&leechesOnly={leechesOnly}&tag={tag}&mistakes={mistakes}&bookmarks={bookmarks}",
                    arguments = listOf(
                        androidx.navigation.navArgument("paperId") {
                            type = androidx.navigation.NavType.StringType
                        },
                        androidx.navigation.navArgument("categories") {
                            type = androidx.navigation.NavType.StringType
                            defaultValue = ""
                        },
                        androidx.navigation.navArgument("leechesOnly") {
                            type = androidx.navigation.NavType.BoolType
                            defaultValue = false
                        },
                        androidx.navigation.navArgument("tag") {
                            type = androidx.navigation.NavType.StringType
                            defaultValue = ""
                        },
                        androidx.navigation.navArgument("mistakes") {
                            type = androidx.navigation.NavType.BoolType
                            defaultValue = false
                        },
                        androidx.navigation.navArgument("bookmarks") {
                            type = androidx.navigation.NavType.BoolType
                            defaultValue = false
                        }
                    )
                ) { entry ->
                    Text(
                        "STUDY_DEST ${entry.arguments?.getString("paperId")} " +
                            "bookmarks=${entry.arguments?.getBoolean("bookmarks")}"
                    )
                }
            }
        }
        waitFor("UIBOOK focused question?")
        compose.onNodeWithTag("bookmarks-study").performClick()

        waitFor("STUDY_DEST")
        compose.onNodeWithText("STUDY_DEST $PAPER bookmarks=true").assertIsDisplayed()
    }

    /**
     * The top bar's Select action is icon-only now, so it is addressed by its
     * tag. It must still enter selection mode exactly as before: the rows gain
     * checkboxes, tapping a row toggles it instead of opening Browse, and the
     * selection bar reports the count and offers Remove selected.
     */
    @Test
    fun selectFromTheTopBarEntersSelectionModeAndTogglesRows() {
        openScreen()
        waitFor("UIBOOK focused question?")
        // Icon-only actions still name themselves for TalkBack.
        compose.onNodeWithTag("bookmarks-select")
            .assertContentDescriptionEquals(app.getString(R.string.bookmarks_select))

        compose.onNodeWithTag("bookmarks-select").performClick()

        waitFor(app.getString(R.string.bookmarks_remove_selected))
        compose.onNodeWithText(app.getString(R.string.bookmarks_selected_count, 0))
            .assertIsDisplayed()
        // In selection mode a tap toggles the row; it no longer navigates.
        compose.onNodeWithText("UIBOOK focused question?").performClick()
        compose.onNodeWithText(app.getString(R.string.bookmarks_selected_count, 1))
            .assertIsDisplayed()
    }

    /**
     * Both paged screens share this error row, which carries the retry action.
     * A screen-level forced DB failure needs a repository seam the app does not
     * expose; this pins the retry wiring the Bookmarks refresh path relies on.
     */
    @Test
    fun refreshErrorRowOffersAWorkingRetry() {
        var retried = false
        compose.setContent {
            MaterialTheme {
                PagingErrorRow(
                    messageRes = R.string.paging_refresh_failed,
                    onRetry = { retried = true }
                )
            }
        }
        compose.onNodeWithText(app.getString(R.string.paging_refresh_failed)).assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.retry)).performClick()
        assertTrue("Retry must invoke the refresh retry action", retried)
    }

    private companion object {
        const val PAPER = "uibook-paper"
        const val CAT = "uibook-cat"
        const val TITLE = "UITest Bookmark Paper"
    }
}
