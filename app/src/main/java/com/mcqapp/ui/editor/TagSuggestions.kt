package com.mcqapp.ui.editor

import com.mcqapp.data.local.TagCount
import com.mcqapp.domain.TagNormalizer

/** Short pause after a keystroke before the debounced suggestion read runs. */
internal const val TAG_SUGGEST_DEBOUNCE_MS = 150L

/** At most this many suggestions are shown: most used first, prefix before substring. */
private const val DEFAULT_SUGGESTION_LIMIT = 6

/**
 * Matches the paper's tag catalogue against what the learner has typed, using
 * the app's folded identity (`TagNormalizer.fold`: trimmed, lowercase). Every
 * prefix match comes before any substring match; within one group the
 * catalogue's order (most used first, then folded name) is kept, so a popular
 * substring never outranks a prefix the learner started to write.
 *
 * A blank query offers nothing: focus alone must not drop the whole catalogue
 * over the form, and the typed draft is never rewritten by this function.
 * The authored spelling in [TagCount.tag] is what a pick writes through
 * `EditorViewModel.addTag`, which still owns the folded dedupe rule.
 */
internal fun tagSuggestions(
    catalogue: List<TagCount>,
    query: String,
    limit: Int = DEFAULT_SUGGESTION_LIMIT
): List<TagCount> {
    val needle = TagNormalizer.fold(query)
    if (needle.isEmpty() || limit <= 0) return emptyList()
    val distinct = catalogue.distinctBy { it.tagFolded }
    val prefixes = ArrayList<TagCount>()
    val substrings = ArrayList<TagCount>()
    for (tag in distinct) {
        when {
            tag.tagFolded.startsWith(needle) -> prefixes += tag
            needle in tag.tagFolded -> substrings += tag
        }
    }
    return (prefixes + substrings).take(limit)
}
