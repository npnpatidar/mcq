package com.mcqapp

import com.mcqapp.domain.MatchField
import com.mcqapp.ui.common.toggledAllSix
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * "All six" is a TOGGLE, not a one-way reset.
 *
 * The chip used to always select every field, so tapping it when all six were
 * already ticked did nothing — there was no one-tap way back to an unscoped
 * search. The owner asked for the deselect, and both surfaces share one pure
 * transition so the chip cannot mean one thing on Search and another on Browse.
 *
 * Pure JVM: no Application, no database, no Robolectric.
 */
class AllSixToggleTest {

    @Test
    fun allSixDeselectsEveryField() {
        assertEquals(
            "tapping All six with every field ticked must clear them all",
            emptySet<MatchField>(),
            toggledAllSix(MatchField.All)
        )
    }

    @Test
    fun allSixReselectsEveryFieldFromAPartialSelection() {
        assertEquals(
            "tapping All six from a partial selection must tick all six",
            MatchField.All,
            toggledAllSix(setOf(MatchField.OPTIONS))
        )
    }

    @Test
    fun allSixReselectsEveryFieldFromNone() {
        assertEquals(
            "tapping All six with nothing ticked must tick all six",
            MatchField.All,
            toggledAllSix(emptySet())
        )
    }

    /** The round trip the owner asked for: all -> none -> all. */
    @Test
    fun allSixTogglesAllTheWayAroundAndBack() {
        var selected = MatchField.All
        selected = toggledAllSix(selected)
        assertEquals(
            "the first tap must deselect everything",
            emptySet<MatchField>(),
            selected
        )
        selected = toggledAllSix(selected)
        assertEquals(
            "the second tap must select everything again",
            MatchField.All,
            selected
        )
    }

    /**
     * The comparison is against [MatchField.All] as a SET, so a selection
     * assembled field-by-field to all six is treated exactly like the default
     * and still deselects on the next tap.
     */
    @Test
    fun aFieldByFieldAllSixIsStillTreatedAsAll() {
        val assembled = MatchField.entries.fold(emptySet<MatchField>()) { acc, field -> acc + field }
        assertEquals(MatchField.All, assembled)
        assertEquals(
            "a hand-assembled all-six must deselect too",
            emptySet<MatchField>(),
            toggledAllSix(assembled)
        )
    }
}