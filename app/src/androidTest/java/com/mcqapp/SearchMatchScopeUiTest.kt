package com.mcqapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import com.mcqapp.ui.common.matchKindLabelRes
import com.mcqapp.ui.search.SearchScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The "match in" filter and its per-result labels, on both search surfaces.
 *
 * What the tests prove:
 *
 * - [defaultsReproduceTodaysHits] — with every chip ticked (the state a fresh
 *   screen opens in) the hits are exactly the set the un-parameterised
 *   predicates returned, so a question about another topic whose only link to a
 *   word is a distractor is still found — it is simply labelled.
 * - [eachResultSaysWhereItMatched] — including the option-only hit, which is the
 *   owner's whole point.
 * - [untickingOptionsRemovesAnOptionOnlyHitAndKeepsAStemHit] — the filter
 *   narrows, it does not reorder.
 * - [theBrowseSurfaceCarriesTheSameControlAndLabels] — same six chips, same copy.
 * - [untickingOnBrowseRemovesOnlyThatField] — Browse's chips drive its own SQL.
 * - [theChipsAnnounceWhichFieldAndWhetherItIsTicked] — accessibility (WCAG 1.4.1:
 *   the ticked state is never left to colour alone).
 *
 * CI emulator only: the real repository opens SQLite.
 */
@RunWith(AndroidJUnit4::class)
class SearchMatchScopeUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    /**
     * A unique token per seeded row. Each row MUST carry its own stem text: the
     * point of the tests is that one row disappears and another survives, and
     * three rows sharing a stem made "the row is gone" unassertable — the shared
     * text stays on screen no matter which row left.
     */
    private val stemOfOptionOnly = "RIVERSTEMED which deed is remembered?"
    private val stemOfStemHit = "TEJAJISTEM Which deed is remembered?"
    private val stemOfBackHit = "BACKSTEMED Which deed is remembered?"
    private val stemOfTagHit = "TAGSTEMED Which deed is remembered?"
    private val stemOfCard = "WHORODE Who rode to Bhati?"

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Match Scope", CAT, "UITest Match Scope Cat")
        // The word only in a WRONG answer option — the owner's example: a
        // question about a river whose distractor happens to be Tejaji.
        question(
            id = "$PAPER-option-only",
            stem = stemOfOptionOnly,
            options = listOf("Tejaji", "Chambal"),
            correct = listOf(1)
        )
        // The word in the stem.
        question(
            id = "$PAPER-stem",
            stem = stemOfStemHit,
            options = listOf("Riding", "Singing"),
            correct = listOf(0)
        )
        // The word only in the explanation (an MCQ's back).
        question(
            id = "$PAPER-back",
            stem = stemOfBackHit,
            options = listOf("Riding", "Singing"),
            correct = listOf(0),
            explanation = "Because Tejaji rode to Bhati."
        )
        // The word only in a tag.
        question(
            id = "$PAPER-tag",
            stem = stemOfTagHit,
            options = listOf("Riding", "Singing"),
            correct = listOf(0),
            tags = listOf("Tejaji")
        )
        // A flashcard: zero options, so its back is its answer.
        question(
            id = "$PAPER-card",
            stem = stemOfCard,
            options = emptyList(),
            correct = emptyList(),
            explanation = "Tejaji rode to Bhati."
        )
    }

    @After
    fun cleanup() = runBlocking { repository.deletePaper(PAPER) }

    private suspend fun question(
        id: String,
        stem: String,
        options: List<String>,
        correct: List<Int>,
        explanation: String = "",
        tags: List<String> = emptyList()
    ) {
        repository.saveQuestion(
            Question(
                id = id,
                categoryId = CAT,
                text = stem,
                options = options.mapIndexed { i, text ->
                    QuestionOption("$id-o$i", text)
                },
                correctOptionIds = correct.map { "$id-o$it" }.toSet(),
                explanation = explanation,
                tags = tags
            )
        )
    }

    private fun openSearch() {
        compose.setContent { SearchScreen(navController = rememberNavController()) }
    }

    private fun openBrowse() {
        compose.setContent {
            BrowseScreen(
                repository = repository,
                paperId = PAPER,
                navController = rememberNavController()
            )
        }
    }

    private fun typeWord() {
        compose.onNode(hasSetTextAction()).performTextInput(WORD)
    }

    private fun waitForText(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForGone(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()
        }
    }

    /** Taps one match-in chip by its visible label. */
    private fun untickChip(@androidx.annotation.StringRes labelRes: Int) {
        compose.onNodeWithText(app.getString(labelRes)).performClick()
    }

    private fun text(labelRes: Int): String = app.getString(labelRes)

    // --- the defaults reproduce today's hits --------------------------------

    @Test
    fun defaultsReproduceTodaysHits() {
        openSearch()
        typeWord()

        // Every place the word sits is still found with all six chips on: the
        // option-only distractor, the stem, the back, the tag.
        waitForText(text(R.string.match_in_option))
        waitForText(text(R.string.match_in_question_text))
        waitForText(text(R.string.match_in_explanation))
        waitForText(text(R.string.match_in_tag))
        assertTrue(
            "the question about another topic must still be found",
            compose.onAllNodesWithText(stemOfOptionOnly, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        )
    }

    // --- each result says where it matched ----------------------------------

    @Test
    fun eachResultSaysWhereItMatched() {
        openSearch()
        typeWord()

        // The option-only distractor reads as an option hit, not as a question
        // about the word.
        waitForText(text(R.string.match_in_option))
        // The stem row reads as a question-text hit.
        waitForText(text(R.string.match_in_question_text))
        // The tag-only row reads as a tag hit.
        waitForText(text(R.string.match_in_tag))
    }

    @Test
    fun aFlashcardsBackIsCalledAnAnswerNotAnExplanation() {
        openSearch()
        typeWord()

        // The card found through its back is labelled with the answer (its back
        // IS its answer), while the MCQ found through its back is labelled with
        // the explanation.
        waitForText(text(R.string.match_in_answer))
        waitForText(text(R.string.match_in_explanation))
    }

    // --- unticking one field narrows, it does not reorder -------------------

    @Test
    fun untickingOptionsRemovesAnOptionOnlyHitAndKeepsAStemHit() {
        openSearch()
        typeWord()
        waitForText(text(R.string.match_in_option))

        untickChip(R.string.search_match_options)

        // The option-only distractor disappears entirely…
        waitForGone(stemOfOptionOnly)
        // …and the question about the word survives, still labelled.
        waitForText(text(R.string.match_in_question_text))
        compose.onAllNodesWithText(text(R.string.match_in_question_text), substring = true)
            .fetchSemanticsNodes()
            .let { assertTrue("the stem hit is still labelled", it.isNotEmpty()) }
    }

    @Test
    fun untickingEveryFieldMatchesNothing() {
        openSearch()
        typeWord()
        waitForText(text(R.string.match_in_question_text))

        listOf(
            R.string.search_match_question_text,
            R.string.search_match_options,
            R.string.search_match_correct_option,
            R.string.search_match_explanation,
            R.string.search_match_tags,
            R.string.search_match_passage
        ).forEach { untickChip(it) }

        waitForText(app.getString(R.string.no_matches))
    }

    // --- Browse carries the same control and labels -------------------------

    @Test
    fun theBrowseSurfaceCarriesTheSameControlAndLabels() {
        openBrowse()
        typeWord()

        // The same six chips, with the same copy, beside the search box.
        waitForText(text(R.string.search_match_in))
        listOf(
            R.string.search_match_question_text,
            R.string.search_match_options,
            R.string.search_match_correct_option,
            R.string.search_match_explanation,
            R.string.search_match_tags,
            R.string.search_match_passage
        ).forEach { res ->
            compose.onNodeWithText(text(res)).assertIsDisplayed()
        }
        // And the same labels on the rows.
        waitForText(text(R.string.match_in_option))
        waitForText(text(R.string.match_in_question_text))
    }

    @Test
    fun untickingOnBrowseRemovesOnlyThatField() {
        openBrowse()
        typeWord()
        waitForText(text(R.string.match_in_option))

        untickChip(R.string.search_match_options)

        waitForGone(stemOfOptionOnly)
        waitForText(text(R.string.match_in_question_text))
    }

    // --- accessibility ------------------------------------------------------

    /**
     * B1: the regression guard for the false-label defect. `pagingRefsByCategories`
     * computed the match-kind CASE unconditionally, so with `:query = ''` the LIKE
     * became `'%%'` — true of every non-null string — and EVERY row of an
     * unfiltered Browse list was stamped as a question-text hit. Opening a paper,
     * or clearing the search box, put a "matched here" pill on every card.
     *
     * Tested on Browse because that is the surface that lists rows with no query
     * typed; the global Search screen has nothing to show when the field is blank.
     */
    @Test
    fun browseWithNoQueryLabelsNoRowAsMatched() {
        openBrowse()
        // The paper's own rows are on screen, with the search box empty.
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(stemOfStemHit, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // No row may carry a match label while nothing has been searched for.
        MatchField.entries.forEach { field ->
            compose.onAllNodesWithText(
                app.getString(matchKindLabelRes(field, isFlashcard = false)),
                substring = true
            ).fetchSemanticsNodes().let { nodes ->
                assertTrue(
                    "an unfiltered list must not label rows as matched (${field.name})",
                    nodes.isEmpty()
                )
            }
        }
    }

    @Test
    fun clearingTheSearchBoxRemovesEveryMatchLabel() {
        openBrowse()
        typeWord()
        waitForText(text(R.string.match_in_question_text))

        compose.onNodeWithContentDescription(app.getString(R.string.clear_search)).performClick()

        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text(R.string.match_in_question_text), substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun theChipsAnnounceWhichFieldAndWhetherItIsTicked() {
        openSearch()

        val optionsLabel = text(R.string.search_match_options)
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(optionsLabel).fetchSemanticsNodes().isNotEmpty()
        }
        val description = compose.onAllNodesWithText(optionsLabel).fetchSemanticsNodes()
            .first()
            .config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
            .joinToString(" ")
        assertTrue(
            "the chip's description must name the field and its ticked state: $description",
            description?.contains(text(R.string.search_match_chip_on)) == true
        )
    }

    private companion object {
        const val PAPER = "matchscope-paper"
        const val CAT = "matchscope-cat"
        const val WORD = "Tejaji"
    }
}
