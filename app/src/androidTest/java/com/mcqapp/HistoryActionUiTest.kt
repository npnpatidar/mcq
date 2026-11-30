package com.mcqapp

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.history.HistoryScreen
import com.mcqapp.ui.history.TEST_TAG_HARDEST_ROW
import com.mcqapp.ui.history.TEST_TAG_WEAKEST_ROW
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * G02: History's weakest-category and hardest-question rows are actionable.
 * These are stub destinations: they read the exact route arguments so a tap
 * that drops the paper, category or mistakes flag fails the test. Both rows
 * keep their old attempt-row navigation untouched (pinned in HistoryUiTest).
 *
 * CI-only: the real repository opens SQLite (x86_64 emulator).
 */
@RunWith(AndroidJUnit4::class)
class HistoryActionUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    @Before
    fun seed(): Unit = runBlocking {
        repository.ensurePaperAndCategory(PAPER, TITLE, CAT, CATEGORY)
        repository.saveQuestion(question("uia-q1", "UIA hard question?"))
        // A wrong answer puts the question in the hardest list and the
        // paper/category in the weakest list.
        repository.saveAttempt(
            paperId = PAPER,
            paperTitle = TITLE,
            questions = listOf(question("uia-q1", "UIA hard question?")),
            selections = mapOf("uia-q1" to setOf("uia-q1-b")),
            negativeMarking = 0.0,
            durationSeconds = 30,
            finishedAt = 1_000L
        )
    }

    @After
    fun cleanup(): Unit = runBlocking { repository.deletePaper(PAPER) }

    private fun question(id: String, text: String) = Question(
        id = id,
        categoryId = CAT,
        text = text,
        options = listOf(QuestionOption("$id-a", "Alpha"), QuestionOption("$id-b", "Beta")),
        correctOptionIds = setOf("$id-a")
    )

    private fun waitForTag(tag: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * One specific weakest row, identified in the merged tree by its tag and
     * both spoken labels. Other rows (including orphans other UI tests leave in
     * `question_stats`) can repeat the same "Mastery 0%" description, and the
     * merged progress-bar node under a row repeats it too but has no tag or
     * state description. Safe lookups keep nodes without those keys neutral.
     */
    private fun weakestRow(stateDescription: String, masteryDescription: String) =
        SemanticsMatcher("weakest row: $stateDescription") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag) == TEST_TAG_WEAKEST_ROW &&
                node.config.getOrNull(SemanticsProperties.StateDescription) == stateDescription &&
                node.config.getOrNull(SemanticsProperties.ContentDescription) ==
                    listOf(masteryDescription)
        }

    private fun hostWithStubDestinations() {
        compose.setContent {
            val nav = rememberNavController()
            NavHost(navController = nav, startDestination = "history") {
                composable("history") {
                    HistoryScreen(repository = repository, navController = nav)
                }
                composable(
                    route = "study/{paperId}?categories={categories}&leechesOnly={leechesOnly}&tag={tag}&mistakes={mistakes}",
                    arguments = listOf(
                        navArgument("paperId") { type = NavType.StringType },
                        navArgument("categories") { type = NavType.StringType; defaultValue = "" },
                        navArgument("leechesOnly") { type = NavType.BoolType; defaultValue = false },
                        navArgument("tag") { type = NavType.StringType; defaultValue = "" },
                        navArgument("mistakes") { type = NavType.BoolType; defaultValue = false }
                    )
                ) { entry ->
                    Text(
                        "STUDY_DEST paper=${entry.arguments?.getString("paperId")}" +
                            " cats=${entry.arguments?.getString("categories")}" +
                            " mistakes=${entry.arguments?.getBoolean("mistakes")}"
                    )
                    Button(onClick = { nav.popBackStack() }) { Text("STUB_BACK") }
                }
                composable(
                    route = "test?paperId={paperId}&categories={categories}&mistakes={mistakes}&drillCount={drillCount}&drillMinutes={drillMinutes}&minutes={minutes}&type={type}&count={count}&exclusion={exclusion}&breadth={breadth}&variant={variant}",
                    arguments = listOf(
                        navArgument("paperId") { type = NavType.StringType },
                        navArgument("categories") { type = NavType.StringType; defaultValue = "" },
                        navArgument("mistakes") { type = NavType.BoolType; defaultValue = false },
                        navArgument("drillCount") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("drillMinutes") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("minutes") { type = NavType.IntType; defaultValue = -1 },
                        navArgument("type") { type = NavType.StringType; defaultValue = "" },
                        navArgument("count") { type = NavType.IntType; defaultValue = 0 },
                        navArgument("exclusion") { type = NavType.StringType; defaultValue = "" },
                        navArgument("breadth") { type = NavType.StringType; defaultValue = "" },
                        navArgument("variant") { type = NavType.StringType; defaultValue = "" }
                    )
                ) { entry ->
                    Text(
                        "TEST_DEST paper=${entry.arguments?.getString("paperId")}" +
                            " cats=${entry.arguments?.getString("categories")}" +
                            " mistakes=${entry.arguments?.getBoolean("mistakes")}" +
                            " type='${entry.arguments?.getString("type")}'"
                    )
                    Button(onClick = { nav.popBackStack() }) { Text("STUB_BACK") }
                }
            }
        }
    }

    @Test
    fun tappingWeakestCategoryStartsScopedStudyAndBackReturnsToHistory() {
        hostWithStubDestinations()
        waitForTag(TEST_TAG_WEAKEST_ROW)

        // The action label is spoken via onClickLabel; the merged row's
        // contentDescription is the mastery percentage itself. Match this
        // test's row too, so a leftover row with the same percentage cannot
        // make the description check or the tap ambiguous.
        val masterySpoken = app.getString(R.string.r2_res_mastery_progress, "0%")
        val seededRow = weakestRow(CATEGORY, masterySpoken)
        compose.onNode(seededRow).assertIsDisplayed()
        compose.onNode(seededRow).performClick()

        waitFor("STUDY_DEST")
        compose.onNodeWithText(
            "STUDY_DEST paper=$PAPER cats=$CAT mistakes=false"
        ).assertIsDisplayed()

        compose.onNodeWithText("STUB_BACK").performClick()
        waitForTag(TEST_TAG_WEAKEST_ROW)
        compose.onNodeWithText(app.getString(R.string.weakest_categories)).assertIsDisplayed()
    }

    @Test
    fun tappingHardestQuestionOpensAMistakesRetestAndBackReturnsToHistory() {
        hostWithStubDestinations()
        waitForTag(TEST_TAG_HARDEST_ROW)

        // Copy must not promise the single tapped question: the destination is
        // a category-scoped Mistakes pool.
        assertEquals(
            "Retest questions like this",
            app.getString(R.string.r2_res_retest_hardest_question)
        )
        compose.onNodeWithContentDescription(
            app.getString(R.string.r2_res_retest_hardest_question)
        ).assertIsDisplayed()
        compose.onNodeWithTag(TEST_TAG_HARDEST_ROW).performClick()

        waitFor("TEST_DEST")
        compose.onNodeWithText(
            "TEST_DEST paper=$PAPER cats=$CAT mistakes=true type=''"
        ).assertIsDisplayed()

        compose.onNodeWithText("STUB_BACK").performClick()
        waitForTag(TEST_TAG_HARDEST_ROW)
        compose.onNodeWithText(app.getString(R.string.hardest_questions)).assertIsDisplayed()
    }

    /**
     * A lifetime bucket whose category title no longer resolves stays a plain
     * row, but must say why instead of silently ignoring the tap.
     */
    @Test
    fun unresolvableWeakestRowSpeaksWhyInsteadOfTappingSilently(): Unit = runBlocking {
        repository.saveAttempt(
            paperId = PAPER,
            paperTitle = TITLE,
            questions = listOf(
                question("uia-unknown", "UIA unknown category?").copy(categoryId = "uia-missing-cat")
            ),
            selections = mapOf("uia-unknown" to setOf("uia-unknown-b")),
            negativeMarking = 0.0,
            durationSeconds = 30,
            finishedAt = 2_000L
        )
        hostWithStubDestinations()
        waitForTag(TEST_TAG_WEAKEST_ROW)

        val unavailableRow = weakestRow(
            app.getString(R.string.r2_res_weakest_unavailable),
            app.getString(R.string.r2_res_mastery_progress, "0%")
        )
        compose.onAllNodes(unavailableRow).assertCountEquals(1)
    }

    private companion object {
        const val PAPER = "uia-action-paper"
        const val TITLE = "UIA Action Paper"
        const val CAT = "uia-action-cat"
        const val CATEGORY = "Algebra"
    }
}
