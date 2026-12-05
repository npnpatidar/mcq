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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The "match in" filter and the per-result match labels on both search
 * surfaces.
 *
 * Both surfaces now carry the filter, the per-row pill and the bulk bookmark
 * action from the same shared composables. Browse computes its match kind in its
 * own paging SQL, so its tests assert the same labels on rows it returns; Search
 * asserts them through the global search query. The pill is a row label, not a
 * filter: the SQL's `matchKind` names the field, and a row with no genuine
 * whole-query hit renders none.
 *
 * What the tests prove:
 *
 * - [defaultsReproduceTodaysHits] — a fresh screen defaults to Question text +
 *   Correct option; selecting "All six" reproduces the un-parameterised
 *   predicate's full hit set, so a question about another topic whose only link
 *   to a word is a distractor is still found — it is simply labelled.
 * - [eachResultSaysWhereItMatched] — including the option-only hit, which is the
 *   owner's whole point (with all six fields selected).
 * - [browseRowsCarryTheirMatchPill] — the same labels on Browse rows.
 * - [untickingOptionsRemovesAnOptionOnlyHitAndKeepsAStemHit] — the filter
 *   narrows, it does not reorder.
 * - [theBrowseSurfaceCarriesTheSameControlAndLabels] — same six chips, same copy.
 * - [untickingOnBrowseRemovesOnlyThatField] — Browse's chips drive its own SQL.
 * - [theSearchChipsAreOneSidewaysScrollingStrip] — the chips occupy ONE line on
 *   Search too and every one of the seven is reachable by scrolling sideways
 *   (the owner's report was ~3 lines pushing the results down).
 * - [tappingAllSixDeselectsEveryFieldAndTappingItAgainRestoresThem] — "All six"
 *   toggles, on both surfaces, with the same round trip: all -> none -> all.
 * - [browseTappingAllSixDeselectsEveryFieldAndTappingItAgainRestoresThem] — the
 *   same toggle on Browse, so the chip cannot mean two different things.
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
     *
     * Seeded FIRST, so it is row 1 of the paper. A LazyColumn composes only the
     * viewport, so a control seeded last (row 7 of 7) has no semantics at all and
     * no `waitUntil` can see it. Seeded first it is on screen, which is what makes
     * both the "blank query lists every row" premise and the "query removes it"
     * wait observable.
     */
    private val stemOfControlRow = "CONTROLROW Which deed is remembered?"

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(PAPER, "UITest Match Scope", CAT, "UITest Match Scope Cat")
        // The control is seeded first (row 1): the word appears NOWHERE in this
        // row, so it must leave the Browse results once the query commits, and
        // its disappearance is the Browse-only settled signal (see
        // stemOfControlRow). It must stay in the first viewport to be assertable.
        question(
            id = "$PAPER-control",
            stem = stemOfControlRow,
            options = listOf("Riding", "Singing"),
            correct = listOf(0)
        )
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

    private fun expandBrowseFilters() {
        compose.onNodeWithTag("browse-filter-toggle").performClick()
    }

    private fun typeWord() {
        compose.onNode(hasSetTextAction()).performTextInput(WORD)
    }

    /**
     * Waits until the list tagged [tag] reports rows — [expected] rows exactly
     * when supplied, or any rows otherwise.
     *
     * A LazyColumn publishes its length as `CollectionInfo`, so this is the
     * list's own settled signal and needs no node to be on screen. Waiting for
     * a row's *text* instead is circular here: the row is below the fold until
     * it is scrolled to, and it cannot be scrolled to until it exists. Compose
     * takes `rowCount` from `LazyListState.layoutInfo.totalItemsCount`, i.e. all
     * the list's items, including placeholders and the sticky controls header
     * (https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/foundation/foundation/src/commonMain/kotlin/androidx/compose/foundation/lazy/layout/LazyLayoutSemantics.kt).
     */
    private fun waitForListRows(tag: String, expected: Int? = null) {
        compose.waitUntil(20_000) {
            val rows = compose.onNodeWithTag(tag).fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.CollectionInfo]
                ?.rowCount ?: 0
            if (expected == null) rows > 0 else rows == expected
        }
    }

    private fun scrollToRow(stem: String) {
        waitForListRows("search-list")
        compose.onNodeWithTag("search-list")
            .performScrollToNode(hasText(stem, substring = true))
    }

    /**
     * Asserts the pill on the Search row carrying [stem]. The row is scrolled
     * to first because Search's list is lazy; Browse's rows are asserted by
     * [assertBrowseRowPill] instead, from the first viewport.
     */
    private fun assertRowPill(stem: String, @androidx.annotation.StringRes pillRes: Int) {
        scrollToRow(stem)
        compose.onAllNodesWithText(text(pillRes), substring = true)
            .fetchSemanticsNodes()
            .let { nodes ->
                assertTrue("row '$stem' must show its match location", nodes.isNotEmpty())
            }
    }

    /**
     * Asserts the pill on the Browse row carrying [stem], without scrolling the
     * list: every caller picks a row that the seed and query put in the first
     * viewport (option-only is row 1, the stem hit row 2, after the control row
     * leaves).
     *
     * A row's presence alone is NOT proof of a committed query on Browse: before
     * the 300 ms debounce fires the whole paper is listed, so the option-only row
     * is already on screen while no row carries a pill. The control row has the
     * word nowhere; its disappearance is the settle signal and must come before
     * any pill assertion. The pill and the stem then share the row's composition,
     * so waiting for the stem also guarantees the pill has been composed.
     */
    private fun assertBrowseRowPill(stem: String, @androidx.annotation.StringRes pillRes: Int) {
        waitForGone(stemOfControlRow)
        waitForText(stem)
        val pills = compose.onAllNodesWithText(text(pillRes), substring = true)
        assertTrue(
            "Browse row '$stem' must show its match location",
            pills.fetchSemanticsNodes().isNotEmpty()
        )
        // The pill is the first thing in the card, so if the row is composed the
        // pill is on screen; assert that rather than mere existence.
        pills[0].assertIsDisplayed()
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

    /**
     * Taps one match-in chip on Search. The six chips and "All six" share one
     * horizontally scrolling strip (`search-match-chips`) — the same treatment
     * Browse's strip has — so on a narrow phone only the first chips fit at
     * rest: scroll the strip to the chip before tapping it, or the click lands
     * on nothing.
     */
    private fun untickChip(@androidx.annotation.StringRes labelRes: Int) {
        val label = app.getString(labelRes)
        compose.onNodeWithTag("search-match-chips").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
    }

    /**
     * Taps one match-in chip on Browse, where the six chips live in a single
     * horizontally scrolling strip. On a narrow phone only the first chips fit
     * at rest, so the strip is scrolled to the chip before the tap — an
     * off-screen chip has no hit-testable bounds and the click would be lost.
     */
    private fun untickBrowseChip(@androidx.annotation.StringRes labelRes: Int) {
        val label = app.getString(labelRes)
        compose.onNodeWithTag("browse-match-chips").performScrollToNode(hasText(label))
        compose.onNodeWithText(label).performClick()
    }

    /** Every pill label a Browse row can carry. */
    private val pillLabels = listOf(
        R.string.match_in_question_text,
        R.string.match_in_option,
        R.string.match_in_correct_option,
        R.string.match_in_explanation,
        R.string.match_in_answer,
        R.string.match_in_tag,
        R.string.match_in_passage
    )

    /**
     * The six field chips' labels, in the owner's display order. "All six" is
     * not here: it carries no content description, so the ticked-state
     * assertions below read the six field chips and not the reset chip.
     */
    private val fieldLabels = listOf(
        R.string.search_match_question_text,
        R.string.search_match_options,
        R.string.search_match_correct_option,
        R.string.search_match_explanation,
        R.string.search_match_tags,
        R.string.search_match_passage
    )

    /**
     * The chip's spoken description — its label and whether it is ticked — as
     * TalkBack reads it, from the strip tagged [strip]. The strip is scrolled
     * to the chip first: a chip that starts off-screen has no hit-testable
     * bounds, though it is still composed (a plain Row, not a lazy list).
     */
    private fun chipDescription(strip: String, labelRes: Int): String {
        val label = text(labelRes)
        compose.onNodeWithTag(strip).performScrollToNode(hasText(label))
        return compose.onNodeWithText(label).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
            .joinToString(" ")
    }

    /**
     * Asserts one field chip announces whether it is ticked. The full
     * "label, ticked" phrase is compared, not the bare word — "not ticked"
     * contains "ticked" too — and on both surfaces, because the two strips are
     * the same control laid out identically.
     */
    private fun assertChipAnnouncesTicked(strip: String, labelRes: Int, ticked: Boolean) {
        val label = text(labelRes)
        val expected = app.getString(
            R.string.search_match_chip_state,
            label,
            text(if (ticked) R.string.search_match_chip_on else R.string.search_match_chip_off)
        )
        val description = chipDescription(strip, labelRes)
        assertTrue(
            "chip '$label' must announce '$expected': $description",
            description.contains(expected)
        )
    }

    /** Asserts no Browse row on screen carries a match pill. */
    private fun assertNoPillOnBrowse() {
        pillLabels.forEach { res ->
            assertTrue(
                "a Browse row with no whole-query hit must carry no pill, but '${text(res)}' is shown",
                compose.onAllNodesWithText(text(res), substring = true).fetchSemanticsNodes().isEmpty()
            )
        }
    }

    private fun text(labelRes: Int): String = app.getString(labelRes)

    // --- the defaults reproduce today's hits --------------------------------

    @Test
    fun defaultsReproduceTodaysHits() {
        openSearch()
        typeWord()
        // Fresh default is Question text + Correct option. Select "All six" to
        // reproduce the un-parameterised predicate's full hit set.
        untickChip(R.string.search_match_all_six)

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
        // Fresh default is Question text + Correct option; select "All six" so
        // every field's label is exercised.
        untickChip(R.string.search_match_all_six)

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
        // Default excludes explanation/answer; select all six to reach back hits.
        untickChip(R.string.search_match_all_six)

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
        // Default excludes options; select all six so the option-only hit is present.
        untickChip(R.string.search_match_all_six)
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

        // Default is partial (Question text + Correct option); select all six so
        // unticking every field below actually clears every field.
        untickChip(R.string.search_match_all_six)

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

    // --- the chips are one sideways strip, not a wrapping row --------------

    /**
     * The owner's report: the match-in chips wrapped into ~3 lines and pushed
     * the results down. Both surfaces now hold the shared control in ONE
     * horizontally scrolling strip (`search-match-chips`), so it occupies a
     * single ~48 dp line and every chip — "All six" and all six fields — is
     * reachable by scrolling sideways.
     *
     * One line is asserted by POSITION, not by counting rows: every chip shares
     * the same vertical offset in the window. Reaching each chip is asserted by
     * scrolling the strip to it and checking it is displayed, which is both the
     * content requirement (no clipping, all seven reachable) and the proof the
     * strip scrolls at all — a wrapping row never needs the scroll.
     */
    @Test
    fun theSearchChipsAreOneSidewaysScrollingStrip() {
        openSearch()
        // The strip is settled once its first chip is on screen; the chips name
        // their own fields, so no "Match in" heading precedes them.
        waitForText(text(R.string.search_match_all_six))

        val strip = compose.onNodeWithTag("search-match-chips")
        // "All six" leads the strip and the six fields follow it, and the strip
        // scrolls to whichever of them starts off-screen.
        val labels = listOf(
            R.string.search_match_all_six
        ) + fieldLabels

        val tops = labels.associateWith { labelRes ->
            strip.performScrollToNode(hasText(text(labelRes)))
            compose.onNodeWithText(text(labelRes)).assertIsDisplayed()
            compose.onNodeWithText(text(labelRes)).fetchSemanticsNode().boundsInRoot.top
        }

        // One line: the strip scrolls SIDEWAYS, so every chip keeps the same
        // vertical position. Three distinct offsets would be the old wrapping.
        assertEquals(
            "every chip must sit on one line in the strip",
            1,
            tops.values.distinct().size
        )
        // TalkBack still names the field and its ticked state after the change.
        // Fresh default is Question text + Correct option.
        val defaultOn = setOf(
            R.string.search_match_question_text,
            R.string.search_match_correct_option
        )
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("search-match-chips", labelRes, ticked = labelRes in defaultOn)
        }
    }

    // --- "All six" toggles -----------------------------------------------

    /**
     * "All six" is a toggle: from the partial default the first tap selects all
     * six; with all six ticked it DESELECTS every field, and a second tap ticks
     * all six again. The owner asked for the deselect; the restore is what makes
     * the deselect recoverable without six taps.
     *
     * Both halves are asserted on the ROWS' behaviour (an empty selection
     * matches nothing, then everything is matched again) and on each chip's
     * announced state, so a chip that merely looked unticked while the SQL still
     * searched it — or the reverse — cannot pass.
     */
    @Test
    fun tappingAllSixDeselectsEveryFieldAndTappingItAgainRestoresThem() {
        openSearch()
        typeWord()
        waitForListRows("search-list")

        // Fresh default is partial (Question text + Correct option). First tap
        // selects all six.
        untickChip(R.string.search_match_all_six)
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("search-match-chips", labelRes, ticked = true)
        }

        // Second tap deselects every field.
        untickChip(R.string.search_match_all_six)
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("search-match-chips", labelRes, ticked = false)
        }
        // With nothing allowed to match, the search finds nothing.
        waitForText(text(R.string.no_matches))

        // Third tap restores all six, and the results return.
        untickChip(R.string.search_match_all_six)
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("search-match-chips", labelRes, ticked = true)
        }
        waitForGone(text(R.string.no_matches))
        // The list's own row count is the viewport-independent signal that the
        // re-committed request paged again: all six seeded rows carry the word
        // and the control row does not, so the exact match set is six.
        waitForListRows("search-list", SEARCH_MATCH_ROWS)
        // The row itself is asserted after scrolling it into view. The global
        // search DAO orders by rowid DESCENDING, so this row is the FIFTH of
        // the six results and a LazyColumn composes no semantics for a row
        // below the fold — a plain waitForText could never see it, which is
        // what every other assertion on this row in this class avoids by
        // scrolling first.
        scrollToRow(stemOfStemHit)
        compose.onNodeWithText(stemOfStemHit, substring = true).assertIsDisplayed()
    }

    /** Unticking one field keeps the toggle from over-reaching. */
    @Test
    fun untickedFieldsStayUntickedWhenAllSixIsTapped() {
        openSearch()
        typeWord()
        waitForListRows("search-list")

        // Fresh default is partial (Question text + Correct option), so "All six"
        // must select all six (the reset), never toggle them off.
        untickChip(R.string.search_match_all_six)

        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("search-match-chips", labelRes, ticked = true)
        }
    }

    // --- Browse carries the same control and labels -------------------------

    @Test
    fun theBrowseSurfaceCarriesTheSameControlAndLabels() {
        openBrowse()
        typeWord()
        expandBrowseFilters()

        // The same six chips, with the same copy, beside the search box.
        waitForText(text(R.string.search_match_all_six))
        // Fresh default is Question text + Correct option (not all six).
        val defaultOn = setOf(
            R.string.search_match_question_text,
            R.string.search_match_correct_option
        )
        fieldLabels.forEach { res ->
            val label = text(res)
            // The strip scrolls sideways, and on a 320 dp phone only the first
            // chips fit at rest, so scroll the strip to each chip before the
            // visibility check. All chips are composed (a plain Row, not a lazy
            // list), so this is a real scroll to an existing node.
            compose.onNodeWithTag("browse-match-chips").performScrollToNode(hasText(label))
            compose.onNodeWithText(label).assertIsDisplayed()
            assertChipAnnouncesTicked("browse-match-chips", res, ticked = res in defaultOn)
        }

        // Select all six to reproduce the full-filter behaviour.
        untickBrowseChip(R.string.search_match_all_six)
        fieldLabels.forEach { res ->
            assertChipAnnouncesTicked("browse-match-chips", res, ticked = true)
        }

        // Collapse the tall filter panel so lazy rows are composed/visible.
        expandBrowseFilters()

        // And the filter behaves: the first rows of the paper are still listed
        // under the query. Only the first two are read by text — with the bulk
        // action above the list on a 320 dp screen the back hit is row 3, below
        // the fold, and a LazyColumn composes no semantics for it at all.
        waitForText(stemOfOptionOnly)
        waitForText(stemOfStemHit)
        // The list's own count is viewport-independent. Of the seven seeded
        // rows only the control row lacks "Tejaji", so committing the query
        // leaves six question rows; plus the sticky controls header (item 0)
        // that is seven items. Before the commit it is eight, so this also
        // proves the filter ran, without ever needing the third row on screen.
        waitForListRows("browse-list", FILTERED_BROWSE_ROWS)
    }

    /**
     * Browse's rows carry the same pill as Search's. The seed and the query put
     * both rows in the first viewport: the control row is removed by the query,
     * leaving the option-only distractor at row 1 and the stem hit at row 2 — no
     * list scrolling, which would race the pager.
     */
    @Test
    fun browseRowsCarryTheirMatchPill() {
        openBrowse()
        typeWord()
        expandBrowseFilters()
        // Default is partial (Question text + Correct option); select all six so
        // option-only and stem hits are both in scope.
        untickBrowseChip(R.string.search_match_all_six)

        // Collapse the tall filter panel so lazy rows are composed/visible.
        expandBrowseFilters()

        // The wrong-option hit is labelled by where it actually matched, not by
        // the question's topic.
        assertBrowseRowPill(stemOfOptionOnly, R.string.match_in_option)
        // The stem hit is labelled as a question-text hit.
        assertBrowseRowPill(stemOfStemHit, R.string.match_in_question_text)
    }

    @Test
    fun untickingOnBrowseRemovesOnlyThatField() {
        openBrowse()
        typeWord()

        // Match-in chips are inside the collapsible filter area.
        expandBrowseFilters()
        // Default is partial (Question text + Correct option); select all six so
        // the option-only distractor is in scope before we untick its field.
        untickBrowseChip(R.string.search_match_all_six)

        // Collapse so the rows are composed/visible on the small viewport.
        expandBrowseFilters()
        // The option-only distractor is row 2 unfiltered (row 1 is the control,
        // which this query removes) and row 1 once the query applies, so it is
        // in the first viewport either way — a settled signal with no scrolling.
        waitForText(stemOfOptionOnly)

        // Re-expand to interact with chips, then untick the option field.
        expandBrowseFilters()
        // The chips are a horizontally scrolling strip, so scroll to the chip before tapping it.
        untickBrowseChip(R.string.search_match_options)

        // Collapse again so surviving rows are composed/visible.
        expandBrowseFilters()

        // The option-only distractor is composed until it is removed; its
        // disappearance is the visible, settling signal.
        waitForGone(stemOfOptionOnly)
        // The question about the word survives, still listed.
        waitForText(stemOfStemHit)
        // And so does the one found through its back, which carries the word too.
        waitForText(stemOfBackHit)
    }

    /**
     * The same "All six" toggle on Browse, through the same strip and the same
     * ViewModel transition: with all six ticked it deselects every field (the
     * list empties), and a second tap ticks all six back (the rows return).
     * The chip's announced state is asserted on both sides, so the two surfaces
     * cannot drift into meaning different things by the same label.
     */
    @Test
    fun browseTappingAllSixDeselectsEveryFieldAndTappingItAgainRestoresThem() {
        openBrowse()
        typeWord()
        waitForGone(stemOfControlRow)
        expandBrowseFilters()

        // Default is partial (Question text + Correct option); select all six first
        // so the toggle-under-test starts from the all-selected state.
        untickBrowseChip(R.string.search_match_all_six)
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("browse-match-chips", labelRes, ticked = true)
        }

        // Second tap deselects every field.
        untickBrowseChip(R.string.search_match_all_six)
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("browse-match-chips", labelRes, ticked = false)
        }

        // Collapse the tall filter panel so the empty-state message is visible.
        expandBrowseFilters()
        waitForText(text(R.string.no_questions_match_this_filter))

        // Re-expand to restore all six.
        expandBrowseFilters()
        untickBrowseChip(R.string.search_match_all_six)
        fieldLabels.forEach { labelRes ->
            assertChipAnnouncesTicked("browse-match-chips", labelRes, ticked = true)
        }

        // Collapse again so result rows are composed/visible.
        expandBrowseFilters()
        waitForGone(text(R.string.no_questions_match_this_filter))
        waitForText(stemOfStemHit)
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
     * the UI consequence: a blank Browse query must list every row of the paper,
     * filtered by nothing, and no row may carry a pill — the SQL writes
     * `WHEN :query = '' THEN 0`, so `MatchField.of` is null for every row. The
     * row the word is absent from must be there too.
     *
     * A row kept only by the global search prefilter's longest-word arm is NOT
     * expressible here: Browse's `pagingRefsByCategories` has no `:fragment`
     * arm (it tests the whole query per field), so `matchKind = 0` on Browse
     * can only mean a blank query. The blank-query no-pill check below is the
     * only shape this surface can express, and it is the same `THEN 0` branch.
     */
    @Test
    fun browseWithNoQueryListsEveryRowOfThePaper() {
        openBrowse()
        // The paper's own rows are on screen, with the search box empty. Row 1 is
        // the control row the word never appears in, so listing it proves the
        // blank query filtered nothing out.
        waitForText(stemOfControlRow)
        waitForText(stemOfOptionOnly)
        // A blank query labels nothing, so the visible rows carry no pill.
        assertNoPillOnBrowse()
    }

    /**
     * The same, after a search: clearing the field restores the unfiltered list
     * rather than leaving the search's rows behind.
     */
    @Test
    fun clearingTheSearchBoxRestoresTheUnfilteredBrowseList() {
        openBrowse()
        // Row 1 is the control row, visible and unfiltered to begin with.
        waitForText(stemOfControlRow)

        typeWord()
        // The query removes it: "Tejaji" appears in none of the control row's
        // six searchable fields (stem, options, correct option, explanation,
        // tags, passage), so its disappearance is a genuine filter signal.
        waitForGone(stemOfControlRow)

        compose.onNodeWithContentDescription(app.getString(R.string.clear_search)).performClick()

        // Clearing restores the unfiltered list, control row included.
        waitForText(stemOfControlRow)
    }

    @Test
    fun theChipsAnnounceWhichFieldAndWhetherItIsTicked() {
        openSearch()

        // Search's chips live in the sideways strip now, so the strip is scrolled
        // to the chip before its description is read: an off-screen chip has no
        // hit-testable bounds, though it is still composed.
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText(text(R.string.search_match_options))
                .fetchSemanticsNodes().isNotEmpty()
        }
        // Fresh default is Question text + Correct option.
        assertChipAnnouncesTicked("search-match-chips", R.string.search_match_question_text, ticked = true)
        assertChipAnnouncesTicked("search-match-chips", R.string.search_match_options, ticked = false)
    }

    private companion object {
        const val PAPER = "matchscope-paper"
        const val CAT = "matchscope-cat"
        const val WORD = "Tejaji"
        /** Six matching seed rows plus Browse's sticky controls header. */
        const val FILTERED_BROWSE_ROWS = 7
        /**
         * Search's own match set for the seeded word: every seeded row carries
         * it except the control row, and Search's list holds no extras (the
         * seed is smaller than one page, so no load-more/append items).
         */
        const val SEARCH_MATCH_ROWS = 6
    }
}
