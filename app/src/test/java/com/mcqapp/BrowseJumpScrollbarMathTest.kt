package com.mcqapp

import com.mcqapp.ui.browse.BROWSE_GO_TO_INPUT_MAX_LENGTH
import com.mcqapp.ui.browse.browseGoToQuestionNumber
import com.mcqapp.ui.browse.browseQuestionForFraction
import com.mcqapp.ui.browse.browseScrollMaxOffset
import com.mcqapp.ui.browse.browseThumbFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The million-question scale proof for Browse's jump dialog and scrollbar.
 *
 * An instrumented paper cannot hold a million rows, so the mapping that has
 * to stay exact at that size — fraction to question, question to fraction,
 * both ends clamped, the sticky-header offset applied the same way in both
 * directions — is pinned here on the pure functions the UI calls.
 *
 * The one invariant both directions share:
 *
 *     lastFirstVisible = totalLazy - visible + 1   (the pinned header is one
 *                                                   of the visible items)
 *     denominator      = totalLazy - visible       (its offset from question 1)
 *     fraction(q)      = (q - 1) / denominator
 *     question(f)      = round(f * denominator) + 1
 *
 * so fraction 1.0 is the bottom-most *first-visible* question, not the paper's
 * last row. A jump there aligns the final screenful, and the last question is
 * on screen. Questions beyond it all clamp to fraction 1.0 and map back to
 * that same row — the documented far end.
 *
 * The last test pins the wiring the math cannot show: the hoisted paging
 * collection, one header-offset jump path, thumb geometry from layoutInfo
 * alone, and a distinct tag for each new control.
 */
class BrowseJumpScrollbarMathTest {

    // 1,000,000 questions + the sticky controls header at lazy index 0.
    private val totalLazy = 1_000_001
    private val questionCount = 1_000_000

    // Header plus five questions in the viewport.
    private val visibleWithHeader = 6

    // Several viewport sizes, from one question visible to a tall tablet.
    private val visibleCounts = listOf(2, 3, 6, 10, 25)

    private fun lastFirstVisible(totalLazyItems: Int, visibleItemCount: Int): Long =
        (totalLazyItems.toLong() - visibleItemCount.toLong() + 1L)
            .coerceAtLeast(1L)

    private fun lastReachable(
        totalLazyItems: Int = totalLazy,
        visibleItemCount: Int = visibleWithHeader
    ): Long = lastFirstVisible(totalLazyItems, visibleItemCount)

    @Test
    fun goToInputParsesAsLongAndValidatesAgainstTheLiveCount() {
        assertEquals(1, browseGoToQuestionNumber("1", questionCount))
        assertEquals(42, browseGoToQuestionNumber(" 42 ", questionCount))
        assertEquals(1_000_000, browseGoToQuestionNumber("1000000", questionCount))
        assertNull(browseGoToQuestionNumber("", questionCount))
        assertNull(browseGoToQuestionNumber("   ", questionCount))
        assertNull(browseGoToQuestionNumber("0", questionCount))
        assertNull(browseGoToQuestionNumber("-3", questionCount))
        assertNull(browseGoToQuestionNumber("1000001", questionCount))
        assertNull(browseGoToQuestionNumber("12x", questionCount))
        // Ten digits overflow an Int; on the Long path this is a clean
        // out-of-range, not a crash.
        assertNull(browseGoToQuestionNumber("9999999999", questionCount))
        assertNull(browseGoToQuestionNumber("99999999999999999999", questionCount))
        assertNull(browseGoToQuestionNumber("5", 0))
        // The cap leaves room for a seven-digit question number.
        assertTrue(BROWSE_GO_TO_INPUT_MAX_LENGTH >= 7)
    }

    @Test
    fun theDenominatorIsTheLastReachableRowsOffsetFromQuestionOne() {
        for (visible in visibleCounts) {
            val last = lastReachable(visibleItemCount = visible)
            assertEquals(
                "visible=$visible: the travel must be the last reachable row's offset",
                last - 1L,
                browseScrollMaxOffset(totalLazy, visible)
            )
        }
    }

    @Test
    fun thumbFractionIsZeroAtTheTopAndOneAtTheLastReachableRow() {
        // Question 1 is lazy index 1: the header's slot is the offset's zero.
        assertEquals(0.0, browseThumbFraction(1, totalLazy, visibleWithHeader), 0.0)
        assertEquals(0.0, browseThumbFraction(0, totalLazy, visibleWithHeader), 0.0)
        // The bottom-most reachable first-visible question at five visible
        // questions is 999996 (lazy index 999996): offset 999995 of 999995.
        assertEquals(1.0, browseThumbFraction(999_996, totalLazy, visibleWithHeader), 0.0)
        // A row below that cannot be first-visible; the thumb is already at
        // the bottom, so it clamps rather than overshooting.
        assertEquals(1.0, browseThumbFraction(1_000_000, totalLazy, visibleWithHeader), 0.0)
    }

    @Test
    fun everyVisibleCountReachesTheVisualBottom() {
        for (visible in visibleCounts) {
            val last = lastReachable(visibleItemCount = visible)
            val bottom = browseThumbFraction(last.toInt(), totalLazy, visible)
            assertEquals("visible=$visible must reach the bottom", 1.0, bottom, 0.0)
            assertTrue("visible=$visible bottom fraction must be >= 0.999", bottom >= 0.999)
        }
    }

    @Test
    fun fractionToQuestionClampsAtBothEndsAtScale() {
        assertEquals(1, browseQuestionForFraction(0.0, totalLazy, visibleWithHeader))
        assertEquals(1, browseQuestionForFraction(-0.5, totalLazy, visibleWithHeader))
        assertEquals(
            999_996,
            browseQuestionForFraction(1.0, totalLazy, visibleWithHeader)
        )
        assertEquals(
            999_996,
            browseQuestionForFraction(2.0, totalLazy, visibleWithHeader)
        )
        // Halfway: round(0.5 * 999995) + 1 = 499998 + 1, computed in Double
        // and rounded as a Long, exact at this size.
        assertEquals(
            499_999,
            browseQuestionForFraction(0.5, totalLazy, visibleWithHeader)
        )
        // One visible question (plus the header): the last first-visible row
        // really is the paper's last question.
        assertEquals(1_000_000, browseQuestionForFraction(1.0, totalLazy, 2))
    }

    @Test
    fun fractionAndQuestionAreMutualInversesForEveryReachableRow() {
        // The whole reachable range, not a sample: at a million rows a Float
        // or an Int product would start skipping or repeating here.
        for (visible in visibleCounts) {
            val last = lastReachable(visibleItemCount = visible)
            for (question in 1L..last) {
                val fraction = browseThumbFraction(question.toInt(), totalLazy, visible)
                assertEquals(
                    question,
                    browseQuestionForFraction(fraction, totalLazy, visible).toLong()
                )
            }
        }
    }

    @Test
    fun everyRowBelowTheLastReachableOneShowsTheFinalScreenful() {
        val last = lastReachable()
        for (question in last + 1..questionCount.toLong()) {
            assertEquals(1.0, browseThumbFraction(question.toInt(), totalLazy, visibleWithHeader), 0.0)
            assertEquals(
                "question $question must land on the last reachable first-visible row",
                last,
                browseQuestionForFraction(
                    browseThumbFraction(question.toInt(), totalLazy, visibleWithHeader),
                    totalLazy,
                    visibleWithHeader
                ).toLong()
            )
        }
        // Question 1 and fraction 0 agree in the other direction too.
        assertEquals(1, browseQuestionForFraction(0.0, totalLazy, visibleWithHeader))
    }

    @Test
    fun aListThatFitsTheViewportNeverDividesByZeroOrNegative() {
        // total <= visible: the denominator coerces to 1 and the fraction
        // clamps instead of going negative (the UI hides the thumb here).
        assertEquals(1L, browseScrollMaxOffset(totalLazyItems = 4, visibleItemCount = 6))
        assertEquals(0.0, browseThumbFraction(1, totalLazyItems = 4, visibleItemCount = 6), 0.0)
        assertEquals(1, browseQuestionForFraction(0.0, totalLazyItems = 1, visibleItemCount = 0))
        assertEquals(1, browseQuestionForFraction(1.0, totalLazyItems = 0, visibleItemCount = 0))
    }

    @Test
    fun theUiTestsMiddleDragLandsWhereItsRangeExpects() {
        // Mirrors BrowseJumpScrollbarUiTest: a 201-item list (header + 200
        // questions). The UI test does not control the viewport, so check
        // plausible visible counts (header + 1..24 rows) instead of assuming 6.
        val total = 201
        for (visible in 2..25) {
            // Halfway, after touch slop eats a few pixels, is still near middle.
            for (fraction in listOf(0.48, 0.5)) {
                val question = browseQuestionForFraction(fraction, total, visible)
                assertTrue(
                    "visible=$visible fraction=$fraction mapped to $question, outside the UI test's window",
                    question in 85..115
                )
            }
        }
    }

    @Test
    fun everyNewStringExistsInBothLocalesWithTheSameFormatSpecifiers() {
        fun entries(path: String): Map<String, String> {
            // DOT_MATCHES_ALL: these files hold multi-line prose strings, and a
            // single-line regex would silently skip them.
            val xml = File(path).readText()
            return Regex(
                """<string name="([a-z0-9_]+)"[^>]*>(.*?)</string>""",
                RegexOption.DOT_MATCHES_ALL
            ).findAll(xml).associate { it.groupValues[1] to it.groupValues[2] }
        }
        val en = entries("src/main/res/values/strings_library_scale.xml")
        val hi = entries("src/main/res/values-hi/strings_library_scale_hi.xml")
        val specifiers = Regex("""%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z]""")
        val added = setOf(
            "browse_go_to_question",
            "browse_go_to_question_title",
            "browse_go_to_question_action",
            "browse_go_to_question_number",
            "browse_go_to_question_range",
            "browse_go_to_question_invalid",
            "browse_scrollbar_bubble"
        )
        for (name in added) {
            assertTrue("$name missing in values", name in en)
            assertTrue("$name missing in values-hi", name in hi)
            assertEquals(
                "format specifiers differ for $name",
                specifiers.findAll(en.getValue(name)).map { it.value }.toSet(),
                specifiers.findAll(hi.getValue(name)).map { it.value }.toSet()
            )
        }
        // The one-argument count placeholders keep their position rather than
        // turning into an implicit %d, which a locale could reorder away.
        for (name in setOf(
            "browse_go_to_question_range",
            "browse_go_to_question_invalid",
            "browse_scrollbar_bubble"
        )) {
            assertTrue(
                "$name must use the positional %1\$d",
                en.getValue(name).contains("%1\$d")
            )
        }
    }

    @Test
    fun everyNewControlIsWiredWithItsTagAndTheJumpUsesTheHeaderOffset() {
        val screen = File("src/main/java/com/mcqapp/ui/browse/BrowseScreen.kt").readText()
        val scrollbar = File("src/main/java/com/mcqapp/ui/browse/BrowseJumpScrollbar.kt").readText()

        // One collection per composition: hoisted above the Scaffold so the
        // top bar can hide the action when the results are empty, and never
        // collected a second time inside the list.
        assertEquals(
            "the paging flow must be collected exactly once",
            1,
            Regex("collectAsLazyPagingItems\\(\\)").findAll(screen).count()
        )
        assertTrue("the go-to entry needs its tag", screen.contains("testTag(\"browse-go-to-question\")"))
        assertTrue(
            "the go-to entry must hide while the results are empty (guard must wrap the tagged action)",
            Regex(
                """if \(items\.itemCount > 0\)\s*\{\s*IconButton\([\s\S]*?testTag\("browse-go-to-question"\)"""
            ).containsMatchIn(screen)
        )
        // A jump requested before rotation must survive (saveable).
        assertTrue(
            "pending jump must survive rotation",
            screen.contains("rememberSaveable { mutableStateOf<Int?>(null) }")
        )
        assertTrue("the dialog must be wired", screen.contains("BrowseGoToQuestionDialog("))
        assertTrue("the scrollbar overlays the browse list", screen.contains("BrowseListScrollbar("))
        assertTrue("the thumb needs its tag", scrollbar.contains("testTag(\"browse-scrollbar-thumb\")"))
        assertTrue("the bubble needs its tag", scrollbar.contains("testTag(\"browse-scrollbar-bubble\")"))
        // The bubble repeats the thumb's number on every drag event, so it is
        // cleared out of the merged tree instead of being announced twice.
        assertTrue(
            "the bubble must stay out of TalkBack's merged tree",
            scrollbar.contains("clearAndSetSemantics { }")
        )
        // The thumb is a 14 dp overlay pill: the list keeps its normal 16 dp end
        // padding and the same 14 dp is the visible/hit width (no reserved strip).
        assertTrue(scrollbar.contains("internal const val BROWSE_SCROLLBAR_THUMB_WIDTH_DP = 14"))
        assertTrue(scrollbar.contains(".width(BROWSE_SCROLLBAR_THUMB_WIDTH_DP.dp)"))
        assertFalse(
            "the old 48dp hit-width constant must not come back",
            scrollbar.contains("BROWSE_SCROLLBAR_HIT_WIDTH_DP")
        )
        assertFalse(
            "the old separate visible-width constant must not come back",
            scrollbar.contains("BROWSE_SCROLLBAR_VISIBLE_WIDTH_DP")
        )
        assertTrue(
            "the list must keep normal 16 dp end padding (no extra reserved strip)",
            screen.contains("end = 16.dp,")
        )
        assertFalse(
            "the list end padding must not use the old scrollbar-width constant",
            screen.contains("BROWSE_SCROLLBAR_HIT_WIDTH_DP")
        )
        // RTL-safe placement: the end edge, no hard-coded left/right.
        assertTrue(scrollbar.contains("Alignment.TopEnd"))
        assertFalse(scrollbar.contains("Alignment.TopRight"))
        // Position comes from layoutInfo inside derivedStateOf only: no
        // paging-item reads, which would also break the O(visible) budget.
        assertTrue(scrollbar.contains("derivedStateOf"))
        assertTrue(scrollbar.contains("listState.layoutInfo"))
        assertFalse(scrollbar.contains("peek("))
        // The drag gesture must not restart mid-drag when counts/size change.
        assertTrue(
            "drag gesture must key only on stable listState (no restart mid-drag)",
            scrollbar.contains(".pointerInput(listState) {")
        )
        assertTrue(
            "drag must read changing geometry through rememberUpdatedState",
            scrollbar.contains("rememberUpdatedState(trackHeightPx)") &&
                scrollbar.contains("rememberUpdatedState(thumbHeightPx)") &&
                scrollbar.contains("latestTrackHeightPx") &&
                scrollbar.contains("latestThumbHeightPx")
        )
    }
}
