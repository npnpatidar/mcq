package com.mcqapp

import com.mcqapp.domain.TestType
import com.mcqapp.domain.stats.CardReference
import com.mcqapp.domain.stats.GroupRetention
import com.mcqapp.ui.stats.sections.StatsActionScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure-JVM coverage for the scope a Statistics finding hands to Study/Test.
 * The route builders percent-encode through Android's Uri, so this test pins
 * the *arguments* rather than the final URL; wrong axes are caught here
 * without a database or an emulator.
 */
class StatsActionScopeTest {

    private fun bar(label: String, drill: CardReference? = null) = GroupRetention(
        label = label,
        reviews = 12,
        passes = 3,
        drill = drill
    )

    @Test
    fun aCardScopeIsItsPaperAndNeverTheQuestionId() {
        val scope = StatsActionScope.fromCard(CardReference("paper-7", "question-9"))

        assertEquals("paper-7", scope.paperId)
        assertEquals("the routes have no question argument", emptyList<String>(), scope.categoryIds)
        assertEquals("", scope.tag)
        assertEquals("", scope.testType)
        assertEquals("", scope.testVariant)
    }

    @Test
    fun aTagBarScopeUsesTheFoldedTagOnBothStudyAndTest() {
        val scope = StatsActionScope.fromTag(bar("Physics|Heat", CardReference("p1", "q1")), "p1")

        assertEquals("p1", scope.paperId)
        assertEquals("Physics|Heat", scope.tag)
        assertEquals(TestType.TAG.name, scope.testType)
        assertEquals("Physics|Heat", scope.testVariant)
        assertTrue("a tag must not leak into the category filter", scope.categoryIds.isEmpty())
    }

    @Test
    fun aCategoryBarScopeCarriesTheResolvedIdNotTheDisplayTitle() {
        val scope = StatsActionScope.fromCategory("p2", "cat-42")

        assertEquals("p2", scope.paperId)
        assertEquals(listOf("cat-42"), scope.categoryIds)
        assertEquals("", scope.tag)
        assertEquals("", scope.testType)
    }

    @Test
    fun tagAndCategoryScopesAreNotInterchangeable() {
        val tag = StatsActionScope.fromTag(bar("cat-42"), "p1")
        val category = StatsActionScope.fromCategory("p1", "cat-42")

        assertEquals(listOf("cat-42"), category.categoryIds)
        assertTrue(tag.categoryIds.isEmpty())
        assertEquals("cat-42", tag.tag)
        assertEquals("", category.tag)
    }

    @Test
    fun theCardButtonsSayTheyCoverThePaperInBothLocales() {
        val english = File("src/main/res/values/strings_stats_actions.xml").readText()
        val hindi = File("src/main/res/values-hi/strings_stats_actions_hi.xml").readText()
        fun value(xml: String, name: String): String =
            Regex("""<string name="$name">(.*?)</string>""")
                .find(xml)?.groupValues?.get(1) ?: ""

        assertTrue(
            "Study must not promise a single card",
            value(english, "stats_action_study").contains("paper", ignoreCase = true)
        )
        assertTrue(
            "Retest must not promise a single card",
            value(english, "stats_action_retest").contains("paper", ignoreCase = true)
        )
        assertTrue(
            "Hindi Study must not promise a single card",
            value(hindi, "stats_action_study").contains("पेपर")
        )
        assertTrue(
            "Hindi Retest must not promise a single card",
            value(hindi, "stats_action_retest").contains("पेपर")
        )
        listOf("stats_action_study_a11y", "stats_action_retest_a11y").forEach { name ->
            assertTrue(
                "the spoken $name must name the paper",
                value(english, name).contains("paper", ignoreCase = true) &&
                    value(hindi, name).contains("पेपर")
            )
        }
    }

    @Test
    fun theActionLabelsAndAccessibilityHintsExistInBothLocales() {
        val names = listOf(
            "stats_action_study", "stats_action_retest", "stats_action_study_these",
            "stats_action_study_a11y", "stats_action_retest_a11y",
            "stats_action_study_these_a11y", "stats_action_retest_these_a11y"
        )
        fun values(path: String) = File(path).readText()
        val english = values("src/main/res/values/strings_stats_actions.xml")
        val hindi = values("src/main/res/values-hi/strings_stats_actions_hi.xml")
        names.forEach { name ->
            assertTrue("missing $name in English", english.contains("name=\"$name\""))
            assertTrue("missing $name in Hindi", hindi.contains("name=\"$name\""))
        }
        listOf("stats_action_study_these_a11y", "stats_action_retest_these_a11y").forEach { name ->
            assertTrue(
                "$name loses the bar label in English",
                Regex("""name="$name">[^<]*%1\${'$'}s""").containsMatchIn(english)
            )
            assertTrue(
                "$name loses the bar label in Hindi",
                Regex("""name="$name">[^<]*%1\${'$'}s""").containsMatchIn(hindi)
            )
        }
    }
}
