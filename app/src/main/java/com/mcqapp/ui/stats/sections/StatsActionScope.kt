package com.mcqapp.ui.stats.sections

import com.mcqapp.domain.TestPlan
import com.mcqapp.domain.TestType
import com.mcqapp.domain.stats.CardReference
import com.mcqapp.domain.stats.GroupRetention

/**
 * The arguments a Statistics drill-down hands to the existing Study/Test
 * routes. Kept as plain data so the scope a row chooses is testable without
 * Compose, navigation or a database; the route builders are the only place
 * that encodes ids.
 *
 * Study and Test share the paper/category/tag axes. `testType`/`testVariant`
 * carry the bounded-Test selector a tag bar needs; a card or category bar
 * leaves them blank and keeps the legacy route shape.
 */
internal data class StatsActionScope(
    val paperId: String,
    val categoryIds: List<String> = emptyList(),
    val tag: String = "",
    val leechesOnly: Boolean = false,
    val mistakes: Boolean = false,
    val testType: String = "",
    val testVariant: String = ""
) {
    fun studyRoute(): String = com.mcqapp.ui.navigation.studyRoute(
        paperId = paperId,
        categoryIds = categoryIds,
        leechesOnly = leechesOnly,
        tag = tag,
        mistakes = mistakes
    )

    fun testRoute(): String = com.mcqapp.ui.navigation.testRoute(
        paperId = paperId,
        categoryIds = categoryIds,
        mistakes = mistakes,
        // A present type with count=0 is refused by TestViewModel; only a
        // blank type is a legacy deep link. Give every Stats action a real
        // requested length so a Retest tap can actually start.
        count = TestPlan.DEFAULT_LENGTH,
        type = testType,
        variant = testVariant
    )

    companion object {
        /**
         * A ranked card opens on its paper. Neither [studyRoute] nor [testRoute]
         * has a question argument: the narrowest scope the destinations support
         * is the paper that owns the card, so that is what the action carries.
         */
        fun fromCard(ref: CardReference): StatsActionScope =
            StatsActionScope(paperId = ref.paperId)

        /** A group bar within the selected paper, scoped to that paper. */
        fun fromPaper(paperId: String): StatsActionScope =
            StatsActionScope(paperId = paperId)

        /**
         * A tag bar. The aggregator keys tag retention by the stored tag's
         * display spelling (`question_tags.tag`), not its folded identity, and
         * both destinations fold that value again before querying — so the
         * bar's label is the right value to hand them.
         */
        fun fromTag(row: GroupRetention, paperId: String): StatsActionScope =
            StatsActionScope(
                paperId = paperId,
                tag = row.label,
                testType = TestType.TAG.name,
                testVariant = row.label
            )

        /**
         * A category bar. Category labels are titles, not ids, and the routes
         * take ids: the caller resolves one id from a card inside the bar and
         * passes it here instead of guessing from the label.
         */
        fun fromCategory(paperId: String, categoryId: String): StatsActionScope =
            StatsActionScope(paperId = paperId, categoryIds = listOf(categoryId))
    }
}

/** The two destinations a Statistics finding can lead to. */
internal enum class StatsAction { STUDY, RETEST }
