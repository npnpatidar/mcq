package com.mcqapp

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.TestSnapshot
import com.mcqapp.ui.navigation.McqNavHost
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * G03 end to end: Save & exit leaves the learner on Library with an unfinished
 * card, and Resume puts the same question, answers and timers back. Back in the
 * resumed sitting still asks to submit — the new action is the only way out
 * that does not grade the attempt.
 */
@RunWith(AndroidJUnit4::class)
class TestSessionSaveAndExitUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    @Before
    fun seed() = runBlocking {
        repository.clearTestProgress()
        repository.ensurePaperAndCategory(PAPER, "G03 Paper", CAT, "G03 Cat")
        repository.saveQuestion(question(Q1))
        repository.saveQuestion(question(Q2))
    }

    @After
    fun tearDown() = runBlocking {
        repository.clearTestProgress()
        repository.deletePaper(PAPER)
    }

    private fun question(id: String) = Question(
        id = id,
        categoryId = CAT,
        text = "G03 $id?",
        options = listOf(QuestionOption("$id-a", "Alpha"), QuestionOption("$id-b", "Beta")),
        correctOptionIds = setOf("$id-a")
    )

    private fun waitFor(text: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(text, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(60_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * The bounded RANDOM plan draws a fresh seed, so the two seeded questions
     * can be presented in either order. Read the one actually on screen instead
     * of assuming [Q1] is first.
     */
    private fun waitForPresentedQuestion(): String {
        var presented: String? = null
        compose.waitUntil(60_000) {
            presented = listOf(Q1, Q2).firstOrNull { id ->
                compose.onAllNodesWithText("G03 $id?", substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            presented != null
        }
        return presented!!
    }

    /**
     * The progress writer is asynchronous: the answer row and the header that
     * points at Q2 land after the UI has already moved. Wait for both before
     * reading them, so the assertions see the settled sitting.
     */
    private fun waitForPersistedSitting(answeredId: String) {
        compose.waitUntil(60_000) {
            runBlocking { repository.loadTestSnapshot()?.currentIndex } == 1 &&
                savedAnswerIds() == setOf(answeredId)
        }
    }

    private fun pressSystemBack() {
        compose.activityRule.scenario.onActivity {
            it.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
    }

    private fun header(): TestSnapshot? = runBlocking { repository.loadTestSnapshot() }

    private fun savedAnswerIds() = runBlocking {
        repository.resumeOffer(PAPER)?.selections?.keys.orEmpty()
    }

    @Test
    fun saveAndExitThenResumeRestoresTheSittingAndBackStillSubmits() {
        compose.setContent { McqNavHost(repository = repository) }

        // A normal test over two questions. Answer whichever one is presented
        // first, move to the second so the saved index is not the trivial zero,
        // then leave without submitting.
        waitFor("G03 Paper")
        compose.onNodeWithTag("paper-test-$PAPER").performClick()
        waitFor("Start a test")
        compose.onNodeWithTag("test-setup-start").performScrollTo().performClick()
        waitFor("Question 1 of 2")
        // Capture which question is first before Next replaces it.
        val firstId = waitForPresentedQuestion()
        compose.onNodeWithText("Alpha", substring = false).performClick()
        compose.onNodeWithText("Next", substring = false).performClick()
        waitFor("Question 2 of 2")

        waitForPersistedSitting(firstId)
        val beforeAnswers = savedAnswerIds()
        check(beforeAnswers == setOf(firstId)) {
            "expected the answered question ($firstId) in the snapshot, got $beforeAnswers"
        }

        compose.onNodeWithContentDescription(
            app.getString(R.string.test_ux_save_and_exit), substring = false
        ).assertIsDisplayed()
        compose.onNodeWithTag("test-save-and-exit").performClick()

        // Library re-reads the slot on resume, so the card appears only after
        // the snapshot has landed. No attempt row may have been written.
        waitForTag("unfinished-test-card")
        compose.onNodeWithTag("unfinished-test-card").assertIsDisplayed()
        // The card is visible only once Save & exit's header has landed. Compare
        // the resumed header with what was actually saved, not with the header
        // read earlier: the countdown may have ticked between the two writes.
        val savedBeforeResume = header()!!
        check(runBlocking { repository.db().attemptDao().getByPaper(PAPER).isEmpty() }) {
            "Save & exit must not submit an attempt"
        }
        compose.onNodeWithText(
            app.getString(R.string.test_ux_unfinished_line, 1), substring = false
        ).assertIsDisplayed()

        compose.onNodeWithTag("unfinished-test-resume").performClick()
        // Two seeded questions make this a short attempt, so the dialog's
        // confirm button carries the count rather than a bare "Resume".
        val resumeLabel = app.resources.getQuantityString(R.plurals.resume_with_n, 2, 2)
        waitFor(resumeLabel)
        compose.onNodeWithText(resumeLabel, substring = false).performClick()

        waitFor("Question 2 of 2")
        compose.onNodeWithText("Question 2 of 2", substring = true).assertIsDisplayed()
        check(savedAnswerIds() == beforeAnswers) {
            "the resumed answers must match the saved ones"
        }
        val after = header()!!
        check(
            after.copy(savedAt = 0, elapsedSeconds = 0) ==
                savedBeforeResume.copy(savedAt = 0, elapsedSeconds = 0)
        ) {
            "the resumed timer/header state must match the saved one"
        }

        // Walk back to the answered question; the restored answer was already
        // verified in the persisted rows above.
        compose.onNodeWithText("Previous", substring = false).performClick()
        waitFor("Question 1 of 2")

        // Back must still be the submit affordance in the resumed sitting.
        pressSystemBack()
        waitFor("Submit test?")
        compose.onNodeWithText("Submit test?", substring = false).assertIsDisplayed()
        compose.onNodeWithText("Question 1 of 2", substring = true).assertIsDisplayed()
    }

    private companion object {
        const val PAPER = "uitest-g03-paper"
        const val CAT = "uitest-g03-cat"
        const val Q1 = "g03-q1"
        const val Q2 = "g03-q2"
    }
}
