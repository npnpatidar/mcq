package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.browse.BrowseFilterSnapshot
import com.mcqapp.ui.browse.BrowseFilterState
import com.mcqapp.ui.browse.planBrowseFilterRestore
import com.mcqapp.ui.browse.restoreBrowseFilters
import com.mcqapp.ui.navigation.browseTagRouteValue
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM guards for the two pieces of Browse's exact-tag filter that survive
 * a screen recreation: the saved filter snapshot and the route's folded tag.
 * No Robolectric here, so these run on the ARM64 host as well as CI.
 */
class BrowseTagFilterPersistenceTest {

    @Test
    fun theFoldedTagSurvivesProcessDeath() {
        val saved = BrowseFilterSnapshot.of(
            BrowseFilterState(query = "q", tagFolded = "café")
        )
        val seed = BrowseFilterState(
            filter = BrowseListFilter.ALL,
            categoryFilterIds = setOf("from-route"),
            matchFields = MatchField.All
        )

        val restored = restoreBrowseFilters(saved, seed)
        assertEquals("café", restored.tagFolded)
        assertEquals("q", restored.query)
        assertEquals(emptySet<String>(), restored.categoryFilterIds)
    }

    @Test
    fun anExplicitlyClearedTagBeatsTheDeepLinkSeed() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFolded = ""))
        val seed = BrowseFilterState(tagFolded = "from-route")

        assertEquals("", restoreBrowseFilters(saved, seed).tagFolded)
        val plan = planBrowseFilterRestore(saved, seed)
        assertEquals("", plan.tagFolded)
        assertTrue(plan.hasChanges)
    }

    @Test
    fun aRotationWithAnUnchangedTagWritesNothing() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFolded = "algebra"))
        val surviving = restoreBrowseFilters(saved, BrowseFilterState())
        val plan = planBrowseFilterRestore(saved, surviving)

        assertFalse(plan.hasChanges)
        assertNull(plan.tagFolded)
        assertEquals(saved, BrowseFilterSnapshot.of(surviving))
    }

    @Test
    fun aRouteTagIsFoldedEscapedAndRoundTrips() {
        assertEquals("", browseTagRouteValue("   "))
        assertEquals("algebra", browseTagRouteValue(" Algebra "))

        val value = browseTagRouteValue("  Café & Co  ")
        assertEquals("caf%C3%A9%20%26%20co", value)
        assertEquals("café & co", URLDecoder.decode(value, "UTF-8"))

        // Every route delimiter is escaped, and a literal percent is escaped
        // too, so one decode yields exactly the folded identity.
        val hostile = "100%&x=/?+Java"
        assertEquals(
            TagNormalizer.fold(hostile),
            URLDecoder.decode(browseTagRouteValue(hostile), "UTF-8")
        )
    }
}
