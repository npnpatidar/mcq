package com.mcqapp.domain

/**
 * In-list question search across a question's whole visible content, its tags,
 * its options and its back. Tables and formulas are searchable; inline markup is
 * not. Case-insensitive substring match; blank queries return everything.
 * (The DAO-level global search stays for cross-paper use; Browse filters
 * its already-loaded paper list so results compose with its chips.)
 *
 * The back is the explanation for a multiple-choice question and the answer for
 * a flashcard. It is searchable in the ALL and QUESTIONS scopes only: the
 * OPTIONS scope promises option texts, and a card's answer is not an option.
 */
object QuestionSearch {

    /** Where to look: question text (+tags), option texts, or both. */
    enum class Scope { ALL, QUESTION, OPTIONS }

    /**
     * The longest single alphanumeric run of the query, ORed into the SQL
     * prefilter beside the whole query.
     *
     * It exists because the prefilter once ran `LIKE` against
     * `questions.text`, which stores the elements *JSON* — markup included — so
     * a phrase whose words sat either side of a tag ("net <em>external</em>
     * force"), either side of two table cells, or across MathML tags was not
     * present there as a literal, and the row was discarded before [filter] ever
     * saw it.
     *
     * The prefilter now runs against the flattened `questions.searchText`
     * column ([List<ContentElement>.searchableText]), which already joins those
     * words with a single space, so the whole query normally matches on its own
     * and this is a cheap superset kept as a safety net. [filter] remains the
     * authority.
     */
    fun prefilterKey(query: String): String {
        val trimmed = query.trim()
        val runs = ALPHANUMERIC_RUN.findAll(trimmed)
            .map { it.value }
            .filter { it.length >= MIN_PREFILTER_RUN }
            .toList()
        return runs.maxByOrNull { it.length } ?: trimmed
    }

    private val ALPHANUMERIC_RUN = Regex("[\\p{L}\\p{N}]+")

    /** Below this a run matches almost everything, so fall back to the query. */
    private const val MIN_PREFILTER_RUN = 2

    /**
     * Escapes a user query for use inside a SQL `LIKE` pattern declared with
     * `ESCAPE '\'`. `%`, `_` and `\` lose their wildcard meaning, so the DAO
     * prefilter matches literally instead of overfetching every row that
     * happens to satisfy a user-typed wildcard.
     */
    fun escapeLike(query: String): String = buildString(query.length) {
        query.forEach { ch ->
            if (ch == '%' || ch == '_' || ch == '\\') append('\\')
            append(ch)
        }
    }

    fun filter(
        questions: List<Question>,
        query: String,
        scope: Scope = Scope.ALL,
        /** Passage id → its searchable text (title + body), for member matches. */
        passageBodies: Map<String, String> = emptyMap()
    ): List<Question> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return questions
        return questions.filter { question ->
            // searchableText, not text: text is textContent, which drops tables
            // and formulas and keeps inline markup.
            val inQuestion = question.elements.searchableText.lowercase().contains(q) ||
                question.tags.any { it.lowercase().contains(q) }
            val inOptions = question.options.any {
                it.elements.searchableText.lowercase().contains(q)
            }
            // A member is also found through its shared context (D7): the
            // passage body is not on the question, so the caller supplies it.
            val inPassage = question.passageId
                ?.let { passageBodies[it] }
                ?.lowercase()?.contains(q) == true
            // The back — a card's answer, an MCQ's explanation — is part of
            // what the learner reads, so ALL and QUESTIONS match it. It is NOT
            // an option, so the OPTIONS scope must not widen to it. The SQL
            // prefilter reads questions.backTextFolded for exactly these two
            // scopes; if this branch were missing, the prefilter's back-only
            // candidate would be dropped here and the hit would vanish.
            val inBack = question.explanationElements.searchableText.lowercase().contains(q)
            when (scope) {
                Scope.QUESTION -> inQuestion || inPassage || inBack
                Scope.OPTIONS -> inOptions
                Scope.ALL -> inQuestion || inOptions || inPassage || inBack
            }
        }
    }

    /**
     * The short "Answer: …" snippet a result row shows when [query] matched
     * this question's BACK and nowhere in what the row already previews, so a
     * back-only hit explains itself instead of looking like a false match.
     *
     * Null when the query is blank, does not occur in the back, or also occurs
     * in the stem, tags or an option — those rows already show why they
     * matched. The passage body is not checked here (the caller does not hand
     * it over); a member that also matches its passage may therefore carry a
     * snippet, which is harmless — the answer really does contain the query.
     *
     * Only a window around the match is returned, never the whole back: a back
     * can hold an inline image or a table, which the row must not try to render.
     *
     * The match is located on [flat]'s own indices with a per-character
     * case-insensitive compare. It deliberately does not search a lowercased
     * copy: case mapping is not length-preserving (`İ` lowercases to two
     * characters), so an index taken from that copy could point past the end of
     * the original and made the substring throw.
     */
    fun backSnippet(
        question: Question,
        query: String,
        maxChars: Int = BACK_SNIPPET_CHARS
    ): String? {
        val needle = query.trim()
        if (needle.isEmpty()) return null
        val back = question.explanationElements.searchableText
        if (back.isBlank()) return null
        // Collapse the flattened back to one line first, so a multi-line back
        // cannot split the matched phrase.
        val flat = WHITESPACE_RUN.replace(back, " ").trim()
        val at = indexOfIgnoreCase(flat, needle)
        if (at < 0) return null
        val q = needle.lowercase()
        if (question.elements.searchableText.lowercase().contains(q)) return null
        if (question.tags.any { it.lowercase().contains(q) }) return null
        if (question.options.any { it.elements.searchableText.lowercase().contains(q) }) return null
        val start = maxOf(0, at - maxChars / 3)
        val end = minOf(flat.length, start + maxChars)
        val body = flat.substring(start, end).trim()
        return (if (start > 0) ELLIPSIS else "") + body + (if (end < flat.length) ELLIPSIS else "")
    }

    /**
     * The index of [needle] in [haystack], compared character by character with
     * case folding and without allocating a second string. A lowercased copy can
     * be longer than its original (`İ` → two characters), so an index found
     * there must never be used to substring the original.
     */
    private fun indexOfIgnoreCase(haystack: String, needle: String): Int {
        if (needle.length > haystack.length) return -1
        for (start in 0..haystack.length - needle.length) {
            if (haystack.regionMatches(start, needle, 0, needle.length, ignoreCase = true)) {
                return start
            }
        }
        return -1
    }

    /** A back snippet's length; long enough to read, short enough for a row. */
    private const val BACK_SNIPPET_CHARS = 60
    private const val ELLIPSIS = "…"
    private val WHITESPACE_RUN = Regex("\\s+")

    /**
     * The "Uncategorized" filter: imports always assign a category, so
     * blank ids never occur — top-level questions land in a category
     * literally titled "Uncategorized". Both count.
     */
    fun filterUncategorized(
        questions: List<Question>,
        titlesByCategoryId: Map<String, String>
    ): List<Question> =
        questions.filter { q ->
            q.categoryId.isBlank() || titlesByCategoryId[q.categoryId] == "Uncategorized"
        }

    /** [filterUncategorized] over browse's lightweight refs. */
    fun filterUncategorizedRefs(
        questions: List<com.mcqapp.data.local.QuestionRef>,
        titlesByCategoryId: Map<String, String>
    ): List<com.mcqapp.data.local.QuestionRef> =
        questions.filter { q ->
            q.categoryId.isBlank() || titlesByCategoryId[q.categoryId] == "Uncategorized"
        }

    /**
     * A cross-paper hit: the question plus where it lives, and where the term
     * was found in it (SQL-computed, see [MatchField]).
     *
     * [matchKind] is null only for hits built without a query — the plain
     * [attach] path, which is not a search result — so a default of null keeps
     * every existing caller compiling.
     */
    data class Hit(
        val question: Question,
        val paperId: String,
        val paperTitle: String,
        val matchKind: MatchField? = null
    )

    /** Attaches provenance; questions from deleted papers/categories drop out. */
    fun attach(
        questions: List<Question>,
        paperByCategoryId: Map<String, Pair<String, String>>
    ): List<Hit> = questions.mapNotNull { q ->
        val (paperId, paperTitle) = paperByCategoryId[q.categoryId] ?: return@mapNotNull null
        Hit(q, paperId, paperTitle)
    }
}

/**
 * The six places a search term can be found, and the one place a result
 * says it was found — the same six on both the "match in" chips and the
 * per-result label.
 *
 * [code] is the value the SQL `CASE` writes into the `matchKind` column, so a
 * row's label is *computed by the query* rather than guessed from rendered
 * text: a hit whose only occurrence is a wrong answer option is stamped
 * [OPTIONS] even though the stem never mentions the word. The codes are in
 * PRIORITY order, which is the order the `CASE` arms are written in — the
 * first matching arm wins, so a row that has the term in more than one place
 * is labelled by the most informative one. A correct option therefore outranks
 * "some option": a question whose right answer carries the term AND whose
 * distractor carries it is an answer-key hit, and losing that to the distractor
 * would hide the one signal worth showing.
 *
 * Zero is reserved for "nothing matched" (and for rows that are not a search
 * result at all), which keeps the Kotlin default on
 * [com.mcqapp.data.local.QuestionRef.matchKind] honest for the unfiltered
 * paths.
 *
 * The enum's own order is NOT the chip order: its codes are the SQL priority
 * above, so [CORRECT_OPTION] precedes [OPTIONS] here while the owner's chip
 * order puts All options before Correct option. The UI renders the chips from
 * an explicit display-ordered list instead of [entries]; keep the two orders
 * independent so a CASE-arm change cannot silently reorder the controls.
 */
enum class MatchField(val code: Int) {
    QUESTION_TEXT(1),
    CORRECT_OPTION(2),
    OPTIONS(3),
    BACK(4),
    TAGS(5),
    PASSAGE(6);

    companion object {
        val All: Set<MatchField> = entries.toSet()

        /**
         * Fresh-search default: question text and the correct option. A narrower
         * default than [All] keeps the first results focused on what the learner
         * asked for; "All six" still selects every field. Shared by Search and
         * Browse so the two surfaces never drift.
         */
        val Default: Set<MatchField> = setOf(QUESTION_TEXT, CORRECT_OPTION)

        /**
         * The value the SQL writes when nothing matched: a blank query, a row
         * that is not a search result at all, or a row the prefilter kept only
         * through its fragment arm where the whole-query `LIKE` the CASE tests
         * found nothing to name. Named so a call site reads
         * [NO_MATCH] rather than a bare `0`.
         */
        const val NO_MATCH = 0

        /**
         * The field whose [code] the query computed; null for [NO_MATCH], which
         * is the caller's signal to render no pill rather than to guess one.
         */
        fun of(code: Int): MatchField? =
            if (code == NO_MATCH) null else entries.firstOrNull { it.code == code }
    }
}

/**
 * The six 0/1 bind flags the search queries read, so one statement serves
 * every chip combination instead of a rebuilt query per combination.
 *
 * Every flag defaults to 1 (on), which is what makes the defaults
 * reproduce today's hits exactly: all six fields on is the behaviour the
 * queries had before they were parameterised.
 */
data class MatchFieldFlags(
    val questionText: Int = 1,
    val options: Int = 1,
    val correctOption: Int = 1,
    val back: Int = 1,
    val tags: Int = 1,
    val passage: Int = 1
) {
    companion object {
        /** The selected set as bind flags; an empty set matches nothing. */
        fun of(fields: Set<MatchField>): MatchFieldFlags = MatchFieldFlags(
            questionText = if (MatchField.QUESTION_TEXT in fields) 1 else 0,
            options = if (MatchField.OPTIONS in fields) 1 else 0,
            correctOption = if (MatchField.CORRECT_OPTION in fields) 1 else 0,
            back = if (MatchField.BACK in fields) 1 else 0,
            tags = if (MatchField.TAGS in fields) 1 else 0,
            passage = if (MatchField.PASSAGE in fields) 1 else 0
        )

        fun of(vararg fields: MatchField): MatchFieldFlags = of(fields.toSet())
    }
}

/** True for the two option-text fields — [OPTIONS] is their superset. */
val MatchField.isOptionText: Boolean
    get() = this == MatchField.OPTIONS || this == MatchField.CORRECT_OPTION

/**
 * The [Scope] the ticked fields are a subset of, so the in-memory filter
 * can never reject a row the SQL prefilter already accepted for them.
 *
 * This is what replaced the old All / Questions / Options chip row: those
 * three ARE preset selections of the six fields (All = every field,
 * Questions = everything but the option texts, Options = the option texts
 * alone), so the row was the same choice expressed three ways at once.
 * With the six ticks in one place there is only one control to read, and
 * the scope is derived from it rather than set beside it.
 *
 * Every non-empty selection maps to one that contains it, so
 * `SQL(fields) ∩ filter(scopeFor(fields))` is exactly the rows the ticked
 * fields match — the memory filter is the authority's superset, the SQL
 * the narrower prefilter, and neither can drop a hit.
 */
fun scopeFor(fields: Set<MatchField>): QuestionSearch.Scope = when {
    // Nothing ticked: the SQL returns no candidates anyway, so the scope
    // is irrelevant; QUESTION is the cheapest valid answer.
    fields.isEmpty() -> QuestionSearch.Scope.QUESTION
    fields.all { it.isOptionText } -> QuestionSearch.Scope.OPTIONS
    fields.none { it.isOptionText } -> QuestionSearch.Scope.QUESTION
    else -> QuestionSearch.Scope.ALL
}

/**
 * Which prefilter query serves the ticked fields: the options-only one when
 * only option texts are wanted, the no-options union when none are, and the
 * full union otherwise. With all six ticked this is the full union, which
 * is exactly the pre-parameterised default's query.
 */
fun searchQueryFor(fields: Set<MatchField>): SearchQueryKind = when {
    fields.isEmpty() -> SearchQueryKind.NO_OPTIONS
    fields.all { it.isOptionText } -> SearchQueryKind.OPTIONS_ONLY
    fields.none { it.isOptionText } -> SearchQueryKind.NO_OPTIONS
    else -> SearchQueryKind.ALL
}

/** The three prefilter statements, named for what they test. */
enum class SearchQueryKind { OPTIONS_ONLY, NO_OPTIONS, ALL }
