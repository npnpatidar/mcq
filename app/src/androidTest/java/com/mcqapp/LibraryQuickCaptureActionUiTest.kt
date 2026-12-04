package com.mcqapp

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.ui.navigation.McqNavHost
import com.mcqapp.util.SharedImport
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * G22: quick capture used to be reachable only by sharing plain text into the
 * app. Library's labelled overflow action must open the very same front/back
 * dialog with empty fields and save one flashcard into the chosen paper.
 * Fails on the old code because there is no `library-quick-capture` action.
 *
 * Instrumentation runs on the CI emulator only.
 */
@RunWith(AndroidJUnit4::class)
class LibraryQuickCaptureActionUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    private companion object {
        const val PAPER = "g22-quick-capture-paper"
        const val PAPER_TITLE = "G22 Paper"
        const val CATEGORY = "g22-quick-capture-cat"
        const val FRONT = "What is 2 + 2?"
        const val BACK = "4"
        const val TAG = "math"
    }

    @After
    fun cleanup() = runBlocking {
        SharedImport.consumeText()
        repository.deletePaper(PAPER)
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun editableText(tag: String): String =
        compose.onNodeWithTag(tag).fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text

    @Test
    fun labelledLibraryActionOpensBlankQuickCaptureAndSavesAFlashcard() {
        runBlocking {
            repository.ensurePaperAndCategory(PAPER, PAPER_TITLE, CATEGORY, "G22 Cat")
        }
        compose.setContent { McqNavHost(repository = repository) }
        waitForTag("paper-title-$PAPER")

        // Visible text, not an icon-only affordance; the tag makes the tap stable.
        compose.onNodeWithTag("library-more-actions").performClick()
        waitForTag("library-quick-capture")
        compose.onNodeWithText(app.getString(R.string.quick_capture_action)).assertIsDisplayed()
        compose.onNodeWithTag("library-quick-capture").performClick()

        waitForTag("quick-capture-dialog")
        assertEquals("", editableText("quick-capture-front"))
        assertEquals("", editableText("quick-capture-back"))
        assertEquals("", editableText("quick-capture-tag"))

        // The dialog defaults to the bank's first paper, which need not be ours
        // when tests share one app data directory. Pick the seeded paper.
        compose.onNodeWithTag("quick-capture-paper-menu").performClick()
        waitForTag("quick-capture-paper-option-$PAPER")
        compose.onNodeWithTag("quick-capture-paper-option-$PAPER").performClick()

        compose.onNodeWithTag("quick-capture-front").performTextInput(FRONT)
        compose.onNodeWithTag("quick-capture-back").performTextInput(BACK)
        compose.onNodeWithTag("quick-capture-tag").performTextInput(TAG)
        compose.onNodeWithTag("quick-capture-save").performClick()

        // The write is fire-and-forget in the VM; wait for the dialog to close
        // and then for the card to land, asserting the stored row directly.
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag("quick-capture-dialog")
                .fetchSemanticsNodes().isEmpty()
        }
        compose.waitUntil(60_000) {
            runBlocking { repository.getQuestionsForPaper(PAPER) }.size == 1
        }
        val saved = runBlocking { repository.getQuestionsForPaper(PAPER) }.single()
        assertEquals(FRONT, saved.text)
        assertEquals(BACK, saved.explanation)
        assertTrue("a captured card has no options", saved.options.isEmpty())
        assertEquals(listOf(TAG), saved.tags)
    }
}
