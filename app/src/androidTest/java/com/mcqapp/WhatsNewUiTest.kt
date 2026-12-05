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
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mcqapp.ui.navigation.McqNavHost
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
 * row opens the page), the copy (title, version, body) and the accessibility
 * seam — the stage exposes the written description, because the animation
 * itself cannot be read.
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

    @Test
    fun theSettingsRowOpensTheWhatsNewPage() {
        openSettings()
        openWhatsNew()
        // The page's own title, matched by tag rather than by text: the Settings
        // row that opens it carries the same words, and both screens are
        // composed while the page is on top.
        compose.onNodeWithTag("whats_new_title")
            .assertTextEquals(app.getString(R.string.whats_new_title))
        // Hidden-cards demo is pinned to its shipped release version, not the current build.
        compose.onNodeWithTag(hiddenCardsVersionTag)
            .assertTextEquals(app.getString(R.string.version, "0.0.82"))
        compose.onNodeWithText(app.getString(R.string.demo_hidden_cards_title))
            .performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.demo_hidden_cards_body))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun theDemoStageIsPresentAndSpeaksItsWrittenDescription() {
        openSettings()
        openWhatsNew()
        compose.onNodeWithTag(hiddenCardsStageTag).performScrollTo().assertIsDisplayed()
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