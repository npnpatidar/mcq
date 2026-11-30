package com.mcqapp

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.ui.browse.BrowseScreen
import com.mcqapp.ui.browse.BrowseViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The deep link into Browse that search and bookmarks use (runs on the CI
 * emulator).
 *
 * Browse is a paging window, so on the first composition the list holds no rows
 * at all, and a question far down a paper is not among the rows the window ever
 * loads by itself. The screen has to wait for the list and then let paging jump
 * to a row it has not loaded — otherwise the reader is left at the top of the
 * paper instead of on the question they picked, which is the bug this pins.
 */
@RunWith(AndroidJUnit4::class)
class BrowseDeepLinkUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val repository
        get() = (ApplicationProvider.getApplicationContext() as McqApplication).repository

    @Before
    fun seed() = runBlocking {
        // Ids unique to this class: instrumented classes share the app database.
        repository.ensurePaperAndCategory(BIG_PAPER, "UITest Deep Link", BIG_CAT, "Only Cat")
        for (i in 1..BIG_COUNT) {
            repository.saveQuestion(question("$BIG_PAPER-q$i", BIG_CAT, "Q$i"))
        }
        repository.ensurePaperAndCategory(SMALL_PAPER, "UITest Deep Link Small", SMALL_CAT, "Only Cat")
        for (i in 1..SMALL_COUNT) {
            repository.saveQuestion(question("$SMALL_PAPER-q$i", SMALL_CAT, "S$i"))
        }
        repository.ensurePaperAndCategory(HUGE_PAPER, "UITest Deep Link Huge", HUGE_CAT, "Only Cat")
        for (i in 1..HUGE_COUNT) {
            repository.saveQuestion(question("$HUGE_PAPER-q$i", HUGE_CAT, "H$i"))
        }
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(BIG_PAPER)
        repository.deletePaper(SMALL_PAPER)
        repository.deletePaper(HUGE_PAPER)
    }

    private fun question(id: String, categoryId: String, text: String) = Question(
        id = id,
        categoryId = categoryId,
        elements = listOf(ContentElement.TextElement(text)),
        options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
        correctOptionIds = setOf("a")
    )

    private fun openFocused(paperId: String, questionId: String) {
        compose.setContent {
            BrowseScreen(
                repository = repository,
                paperId = paperId,
                focusQuestionId = questionId,
                navController = rememberNavController()
            )
        }
    }

    /**
     * Waits until the deep-linked row is in the semantics tree.
     *
     * [DEEP_LINK_TIMEOUT_MS] is a ceiling for a jump that never lands, not a
     * performance budget. The beyond-threshold case reloads the window around
     * the target and is the slow one: it overran the old fixed 30 s on three
     * CI runs (37-39 s total) while the other two deep links finish in 7-8 s,
     * so the wait is deliberately generous. When it does expire the failure
     * says what the list was showing — a bare "condition not satisfied"
     * cannot distinguish "still loading" from "landed at the top of the paper".
     */
    private fun waitForRow(row: String) {
        try {
            compose.waitUntil(DEEP_LINK_TIMEOUT_MS) {
                compose.onAllNodesWithText(row, substring = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            // The description must never replace the timeout with its own
            // failure, so a tree mid-teardown degrades to a plain note.
            val state = runCatching { browseListState() }
                .getOrElse { "list state unavailable (${it.message})" }
            throw AssertionError(
                "Timed out after ${DEEP_LINK_TIMEOUT_MS / 1000} s waiting for Browse row " +
                    "\"$row\"; $state",
                e
            )
        }
    }

    /** The list's scroll position and composed rows, for [waitForRow]'s failure. */
    private fun browseListState(): String {
        val list = compose.onAllNodesWithTag(BROWSE_LIST_TAG)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .firstOrNull() ?: return "the browse list is not composed yet"
        val labels = linkedSetOf<String>()
        fun collect(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { text ->
                if (ROW_LABEL.matches(text.text)) labels.add(text.text)
            }
            node.children.forEach(::collect)
        }
        collect(list)
        val firstVisible = list.config
            .getOrNull(SemanticsProperties.VerticalScrollAxisRange)
            ?.value?.invoke()?.toInt()
        return "browse list at item ${firstVisible ?: "unknown"}, " +
            "${labels.size} composed row labels" +
            if (labels.isEmpty()) "" else ": ${labels.joinToString(", ")}"
    }

    /**
     * Row [FAR] is past the two pages the list loads to begin with, so it is
     * not merely below the viewport — it is not in the list at all until paging
     * is asked to jump to it.
     */
    @Test
    fun aDeepLinkLandsOnAQuestionTheFirstPagesDoNotHold() {
        openFocused(BIG_PAPER, "$BIG_PAPER-q$FAR")
        waitForRow("Q$FAR")
        compose.waitForIdle()
        compose.onNodeWithText("Q$FAR", substring = true).assertIsDisplayed()
        // Numbered by its place in the paper, not by its place in the window:
        // that is what placeholders give the list, and it is why the same
        // number is on screen as in the editor's "N of M".
        compose.onNodeWithText("$FAR.").assertIsDisplayed()
    }

    /**
     * The same deep link inside the first page still has to wait: the list does
     * not exist until its first page arrives, so a scroll asked for on the
     * first composition is asked of nothing.
     */
    @Test
    fun aDeepLinkLandsOnAQuestionInsideTheFirstPage() {
        openFocused(SMALL_PAPER, "$SMALL_PAPER-q$NEAR")
        waitForRow("S$NEAR")
        compose.waitForIdle()
        compose.onNodeWithText("S$NEAR", substring = true).assertIsDisplayed()
        compose.onNodeWithText("$NEAR.").assertIsDisplayed()
    }

    /**
     * G10 regression: the controls are now a sticky header. A plain
     * `scrollToItem(index + 1)` parks the focused card's top at the viewport
     * top, underneath the pinned header, hiding its index and stem. The
     * deep-link scroll offsets by the measured header height; pin that the
     * card actually starts below the header, not behind it.
     */
    @Test
    fun aDeepLinkedQuestionStartsBelowThePinnedControls() {
        openFocused(SMALL_PAPER, "$SMALL_PAPER-q$NEAR")
        waitForRow("S$NEAR")
        compose.waitForIdle()

        // Compare first: an occlusion failure from assertIsDisplayed would
        // otherwise mask the exact regression this test is about.
        val headerBottom = compose.onNodeWithTag(CONTROLS_HEADER_TAG)
            .fetchSemanticsNode().boundsInRoot.bottom
        val questionTop = compose.onNodeWithText("$NEAR.")
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "Deep-linked question $NEAR starts at y=$questionTop, above the pinned " +
                "controls header's bottom at y=$headerBottom (its top is hidden under it)",
            questionTop >= headerBottom - BOUNDS_TOLERANCE_PX
        )

        compose.onNodeWithText("S$NEAR", substring = true).assertIsDisplayed()
        compose.onNodeWithText("$NEAR.").assertIsDisplayed()
    }

    /**
     * A jump well past both the initial window and the jump threshold.
     *
     * Pins the jump path end to end: with `jumpThreshold` set, Paging requires
     * the source to support jumps (`jumpingSupported`) and then invalidates and
     * reloads the page around the target instead of appending pages from row 0.
     * This fails loudly if the browse source ever stops supporting jumps, or if
     * the threshold is lost again — either way the row is never reached.
     */
    @Test
    fun aDeepLinkBeyondTheJumpThresholdLandsOnTheRow() {
        openFocused(HUGE_PAPER, "$HUGE_PAPER-q$HUGE_JUMP")
        waitForRow("H$HUGE_JUMP")
        compose.waitForIdle()
        compose.onNodeWithText("H$HUGE_JUMP", substring = true).assertIsDisplayed()
        compose.onNodeWithText("$HUGE_JUMP.").assertIsDisplayed()
    }

    private companion object {
        /**
         * Generous on purpose: the beyond-threshold jump reloads the window and
         * has taken over 37 s on a loaded CI emulator. See [waitForRow].
         */
        const val DEEP_LINK_TIMEOUT_MS = 60_000L

        /** The list's stable tag, used only to describe a timed-out wait. */
        const val BROWSE_LIST_TAG = "browse-list"

        /** The pinned controls header, measured by the deep-link scroll. */
        const val CONTROLS_HEADER_TAG = "browse-controls-header"

        /** Sub-pixel/rounding slack; far smaller than the header's height. */
        const val BOUNDS_TOLERANCE_PX = 2f

        /** A rendered row label: "151", "151.", or a question's "Q151". */
        val ROW_LABEL = Regex("^(?:[A-Z]+)?\\d+\\.?$")

        const val BIG_PAPER = "uitest-deeplink-paper"
        const val BIG_CAT = "uitest-deeplink-c"
        const val BIG_COUNT = 200

        /** Past initialLoadSize (120): must be jumped to, not scrolled past. */
        const val FAR = 151

        const val SMALL_PAPER = "uitest-deeplink-small"
        const val SMALL_CAT = "uitest-deeplink-small-c"
        const val SMALL_COUNT = 30

        /** On the first page, but below the viewport of an un-scrolled list. */
        const val NEAR = 20

        const val HUGE_PAPER = "uitest-deeplink-huge"
        const val HUGE_CAT = "uitest-deeplink-huge-c"
        const val HUGE_COUNT = 400

        /**
         * Six pages in: past initialLoadSize (120) and past the three-page jump
         * threshold (180), so reaching it requires a jump, not an append.
         */
        const val HUGE_JUMP = BrowseViewModel.BROWSE_PAGE * 6
    }
}
