package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.browse.BrowseFilterSnapshot
import com.mcqapp.ui.browse.BrowseFilterState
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

        // The framework decodes a query argument exactly ONCE, so encoding once
        // is its exact inverse: one decode yields the folded identity Browse
        // filters by, with no second pass to partially unescape it.
        val value = browseTagRouteValue("  Café & Co  ")
        assertEquals("caf%C3%A9%20%26%20co", value)
        assertEquals("café & co", URLDecoder.decode(value, "UTF-8"))

        // Every route delimiter is escaped, and a literal percent is escaped
        // too, so that one decode yields exactly the folded identity — not a
        // partially decoded remainder of it.
        val hostile = "100%&x=/?+Java"
        assertEquals(
            TagNormalizer.fold(hostile),
            URLDecoder.decode(browseTagRouteValue(hostile), "UTF-8")
        )
    }

    @Test
    fun aFoldedTagThatContainsAEscapeSurvivesTheRoutesSingleDecode() {
        // The identity itself carries a percent escape: `%20off` is a literal
        // part of the tag, not a space. Upstream used to decode deep link
        // arguments a second time, which unwound the escape and left Browse
        // filtering by `50 off`; that was fixed to decode once, so the escape has
        // to survive exactly one decode — which it does when it is escaped once.
        val folded = "50%20off"
        assertEquals("50%20off", TagNormalizer.fold(folded))

        val value = browseTagRouteValue(folded)
        assertEquals("50%2520off", value)
        assertEquals(folded, URLDecoder.decode(value, "UTF-8"))
    }

    @Test
    fun aSnapshotWrittenByAnOlderBuildRestoresWithoutCrashing() {
        // A stream written by 0.0.82 carries only query, filter and
        // categoryFilterIds: [BrowseFilterSnapshot]'s two newer fields deserialise
        // as null there. The restore must coalesce them back to the defaults a
        // fresh screen would have used, not throw a Kotlin null check on the way
        // into the ViewModel — that NPE took the whole Browse recreation with it.
        val legacy = legacySnapshot(
            query = "algebra",
            filter = BrowseListFilter.NO_EXPLANATION,
            categoryFilterIds = setOf("from-route")
        )

        val seed = BrowseFilterState(tagFolded = "from-route")
        val restored = restoreBrowseFilters(legacy, seed)
        // The three fields the old build knew come back exactly.
        assertEquals("algebra", restored.query)
        assertEquals(BrowseListFilter.NO_EXPLANATION, restored.filter)
        assertEquals(setOf("from-route"), restored.categoryFilterIds)
        // The two it did not know fall back to the fresh-screen defaults.
        assertEquals(MatchField.All, restored.matchFields)
        assertEquals("", restored.tagFolded)
    }

    @Test
    fun anOldSnapshotsNullTagIsStillPlannedAsAChangeAgainstASeededTag() {
        // The rebuild after process death replays the saved chips against the
        // route-seeded VM, so the coalesced tag must be COMPARED with the seed,
        // not just restored: an old snapshot's absent tag means "no tag axis",
        // which is a real change when the deep link seeded one.
        val legacy = legacySnapshot(query = "", filter = BrowseListFilter.ALL, categoryFilterIds = emptySet())
        val current = BrowseFilterState(tagFolded = "from-route")

        val plan = planBrowseFilterRestore(legacy, current)
        assertEquals("", plan.tagFolded)
        assertTrue(plan.hasChanges)
    }
}

/**
 * Builds a [BrowseFilterSnapshot] in the **0.0.82 shape** — a Java-serialisable
 * stream carrying only `query`, `filter` and `categoryFilterIds`, the three
 * fields that class had before the match-in and tag axes existed. Java fills the
 * fields a stream does not carry with null, which is exactly what a pre-0.0.83
 * saved-state Bundle hands a fresh process on upgrade.
 */
private fun legacySnapshot(
    query: String,
    filter: BrowseListFilter,
    categoryFilterIds: Set<String>
): BrowseFilterSnapshot {
    val legacy = LegacyBrowseFilterSnapshot(query, filter, categoryFilterIds)
    val bos = ByteArrayOutputStream()
    ObjectOutputStream(bos).use { it.writeObject(legacy) }
    val legacyBytes = bos.toByteArray()

    // Splice the legacy stream onto THIS class: keep the legacy's flags, three
    // field entries, block data and values verbatim, but claim the snapshot's
    // own name and serialVersionUID so the reader binds the object here.
    val spliced = ByteArrayOutputStream()
    DataOutputStream(spliced).use { out ->
        out.writeShort(0xACED)                       // STREAM_MAGIC
        out.writeShort(0x0005)                       // STREAM_VERSION
        out.writeByte(0x73)                          // TC_OBJECT
        out.writeByte(0x72)                          // TC_CLASSDESC
        out.writeUTF(BrowseFilterSnapshot::class.java.name)
        out.writeLong(
            ObjectStreamClass.lookup(BrowseFilterSnapshot::class.java).serialVersionUID
        )
        DataInputStream(
            ByteArrayInputStream(legacyBytes, 4, legacyBytes.size - 4)
        ).use { d ->
            d.readUnsignedByte()                     // TC_OBJECT
            d.readUnsignedByte()                     // TC_CLASSDESC
            d.readUTF()                              // the legacy class name
            d.readLong()                             // the legacy SUID
            // Everything from the classdesc's flags onward.
            out.write(legacyBytes, legacyBytes.size - d.available(), d.available())
        }
    }
    return ObjectInputStream(ByteArrayInputStream(spliced.toByteArray())).use {
        it.readObject() as BrowseFilterSnapshot
    }
}

/** The 0.0.82 shape: only the three original fields. */
private class LegacyBrowseFilterSnapshot(
    val query: String,
    val filter: BrowseListFilter,
    val categoryFilterIds: Set<String>
) : java.io.Serializable
