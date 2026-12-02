package com.mcqapp.ui.tags

import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.domain.TestPlan
import com.mcqapp.domain.TestType
import com.mcqapp.ui.navigation.browseRoutePure
import com.mcqapp.ui.navigation.studyRoutePure
import com.mcqapp.ui.navigation.testRoutePure

/**
 * The scope one Tags row hands to an action: the paper the learner picked in
 * the breakdown sheet, and the census row's folded tag identity.
 *
 * All three destinations need a paper id, so there is deliberately no
 * "aggregate" action: the per-paper breakdown row is the selector. The query
 * string itself stays all-papers, exactly as the owner chose.
 */
internal data class TagPaperScope(val paperId: String, val foldedTag: String)

/**
 * Test samples multiple-choice questions only: a paper row whose tagged
 * questions are all flashcards gets a disabled Test action and a short reason.
 * Study and Browse stay available for the same row.
 */
internal val TagPaperCount.canStartTest: Boolean get() = mcqCount > 0

/**
 * The three actions on a Tags breakdown row. These call the same shared
 * `*With` constructions that back `browseRoute`, `studyRoute` and `testRoute`,
 * with the pure encoder injected so the exact URL is testable on the ARM64
 * host as well as CI. No route shape is new.
 */
internal object TagActionRoutes {
    fun study(scope: TagPaperScope): String =
        studyRoutePure(paperId = scope.paperId, tag = scope.foldedTag)

    fun test(scope: TagPaperScope): String = testRoutePure(
        paperId = scope.paperId,
        type = TestType.TAG.name,
        // A present type with count=0 is refused by TestViewModel; this is the
        // same startable length Stats' tag-retest action uses.
        count = TestPlan.DEFAULT_LENGTH,
        variant = scope.foldedTag
    )

    fun browse(scope: TagPaperScope): String =
        browseRoutePure(paperId = scope.paperId, tag = scope.foldedTag)
}
