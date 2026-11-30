package com.mcqapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
 * G10: Browse's search field, filter chips and category dropdown used to be
 * item 0 of the LazyColumn, so a long paper scrolled them off screen and the
 * only way back was a fling to the top. They are now a sticky header, which
 * keeps them reachable while leaving the header at index 0 — the deep-link
 * `scrollToItem(index + 1)` and BrowseWindow's `lazyIndex - 1` mapping still
 * describe the same rows. The chips + category panel are now collapsed behind
 * a small toggle beside the search field; tests that use them expand first.
 *
 * CI emulator only: the real repository opens SQLite. The paper is longer than
 * a viewport so scrolling to [DEEP_INDEX] really does leave item 0 behind.
 */
@RunWith(AndroidJUnit4::class)
class BrowseStickyControlsUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Sticky Controls", CATEGORY, "Only Cat")
        for (i in 1..COUNT) {
            repository.saveQuestion(
                Question(
                    id = "$PAPER-q$i",
                    categoryId = CATEGORY,
                    // Exactly one row carries a unique token, so a typed query
                    // has a single predictable result to assert on.
                    text = if (i == MARKER_INDEX) "$UNIQUE Item $i" else "Item $i",
                    options = listOf(
                        QuestionOption("a", "opt-$i-a"),
                        QuestionOption("b", "opt-$i-b")
                    ),
                    correctOptionIds = setOf("a")
                )
            )
        }
    }

    @After
    fun cleanup() = runBlocking { repository.deletePaper(PAPER) }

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

    /** Question n is at LazyColumn index n: index 0 is still the controls header. */
    private fun scrollDeep() {
        // Anchor on the list's own tag, not on a generic scroll-action match:
        // the sticky controls expose their own scrollable nodes, so the old
        // matcher could resolve to something other than the question list.
        compose.onNodeWithTag("browse-list").performScrollToIndex(DEEP_INDEX)
        compose.waitForIdle()
    }

    /** The chips only compose while the panel is expanded. */
    private fun expandFilters() {
        compose.onNodeWithTag("browse-filter-toggle").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(app.getString(R.string.r2_browse_filter_no_answer))
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun searchChipsAndCategoryFilterRemainVisibleAtADeepScrollOffset() {
        open()
        awaitRow("Item 1")

        // The panel starts collapsed on every visit: only the search field and
        // its toggle are composed, not the chips or the category dropdown.
        compose.onNodeWithTag("browse-search").assertIsDisplayed()
        compose.onNodeWithTag("browse-filter-toggle").assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.r2_browse_filter_no_answer))
            .assertDoesNotExist()
        compose.onNodeWithTag("browse-category-filter").assertDoesNotExist()

        expandFilters()
        scrollDeep()

        // The deep row is on screen, so item 0 really has scrolled away.
        compose.onNodeWithText("Item $DEEP_INDEX", substring = true).assertIsDisplayed()

        // All controls are still reachable without a fling back to the top.
        compose.onNodeWithTag("browse-search").assertIsDisplayed()
        compose.onNodeWithTag("browse-filter-toggle").assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.r2_browse_filter_no_answer))
            .assertIsDisplayed()
        compose.onNodeWithTag("browse-category-filter").assertIsDisplayed()
    }

    @Test
    fun theSearchFieldStillFiltersFromADeepScrollOffset() {
        open()
        awaitRow("Item 1")
        scrollDeep()
        compose.onNodeWithTag("browse-search").assertIsDisplayed()
        expandFilters()

        compose.onNodeWithTag("browse-search").performTextInput(UNIQUE)
        // The query is debounced by 300 ms and the pager is rebuilt, so wait for
        // the settled single result rather than sleeping for a fixed duration.
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(UNIQUE, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(UNIQUE, substring = true).assertIsDisplayed()
        // The row that was on screen before the query no longer matches.
        compose.onNodeWithText("Item $DEEP_INDEX", substring = true).assertDoesNotExist()
    }

    @Test
    fun aFilterChipStillFiltersFromADeepScrollOffset() {
        open()
        awaitRow("Item 1")
        scrollDeep()
        compose.onNodeWithTag("browse-search").assertIsDisplayed()
        expandFilters()

        // Every seeded question has an answer key, so this chip must empty the
        // list and reveal the filter's empty-state message inside the header.
        compose.onNodeWithText(app.getString(R.string.r2_browse_filter_no_answer))
            .performClick()
        val empty = app.getString(R.string.no_questions_match_this_filter)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(empty, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(empty, substring = true).assertIsDisplayed()
    }

    @Test
    fun emptyStateIsShownWhileTheFilterPanelIsCollapsed() {
        open()
        awaitRow("Item 1")

        // Never expand: on entry the chips and dropdown are absent, so the
        // always-visible search field is the way to produce an empty result.
        val chip = app.getString(R.string.r2_browse_filter_no_answer)
        compose.onNodeWithText(chip).assertDoesNotExist()
        compose.onNodeWithTag("browse-category-filter").assertDoesNotExist()

        compose.onNodeWithTag("browse-search").performTextInput("ZZZNOMATCH")
        val empty = app.getString(R.string.no_questions_match_this_filter)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(empty, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(empty, substring = true).assertIsDisplayed()
        // The explanation is in the header, not behind the panel toggle.
        compose.onNodeWithText(chip).assertDoesNotExist()
        compose.onNodeWithTag("browse-category-filter").assertDoesNotExist()
    }

    @Test
    fun filterToggleHidesAndShowsTheChips() {
        open()
        awaitRow("Item 1")
        val chip = app.getString(R.string.r2_browse_filter_no_answer)

        // Collapsed on first visit: neither the chip nor the dropdown is in
        // semantics, while the search field and its toggle stay visible.
        compose.onNodeWithText(chip).assertDoesNotExist()
        compose.onNodeWithTag("browse-category-filter").assertDoesNotExist()
        compose.onNodeWithTag("browse-search").assertIsDisplayed()
        compose.onNodeWithTag("browse-filter-toggle").assertIsDisplayed()

        expandFilters()
        compose.onNodeWithText(chip).assertIsDisplayed()
        compose.onNodeWithTag("browse-category-filter").assertIsDisplayed()

        // Toggling back removes them again; the search field is unaffected.
        compose.onNodeWithTag("browse-filter-toggle").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(chip).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText(chip).assertDoesNotExist()
        compose.onNodeWithTag("browse-category-filter").assertDoesNotExist()
        compose.onNodeWithTag("browse-search").assertIsDisplayed()
    }

    private companion object {
        const val PAPER = "uitest-sticky-controls-paper"
        const val CATEGORY = "uitest-sticky-controls-c"

        /** Longer than a viewport plus the window margin, so the header scrolls off. */
        const val COUNT = 120
        const val DEEP_INDEX = 100
        const val MARKER_INDEX = 5
        const val UNIQUE = "ZEBRAUNIQUE"
    }
}
