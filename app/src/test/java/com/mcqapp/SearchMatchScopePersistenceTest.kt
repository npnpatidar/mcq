package com.mcqapp

import com.mcqapp.data.repository.BrowseListFilter
import com.mcqapp.domain.MatchField
import com.mcqapp.ui.browse.BrowseFilterSnapshot
import com.mcqapp.ui.search.SearchMatchSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The match-in ticks survive a process death, exactly as Browse's filter chips
 * already did. Pure — the snapshot types are serialisable data classes and the
 * rule is a round trip — so this runs everywhere.
 *
 * The asymmetry it closes: Browse saved its chips in a
 * [BrowseFilterSnapshot] and restored them, while Search's ticks lived only in
 * the ViewModel. A rotation keeps the ViewModel, so the difference only showed
 * up on a process death, which would silently widen a learner's narrow filter
 * back to all six fields.
 */
class SearchMatchScopePersistenceTest {

    @Test
    fun theTicksRoundTripThroughTheSnapshot() {
        val fields = setOf(MatchField.OPTIONS, MatchField.TAGS)

        val restored = SearchMatchSnapshot(fields).fields

        assertEquals(fields, restored)
    }

    @Test
    fun anAllSixSelectionRoundTrips() {
        val restored = SearchMatchSnapshot(MatchField.All).fields

        assertEquals(MatchField.All, restored)
    }

    @Test
    fun freshDefaultIsQuestionTextAndCorrectOption() {
        assertEquals(
            setOf(MatchField.QUESTION_TEXT, MatchField.CORRECT_OPTION),
            MatchField.Default
        )
    }

    @Test
    fun anEmptySelectionIsPreservedRatherThanReopenedToAllSix() {
        // The empty selection is a real choice — nothing matches — so restoring
        // it as "all six" would turn a deliberate empty result into a flood.
        val restored = SearchMatchSnapshot(emptySet()).fields

        assertTrue(restored.isEmpty())
    }

    @Test
    fun theSnapshotIsSerializableLikeBrowses() {
        // Both surfaces use a Serializable snapshot; if this stops being true
        // the rememberSaveable restore stops working at all.
        assertTrue(SearchMatchSnapshot(MatchField.All) is java.io.Serializable)
        assertTrue(
            BrowseFilterSnapshot("q", BrowseListFilter.ALL, emptySet(), MatchField.All)
                is java.io.Serializable
        )
    }

    @Test
    fun bothSurfacesSaveTheSameFieldType() {
        // One type, so a search tick and a browse tick cannot disagree about
        // what a field is.
        val fields = setOf(MatchField.CORRECT_OPTION)
        assertEquals(SearchMatchSnapshot(fields).fields, fields)
        assertEquals(
            BrowseFilterSnapshot("q", BrowseListFilter.ALL, emptySet(), fields).matchFields,
            fields
        )
    }
}