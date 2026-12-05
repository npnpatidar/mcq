package com.mcqapp

import com.mcqapp.domain.MatchField
import com.mcqapp.ui.browse.BrowseFilterState
import com.mcqapp.ui.search.SearchUiState
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchBrowseDefaultMatchFieldsTest {

    @Test
    fun searchFreshDefaultIsQuestionTextAndCorrectOptionOnly() {
        assertEquals(
            setOf(MatchField.QUESTION_TEXT, MatchField.CORRECT_OPTION),
            SearchUiState().matchFields
        )
    }

    @Test
    fun browseFreshDefaultIsQuestionTextAndCorrectOptionOnly() {
        assertEquals(
            setOf(MatchField.QUESTION_TEXT, MatchField.CORRECT_OPTION),
            BrowseFilterState().matchFields
        )
    }
}
