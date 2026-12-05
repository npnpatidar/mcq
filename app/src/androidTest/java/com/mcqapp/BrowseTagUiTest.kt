package com.mcqapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.browse.BrowseScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The two user-visible halves of Browse's tag work, on the CI emulator:
 * an exact tag chip narrows the whole list and clearing it restores the rows,
 * and the selection's Add tag action writes one tag through the normalised
 * repository path. Only two short cards are seeded, so every row assertion
 * stays inside the first viewport of the 320x616 AVD.
 *
 * CI emulator only — the real repository opens SQLite.
 */
@RunWith(AndroidJUnit4::class)
class BrowseTagUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Browse Tags", CATEGORY, "Only Cat")
        repository.saveQuestion(question("q1", "TagUi One", listOf("AlphaTag")))
        repository.saveQuestion(question("q2", "TagUi Two", listOf("BetaTag")))
    }

    @After
    fun cleanup() = runBlocking { repository.deletePaper(PAPER) }

    private fun question(id: String, text: String, tags: List<String>) = Question(
        id = "$PAPER-$id",
        categoryId = CATEGORY,
        text = text,
        options = listOf(QuestionOption("$id-a", "Alpha")),
        correctOptionIds = setOf("$id-a"),
        tags = tags
    )

    private fun open() {
        compose.setContent {
            BrowseScreen(
                repository = repository,
                paperId = PAPER,
                navController = rememberNavController()
            )
        }
    }

    private fun awaitRow(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun expandFilters() {
        compose.onNodeWithTag("browse-filter-toggle").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("browse-tag-chip-alphatag")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Waits for a repository write that happens in the ViewModel's scope. */
    private fun awaitTags(tag: String, vararg ids: String) {
        val folded = TagNormalizer.fold(tag)
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            val done = runBlocking {
                ids.all { id ->
                    repository.getQuestion("$PAPER-$id")?.tags
                        ?.any { TagNormalizer.fold(it) == folded } == true
                }
            }
            if (done) return
            compose.waitForIdle()
        }
        assertTrue("the tag was not written to every selected row", false)
    }

    @Test
    fun selectingATagNarrowsTheListAndClearingItRestoresIt() {
        open()
        awaitRow("TagUi One")
        expandFilters()

        compose.onNodeWithTag("browse-tag-chip-alphatag").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("TagUi Two", substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
        // assertExists, not assertIsDisplayed: the expanded panel is tall, and
        // the surviving row only has to be in the list, not in the first fold.
        compose.onNodeWithText("TagUi One", substring = true).assertExists()
        compose.onNodeWithText("TagUi Two", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("browse-tag-active").assertIsDisplayed()

        // Clearing the selected tag restores the unfiltered list. The "All tags"
        // chip now toggles select-all/clear-all, so tapping the active tag chip
        // itself is the direct clear action.
        compose.onNodeWithTag("browse-tag-chip-alphatag").performClick()
        // The expanded panel plus the active-tag label pushed the second card
        // below the viewport, where LazyColumn never composes it. Collapse the
        // panel through the same toggle expandFilters() uses so both short
        // seeded rows are composed and the restoration assertion can run.
        compose.onNodeWithTag("browse-filter-toggle").performClick()
        awaitRow("TagUi Two")
        compose.onNodeWithText("TagUi One", substring = true).assertExists()
        compose.onNodeWithText("TagUi Two", substring = true).assertExists()
        compose.onNodeWithTag("browse-tag-active").assertDoesNotExist()
    }

    @Test
    fun addTagWritesOneTagToEverySelectedRow() {
        open()
        awaitRow("TagUi One")

        compose.onNodeWithText("Select", substring = false).performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.r2_browse_select_question, 1)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        listOf(1, 2).forEach { index ->
            compose.onNodeWithContentDescription(
                app.getString(R.string.r2_browse_select_question, index)
            ).performScrollTo().performClick()
        }

        compose.onNodeWithTag("browse-select-overflow").performClick()
        compose.onNodeWithTag("browse-select-add-tag").performClick()
        compose.onNodeWithTag("browse-add-tag-field").performTextInput("Review")
        compose.onNodeWithTag("browse-add-tag-confirm").performClick()

        awaitTags("Review", "q1", "q2")
        val saved = runBlocking {
            repository.getQuestionsByIds(listOf("$PAPER-q1", "$PAPER-q2")).associateBy { it.id }
        }
        assertTrue(saved.getValue("$PAPER-q1").tags.any { TagNormalizer.fold(it) == "review" })
        assertTrue(saved.getValue("$PAPER-q2").tags.any { TagNormalizer.fold(it) == "review" })
    }

    /**
     * Whitespace is not a tag. The confirm button used to enable on any
     * non-blank *raw* text, so a space looked like a valid tag, the write then
     * trimmed it to nothing, and the screen reported "added to 0 of N" as a
     * success. A blank tag has no rows to change, so the action is disabled
     * until the trimmed value is non-empty.
     */
    @Test
    fun addTagIsDisabledForWhitespaceOnlyInput() {
        open()
        awaitRow("TagUi One")
        openAddTagDialog()

        // Blank to begin with, and blank after only spaces.
        compose.onNodeWithTag("browse-add-tag-confirm").assertIsNotEnabled()
        compose.onNodeWithTag("browse-add-tag-field").performTextInput("   ")
        compose.onNodeWithTag("browse-add-tag-confirm").assertIsNotEnabled()

        // A real tag re-enables it, so nothing else about the dialog changed.
        compose.onNodeWithTag("browse-add-tag-field").performTextInput("real")
        compose.onNodeWithTag("browse-add-tag-confirm").assertIsEnabled()
    }

    /** Opens the selection's Add tag dialog over the two seeded rows. */
    private fun openAddTagDialog() {
        compose.onNodeWithText("Select", substring = false).performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.r2_browse_select_question, 1)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(
            app.getString(R.string.r2_browse_select_question, 1)
        ).performScrollTo().performClick()
        compose.onNodeWithTag("browse-select-overflow").performClick()
        compose.onNodeWithTag("browse-select-add-tag").performClick()
        compose.onNodeWithTag("browse-add-tag-field").assertIsDisplayed()
    }

    private companion object {
        const val PAPER = "uitest-browse-tags-paper"
        const val CATEGORY = "uitest-browse-tags-c"
    }
}
