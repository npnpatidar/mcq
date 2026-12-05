package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.browse.BrowseFilterSnapshot
import com.mcqapp.ui.browse.BrowseFilterState
import com.mcqapp.ui.browse.TagMatchMode
import com.mcqapp.ui.browse.planBrowseFilterRestore
import com.mcqapp.ui.browse.restoreBrowseFilters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * B7 — query and filter chips survive process death. The saved snapshot wins
 * over the freshly created (route-seeded) VM state; with nothing saved the
 * route's initial category filter is kept.
 */
class Round2BrowsePersistenceTest {

    private val routeSeeded = BrowseFilterState(
        query = "",
        cardFilters = emptySet(),
        categoryFilterIds = setOf("from-route")
    )

    @Test
    fun savedChipsAreRestoredAfterProcessDeath() {
        val saved = BrowseFilterSnapshot.of(
            BrowseFilterState(
                query = "biology",
                cardFilters = setOf(BrowseListFilter.NO_ANSWER),
                categoryFilterIds = setOf("saved-a", "saved-b"),
                matchFields = MatchField.All
            )
        )
        val restored = restoreBrowseFilters(saved, routeSeeded)
        assertEquals("biology", restored.query)
        assertEquals(setOf(BrowseListFilter.NO_ANSWER), restored.cardFilters)
        assertEquals(setOf("saved-a", "saved-b"), restored.categoryFilterIds)
    }

    @Test
    fun withNothingSavedTheRouteSeededFilterIsKept() {
        val restored = restoreBrowseFilters(null, routeSeeded)
        assertEquals(routeSeeded, restored)
    }

    @Test
    fun anExplicitlyClearedSnapshotWinsOverTheSeed() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState())
        val restored = restoreBrowseFilters(saved, routeSeeded)
        assertEquals(emptySet<String>(), restored.categoryFilterIds)
        assertEquals("", restored.query)
        assertEquals(emptySet<BrowseListFilter>(), restored.cardFilters)
    }

    @Test
    fun snapshotOfStateRoundTripsEveryField() {
        val state = BrowseFilterState(
            query = "q",
            cardFilters = setOf(BrowseListFilter.NO_EXPLANATION),
            categoryFilterIds = setOf("c"),
            matchFields = setOf(MatchField.OPTIONS),
            tagFoldeds = setOf("tag1", "tag2"),
            tagMatchMode = TagMatchMode.AND
        )
        assertEquals(state, restoreBrowseFilters(BrowseFilterSnapshot.of(state), routeSeeded))
    }

    @Test
    fun theMatchInTicksSurviveProcessDeathToo() {
        val state = BrowseFilterState(
            query = "q",
            cardFilters = setOf(BrowseListFilter.NO_EXPLANATION),
            categoryFilterIds = setOf("c"),
            matchFields = setOf(MatchField.OPTIONS)
        )
        val restored = restoreBrowseFilters(BrowseFilterSnapshot.of(state), routeSeeded)

        assertEquals(setOf(MatchField.OPTIONS), restored.matchFields)
    }

    @Test
    fun theMatchInTicksArePartOfTheRestorePlan() {
        val saved = BrowseFilterSnapshot.of(
            BrowseFilterState(matchFields = setOf(MatchField.TAGS))
        )
        val fresh = BrowseFilterState(matchFields = MatchField.All)

        val plan = planBrowseFilterRestore(saved, fresh)

        assertEquals(setOf(MatchField.TAGS), plan.matchFields)
        assertTrue("a changed tick is a planned change", plan.hasChanges)
    }

    private val savedChips = BrowseFilterSnapshot.of(
        BrowseFilterState(
            query = "biology",
            cardFilters = setOf(BrowseListFilter.NO_ANSWER),
            categoryFilterIds = setOf("saved-a"),
            matchFields = MatchField.All
        )
    )

    @Test
    fun processDeathAppliesSavedChipsToAFreshViewModel() {
        val freshVm = routeSeeded
        val plan = planBrowseFilterRestore(savedChips, freshVm)
        assertTrue(plan.hasChanges)
        assertEquals("biology", plan.query)
        assertEquals(setOf(BrowseListFilter.NO_ANSWER), plan.cardFilters)
        assertEquals(setOf("saved-a"), plan.categoryFilterIds)
    }

    @Test
    fun rotationWithTheSameViewModelAppliesNothing() {
        val survivingVm = restoreBrowseFilters(savedChips, routeSeeded)
        val plan = planBrowseFilterRestore(savedChips, survivingVm)
        assertFalse(plan.hasChanges)
        assertNull(plan.query)
        assertNull(plan.cardFilters)
        assertNull(plan.categoryFilterIds)
        assertEquals(savedChips, BrowseFilterSnapshot.of(survivingVm))
    }

    @Test
    fun rotationWithNoSavedStateLeavesTheRouteSeedAlone() {
        val plan = planBrowseFilterRestore(null, routeSeeded)
        assertFalse(plan.hasChanges)
        assertEquals(routeSeeded, restoreBrowseFilters(null, routeSeeded))
    }

    @Test
    fun theExactTagSurvivesProcessDeathAndIsPlannedOnARestore() {
        val state = BrowseFilterState(query = "q", tagFoldeds = setOf("café"))
        val saved = BrowseFilterSnapshot.of(state)
        val fresh = BrowseFilterState(categoryFilterIds = setOf("from-route"))

        assertEquals(setOf("café"), restoreBrowseFilters(saved, fresh).tagFoldeds)
        val plan = planBrowseFilterRestore(saved, fresh)
        assertEquals(setOf("café"), plan.tagFoldeds)
        assertTrue("a changed tag is a planned change", plan.hasChanges)
    }

    @Test
    fun anExplicitlyClearedTagWinsOverASeededTag() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFoldeds = emptySet()))
        val seeded = BrowseFilterState(tagFoldeds = setOf("from-route"))

        assertEquals(emptySet<String>(), restoreBrowseFilters(saved, seeded).tagFoldeds)
        val plan = planBrowseFilterRestore(saved, seeded)
        assertEquals(emptySet<String>(), plan.tagFoldeds)
        assertTrue("clearing the tag is a planned change", plan.hasChanges)
    }

    @Test
    fun aRotationWithTheSameTagAppliesNothing() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFoldeds = setOf("algebra")))
        val surviving = restoreBrowseFilters(saved, routeSeeded)
        val plan = planBrowseFilterRestore(saved, surviving)

        assertFalse(plan.hasChanges)
        assertNull(plan.tagFoldeds)
        assertEquals(saved, BrowseFilterSnapshot.of(surviving))
    }
}
