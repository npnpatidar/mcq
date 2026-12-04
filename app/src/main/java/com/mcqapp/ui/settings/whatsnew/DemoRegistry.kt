package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mcqapp.BuildConfig
import com.mcqapp.R

/**
 * One feature demo card on the What's new page.
 *
 * Each demo lives in its own *Demo.kt file and owns its own per-demo string
 * resources (`strings_demo_<id>.xml` / `strings_demo_<id>_hi.xml`) so new demos
 * can be added in parallel without editing shared chrome or other demos.
 *
 * [id] is a stable slug used for test tags (`whats_new_demo_stage_<id>`).
 * [versionLabel] is the version label shown on the card; use a literal shipped
 * version for released features, or [BuildConfig.VERSION_NAME] for unreleased demos.
 */
internal data class DemoCardDef(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    @StringRes val demoDescriptionRes: Int,
    val versionLabel: String,
    val demo: @Composable (active: Boolean, modifier: Modifier) -> Unit,
)

/**
 * All what's-new demo cards, in display order (newest first).
 *
 * To add a demo in parallel: create `XxxDemo.kt` with a `@Composable` scene
 * that uses [DemoLoop]/[DemoTargets]/[DemoFinger], add its strings in new
 * `values/strings_demo_xxx.xml` and `values-hi/strings_demo_xxx_hi.xml` files,
 * then append one [DemoCardDef] entry here. No other existing demo file or
 * per-demo string file needs to change.
 */
internal fun demoCards(): List<DemoCardDef> = listOf(
    DemoCardDef(
        id = "hidden_cards",
        titleRes = R.string.demo_hidden_cards_title,
        bodyRes = R.string.demo_hidden_cards_body,
        demoDescriptionRes = R.string.demo_hidden_cards_demo_description,
        versionLabel = "0.0.82",
        demo = { active, modifier -> HiddenCardsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_check",
        titleRes = R.string.demo_study_check_title,
        bodyRes = R.string.demo_study_check_body,
        demoDescriptionRes = R.string.demo_study_check_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyCheckDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "guessing",
        titleRes = R.string.demo_guessing_title,
        bodyRes = R.string.demo_guessing_body,
        demoDescriptionRes = R.string.demo_guessing_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> GuessingDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_scope",
        titleRes = R.string.demo_study_scope_title,
        bodyRes = R.string.demo_study_scope_body,
        demoDescriptionRes = R.string.demo_study_scope_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyScopeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_bookmark",
        titleRes = R.string.demo_study_bookmark_title,
        bodyRes = R.string.demo_study_bookmark_body,
        demoDescriptionRes = R.string.demo_study_bookmark_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyBookmarkDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "flashcard_reveal",
        titleRes = R.string.demo_flashcard_reveal_title,
        bodyRes = R.string.demo_flashcard_reveal_body,
        demoDescriptionRes = R.string.demo_flashcard_reveal_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> FlashcardRevealDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "grade_intervals",
        titleRes = R.string.demo_grade_intervals_title,
        bodyRes = R.string.demo_grade_intervals_body,
        demoDescriptionRes = R.string.demo_grade_intervals_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> GradeIntervalsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "dwell_pause",
        titleRes = R.string.demo_dwell_pause_title,
        bodyRes = R.string.demo_dwell_pause_body,
        demoDescriptionRes = R.string.demo_dwell_pause_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DwellPauseDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "session_summary",
        titleRes = R.string.demo_session_summary_title,
        bodyRes = R.string.demo_session_summary_body,
        demoDescriptionRes = R.string.demo_session_summary_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> SessionSummaryDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "break_reminder",
        titleRes = R.string.demo_break_reminder_title,
        bodyRes = R.string.demo_break_reminder_body,
        demoDescriptionRes = R.string.demo_break_reminder_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BreakReminderDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "why_this_card",
        titleRes = R.string.demo_why_this_card_title,
        bodyRes = R.string.demo_why_this_card_body,
        demoDescriptionRes = R.string.demo_why_this_card_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> WhyThisCardDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "tricky_drill",
        titleRes = R.string.demo_tricky_drill_title,
        bodyRes = R.string.demo_tricky_drill_body,
        demoDescriptionRes = R.string.demo_tricky_drill_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TrickyDrillDemo(active = active, modifier = modifier) },
    ),
)
