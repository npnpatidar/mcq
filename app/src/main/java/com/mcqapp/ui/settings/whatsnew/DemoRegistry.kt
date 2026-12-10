package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mcqapp.BuildConfig
import com.mcqapp.R

/** Feature area a demo belongs to. Used to group demos into browsable sections. */
internal enum class DemoCategory(@StringRes val titleRes: Int) {
    STUDY(R.string.whats_new_category_study),
    BROWSE(R.string.whats_new_category_browse),
    LIBRARY(R.string.whats_new_category_library),
    EDITOR(R.string.whats_new_category_editor),
    TEST(R.string.whats_new_category_test),
    PROGRESS_SETTINGS(R.string.whats_new_category_progress_settings),
}

/** One section: a category and the demos that belong to it, in display order. */
internal data class DemoSection(
    val category: DemoCategory,
    val demos: List<DemoCardDef>,
)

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
    val category: DemoCategory,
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
 *
 * ## Section rule (owner decision, 2026-12-06)
 *
 * **A section names the learner's task, not the screen that carries it.** The
 * three cards below sit with the task the learner is trying to do, even
 * though the app opens the feature from somewhere else, and they stay where
 * they are by owner decision — this list is the record of that ruling, so no
 * future edit "corrects" them into a screen-literal grouping:
 *
 * - `study_bookmarks` stays in STUDY. Its screen is Bookmarks
 *   (`ui/history/BookmarksScreen.kt`) and the only menu entry for it is in
 *   the Library drawer (`ui/library/LibraryScreen.kt`). The task a learner
 *   comes here for is studying bookmarked cards, which is Study's job.
 * - `passages_manager` stays in BROWSE. The Library drawer opens the manager
 *   (`ui/library/LibraryScreen.kt` navigates to `passages`); the Browse entry
 *   edits one passage (`ui/browse/BrowseScreen.kt`). Browsing passages is
 *   what the learner is doing.
 * - `backup_restore` stays in LIBRARY. Its real screen is a Settings section
 *   (`ui/settings/SettingsScreen.kt` renders `BackupDataSection`). Keeping
 *   a copy of the data is a Library task.
 *
 * The consequence is deliberate and documented: a card's section is **not**
 * a claim about where the app routes it, so no test compares a card's
 * category with the real screen's area. What is pinned instead is the
 * owner's ruling, by
 * `WhatsNewDemoParityTest.theThreeCardsWhoseScreenLivesElsewhereKeepTheirTaskSection`.
 *
 * ## Scene height rule
 *
 * Every demo plays in the one fixed stage: a single height computed once per
 * screen in `WhatsNewScreen` — the viewport height minus the section chrome,
 * the tallest card's compact one-row strip (badge pill, version and
 * single-line title side by side), the fixed `BODY_STRIP_HEIGHT` body strip
 * (about two visible body lines) and DemoPage's two remaining 10 dp gaps,
 * clamped to 280–1400 dp — plumbed to every card at the pager page's full
 * width, so the stage fills the screen. The card body sits in its
 * fixed-height scroll strip below the stage and scrolls there for longer
 * texts, so no card's texts can squeeze it: the stage is never squeezed.
 * Fixed-height children cannot squeeze, so below about a 440 dp viewport —
 * where the 280 dp floor binds — strip, stage and body strip together
 * overflow the pager and clip at its bottom; that floor case is accepted
 * rather than reintroducing per-card variance in the stage height. The
 * scene is measured exactly at that size and drawn at the app's own text
 * size — never scaled to fit, so no step, phase or locale can change a
 * demo's width. See `FixedSizeDemo`'s KDoc (`WhatsNewScreen.kt`) for the
 * rule and `WhatsNewDemoParityTest` for the guard. Content taller than the
 * stage scrolls inside the scene instead of clipping or shrinking: the
 * scene wraps exactly the region that scrolls on the real screen in a
 * `DemoScroll` viewport (`Modifier.viewport(scroll)`, driven by
 * `scrollToTarget` before the finger re-reads its target) and keeps the
 * chrome outside that region fixed. A real dialog's own list cap stays a
 * legitimate sub-viewport bound inside the fixed stage. Content
 * that does not fit must scroll in its real region or be trimmed with
 * the trim documented in the scene; undocumented overflow clips
 * visibly (audit-forcing).
 *
 * ## String rules
 *
 * Each demo owns its string pair: every `demo_<id>_*` name a scene reads is
 * declared in that demo's own `strings_demo_<id>.xml` (and its Hindi pair)
 * and in no other demo's file. Both sides are pinned by
 * `WhatsNewDemoParityTest.everySceneReadsOnlyItsOwnDemoStrings` (the read
 * side, per scene) and `WhatsNewDemoParityTest.noDemoStringNameIsDeclaredInAnotherDemosFile`
 * (the declaration side, per name). A new card's `demo_<id>_demo_description`
 * opens with "Live demo:" — the wording the 45 released cards use; the six
 * "Animation:" cards and the one one-off opening are copy in the per-demo
 * string files, which their own area owns.
 */
internal fun demoCards(): List<DemoCardDef> = listOf(
    DemoCardDef(
        id = "hidden_cards",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_hidden_cards_title,
        bodyRes = R.string.demo_hidden_cards_body,
        demoDescriptionRes = R.string.demo_hidden_cards_demo_description,
        versionLabel = "0.0.82",
        demo = { active, modifier -> HiddenCardsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_check",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_study_check_title,
        bodyRes = R.string.demo_study_check_body,
        demoDescriptionRes = R.string.demo_study_check_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyCheckDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "guessing",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_guessing_title,
        bodyRes = R.string.demo_guessing_body,
        demoDescriptionRes = R.string.demo_guessing_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> GuessingDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_scope",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_study_scope_title,
        bodyRes = R.string.demo_study_scope_body,
        demoDescriptionRes = R.string.demo_study_scope_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyScopeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_bookmark",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_study_bookmark_title,
        bodyRes = R.string.demo_study_bookmark_body,
        demoDescriptionRes = R.string.demo_study_bookmark_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyBookmarkDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "flashcard_reveal",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_flashcard_reveal_title,
        bodyRes = R.string.demo_flashcard_reveal_body,
        demoDescriptionRes = R.string.demo_flashcard_reveal_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> FlashcardRevealDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "grade_intervals",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_grade_intervals_title,
        bodyRes = R.string.demo_grade_intervals_body,
        demoDescriptionRes = R.string.demo_grade_intervals_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> GradeIntervalsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "dwell_pause",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_dwell_pause_title,
        bodyRes = R.string.demo_dwell_pause_body,
        demoDescriptionRes = R.string.demo_dwell_pause_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DwellPauseDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "session_summary",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_session_summary_title,
        bodyRes = R.string.demo_session_summary_body,
        demoDescriptionRes = R.string.demo_session_summary_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> SessionSummaryDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "break_reminder",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_break_reminder_title,
        bodyRes = R.string.demo_break_reminder_body,
        demoDescriptionRes = R.string.demo_break_reminder_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BreakReminderDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "why_this_card",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_why_this_card_title,
        bodyRes = R.string.demo_why_this_card_body,
        demoDescriptionRes = R.string.demo_why_this_card_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> WhyThisCardDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "tricky_drill",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_tricky_drill_title,
        bodyRes = R.string.demo_tricky_drill_body,
        demoDescriptionRes = R.string.demo_tricky_drill_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TrickyDrillDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "browse_search",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_browse_search_title,
        bodyRes = R.string.demo_browse_search_body,
        demoDescriptionRes = R.string.demo_browse_search_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BrowseSearchDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "match_in_fields",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_match_in_fields_title,
        bodyRes = R.string.demo_match_in_fields_body,
        demoDescriptionRes = R.string.demo_match_in_fields_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> MatchInFieldsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "global_search",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_global_search_title,
        bodyRes = R.string.demo_global_search_body,
        demoDescriptionRes = R.string.demo_global_search_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> GlobalSearchDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "bookmark_browse",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_bookmark_browse_title,
        bodyRes = R.string.demo_bookmark_browse_body,
        demoDescriptionRes = R.string.demo_bookmark_browse_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BookmarkBrowseDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "category_scope",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_category_scope_title,
        bodyRes = R.string.demo_category_scope_body,
        demoDescriptionRes = R.string.demo_category_scope_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> CategoryScopeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "selection_bulk",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_selection_bulk_title,
        bodyRes = R.string.demo_selection_bulk_body,
        demoDescriptionRes = R.string.demo_selection_bulk_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> SelectionBulkDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "bulk_move_copy",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_bulk_move_copy_title,
        bodyRes = R.string.demo_bulk_move_copy_body,
        demoDescriptionRes = R.string.demo_bulk_move_copy_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BulkMoveCopyDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "delete_undo",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_delete_undo_title,
        bodyRes = R.string.demo_delete_undo_body,
        demoDescriptionRes = R.string.demo_delete_undo_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DeleteUndoDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "export_share",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_export_share_title,
        bodyRes = R.string.demo_export_share_body,
        demoDescriptionRes = R.string.demo_export_share_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ExportShareDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "duplicate_merge",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_duplicate_merge_title,
        bodyRes = R.string.demo_duplicate_merge_body,
        demoDescriptionRes = R.string.demo_duplicate_merge_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DuplicateMergeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "move_position",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_move_position_title,
        bodyRes = R.string.demo_move_position_body,
        demoDescriptionRes = R.string.demo_move_position_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> MovePositionDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_bookmarks",
        category = DemoCategory.STUDY,
        titleRes = R.string.demo_study_bookmarks_title,
        bodyRes = R.string.demo_study_bookmarks_body,
        demoDescriptionRes = R.string.demo_study_bookmarks_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyBookmarksDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "library_home",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_library_home_title,
        bodyRes = R.string.demo_library_home_body,
        demoDescriptionRes = R.string.demo_library_home_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> LibraryHomeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "test_setup",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_test_setup_title,
        bodyRes = R.string.demo_test_setup_body,
        demoDescriptionRes = R.string.demo_test_setup_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TestSetupDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "create_paper",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_create_paper_title,
        bodyRes = R.string.demo_create_paper_body,
        demoDescriptionRes = R.string.demo_create_paper_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> CreatePaperDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "import_preview",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_import_preview_title,
        bodyRes = R.string.demo_import_preview_body,
        demoDescriptionRes = R.string.demo_import_preview_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ImportPreviewDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "export_paper",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_export_paper_title,
        bodyRes = R.string.demo_export_paper_body,
        demoDescriptionRes = R.string.demo_export_paper_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ExportPaperDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "quick_capture",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_quick_capture_title,
        bodyRes = R.string.demo_quick_capture_body,
        demoDescriptionRes = R.string.demo_quick_capture_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> QuickCaptureDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "passages_manager",
        category = DemoCategory.BROWSE,
        titleRes = R.string.demo_passages_manager_title,
        bodyRes = R.string.demo_passages_manager_body,
        demoDescriptionRes = R.string.demo_passages_manager_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> PassagesManagerDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "backup_restore",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_backup_restore_title,
        bodyRes = R.string.demo_backup_restore_body,
        demoDescriptionRes = R.string.demo_backup_restore_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BackupRestoreDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "welcome_chooser",
        category = DemoCategory.LIBRARY,
        titleRes = R.string.demo_welcome_chooser_title,
        bodyRes = R.string.demo_welcome_chooser_body,
        demoDescriptionRes = R.string.demo_welcome_chooser_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> WelcomeChooserDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "new_mcq",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_new_mcq_title,
        bodyRes = R.string.demo_new_mcq_body,
        demoDescriptionRes = R.string.demo_new_mcq_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> NewMcqDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "card_type_switch",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_card_type_switch_title,
        bodyRes = R.string.demo_card_type_switch_body,
        demoDescriptionRes = R.string.demo_card_type_switch_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> CardTypeSwitchDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "tags_difficulty",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_tags_difficulty_title,
        bodyRes = R.string.demo_tags_difficulty_body,
        demoDescriptionRes = R.string.demo_tags_difficulty_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TagsDifficultyDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "rich_blocks",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_rich_blocks_title,
        bodyRes = R.string.demo_rich_blocks_body,
        demoDescriptionRes = R.string.demo_rich_blocks_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> RichBlocksDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "unsaved_guard",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_unsaved_guard_title,
        bodyRes = R.string.demo_unsaved_guard_body,
        demoDescriptionRes = R.string.demo_unsaved_guard_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> UnsavedGuardDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "editor_queue",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_editor_queue_title,
        bodyRes = R.string.demo_editor_queue_body,
        demoDescriptionRes = R.string.demo_editor_queue_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> EditorQueueDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "ai_schema",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_ai_schema_title,
        bodyRes = R.string.demo_ai_schema_body,
        demoDescriptionRes = R.string.demo_ai_schema_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> AiSchemaDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "rich_table_cell",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_rich_table_cell_title,
        bodyRes = R.string.demo_rich_table_cell_body,
        demoDescriptionRes = R.string.demo_rich_table_cell_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> RichTableCellDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "image_pick",
        category = DemoCategory.EDITOR,
        titleRes = R.string.demo_image_pick_title,
        bodyRes = R.string.demo_image_pick_body,
        demoDescriptionRes = R.string.demo_image_pick_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ImagePickDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "test_nav_flag",
        category = DemoCategory.TEST,
        titleRes = R.string.demo_test_nav_flag_title,
        bodyRes = R.string.demo_test_nav_flag_body,
        demoDescriptionRes = R.string.demo_test_nav_flag_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TestNavFlagDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "result_review",
        category = DemoCategory.TEST,
        titleRes = R.string.demo_result_review_title,
        bodyRes = R.string.demo_result_review_body,
        demoDescriptionRes = R.string.demo_result_review_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ResultReviewDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "daily_goal",
        category = DemoCategory.PROGRESS_SETTINGS,
        titleRes = R.string.demo_daily_goal_title,
        bodyRes = R.string.demo_daily_goal_body,
        demoDescriptionRes = R.string.demo_daily_goal_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DailyGoalDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "practice_reveal",
        category = DemoCategory.TEST,
        titleRes = R.string.demo_practice_reveal_title,
        bodyRes = R.string.demo_practice_reveal_body,
        demoDescriptionRes = R.string.demo_practice_reveal_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> PracticeRevealDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "strict_jump_grid",
        category = DemoCategory.TEST,
        titleRes = R.string.demo_strict_jump_grid_title,
        bodyRes = R.string.demo_strict_jump_grid_body,
        demoDescriptionRes = R.string.demo_strict_jump_grid_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StrictJumpGridDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "history_trends",
        category = DemoCategory.PROGRESS_SETTINGS,
        titleRes = R.string.demo_history_trends_title,
        bodyRes = R.string.demo_history_trends_body,
        demoDescriptionRes = R.string.demo_history_trends_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> HistoryTrendsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "stats_drilldown",
        category = DemoCategory.PROGRESS_SETTINGS,
        titleRes = R.string.demo_stats_drilldown_title,
        bodyRes = R.string.demo_stats_drilldown_body,
        demoDescriptionRes = R.string.demo_stats_drilldown_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StatsDrilldownDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "appearance_settings",
        category = DemoCategory.PROGRESS_SETTINGS,
        titleRes = R.string.demo_appearance_settings_title,
        bodyRes = R.string.demo_appearance_settings_body,
        demoDescriptionRes = R.string.demo_appearance_settings_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> AppearanceSettingsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "timed_warning",
        category = DemoCategory.TEST,
        titleRes = R.string.demo_timed_warning_title,
        bodyRes = R.string.demo_timed_warning_body,
        demoDescriptionRes = R.string.demo_timed_warning_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TimedWarningDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "fsrs_reset_guard",
        category = DemoCategory.PROGRESS_SETTINGS,
        titleRes = R.string.demo_fsrs_reset_guard_title,
        bodyRes = R.string.demo_fsrs_reset_guard_body,
        demoDescriptionRes = R.string.demo_fsrs_reset_guard_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> FsrsResetGuardDemo(active = active, modifier = modifier) },
    ),
)

/** Demos grouped by category in display order, preserving per-category demo order. */
internal fun demoSections(): List<DemoSection> {
    val byCategory = demoCards().groupBy { it.category }
    return DemoCategory.entries.mapNotNull { category ->
        val demos = byCategory[category].orEmpty()
        if (demos.isEmpty()) null else DemoSection(category = category, demos = demos)
    }
}
