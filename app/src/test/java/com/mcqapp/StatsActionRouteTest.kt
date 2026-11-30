package com.mcqapp

import com.mcqapp.domain.TestType
import com.mcqapp.domain.stats.CardReference
import com.mcqapp.domain.stats.GroupRetention
import com.mcqapp.ui.stats.sections.StatsActionScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The route builders percent-encode through android.net.Uri, so the emitted
 * URL is checked under Robolectric (no database). The regression here is a
 * `type=TAG&count=0` Retest: TestViewModel refuses every plan with a non-positive
 * count, so a tap that produced that URL failed with a generic error.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatsActionRouteTest {

    private fun bar(label: String) = GroupRetention(label, reviews = 10, passes = 4)

    private fun requestedCount(route: String): Int {
        val raw = Regex("""(?:^|[?&])count=(\d+)""").find(route)?.groupValues?.get(1)
        assertTrue("no count in route: $route", raw != null)
        return raw!!.toInt()
    }

    @Test
    fun everyStatsTestRouteCarriesAStartableLength() {
        val routes = listOf(
            StatsActionScope.fromCard(CardReference("p1", "q1")).testRoute(),
            StatsActionScope.fromPaper("p1").testRoute(),
            StatsActionScope.fromCategory("p1", "cat-42").testRoute(),
            StatsActionScope.fromTag(bar("Physics"), "p1").testRoute()
        )
        routes.forEach { route ->
            val count = requestedCount(route)
            assertTrue("count must be positive, got $count in $route", count > 0)
            assertEquals("count must be the default requested length", 20, count)
        }
    }

    @Test
    fun aTagRetestRouteCarriesTheSelectorItsVariantAndARealCount() {
        val route = StatsActionScope.fromTag(bar("Physics"), "p1").testRoute()

        assertTrue("missing paper in $route", route.contains("paperId=p1"))
        assertTrue("missing type in $route", route.contains("type=${TestType.TAG.name}"))
        assertTrue("missing variant in $route", route.contains("variant=Physics"))
        assertTrue("count must start a test", requestedCount(route) > 0)
    }

    @Test
    fun aCategoryRetestRouteKeepsTheResolvedCategoryId() {
        val route = StatsActionScope.fromCategory("p1", "cat-42").testRoute()

        assertTrue("missing category id in $route", route.contains("categories=cat-42"))
        assertTrue("count must start a test", requestedCount(route) > 0)
    }
}
