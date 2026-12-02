package com.mcqapp

import com.mcqapp.data.local.TagCount
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.editor.tagSuggestions
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The editor's tag dropdown must match by the app's folded identity, with a
 * folded prefix outranking a folded substring. Pure JVM: no Compose, no Room.
 */
class TagSuggestionsTest {

    private fun tagCount(tag: String, count: Int = 1): TagCount =
        TagCount(tag, TagNormalizer.fold(tag), count)

    @Test
    fun `a blank query offers nothing`() {
        val catalogue = listOf(tagCount("Photosynthesis"))
        // Documented choice: focus must not dump the catalogue over the form;
        // the Add button remains the way to enter a brand-new tag.
        assertEquals(emptyList<TagCount>(), tagSuggestions(catalogue, ""))
        assertEquals(emptyList<TagCount>(), tagSuggestions(catalogue, "   "))
    }

    @Test
    fun `a folded prefix outranks a substring even when the substring is more used`() {
        val catalogue = listOf(
            tagCount("x photosynthesis y", 20), // substring, most used
            tagCount("Photosynthesis", 2) // prefix, authored spelling
        )
        assertEquals(
            listOf("Photosynthesis", "x photosynthesis y"),
            tagSuggestions(catalogue, "photo").map { it.tag }
        )
    }

    @Test
    fun `matching ignores case and surrounding whitespace and keeps authored spelling`() {
        val catalogue = listOf(tagCount("Machine Learning", 3), tagCount("DART", 2))
        assertEquals(
            listOf("Machine Learning"),
            tagSuggestions(catalogue, "  mAcHINE  ").map { it.tag }
        )
        assertEquals(listOf("DART"), tagSuggestions(catalogue, " daRt ").map { it.tag })
    }

    @Test
    fun `two spellings of one folded tag are offered once`() {
        val catalogue = listOf(
            TagCount("Java", "java", 4),
            TagCount("JAVA", "java", 3)
        )
        assertEquals(listOf("Java"), tagSuggestions(catalogue, "java").map { it.tag })
    }

    @Test
    fun `within one group the catalogue order is kept and the list is bounded`() {
        val catalogue = listOf(
            tagCount("alpha one", 5),
            tagCount("alpha two", 4),
            tagCount("alpha three", 3)
        )
        assertEquals(
            listOf("alpha one", "alpha two"),
            tagSuggestions(catalogue, "alpha", limit = 2).map { it.tag }
        )
    }
}
