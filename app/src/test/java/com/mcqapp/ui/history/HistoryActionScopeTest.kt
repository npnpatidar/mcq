package com.mcqapp.ui.history

import com.mcqapp.domain.Mastery
import com.mcqapp.domain.QuestionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * G02: the two History top-lists only carry titles / question ids, so the
 * actionable route scope is derived from live lookups. These are pure tests —
 * no Robolectric, no Room — of that derivation; the instrumentation test in
 * [com.mcqapp.HistoryActionUiTest] verifies the resulting taps end up at the
 * right destinations.
 */
class HistoryActionScopeTest {

    private fun mastery(
        title: String = "Algebra",
        paper: String = "p1",
        paperTitle: String = "Paper One"
    ) = Mastery.CategoryMastery(
        paperId = paper,
        paperTitle = paperTitle,
        categoryTitle = title,
        correct = 1,
        graded = 4
    )

    private fun stat(id: String = "q1") = QuestionStats.Stat(
        questionId = id,
        text = "A hard question?",
        attempts = 4,
        correct = 0,
        wrong = 3,
        skipped = 1,
        ungraded = 0
    )

    @Test
    fun weakestRowTargetsScopedStudyInItsOwnPaper() {
        val scope = weakestCategoryActionScope(mastery(title = "Algebra", paper = "p1")) { title ->
            if (title == "Algebra") "cat-algebra" else null
        }

        assertEquals("p1", scope?.paperId)
        assertEquals(listOf("cat-algebra"), scope?.categoryIds)
        assertEquals(false, scope?.mistakes)
    }

    @Test
    fun weakestRowIsInactiveWhenTheCategoryNoLongerResolves() {
        // The lifetime aggregate keeps the bucket after a rename/delete; the
        // card must stay a plain row instead of opening an empty scope.
        assertNull(weakestCategoryActionScope(mastery(title = "gone")) { null })
        assertNull(weakestCategoryActionScope(mastery()) { "" })
    }

    @Test
    fun hardestRowRetestsThroughMistakesInTheQuestionsOwnPaperAndCategory() {
        val scope = hardestQuestionActionScope(
            stat("q1"),
            paperIdForQuestion = { if (it == "q1") "p1" else null },
            categoryIdForQuestion = { if (it == "q1") "cat-algebra" else null }
        )

        assertEquals("p1", scope?.paperId)
        assertEquals(listOf("cat-algebra"), scope?.categoryIds)
        assertTrue(scope?.mistakes == true)
    }

    @Test
    fun hardestRowFallsBackToWholePaperMistakesWhenCategoryIsGone() {
        val scope = hardestQuestionActionScope(
            stat("q1"),
            paperIdForQuestion = { "p1" },
            categoryIdForQuestion = { null }
        )

        assertEquals("p1", scope?.paperId)
        assertEquals(emptyList<String>(), scope?.categoryIds)
        assertTrue(scope?.mistakes == true)
    }

    @Test
    fun hardestRowIsInactiveWhenTheQuestionIsGone() {
        assertNull(hardestQuestionActionScope(stat("q1"), paperIdForQuestion = { null }))
        assertNull(hardestQuestionActionScope(stat("q1"), paperIdForQuestion = { "" }))
    }

    @Test
    fun deriveKeysEveryRowSoDistinctPapersWithTheSameTitleStayDistinct() {
        val hard = listOf(stat("q1"))
        val weak = listOf(
            mastery(title = "Algebra", paper = "p1"),
            mastery(title = "Algebra", paper = "p2")
        )
        val (hardScopes, weakScopes) = deriveHistoryActionScopes(
            hardest = hard,
            weakest = weak,
            paperIdForQuestion = { "p1" },
            categoryIdForQuestion = { "cat-1" },
            categoryIdForTitle = { paper, _ -> if (paper == "p1") "cat-1" else "cat-2" }
        )

        assertEquals(
            mapOf("q1" to HistoryActionScope("p1", listOf("cat-1"), mistakes = true)),
            hardScopes
        )
        assertEquals(2, weakScopes.size)
        assertEquals(
            HistoryActionScope("p1", listOf("cat-1")),
            weakScopes[weakestRowKey(weak[0])]
        )
        assertEquals(
            HistoryActionScope("p2", listOf("cat-2")),
            weakScopes[weakestRowKey(weak[1])]
        )
    }

    @Test
    fun deriveSkipsUnresolvableRowsButKeepsTheRest() {
        val weak = listOf(mastery(title = "Live"), mastery(title = "Renamed"))
        val (_, weakScopes) = deriveHistoryActionScopes(
            hardest = emptyList(),
            weakest = weak,
            paperIdForQuestion = { null },
            categoryIdForQuestion = { null },
            categoryIdForTitle = { _, title -> if (title == "Live") "cat-live" else null }
        )

        assertEquals(1, weakScopes.size)
        assertEquals(listOf("cat-live"), weakScopes[weakestRowKey(weak[0])]?.categoryIds)
        assertNull(weakScopes[weakestRowKey(weak[1])])
    }

    @Test
    fun weakestRowKeyIsStableAcrossEqualRows() {
        val a = mastery(title = "Algebra", paper = "p1")
        val b = a.copy()
        assertEquals(weakestRowKey(a), weakestRowKey(b))
        assertTrue(weakestRowKey(a) != weakestRowKey(a.copy(paperId = "p2")))
    }

    @Test
    fun retestCopyDoesNotPromiseASingleQuestionInEitherLocale() {
        val english = File("src/main/res/values/strings_round2_results.xml").readText()
        val hindi = File("src/main/res/values-hi/strings_round2_results_hi.xml").readText()

        assertTrue(
            "EN must describe the Mistakes pool, not one question",
            Regex("""name="r2_res_retest_hardest_question">Retest questions like this<""")
                .containsMatchIn(english)
        )
        assertTrue(
            "HI must describe the Mistakes pool, not one question",
            Regex("""name="r2_res_retest_hardest_question">इसी तरह के प्रश्न दोबारा हल करें<""")
                .containsMatchIn(hindi)
        )
        assertFalse("the old overpromise is back in EN", "Retest this question" in english)
        assertFalse("the old overpromise is back in HI", "इस प्रश्न को दोबारा हल करें" in hindi)
    }

    @Test
    fun unavailableReasonIsPresentInBothLocales() {
        val english = File("src/main/res/values/strings_round2_results.xml").readText()
        val hindi = File("src/main/res/values-hi/strings_round2_results_hi.xml").readText()

        assertTrue(
            "EN has no spoken reason for an unresolvable weakest row",
            Regex("""name="r2_res_weakest_unavailable">Unavailable — category no longer exists<""")
                .containsMatchIn(english)
        )
        assertTrue(
            "HI has no spoken reason for an unresolvable weakest row",
            Regex("""name="r2_res_weakest_unavailable">उपलब्ध नहीं — श्रेणी अब मौजूद नहीं है<""")
                .containsMatchIn(hindi)
        )
    }

    @Test
    fun navigationGuardRejectsRapidSecondTapButAllowsLaterOnes() {
        assertFalse(shouldNavigateFromAction(1_000L, 1_000L - ACTION_NAV_GUARD_MS + 1))
        assertFalse(shouldNavigateFromAction(1_000L, 1_000L))
        assertTrue(shouldNavigateFromAction(1_000L, 1_000L - ACTION_NAV_GUARD_MS))
        assertTrue(shouldNavigateFromAction(1_000L, 0L))
    }
}
