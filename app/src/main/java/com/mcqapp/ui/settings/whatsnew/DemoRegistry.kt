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
    DemoCardDef(
        id = "browse_search",
        titleRes = R.string.demo_browse_search_title,
        bodyRes = R.string.demo_browse_search_body,
        demoDescriptionRes = R.string.demo_browse_search_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BrowseSearchDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "match_in_fields",
        titleRes = R.string.demo_match_in_fields_title,
        bodyRes = R.string.demo_match_in_fields_body,
        demoDescriptionRes = R.string.demo_match_in_fields_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> MatchInFieldsDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "global_search",
        titleRes = R.string.demo_global_search_title,
        bodyRes = R.string.demo_global_search_body,
        demoDescriptionRes = R.string.demo_global_search_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> GlobalSearchDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "bookmark_browse",
        titleRes = R.string.demo_bookmark_browse_title,
        bodyRes = R.string.demo_bookmark_browse_body,
        demoDescriptionRes = R.string.demo_bookmark_browse_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BookmarkBrowseDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "category_scope",
        titleRes = R.string.demo_category_scope_title,
        bodyRes = R.string.demo_category_scope_body,
        demoDescriptionRes = R.string.demo_category_scope_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> CategoryScopeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "selection_bulk",
        titleRes = R.string.demo_selection_bulk_title,
        bodyRes = R.string.demo_selection_bulk_body,
        demoDescriptionRes = R.string.demo_selection_bulk_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> SelectionBulkDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "bulk_move_copy",
        titleRes = R.string.demo_bulk_move_copy_title,
        bodyRes = R.string.demo_bulk_move_copy_body,
        demoDescriptionRes = R.string.demo_bulk_move_copy_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BulkMoveCopyDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "delete_undo",
        titleRes = R.string.demo_delete_undo_title,
        bodyRes = R.string.demo_delete_undo_body,
        demoDescriptionRes = R.string.demo_delete_undo_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DeleteUndoDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "export_share",
        titleRes = R.string.demo_export_share_title,
        bodyRes = R.string.demo_export_share_body,
        demoDescriptionRes = R.string.demo_export_share_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ExportShareDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "duplicate_merge",
        titleRes = R.string.demo_duplicate_merge_title,
        bodyRes = R.string.demo_duplicate_merge_body,
        demoDescriptionRes = R.string.demo_duplicate_merge_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> DuplicateMergeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "move_position",
        titleRes = R.string.demo_move_position_title,
        bodyRes = R.string.demo_move_position_body,
        demoDescriptionRes = R.string.demo_move_position_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> MovePositionDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "study_bookmarks",
        titleRes = R.string.demo_study_bookmarks_title,
        bodyRes = R.string.demo_study_bookmarks_body,
        demoDescriptionRes = R.string.demo_study_bookmarks_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> StudyBookmarksDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "library_home",
        titleRes = R.string.demo_library_home_title,
        bodyRes = R.string.demo_library_home_body,
        demoDescriptionRes = R.string.demo_library_home_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> LibraryHomeDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "test_setup",
        titleRes = R.string.demo_test_setup_title,
        bodyRes = R.string.demo_test_setup_body,
        demoDescriptionRes = R.string.demo_test_setup_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TestSetupDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "create_paper",
        titleRes = R.string.demo_create_paper_title,
        bodyRes = R.string.demo_create_paper_body,
        demoDescriptionRes = R.string.demo_create_paper_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> CreatePaperDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "import_preview",
        titleRes = R.string.demo_import_preview_title,
        bodyRes = R.string.demo_import_preview_body,
        demoDescriptionRes = R.string.demo_import_preview_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ImportPreviewDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "export_paper",
        titleRes = R.string.demo_export_paper_title,
        bodyRes = R.string.demo_export_paper_body,
        demoDescriptionRes = R.string.demo_export_paper_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> ExportPaperDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "quick_capture",
        titleRes = R.string.demo_quick_capture_title,
        bodyRes = R.string.demo_quick_capture_body,
        demoDescriptionRes = R.string.demo_quick_capture_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> QuickCaptureDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "passages_manager",
        titleRes = R.string.demo_passages_manager_title,
        bodyRes = R.string.demo_passages_manager_body,
        demoDescriptionRes = R.string.demo_passages_manager_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> PassagesManagerDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "backup_restore",
        titleRes = R.string.demo_backup_restore_title,
        bodyRes = R.string.demo_backup_restore_body,
        demoDescriptionRes = R.string.demo_backup_restore_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> BackupRestoreDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "welcome_chooser",
        titleRes = R.string.demo_welcome_chooser_title,
        bodyRes = R.string.demo_welcome_chooser_body,
        demoDescriptionRes = R.string.demo_welcome_chooser_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> WelcomeChooserDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "new_mcq",
        titleRes = R.string.demo_new_mcq_title,
        bodyRes = R.string.demo_new_mcq_body,
        demoDescriptionRes = R.string.demo_new_mcq_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> NewMcqDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "card_type_switch",
        titleRes = R.string.demo_card_type_switch_title,
        bodyRes = R.string.demo_card_type_switch_body,
        demoDescriptionRes = R.string.demo_card_type_switch_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> CardTypeSwitchDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "tags_difficulty",
        titleRes = R.string.demo_tags_difficulty_title,
        bodyRes = R.string.demo_tags_difficulty_body,
        demoDescriptionRes = R.string.demo_tags_difficulty_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> TagsDifficultyDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "rich_blocks",
        titleRes = R.string.demo_rich_blocks_title,
        bodyRes = R.string.demo_rich_blocks_body,
        demoDescriptionRes = R.string.demo_rich_blocks_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> RichBlocksDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "unsaved_guard",
        titleRes = R.string.demo_unsaved_guard_title,
        bodyRes = R.string.demo_unsaved_guard_body,
        demoDescriptionRes = R.string.demo_unsaved_guard_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> UnsavedGuardDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "editor_queue",
        titleRes = R.string.demo_editor_queue_title,
        bodyRes = R.string.demo_editor_queue_body,
        demoDescriptionRes = R.string.demo_editor_queue_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> EditorQueueDemo(active = active, modifier = modifier) },
    ),
    DemoCardDef(
        id = "ai_schema",
        titleRes = R.string.demo_ai_schema_title,
        bodyRes = R.string.demo_ai_schema_body,
        demoDescriptionRes = R.string.demo_ai_schema_demo_description,
        versionLabel = BuildConfig.VERSION_NAME,
        demo = { active, modifier -> AiSchemaDemo(active = active, modifier = modifier) },
    ),
)
