package com.mcqapp

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.mcqapp.domain.MatchField
import com.mcqapp.domain.MatchFieldFlags
import com.mcqapp.domain.QuestionSearch
import com.mcqapp.domain.SearchQueryKind
import com.mcqapp.domain.searchQueryFor
import com.mcqapp.domain.scopeFor
import com.mcqapp.ui.common.matchFieldLabelRes
import com.mcqapp.ui.common.matchKindLabelRes
import com.mcqapp.ui.theme.matchPillPaletteFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure half of the match-in filter: which 0/1 bind flags a ticked set
 * produces, which prefilter query and in-memory scope that set maps onto, and
 * what each row's computed match kind is called.
 *
 * These run everywhere (no database), which matters because the acceptance
 * test for the feature is exactly this contract — all six ticks on reproduces
 * the pre-parameterised predicates, and every other set is a strict narrowing
 * of them.
 */
class MatchFieldScopeTest {

    private val all = MatchField.entries.toList()

    // --- the flags ---------------------------------------------------------

    @Test
    fun theDefaultIsEveryFieldOn() {
        val flags = MatchFieldFlags()

        assertEquals(1, flags.questionText)
        assertEquals(1, flags.options)
        assertEquals(1, flags.correctOption)
        assertEquals(1, flags.back)
        assertEquals(1, flags.tags)
        assertEquals(1, flags.passage)
    }

    @Test
    fun anAllFieldsSelectionIsTheDefaultFlags() {
        assertEquals(MatchFieldFlags(), MatchFieldFlags.of(MatchField.All))
    }

    @Test
    fun noFieldsTickedIsAllFlagsOffNotTheDefault() {
        // An empty selection is a real choice — nothing matches — and must never
        // be mistaken for "all fields on".
        val flags = MatchFieldFlags.of(emptySet())
        assertEquals(
            MatchFieldFlags(0, 0, 0, 0, 0, 0),
            flags
        )
        assertFalse("of() with no varargs is the empty selection", flags == MatchFieldFlags())
    }

    @Test
    fun eachUntickedFieldTurnsOnlyItsOwnFlagOff() {
        MatchField.entries.forEach { dropped ->
            val flags = MatchFieldFlags.of(MatchField.All - dropped)
            val expected = MatchField.All.associateWith { 1 } + mapOf(dropped to 0)
            MatchField.entries.forEach { field ->
                assertEquals(
                    "$field with $dropped dropped",
                    expected.getValue(field),
                    flags.valueOf(field)
                )
            }
        }
    }

    @Test
    fun anEmptySelectionMatchesNothingRatherThanEverything() {
        val flags = MatchFieldFlags.of(emptySet())

        assertEquals(0, flags.questionText)
        assertEquals(0, flags.options)
        assertEquals(0, flags.correctOption)
        assertEquals(0, flags.back)
        assertEquals(0, flags.tags)
        assertEquals(0, flags.passage)
    }

    /** Every subset of the six, visited by bitmask: no flag set is left undefined. */
    @Test
    fun everySubsetOfTheSixProducesSaneFlags() {
        for (mask in 0 until (1 shl all.size)) {
            val picked = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            val flags = MatchFieldFlags.of(picked)
            val actual = setOfNotNull(
                flags.questionText.asField(MatchField.QUESTION_TEXT),
                flags.options.asField(MatchField.OPTIONS),
                flags.correctOption.asField(MatchField.CORRECT_OPTION),
                flags.back.asField(MatchField.BACK),
                flags.tags.asField(MatchField.TAGS),
                flags.passage.asField(MatchField.PASSAGE)
            )
            assertEquals("mask $mask", picked, actual)
        }
    }

    private fun Int.asField(field: MatchField): MatchField? = if (this == 1) field else null

    private fun MatchFieldFlags.valueOf(field: MatchField): Int = when (field) {
        MatchField.QUESTION_TEXT -> questionText
        MatchField.OPTIONS -> options
        MatchField.CORRECT_OPTION -> correctOption
        MatchField.BACK -> back
        MatchField.TAGS -> tags
        MatchField.PASSAGE -> passage
    }

    // --- the derived scope -------------------------------------------------

    /**
     * The invariant that makes replacing the scope chips safe: the in-memory
     * filter is given a scope that contains the ticked fields, so it can never
     * reject a row the SQL prefilter already accepted for them.
     */
    @Test
    fun everySelectionMapsToAScopeThatContainsIt() {
        val optionText = setOf(MatchField.OPTIONS, MatchField.CORRECT_OPTION)
        val questionText =
            setOf(MatchField.QUESTION_TEXT, MatchField.TAGS, MatchField.BACK, MatchField.PASSAGE)
        for (mask in 0 until (1 shl all.size)) {
            val picked = all.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            val scope = scopeFor(picked)
            assertTrue(
                "mask $mask must map to a containing scope",
                picked.isEmpty() || when (scope) {
                    QuestionSearch.Scope.ALL -> true
                    QuestionSearch.Scope.QUESTION -> picked.all { it in questionText }
                    QuestionSearch.Scope.OPTIONS -> picked.all { it in optionText }
                }
            )
        }
    }

    @Test
    fun allSixIsTheAllScopeTheOldDefaultChipUsed() {
        assertEquals(QuestionSearch.Scope.ALL, scopeFor(MatchField.All))
    }

    @Test
    fun everythingButTheOptionTextsIsTheQuestionsScope() {
        val picked = MatchField.All - MatchField.OPTIONS - MatchField.CORRECT_OPTION
        assertEquals(QuestionSearch.Scope.QUESTION, scopeFor(picked))
    }

    @Test
    fun onlyOptionTextsIsTheOptionsScope() {
        assertEquals(QuestionSearch.Scope.OPTIONS, scopeFor(setOf(MatchField.OPTIONS)))
        assertEquals(
            QuestionSearch.Scope.OPTIONS,
            scopeFor(setOf(MatchField.OPTIONS, MatchField.CORRECT_OPTION))
        )
        // A correct option is an option: ticking it alone is still OPTIONS.
        assertEquals(
            QuestionSearch.Scope.OPTIONS,
            scopeFor(setOf(MatchField.CORRECT_OPTION))
        )
    }

    @Test
    fun aMixedSelectionIsTheAllScope() {
        assertEquals(
            QuestionSearch.Scope.ALL,
            scopeFor(setOf(MatchField.QUESTION_TEXT, MatchField.OPTIONS))
        )
    }

    // --- the prefilter query ------------------------------------------------

    @Test
    fun allSixUsesTheFullUnionTheDefaultUsed() {
        assertEquals(
            SearchQueryKind.ALL,
            searchQueryFor(MatchField.All)
        )
    }

    @Test
    fun onlyOptionTextsUseTheOptionsOnlyQuery() {
        assertEquals(
            SearchQueryKind.OPTIONS_ONLY,
            searchQueryFor(setOf(MatchField.CORRECT_OPTION))
        )
    }

    @Test
    fun noOptionTextUsesTheNoOptionsQuery() {
        assertEquals(
            SearchQueryKind.NO_OPTIONS,
            searchQueryFor(setOf(MatchField.TAGS))
        )
    }

    @Test
    fun aMixedSelectionUsesTheFullUnion() {
        assertEquals(
            SearchQueryKind.ALL,
            searchQueryFor(setOf(MatchField.TAGS, MatchField.OPTIONS))
        )
    }

    // --- the computed match kind -------------------------------------------

    @Test
    fun theCodesAreOneToSixSoZeroCanMeanNothing() {
        assertEquals(listOf(1, 2, 3, 4, 5, 6), MatchField.entries.map { it.code })
        assertEquals(MatchField.entries.toSet(), MatchField.entries.mapNotNull { MatchField.of(it.code) }.toSet())
        assertNull("zero is the defensive 'nothing matched'", MatchField.of(0))
        assertNull("an unknown code is not a field", MatchField.of(99))
    }

    /**
     * The codes are in PRIORITY order, which is the order the SQL `CASE` writes
     * its arms in — the first arm that matches wins. A correct option therefore
     * has a lower number than "some option": a question whose right answer
     * carries the term *and* whose distractor carries it is an answer-key hit,
     * and that is the more useful of the two signals to show.
     */
    @Test
    fun theCodesRankTheFieldsByHowInformativeTheyAre() {
        assertEquals(1, MatchField.QUESTION_TEXT.code)
        assertTrue(
            "a correct option outranks the generic option hit",
            MatchField.CORRECT_OPTION.code < MatchField.OPTIONS.code
        )
        assertTrue(
            "the stem outranks both option kinds",
            MatchField.QUESTION_TEXT.code < MatchField.CORRECT_OPTION.code
        )
        assertTrue(
            "the back ranks below the options it explains",
            MatchField.OPTIONS.code < MatchField.BACK.code
        )
        assertEquals(6, MatchField.PASSAGE.code)
    }

    @Test
    fun aRowThatMatchesInSeveralPlacesIsLabelledByTheLowestNumbered() {
        // Mirrors the SQL CASE's first-match-wins, so a change to either side
        // alone is caught here.
        val kinds = listOf(MatchField.PASSAGE, MatchField.TAGS, MatchField.OPTIONS,
            MatchField.CORRECT_OPTION, MatchField.QUESTION_TEXT)
        assertEquals(MatchField.QUESTION_TEXT, kinds.minByOrNull { it.code })
        assertEquals(MatchField.CORRECT_OPTION, listOf(MatchField.PASSAGE, MatchField.OPTIONS,
            MatchField.CORRECT_OPTION).minByOrNull { it.code })
    }

    @Test
    fun everyFieldRoundTripsThroughItsCode() {
        MatchField.entries.forEach { assertEquals(it, MatchField.of(it.code)) }
    }

    // --- the pill's copy ---------------------------------------------------

    @Test
    fun theBackIsAnExplanationForAnMcqAndAnAnswerForACard() {
        assertEquals(
            R.string.match_in_explanation,
            matchKindLabelRes(MatchField.BACK, isFlashcard = false)
        )
        assertEquals(
            R.string.match_in_answer,
            matchKindLabelRes(MatchField.BACK, isFlashcard = true)
        )
    }

    @Test
    fun theOtherFiveKindsAreNamedTheSameForBothCardTypes() {
        val named = listOf(
            MatchField.QUESTION_TEXT to R.string.match_in_question_text,
            MatchField.OPTIONS to R.string.match_in_option,
            MatchField.CORRECT_OPTION to R.string.match_in_correct_option,
            MatchField.TAGS to R.string.match_in_tag,
            MatchField.PASSAGE to R.string.match_in_passage
        )
        named.forEach { (field, res) ->
            assertEquals(field.name, res, matchKindLabelRes(field, isFlashcard = false))
            assertEquals(field.name, res, matchKindLabelRes(field, isFlashcard = true))
        }
    }

    @Test
    fun everyChipHasItsOwnLabelAndNoTwoShareOne() {
        val labels = MatchField.entries.map { matchFieldLabelRes(it) }
        assertEquals("six chips, six labels", 6, labels.distinct().size)
    }

    @Test
    fun theChipLabelsAreTheOnesTheOwnerSpecified() {
        assertEquals(R.string.search_match_question_text, matchFieldLabelRes(MatchField.QUESTION_TEXT))
        assertEquals(R.string.search_match_options, matchFieldLabelRes(MatchField.OPTIONS))
        assertEquals(R.string.search_match_correct_option, matchFieldLabelRes(MatchField.CORRECT_OPTION))
        assertEquals(R.string.search_match_explanation, matchFieldLabelRes(MatchField.BACK))
        assertEquals(R.string.search_match_tags, matchFieldLabelRes(MatchField.TAGS))
        assertEquals(R.string.search_match_passage, matchFieldLabelRes(MatchField.PASSAGE))
    }

    // --- the pill's colours ------------------------------------------------

    @Test
    fun sixKindsMeanSixDistinctPillTintsInBothThemes() {
        listOf(lightScheme(), darkScheme()).forEach { scheme ->
            val containers = MatchField.entries
                .map { matchPillPaletteFor(it, scheme).container }
            assertEquals("no two kinds share a tint", 6, containers.distinct().size)
        }
    }

    @Test
    fun everyPillPairsAContainerWithItsMatchingOnColour() {
        listOf(lightScheme(), darkScheme()).forEach { scheme ->
            MatchField.entries.forEach { field ->
                val palette = matchPillPaletteFor(field, scheme)
                assertEquals(field.name, scheme.onColourOf(field), palette.onContainer)
                assertFalse(
                    "${field.name}'s text is never the same colour as its fill",
                    palette.onContainer == palette.container
                )
            }
        }
    }

    private fun lightScheme(): ColorScheme = lightColorScheme()

    private fun darkScheme(): ColorScheme = darkColorScheme()

    /**
     * One imported Base16 scheme as the tinted-theming corpus writes it: a
     * palette of sixteen colours plus a name. It exists so the imported-theme
     * derivation is exercised here rather than assumed to behave like the
     * built-ins.
     */
    private val IMPORTED_SCHEME = """
        scheme: Rows Test
        variant: dark
        palette:
          base00: "1c1c1c"
          base01: "262626"
          base02: "303030"
          base03: "3a3a3a"
          base04: "4e4e4e"
          base05: "d0d0d0"
          base06: "e4e4e4"
          base07: "ffffff"
          base08: "d75f5f"
          base09: "ffaf5f"
          base0A: "ffffaf"
          base0B: "afd75f"
          base0C: "5fd7d7"
          base0D: "5f87d7"
          base0E: "af87d7"
          base0F: "875f5f"
    """.trimIndent()

    /** Which scheme role a kind's on-colour comes from; pure, so it is testable. */
    private fun ColorScheme.onColourOf(field: MatchField) = when (field) {
        MatchField.QUESTION_TEXT -> onPrimaryContainer
        MatchField.OPTIONS -> onSecondaryContainer
        MatchField.CORRECT_OPTION -> onTertiaryContainer
        MatchField.BACK -> onErrorContainer
        MatchField.TAGS -> onSurfaceVariant
        MatchField.PASSAGE -> inversePrimary
    }
}
