package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.browse.BrowseFilterSnapshot
import com.mcqapp.ui.browse.BrowseFilterState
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
        filter = BrowseListFilter.ALL,
        categoryFilterIds = setOf("from-route")
    )

    @Test
    fun savedChipsAreRestoredAfterProcessDeath() {
        val saved = BrowseFilterSnapshot(
            query = "biology",
            filter = BrowseListFilter.NO_ANSWER,
            categoryFilterIds = setOf("saved-a", "saved-b"),
            matchFields = MatchField.All
        )
        val restored = restoreBrowseFilters(saved, routeSeeded)
        assertEquals("biology", restored.query)
        assertEquals(BrowseListFilter.NO_ANSWER, restored.filter)
        assertEquals(setOf("saved-a", "saved-b"), restored.categoryFilterIds)
    }

    @Test
    fun withNothingSavedTheRouteSeededFilterIsKept() {
        val restored = restoreBrowseFilters(null, routeSeeded)
        assertEquals(routeSeeded, restored)
    }

    @Test
    fun anExplicitlyClearedSnapshotWinsOverTheSeed() {
        // The user really did clear the chips: saved-empty is a real state and
        // must not be mistaken for "nothing saved" and re-seeded from the route.
        val saved = BrowseFilterSnapshot("", BrowseListFilter.ALL, emptySet(), MatchField.All)
        val restored = restoreBrowseFilters(saved, routeSeeded)
        assertEquals(emptySet<String>(), restored.categoryFilterIds)
        assertEquals("", restored.query)
    }

    @Test
    fun snapshotOfStateRoundTripsEveryField() {
        val state = BrowseFilterState("q", BrowseListFilter.NO_EXPLANATION, setOf("c"))
        assertEquals(state, restoreBrowseFilters(BrowseFilterSnapshot.of(state), routeSeeded))
    }

    @Test
    fun theMatchInTicksSurviveProcessDeathToo() {
        val state = BrowseFilterState(
            query = "q",
            filter = BrowseListFilter.NO_EXPLANATION,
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
        val fresh = BrowseFilterState() // the default: all six on

        val plan = planBrowseFilterRestore(saved, fresh)

        assertEquals(setOf(MatchField.TAGS), plan.matchFields)
        assertTrue("a changed tick is a planned change", plan.hasChanges)
    }

    private val savedChips = BrowseFilterSnapshot(
        "biology", BrowseListFilter.NO_ANSWER, setOf("saved-a"), MatchField.All
    )

    @Test
    fun processDeathAppliesSavedChipsToAFreshViewModel() {
        // New VM, recreated from the route ⇒ only the seed, while the saved
        // snapshot came back from saved state. Every field must be written.
        val freshVm = routeSeeded
        val plan = planBrowseFilterRestore(savedChips, freshVm)
        assertTrue(plan.hasChanges)
        assertEquals("biology", plan.query)
        assertEquals(BrowseListFilter.NO_ANSWER, plan.filter)
        assertEquals(setOf("saved-a"), plan.categoryFilterIds)
    }

    @Test
    fun rotationWithTheSameViewModelAppliesNothing() {
        // The VM survived and already holds the filters; the per-composition
        // guard replays once but must not write equal values (which would
        // rebuild the pager) nor lose the snapshot.
        val survivingVm = restoreBrowseFilters(savedChips, routeSeeded)
        val plan = planBrowseFilterRestore(savedChips, survivingVm)
        assertFalse(plan.hasChanges)
        assertNull(plan.query)
        assertNull(plan.filter)
        assertNull(plan.categoryFilterIds)
        assertEquals(savedChips, BrowseFilterSnapshot.of(survivingVm))
    }

    @Test
    fun rotationWithNoSavedStateLeavesTheRouteSeedAlone() {
        val plan = planBrowseFilterRestore(null, routeSeeded)
        assertFalse(plan.hasChanges)
        assertEquals(routeSeeded, restoreBrowseFilters(null, routeSeeded))
    }

    /** The exact tag is part of the same saved-state contract as the chips. */
    @Test
    fun theExactTagSurvivesProcessDeathAndIsPlannedOnARestore() {
        val state = BrowseFilterState(query = "q", tagFolded = "café")
        val saved = BrowseFilterSnapshot.of(state)
        val fresh = BrowseFilterState(categoryFilterIds = setOf("from-route"))

        assertEquals("café", restoreBrowseFilters(saved, fresh).tagFolded)
        val plan = planBrowseFilterRestore(saved, fresh)
        assertEquals("café", plan.tagFolded)
        assertTrue("a changed tag is a planned change", plan.hasChanges)
    }

    @Test
    fun anExplicitlyClearedTagWinsOverASeededTag() {
        // Empty is a real saved state: the learner cleared the tag filter, so
        // process death must not re-apply the deep link's tag.
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFolded = ""))
        val seeded = BrowseFilterState(tagFolded = "from-route")

        assertEquals("", restoreBrowseFilters(saved, seeded).tagFolded)
        val plan = planBrowseFilterRestore(saved, seeded)
        assertEquals("", plan.tagFolded)
        assertTrue("clearing the tag is a planned change", plan.hasChanges)
    }

    @Test
    fun aRotationWithTheSameTagAppliesNothing() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFolded = "algebra"))
        val surviving = restoreBrowseFilters(saved, routeSeeded)
        val plan = planBrowseFilterRestore(saved, surviving)

        assertFalse(plan.hasChanges)
        assertNull(plan.tagFolded)
        assertEquals(saved, BrowseFilterSnapshot.of(surviving))
    }
}
