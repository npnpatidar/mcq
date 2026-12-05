package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Source-level pins for the ONE shared search resolution in SearchViewModel.
 *
 * The header count ([com.mcqapp.ui.search.SearchViewModel.resultCount]) and the
 * bulk action's count ([com.mcqapp.ui.search.SearchViewModel.bulkSummary])
 * used to be TWO independent walks of the same committed flow: the header
 * resolved each committed request sequentially (a `transform`, so it lagged
 * behind a narrowed request and could paint the previous request's exact
 * total beside the new label), while the summary resolved only the newest one
 * (`mapLatest`). The bulk action compounded it by reading the newest request
 * out of `committed.replayCache` — a cache read, not a contract.
 *
 * Both numbers are now read from the one `resolved` declaration: `resultCount`
 * waits for that resolution to be for the request it is showing before it
 * publishes an exact total, `bulkSummary` publishes only while the resolution
 * still belongs to the current committed request, and `launchBulkBookmark`
 * names its request from the `lastCommitted` value. These pins fail on the
 * pre-fix shape (no `resolved` at all, a second `searchCount` walk inside
 * `resultCount` under a sequential `transform` rather than `flatMapLatest`,
 * a direct `summaryOf` walk inside `bulkSummary`, and the bare
 * replay-cache read in `launchBulkBookmark`); the behavioural half of the
 * contract — a settled broad query and a narrowed token never disagreeing —
 * is pinned against the real repository in `BulkSummaryRaceTest`.
 */
class SearchResolutionFlowStructureTest {

    private val source = File("src/main/java/com/mcqapp/ui/search/SearchViewModel.kt").readText()

    private fun occurrences(haystack: String, needle: String): Int =
        Regex(Regex.escape(needle)).findAll(haystack).count()

    /**
     * The text after the first [marker] and before the first [endMarker] after
     * it — how the sibling structure tests slice one declaration out of a file.
     * A missing marker yields a section the assertions below reject, so a
     * renamed or deleted declaration fails here rather than passing vacuously.
     */
    private fun sectionAfter(marker: String, endMarker: String): String {
        assertTrue("marker not found: $marker", marker in source)
        val afterMarker = source.substringAfter(marker)
        assertTrue("end marker not found after $marker: $endMarker", endMarker in afterMarker)
        return afterMarker.substringBefore(endMarker)
    }

    // --- the sections under test, sliced at the declarations around them ----

    /** The `resolved` declaration, up to the `resultCount` declaration. */
    private val resolvedSection: String
        get() = sectionAfter("private val resolved:", "val resultCount:")

    /** The `resultCount` declaration, up to the paging-source holder. */
    private val resultCountSection: String
        get() = sectionAfter("val resultCount:", "private val invalidationRelay")

    /** The `bulkSummary` declaration, up to the one walk behind `resolved`. */
    private val bulkSummarySection: String
        get() = sectionAfter("val bulkSummary:", "private suspend fun summaryOf")

    /** The one walk behind `resolved`, up to the epoch-bump helper. */
    private val summaryOfSection: String
        get() = sectionAfter("private suspend fun summaryOf", "private fun bookmarkEpochChanged")

    /** `launchBulkBookmark`, up to the ViewModel's init block. */
    private val launchBulkBookmarkSection: String
        get() = sectionAfter("private fun launchBulkBookmark(", "\n    init {")

    /**
     * Exactly one `resolved` declaration exists, and both published numbers
     * are read from it: `resultCount` waits for the resolution of the request
     * it is showing and publishes that resolution's total as its exact count;
     * `bulkSummary` publishes a resolution's numbers only while they still
     * belong to the current committed request. The pre-fix shape had no
     * `resolved` declaration at all and fails every assertion here.
     */
    @Test
    fun bothNumbersDeriveFromTheOneSharedResolvedDeclaration() {
        assertEquals(
            "there must be exactly one shared resolution declaration",
            1,
            occurrences(source, "private val resolved:")
        )
        assertEquals(
            "the shared resolution must be a single StateFlow<ResolvedSearch?>",
            1,
            occurrences(source, "StateFlow<ResolvedSearch?>")
        )
        assertTrue(
            "the shared resolution must re-resolve only the newest committed request",
            "combine(committed, bookmarkEpoch)" in resolvedSection &&
                "summaryOf(request)" in resolvedSection
        )

        assertTrue(
            "resultCount must wait for the shared resolution of its own request",
            "resolved.first {" in resultCountSection &&
                "it.request == request" in resultCountSection
        )
        assertTrue(
            "resultCount's exact total must be the shared resolution's total",
            "SearchCount(settled.total, true)" in resultCountSection
        )

        assertTrue(
            "bulkSummary must combine the committed request with the shared resolution",
            "resolved" in bulkSummarySection
        )
        assertTrue(
            "bulkSummary must publish only while the resolution is the current request's",
            "takeIf { it.request == request }" in bulkSummarySection
        )
        assertTrue(
            "bulkSummary's total must be the shared resolution's total",
            "BulkBookmarkSummary(settled.total, settled.bookmarked)" in bulkSummarySection
        )
    }

    /**
     * Superseded walks are cancelled, not queued behind. `resolved` resolves
     * only the newest committed request via `mapLatest`, and `resultCount`'s
     * bounded pass likewise runs under `flatMapLatest`, so a request arriving
     * mid-walk cancels the walk it supersedes instead of publishing behind the
     * newer request. Both checks are section-scoped (a whole-file search would
     * false-pass on `pagingData`'s `flatMapLatest` and on import lines): the
     * pre-fix shape had no `resolved` declaration at all and its `resultCount`
     * used a sequential `transform`, so both assertions fail there.
     */
    @Test
    fun supersededWalksAreCancelledByTheLatestOperators() {
        assertTrue(
            "the shared resolution must cancel superseded walks with mapLatest",
            ".mapLatest" in resolvedSection
        )
        assertTrue(
            "resultCount must cancel superseded bounded walks with flatMapLatest",
            ".flatMapLatest" in resultCountSection
        )
    }

    /**
     * Neither published number walks the result set itself. The only
     * `searchIds` walk that feeds a number is the one inside `summaryOf`
     * behind `resolved` (the other walk, in `launchBulkBookmark`, feeds the
     * write itself and reads no label), and the unbounded `searchCount` walk
     * that used to sit inside `resultCount` is gone from the ViewModel: the
     * bounded first pass (`searchCountBounded`) is the only count walk left
     * beside it, and it feeds no exact total.
     */
    @Test
    fun neitherNumberWalksTheResultSetItself() {
        assertTrue(
            "resultCount must not walk the ids itself",
            "searchIds(" !in resultCountSection
        )
        assertTrue(
            "resultCount must not run its own unbounded exact walk",
            "repository.searchCount(" !in resultCountSection
        )
        assertTrue(
            "bulkSummary must not walk the ids itself",
            "searchIds(" !in bulkSummarySection
        )
        assertTrue(
            "bulkSummary must not resolve through its own summaryOf walk",
            "summaryOf(" !in bulkSummarySection
        )
        assertEquals(
            "the unbounded exact searchCount walk must be gone from the ViewModel",
            0,
            occurrences(source, "repository.searchCount(")
        )
        assertTrue(
            "the one walk behind resolved must be summaryOf's id walk",
            "repository.searchIds(" in summaryOfSection
        )
        assertEquals(
            "exactly two id walks may remain: summaryOf's (feeding resolved) and " +
                "launchBulkBookmark's (feeding the write)",
            2,
            occurrences(source, "repository.searchIds(")
        )
    }

    /**
     * The bulk action names the set it is about to write from the
     * `lastCommitted` value — a StateFlow the action can read even before the
     * shared resolution has answered — never by reaching into the committed
     * SharedFlow's replay cache. The pre-fix read fails both assertions.
     */
    @Test
    fun launchBulkBookmarkDoesNotReadTheCommittedReplayCache() {
        assertEquals(
            "lastCommitted must be declared exactly once",
            1,
            occurrences(source, "private val lastCommitted:")
        )
        assertTrue(
            "launchBulkBookmark must not read committed.replayCache",
            "replayCache" !in launchBulkBookmarkSection
        )
        assertTrue(
            "launchBulkBookmark must name its request from the lastCommitted value",
            "lastCommitted.value" in launchBulkBookmarkSection
        )
    }
}
