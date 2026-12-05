package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.MatchField
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowseFilterScopeTest {

    @Test
    fun cardFiltersCombineAsOrFlags() {
        val scope = McqRepository.BrowseScope.of(
            paperId = "p1",
            query = "",
            cardFilters = setOf(BrowseListFilter.NO_ANSWER, BrowseListFilter.UNCATEGORIZED),
            categoryFilterIds = null,
            matchFields = MatchField.All,
            tagFoldeds = emptySet(),
            tagMatchAnd = false
        )
        assertEquals(1, scope.noAnswer)
        assertEquals(0, scope.noExplanation)
        assertEquals(1, scope.uncategorized)
    }

    @Test
    fun emptyCardFiltersMeansNoRestriction() {
        val scope = McqRepository.BrowseScope.of(
            paperId = "p1",
            query = "",
            cardFilters = emptySet(),
            categoryFilterIds = null
        )
        assertEquals(0, scope.noAnswer)
        assertEquals(0, scope.noExplanation)
        assertEquals(0, scope.uncategorized)
    }

    @Test
    fun tagFoldedsBuildCsvAndMode() {
        val scope = McqRepository.BrowseScope.of(
            paperId = "p1",
            query = "",
            cardFilters = emptySet(),
            categoryFilterIds = null,
            tagFoldeds = setOf(" Math ", "algebra"),
            tagMatchAnd = true
        )
        assertEquals(1, scope.tagMatchAnd)
        assertEquals(2, scope.tagCount)
        // folded, distinct, csv wrapped
        val csv = scope.tagFoldedCsv
        assertEquals(true, csv.contains(",math,"))
        assertEquals(true, csv.contains(",algebra,"))
    }

    @Test
    fun singleTagDefaultsToOrModeFlagOff() {
        val scope = McqRepository.BrowseScope.of(
            paperId = "p1",
            query = "",
            cardFilters = emptySet(),
            categoryFilterIds = null,
            tagFoldeds = setOf("math"),
            tagMatchAnd = true
        )
        // AND only meaningful for 2+ tags
        assertEquals(0, scope.tagMatchAnd)
        assertEquals(1, scope.tagCount)
    }
}
