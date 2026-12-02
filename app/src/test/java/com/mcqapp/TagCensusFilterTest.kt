package com.mcqapp

import com.mcqapp.data.local.TagCount
import com.mcqapp.ui.tags.filterTagCensus
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure-JVM guard for the Tags search field's folded containment filter. */
class TagCensusFilterTest {

    private val census = listOf(
        TagCount("Algebra", "algebra", 5),
        TagCount("Biology", "biology", 2),
        TagCount("CAFÉ", "café", 1)
    )

    @Test
    fun aSearchFoldsTheQueryAndKeepsCensusOrder() {
        assertEquals(census, filterTagCensus(census, ""))
        assertEquals(census, filterTagCensus(census, "   "))
        assertEquals(listOf(census[0]), filterTagCensus(census, " ALGEBRA "))
        assertEquals(
            listOf(census[0], census[2]),
            filterTagCensus(census, "a")
        )
        assertEquals(listOf(census[2]), filterTagCensus(census, "café"))
    }

    @Test
    fun aQueryWithNoMatchReturnsAnEmptyList() {
        assertEquals(emptyList<TagCount>(), filterTagCensus(census, "zeta"))
    }
}
