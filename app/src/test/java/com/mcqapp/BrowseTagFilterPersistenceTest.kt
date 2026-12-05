package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.browse.BrowseFilterSnapshot
import com.mcqapp.ui.browse.BrowseFilterState
import com.mcqapp.ui.browse.TagMatchMode
import com.mcqapp.ui.browse.planBrowseFilterRestore
import com.mcqapp.ui.browse.restoreBrowseFilters
import com.mcqapp.ui.navigation.browseTagRouteValue
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamClass
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM guards for Browse filter persistence: saved filter snapshot and the
 * route's folded tag. No Robolectric here, so these run on the ARM64 host as
 * well as CI.
 */
class BrowseTagFilterPersistenceTest {

    @Test
    fun theFoldedTagSurvivesProcessDeath() {
        val saved = BrowseFilterSnapshot.of(
            BrowseFilterState(query = "q", tagFoldeds = setOf("café"))
        )
        val seed = BrowseFilterState(
            cardFilters = emptySet(),
            categoryFilterIds = setOf("from-route"),
            matchFields = MatchField.All
        )

        val restored = restoreBrowseFilters(saved, seed)
        assertEquals(setOf("café"), restored.tagFoldeds)
        assertEquals("q", restored.query)
        assertEquals(emptySet<String>(), restored.categoryFilterIds)
    }

    @Test
    fun anExplicitlyClearedTagBeatsTheDeepLinkSeed() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFoldeds = emptySet()))
        val seed = BrowseFilterState(tagFoldeds = setOf("from-route"))

        assertEquals(emptySet<String>(), restoreBrowseFilters(saved, seed).tagFoldeds)
        val plan = planBrowseFilterRestore(saved, seed)
        assertEquals(emptySet<String>(), plan.tagFoldeds)
        assertTrue(plan.hasChanges)
    }

    @Test
    fun aRotationWithAnUnchangedTagWritesNothing() {
        val saved = BrowseFilterSnapshot.of(BrowseFilterState(tagFoldeds = setOf("algebra")))
        val surviving = restoreBrowseFilters(saved, BrowseFilterState())
        val plan = planBrowseFilterRestore(saved, surviving)

        assertFalse(plan.hasChanges)
        assertNull(plan.tagFoldeds)
        assertEquals(saved, BrowseFilterSnapshot.of(surviving))
    }

    @Test
    fun aRouteTagIsFoldedEscapedAndRoundTrips() {
        assertEquals("", browseTagRouteValue("   "))
        assertEquals("algebra", browseTagRouteValue(" Algebra "))

        val value = browseTagRouteValue("  Café & Co  ")
        assertEquals("caf%C3%A9%20%26%20co", value)
        assertEquals("café & co", URLDecoder.decode(value, "UTF-8"))

        val hostile = "100%&x=/?+Java"
        assertEquals(
            TagNormalizer.fold(hostile),
            URLDecoder.decode(browseTagRouteValue(hostile), "UTF-8")
        )
    }

    @Test
    fun aFoldedTagThatContainsAEscapeSurvivesTheRoutesSingleDecode() {
        val folded = "50%20off"
        assertEquals("50%20off", TagNormalizer.fold(folded))

        val value = browseTagRouteValue(folded)
        assertEquals("50%2520off", value)
        assertEquals(folded, URLDecoder.decode(value, "UTF-8"))
    }

    @Test
    fun aSnapshotWrittenByAnOlderBuildRestoresWithoutCrashing() {
        val legacy = legacySnapshot(
            query = "algebra",
            filter = BrowseListFilter.NO_EXPLANATION,
            categoryFilterIds = setOf("from-route")
        )

        val seed = BrowseFilterState(tagFoldeds = setOf("from-route"))
        val restored = restoreBrowseFilters(legacy, seed)
        assertEquals("algebra", restored.query)
        assertEquals(setOf(BrowseListFilter.NO_EXPLANATION), restored.cardFilters)
        assertEquals(setOf("from-route"), restored.categoryFilterIds)
        assertEquals(MatchField.All, restored.matchFields)
        assertEquals(emptySet<String>(), restored.tagFoldeds)
    }

    @Test
    fun anOldSnapshotsNullTagIsStillPlannedAsAChangeAgainstASeededTag() {
        val legacy = legacySnapshot(query = "", filter = BrowseListFilter.ALL, categoryFilterIds = emptySet())
        val current = BrowseFilterState(tagFoldeds = setOf("from-route"))

        val plan = planBrowseFilterRestore(legacy, current)
        assertEquals(emptySet<String>(), plan.tagFoldeds)
        assertTrue(plan.hasChanges)
    }
}

private fun legacySnapshot(
    query: String,
    filter: BrowseListFilter,
    categoryFilterIds: Set<String>
): BrowseFilterSnapshot {
    val legacy = LegacyBrowseFilterSnapshot(query, filter, categoryFilterIds)
    val bos = ByteArrayOutputStream()
    ObjectOutputStream(bos).use { it.writeObject(legacy) }
    val legacyBytes = bos.toByteArray()

    val spliced = ByteArrayOutputStream()
    DataOutputStream(spliced).use { out ->
        out.writeShort(0xACED)
        out.writeShort(0x0005)
        out.writeByte(0x73)
        out.writeByte(0x72)
        out.writeUTF(BrowseFilterSnapshot::class.java.name)
        out.writeLong(
            ObjectStreamClass.lookup(BrowseFilterSnapshot::class.java).serialVersionUID
        )
        DataInputStream(
            ByteArrayInputStream(legacyBytes, 4, legacyBytes.size - 4)
        ).use { d ->
            d.readUnsignedByte()
            d.readUnsignedByte()
            d.readUTF()
            d.readLong()
            out.write(legacyBytes, legacyBytes.size - d.available(), d.available())
        }
    }
    return ObjectInputStream(ByteArrayInputStream(spliced.toByteArray())).use {
        it.readObject() as BrowseFilterSnapshot
    }
}

private class LegacyBrowseFilterSnapshot(
    val query: String,
    val filter: BrowseListFilter,
    val categoryFilterIds: Set<String>
) : java.io.Serializable
