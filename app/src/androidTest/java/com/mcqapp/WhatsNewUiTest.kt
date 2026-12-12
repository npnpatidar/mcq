package com.mcqapp

import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mcqapp.ui.navigation.McqNavHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The What's new page and the Settings row that opens it.
 *
 * The page is a live Compose scene, so it can only be asserted on a device:
 * the JVM suite cannot drive Compose, and this class opens the real
 * repository behind the navigation graph. It runs on the CI emulator.
 *
 * Assertions stay off the animation: the demo loops forever, so nothing here
 * depends on a frame, a step or a timing. What is pinned is the wiring (the
 * row opens the page), the copy (title, version), the accessibility seam —
 * the stage exposes the written description, because the animation itself
 * cannot be read — the stage filling the pager page, sections paging
 * vertically whole (one section per page, never resting half on the next),
 * and the demo body text living only in the dialog that tapping the demo
 * title opens.
 */
@RunWith(AndroidJUnit4::class)
class WhatsNewUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<McqApplication>()

    private val repository get() = app.repository

    private fun waitForTag(tag: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Library, then the drawer, then Settings — the same path SettingsUiTest walks. */
    private fun openSettings() {
        compose.setContent { McqNavHost(repository = repository) }
        // The strings, not the English: the run may be on any language.
        val settings = app.getString(R.string.settings)
        waitFor(settings)
        compose.onNodeWithContentDescription(app.getString(R.string.open_menu)).performClick()
        waitFor(settings)
        compose.onNodeWithText(settings, substring = false).performClick()
        waitForTag("settings-section-appearance")
    }

    /**
     * The What's new row sits in a section that starts collapsed, like the AI
     * schema block, so it expands before its button can be tapped.
     *
     * The section starts collapsed on every entry through this helper, so the
     * row is asserted absent first: a section that arrived already expanded
     * would make the scroll+click below a no-op that still "passed".
     */
    private fun openWhatsNew() {
        compose.onNodeWithTag("settings-open-whats-new").assertDoesNotExist()
        compose.onNodeWithTag("settings-section-whats-new").performScrollTo().performClick()
        compose.onNodeWithTag("settings-open-whats-new").performScrollTo().performClick()
        waitForTag("whats_new_page")
    }

    private val hiddenCardsStageTag = "whats_new_demo_stage_hidden_cards"
    private val hiddenCardsVersionTag = "whats_new_version_hidden_cards"
    private val hiddenCardsTitleTag = "whats_new_demo_title_hidden_cards"
    private val hiddenCardsDescriptionTitleTag = "whats_new_description_title_hidden_cards"
    private val hiddenCardsDescriptionCloseTag = "whats_new_description_close_hidden_cards"

    // The next card in the Study section: its tag is built the same way from
    // its registry id.
    private val studyCheckStageTag = "whats_new_demo_stage_study_check"

    // The first card of the next section (Browse, after Study): the stage a
    // vertical page turn lands on.
    private val browseSearchStageTag = "whats_new_demo_stage_browse_search"

    @Test
    fun theSettingsRowOpensTheWhatsNewPage() {
        openSettings()
        openWhatsNew()
        // The page's own title, matched by tag rather than by text: the Settings
        // row that opens it carries the same words, and both screens are
        // composed while the page is on top.
        compose.onNodeWithTag("whats_new_title")
            .assertTextEquals(app.getString(R.string.whats_new_title))
        // Every card, hidden_cards included, labels itself with the current build version.
        compose.onNodeWithTag(hiddenCardsVersionTag)
            .assertTextEquals(app.getString(R.string.version, BuildConfig.VERSION_NAME))
        // The first demo of the first section is already on the first
        // vertical pager page: no scrolling brings it into view.
        compose.onNodeWithText(app.getString(R.string.demo_hidden_cards_title))
            .assertIsDisplayed()
        // The body text is not on the page: it lives in the title-tap dialog.
        assertTrue(
            "the hidden-cards body must not be displayed on the page itself",
            compose.onAllNodesWithText(app.getString(R.string.demo_hidden_cards_body))
                .fetchSemanticsNodes().isEmpty()
        )
    }

    /**
     * Tapping the demo title opens the description popup: the dialog carries
     * the demo title and its body text, and Close dismisses it back to the
     * page. Before the tap the body text is nowhere on the page.
     */
    @Test
    fun theDemoTitleOpensTheDescriptionDialogAndCloseDismissesIt() {
        openSettings()
        openWhatsNew()
        waitForTag(hiddenCardsTitleTag)
        compose.onNodeWithTag(hiddenCardsTitleTag).assertIsDisplayed()
        assertTrue(
            "the hidden-cards body must not be on the page before the title is tapped",
            compose.onAllNodesWithText(app.getString(R.string.demo_hidden_cards_body))
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "the description dialog must not be open before the title is tapped",
            compose.onAllNodesWithTag(hiddenCardsDescriptionTitleTag)
                .fetchSemanticsNodes().isEmpty()
        )

        compose.onNodeWithTag(hiddenCardsTitleTag).performClick()
        waitFor(app.getString(R.string.demo_hidden_cards_body))
        compose.onNodeWithTag(hiddenCardsDescriptionTitleTag)
            .assertIsDisplayed()
            .assertTextEquals(app.getString(R.string.demo_hidden_cards_title))
        compose.onNodeWithText(app.getString(R.string.demo_hidden_cards_body))
            .assertIsDisplayed()

        compose.onNodeWithTag(hiddenCardsDescriptionCloseTag).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(hiddenCardsDescriptionTitleTag)
                .fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithText(app.getString(R.string.demo_hidden_cards_body))
                    .fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithTag(hiddenCardsTitleTag).assertIsDisplayed()
    }

    @Test
    fun theDemoStageIsPresentAndSpeaksItsWrittenDescription() {
        openSettings()
        openWhatsNew()
        compose.onNodeWithTag(hiddenCardsStageTag).assertIsDisplayed()
        // What TalkBack reads instead of the animation. The stage clears its
        // scene's semantics, so this description is the only way in.
        compose.onNodeWithContentDescription(app.getString(R.string.demo_hidden_cards_demo_description))
            .assertIsDisplayed()
        // Negative: an unknown demo id has no stage.
        assertTrue(
            "unknown demo stage tag must not exist",
            compose.onAllNodesWithTag("whats_new_demo_stage_does_not_exist")
                .fetchSemanticsNodes().isEmpty()
        )
    }

    /**
     * Every demo stage is the same size. The stage is the weighted child of
     * the pager page — the pager height minus the section header and the
     * one-row title strip — so two cards in a section still get stages of
     * identical width and height, whichever demo is showing.
     *
     * Regression: the stage used to take whatever height the card's body
     * text left of the pager, so these two stages differed in height by
     * roughly the difference between their bodies, and this test failed. The
     * body text is no longer on the page at all: it lives in the dialog that
     * tapping the title opens, so it cannot squeeze a stage down to a
     * leftover, and the weighted stage fills the pager page on every card.
     */
    @Test
    fun everyDemoStageHasTheSameSizeAcrossCards() {
        openSettings()
        openWhatsNew()
        compose.waitForIdle()
        waitForTag(hiddenCardsStageTag)
        compose.waitForIdle()
        compose.onNodeWithTag(hiddenCardsStageTag).assertIsDisplayed()
        compose.waitForIdle()
        // Re-fetch after the waits: a settled stage, not one still being
        // laid out after the page arrived.
        val firstSize = compose.onNodeWithTag(hiddenCardsStageTag).fetchSemanticsNode().size

        // Page sideways to the Study section's next demo.
        compose.onNodeWithTag(hiddenCardsStageTag).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        waitForTag(studyCheckStageTag)
        compose.waitForIdle()
        compose.onNodeWithTag(studyCheckStageTag).assertIsDisplayed()
        compose.waitForIdle()
        val secondSize = compose.onNodeWithTag(studyCheckStageTag).fetchSemanticsNode().size

        assertEquals(
            "every demo stage must have the same width",
            firstSize.width,
            secondSize.width
        )
        assertEquals(
            "every demo stage must have the same height",
            firstSize.height,
            secondSize.height
        )
    }

    /**
     * Sections page vertically, whole: one swipe up from the Study section
     * lands on the Browse section as a full page — its first demo's stage is
     * displayed at the same size, and the Study stage is gone rather than
     * resting half-visible beside it.
     *
     * Regression: sections used to sit in a continuous vertical list, so a
     * swipe could leave the page resting with half of one section's demo showing
     * and half of the next. The stage's own scrolling region cannot consume
     * this swipe: at the size the stage now fills, the hidden-cards card
     * content fits its viewport, so the upward drag is unconsumed there and
     * the vertical pager turns the page.
     */
    @Test
    fun aVerticalSwipePagesToTheNextSectionWhole() {
        openSettings()
        openWhatsNew()
        compose.waitForIdle()
        waitForTag(hiddenCardsStageTag)
        compose.waitForIdle()
        compose.onNodeWithTag(hiddenCardsStageTag).assertIsDisplayed()
        compose.waitForIdle()
        // Re-fetch after the waits: a settled stage, not one still being
        // laid out after the page arrived.
        val firstSize = compose.onNodeWithTag(hiddenCardsStageTag).fetchSemanticsNode().size

        // Page up to the next section: Browse, whose first demo is
        // browse_search.
        compose.onNodeWithTag(hiddenCardsStageTag).performTouchInput { swipeUp() }
        waitForTag(browseSearchStageTag)
        compose.waitForIdle()
        compose.onNodeWithTag(browseSearchStageTag).assertIsDisplayed()
        compose.waitForIdle()
        val secondSize = compose.onNodeWithTag(browseSearchStageTag).fetchSemanticsNode().size

        assertEquals(
            "the next section's stage must be a whole page at the same width",
            firstSize.width,
            secondSize.width
        )
        assertEquals(
            "the next section's stage must be a whole page at the same height",
            firstSize.height,
            secondSize.height
        )
        assertTrue(
            "the first section must not rest half-visible after the page turn",
            compose.onAllNodesWithTag(hiddenCardsStageTag).fetchSemanticsNodes().isEmpty()
        )
    }

    /**
     * Leaving the page must take the demo with it: a stage left running behind
     * Settings would animate where nobody watches it, and its spoken
     * description would sit in the tree with nothing to describe.
     */
    @Test
    fun backFromThePageReturnsToSettingsAndHidesTheDemoStage() {
        openSettings()
        openWhatsNew()
        compose.onNodeWithTag(hiddenCardsStageTag).assertExists()

        val instrumentation = InstrumentationRegistry.getInstrumentation()

        fun pressSystemBack() {
            instrumentation.sendKeySync(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
            instrumentation.sendKeySync(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            instrumentation.waitForIdleSync()
            compose.waitForIdle()
        }

        pressSystemBack()
        // Settings is back, and the page's own furniture is gone with it.
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("settings-open-whats-new").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("settings-section-appearance").performScrollTo().assertIsDisplayed()
        assertTrue(
            "the demo stage must not outlive the page",
            compose.onAllNodesWithTag(hiddenCardsStageTag).fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "the demo description must go with the page",
            compose.onAllNodesWithContentDescription(app.getString(R.string.demo_hidden_cards_demo_description))
                .fetchSemanticsNodes().isEmpty()
        )
    }
}