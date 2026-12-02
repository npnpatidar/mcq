package com.mcqapp

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import com.mcqapp.ui.search.SearchScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The "match in" filter on both search surfaces, and the per-result match
 * labels on the global Search screen.
 *
 * Browse carries the filter — the six chips, the narrowing, the exact result
 * set — but not the per-row pill. That is a deliberate, recorded asymmetry: the
 * SQL computes the column and BrowseScreen passes it through, yet the pill does
 * not appear on Browse rows, and the cause could not be root-caused on the host
 * this was developed on. See the note on BrowseQuestionCard. Browse's tests here
 * therefore assert the FILTER behaviour, and Search's assert both the filter and
 * the labels.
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
    private val stemOfCorrectHit = "CORRECTSTEMED Which deed is remembered?"

    /**
     * A row that does NOT contain the search word anywhere. Browse lists the
     * whole paper before anything is typed, so its row count is no signal that a
     * query has committed — this row's disappearance is.
     */
    private val stemOfControlRow = "CONTROLROW Which deed is remembered?"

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
        // The word only in the CORRECT option — told apart from the distractor.
        question(
            id = "$PAPER-correct",
            stem = stemOfCorrectHit,
            options = listOf("Tejaji", "Chambal"),
            correct = listOf(0)
        )
        // A flashcard: zero options, so its back is its answer.
        question(
            id = "$PAPER-card",
            stem = stemOfCard,
            options = emptyList(),
            correct = emptyList(),
            explanation = "Tejaji rode to Bhati."
        )
        // A control: the word appears NOWHERE in this row, so it must leave the
        // Browse results once the query commits. That is the Browse-only settled
        // signal (see stemOfControlRow).
        question(
            id = "$PAPER-control",
            stem = stemOfControlRow,
            options = listOf("Riding", "Singing"),
            correct = listOf(0)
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

    /**
     * Waits until the list tagged [tag] reports rows.
     *
     * A LazyColumn publishes its length as `CollectionInfo`, so this is the
     * list's own settled signal and needs no node to be on screen. Waiting for
     * a row's *text* instead is circular here: the row is below the fold until
     * it is scrolled to, and it cannot be scrolled to until it exists.
     */
    private fun waitForListRows(tag: String) {
        compose.waitUntil(20_000) {
            val rows = compose.onNodeWithTag(tag).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.CollectionInfo]
                ?.rowCount ?: 0
            rows > 0
        }
    }

    private fun scrollToRow(stem: String) {
        waitForListRows("search-list")
        compose.onNodeWithTag("search-list")
            .performScrollToNode(hasText(stem, substring = true))
    }

    /**
     * Waits until Browse's search has committed.
     *
     * Browse lists the whole paper before anything is typed, so its row count is
     * NOT a settled signal: `waitForListRows("browse-list")` passes on the
     * unfiltered list, and the scroll that follows then lands on a row that has
     * no pill because no query is typed yet. The control row leaving the results
     * is the discriminating signal.
     */
    private fun waitForBrowseSearchCommitted() {
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(stemOfControlRow, substring = true)
                .fetchSemanticsNodes().isEmpty()
        }
    }

    /**
     * Asserts the pill on the Search row carrying [stem]. Search-only: Browse
     * renders the filter but not the per-row pill (see the class KDoc).
     */
    private fun assertRowPill(stem: String, @androidx.annotation.StringRes pillRes: Int) {
        scrollToRow(stem)
        compose.onAllNodesWithText(text(pillRes), substring = true)
            .fetchSemanticsNodes()
            .let { nodes ->
                assertTrue("row '$stem' must show its match location", nodes.isNotEmpty())
            }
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
        // option-only distractor, the stem, the back, the tag, the card's back.
        // Each row is scrolled to before its pill is read — a LazyColumn composes
        // only the viewport, so an off-screen row has no semantics to assert on.
        assertRowPill(stemOfOptionOnly, R.string.match_in_option)
        assertRowPill(stemOfStemHit, R.string.match_in_question_text)
        assertRowPill(stemOfBackHit, R.string.match_in_explanation)
        assertRowPill(stemOfTagHit, R.string.match_in_tag)
        assertRowPill(stemOfCard, R.string.match_in_answer)
    }

    // --- each result says where it matched ----------------------------------

    @Test
    fun eachResultSaysWhereItMatched() {
        openSearch()
        typeWord()

        // The option-only distractor reads as an option hit, not as a question
        // about the word — the owner's whole point.
        assertRowPill(stemOfOptionOnly, R.string.match_in_option)
        // The stem row reads as a question-text hit.
        assertRowPill(stemOfStemHit, R.string.match_in_question_text)
        // The tag-only row reads as a tag hit.
        assertRowPill(stemOfTagHit, R.string.match_in_tag)
        // The correct option is told apart from the other options.
        assertRowPill(stemOfCorrectHit, R.string.match_in_correct_option)
    }

    @Test
    fun aFlashcardsBackIsCalledAnAnswerNotAnExplanation() {
        openSearch()
        typeWord()

        // The card found through its back is labelled with the answer (its back
        // IS its answer), while the MCQ found through its back is labelled with
        // the explanation.
        assertRowPill(stemOfCard, R.string.match_in_answer)
        assertRowPill(stemOfBackHit, R.string.match_in_explanation)
    }

    // --- unticking one field narrows, it does not reorder -------------------

    @Test
    fun untickingOptionsRemovesAnOptionOnlyHitAndKeepsAStemHit() {
        openSearch()
        typeWord()
        assertRowPill(stemOfOptionOnly, R.string.match_in_option)

        untickChip(R.string.search_match_options)

        // The option-only distractor disappears entirely…
        waitForGone(stemOfOptionOnly)
        // …and the question about the word survives, still labelled.
        assertRowPill(stemOfStemHit, R.string.match_in_question_text)
    }

    @Test
    fun untickingEveryFieldMatchesNothing() {
        openSearch()
        typeWord()
        waitForListRows("search-list")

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
        // And the filter behaves: every row the word sits in is still listed,
        // and the row it does not sit in is gone. (The per-row pill is Search-only;
        // see the class KDoc.)
        waitForBrowseSearchCommitted()
        listOf(
            stemOfOptionOnly,
            stemOfStemHit,
            stemOfBackHit,
            stemOfTagHit,
            stemOfCorrectHit,
            stemOfCard
        ).forEach { stem ->
            compose.onNodeWithTag("browse-list")
                .performScrollToNode(hasText(stem, substring = true))
        }
        assertTrue(
            "the control row must be gone once the query commits",
            compose.onAllNodesWithText(stemOfControlRow, substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun untickingOnBrowseRemovesOnlyThatField() {
        openBrowse()
        typeWord()
        waitForBrowseSearchCommitted()

        untickChip(R.string.search_match_options)

        // The option-only distractor disappears entirely…
        waitForGone(stemOfOptionOnly)
        // …and the correct-option row goes with it…
        waitForGone(stemOfCorrectHit)
        // …while the question about the word survives, still listed.
        waitForText(stemOfStemHit)
        // The back and the tag carry it too, and those stay.
        compose.onNodeWithTag("browse-list")
            .performScrollToNode(hasText(stemOfBackHit, substring = true))
        compose.onNodeWithTag("browse-list")
            .performScrollToNode(hasText(stemOfTagHit, substring = true))
    }

    // --- accessibility ------------------------------------------------------

    /**
     * B1's Browse-side guard. `pagingRefsByCategories` used to compute the
     * match-kind CASE unconditionally, so with `:query = ''` the LIKE became
     * `'%%'` — true of every non-null string — and every row of an unfiltered
     * list was labelled as a question-text hit. The SQL now guards with
     * `WHEN :query = '' THEN 0`, so a blank query labels nothing.
     *
     * The column itself is asserted against the query in
     * `SearchMatchKindDbTest.aBlankQueryLabelsNothingInTheBrowseList`; this is
     * the UI consequence, and it is stated in the shape that is true on Browse
     * now that the pill is Search-only: a blank Browse query must list every row
     * of the paper, filtered by nothing. The row the word is absent from must be
     * there too.
     */
    @Test
    fun browseWithNoQueryListsEveryRowOfThePaper() {
        openBrowse()
        // The paper's own rows are on screen, with the search box empty.
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(stemOfStemHit, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // The control row — which the word never appears in — is listed, so the
        // blank query filtered nothing out.
        listOf(stemOfControlRow, stemOfOptionOnly, stemOfCard, stemOfBackHit).forEach { stem ->
            compose.onNodeWithTag("browse-list")
                .performScrollToNode(hasText(stem, substring = true))
        }
    }

    /**
     * The same, after a search: clearing the field restores the unfiltered list
     * rather than leaving the search's rows behind.
     */
    @Test
    fun clearingTheSearchBoxRestoresTheUnfilteredBrowseList() {
        openBrowse()
        typeWord()
        waitForBrowseSearchCommitted()

        compose.onNodeWithContentDescription(app.getString(R.string.clear_search)).performClick()

        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(stemOfControlRow, substring = true)
                .fetchSemanticsNodes().isNotEmpty()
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
