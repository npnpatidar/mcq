package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure-JVM source guard for the two user-facing Bookmarks exports (the SAF
 * save and the share handoff) — the call sites the behaviour tests cannot see,
 * because those tests call `PaperExporter.exportStream` directly. It pins the
 * explicit scheduling intent at both sites so a future default flip, or one
 * call site losing its opt-in, cannot change exported decks unnoticed while
 * every APKG test stays green.
 *
 * BEHAVIOUR: both Bookmarks export paths — the SAF save and the share handoff —
 * explicitly opt into FSRS scheduling with `includeScheduling = true`, and the
 * `exportStream` call count stays exactly two.
 *
 * Runs on the ARM64 host too: it only reads source, no SQLite.
 */
class BookmarkExportSchedulingGuardTest {

    private val bookmarksViewModel by lazy {
        File("src/main/java/com/mcqapp/ui/history/BookmarksViewModel.kt").readText()
    }

    @Test
    fun bothBookmarksExportStreamCallSitesPassIncludeScheduling() {
        // Count first: a loose "contains" would still pass with only one of
        // the two call sites pinned.
        val callSites = Regex("""\.exportStream\(""").findAll(bookmarksViewModel).toList()
        assertEquals(
            "exactly the SAF save and the share handoff may call exportStream",
            2,
            callSites.size
        )
        callSites.forEachIndexed { index, match ->
            val from = match.range.first
            val to = callSites.getOrNull(index + 1)?.range?.first ?: bookmarksViewModel.length
            val call = bookmarksViewModel.substring(from, to)
            assertTrue(
                "exportStream call #${index + 1} must opt into schedules: $call",
                "includeScheduling = true" in call
            )
        }
    }
}
