# Actionable gaps (discovery pass, 1 Dec 2026)

Source: eight read-only discovery agents covering Study, Test/Results/History,
Statistics, Browse/Editor, Import, Export/Backup, daily-use correctness and
discoverability. Findings were filtered against the owner's premises: honest
user, normal-speed learners, no clock games, and no vanity/rarely-used features.

This is a **working document**. It is not committed and is not a plan to ship
everything at once. Work one item at a time: pick an ID → branch from `main` →
implementation subagent → separate reviewer(s) → local gate → draft PR → CI →
owner test → release decision.

Status key: `OPEN` / `IN PROGRESS` / `DONE` / `DEFERRED`.

---

## Tier 1 — recommended first (frequent, actionable, low–medium complexity)

### G01 — Make Statistics findings actionable
**Status:** OPEN · **Complexity:** low–medium

- **Problem:** Most-forgotten cards, leeches, slow cards, shaky cards, fragile
  topics and retention bars open a read-only info sheet. The learner cannot act
  on the finding from Statistics.
- **Everyday trigger:** After reviewing any Statistics tab, the natural next
  thought is "study these" or "retest this topic".
- **Evidence:** `ui/stats/CardInfoSheet.kt:40-153`; `ui/stats/StatsScreen.kt:169-232`;
  row taps in `sections/OverviewSection.kt:305-320`, `CardsSection.kt:316-330`,
  `WorkloadSection.kt:490-500`, `GuessingSection.kt:485-500`,
  `RetentionSection.kt:563-660`. Routes already exist: `ui/navigation/Routes.kt:87-143`.
- **Acceptance criteria:**
  1. Each ranked card/topic row offers a "Study"/"Retest" action scoped to that
     card/topic/category/tag, using existing `studyRoute`/`testRoute`.
  2. Tapping it opens the correct scope; back returns to Statistics.
  3. No new data model, no new statistic; existing a11y labels and tags kept.
  4. Instrumentation test for one card list and one category/tag bar.

### G02 — Make History's weakest/hardest lists tappable
**Status:** OPEN · **Complexity:** low

- **Problem:** History's "Weakest categories" and "Hardest questions" are plain
  cards; only attempt rows navigate.
- **Evidence:** `ui/history/HistoryScreen.kt:196-268` vs `:276-297`;
  `HistoryViewModel.kt:46-50,86-87`; routes at `Routes.kt:87-143`.
- **Acceptance criteria:**
  1. Weakest category → scoped Study or Weakest-topics test.
  2. Hardest question → Mistakes/fixed-set retest (small route addition if needed).
  3. Existing attempt-row navigation unchanged; UI test.

### G03 — Save & exit from a live Test
**Status:** OPEN · **Complexity:** medium

- **Problem:** Back always opens Submit; an interrupted learner must submit a
  half-answered attempt or kill the app. A resumable snapshot is already written.
- **Evidence:** `ui/test/TestSessionScreen.kt:360-372,445-520`;
  `TestViewModel.kt:1530-1579,1619-1622`; `common/UnfinishedTestCard.kt:23-69`;
  README:2875-2877.
- **Acceptance criteria:**
  1. A visible "Save & exit" action persists the snapshot and pops to Library.
  2. Back still confirms Submit (unchanged); no in-flight DataStore write is cancelled.
  3. Unfinished card offers Resume; resuming restores position/answers/timer.
  4. UI test for exit → resume, and for an in-flight save tap.

### G04 — CSV free-text answers become flashcard backs
**Status:** OPEN · **Complexity:** low

- **Problem:** `question,answer` with `Four`, or `a, d`, is rejected row by row;
  import disabled. No in-app fix.
- **Evidence:** `data/io/CsvTsvParser.kt:185-221`; `CsvTsvParserTest.kt:186-201`
  pins current rejection; copy at `values/strings_onboarding_features.xml:53`.
- **Acceptance criteria:**
  1. With no option columns, any non-key answer text becomes the back/explanation
     of a zero-option card; single letters still mean "correct option" where
     options exist.
  2. Multi-letter keys (`a, d`) still produce a multi-answer key when options exist.
  3. Positive and negative parser tests; preview warning copy updated.

### G05 — Stable CSV ids so inserting a row does not reset schedules
**Status:** OPEN · **Complexity:** low–medium

- **Problem:** ids are `csv-<row index>`; inserting a row at the top changes every
  later id and resets their schedules.
- **Evidence:** `CsvTsvParser.kt:179,198,225`; `Importer.kt:617-673`;
  contrast `LegacyParser.kt:1425-1436,1475-1479`.
- **Acceptance criteria:**
  1. Id derived deterministically from question content (prompt, as JSON path does),
     not row position; duplicate handling unchanged.
  2. Regression test: import bank, study, insert a row, re-import → schedules for
     unchanged rows survive.
  3. Existing CSV imports still match their rows (content-hash parity test).

### G06 — Browse-selection Anki export carries schedules
**Status:** OPEN · **Complexity:** low

- **Problem:** Library paper export includes FSRS state; the same questions
  selected in Browse and exported to `.apkg` arrive as new cards.
- **Evidence:** `ui/browse/BrowseViewModel.kt:1185-1187,1315-1317`;
  `data/export/PaperExporter.kt:56-65,115-120,169-171`;
  `data/anki/AnkiPackageWriter.kt:154-182`.
- **Acceptance criteria:**
  1. `exportDto` path passes `loadScheduling` into `render`.
  2. Test: selection APKG contains the same schedule rows as paper APKG for the
     same studied ids.
  3. No behaviour change for formats that intentionally omit schedules.

### G07 — Passage-related resets preserve suspend/bury flags
**Status:** OPEN · **Complexity:** low

- **Problem:** Unassigning a passage member or re-importing a corrected passage
  deletes `card_state` entirely, so suspended/buried cards reappear. Every
  sibling reset preserves the two v30 hide flags; three group paths do not.
- **Evidence:** `data/repository/PassageStore.kt:184-195`;
  `data/io/Importer.kt:932-937`; `data/io/StreamingImportSession.kt:826-831`;
  rule and helper at `data/repository/HiddenCardReset.kt:16-31`.
- **Acceptance criteria:**
  1. All three paths use the flag-preserving reset helper.
  2. Room tests: suspend and bury survive unassign/re-import; schedules still reset.
  3. Disclosure copy says hide flags are kept.

### G08 — Undo snackbar binds to the deletion it describes
**Status:** OPEN · **Complexity:** low–medium

- **Problem:** `lastDeleted` is a single mutable slot; two quick deletes then
  Undo on the first message restores the second. No "Restored" feedback.
- **Evidence:** `ui/browse/BrowseViewModel.kt:225-226,788-863`;
  `BrowseScreen.kt:1048-1063`; `common/UiMessage.kt:73-85`;
  bookmarks pattern `BookmarksViewModel.kt:313-340`.
- **Acceptance criteria:**
  1. Each Undo message carries its own snapshot/token; stale token is refused.
  2. A result message confirms what was restored.
  3. Tests: two deletes → Undo first message → correct deletion restored.

### G09 — Bookmarks as a Study pool
**Status:** OPEN · **Complexity:** low–medium

- **Problem:** Bookmarks are prominent but open Browse; "save to study later"
  cannot feed FSRS. Bookmarked practice tests are explicitly practice-only.
- **Evidence:** `ui/study/StudyScopeDialog.kt:32-33,85-112`;
  `data/repository/StudyStore.kt:176-215`; `Routes.kt:87-102`;
  `StudyViewModel.kt:188,539`.
- **Acceptance criteria:**
  1. New Bookmarks study scope (route flag), reusing the existing id-based queue.
  2. Empty state and counts accurate; no schema change.
  3. UI test: bookmark a card, start scope, card is served; bookmark removal
     updates the pool.

### G10 — Browse search/filter controls stay reachable
**Status:** OPEN · **Complexity:** medium

- **Problem:** Search field, chips and category filter are item 0 of the
  `LazyColumn`; deep in a long paper you must fling back to the top.
- **Evidence:** `ui/browse/BrowseScreen.kt:672-803`; only `scrollToItem` is the
  deep-link jump at `:642-650`; `BrowseWindow.kt:15-35` assumes header index 0.
- **Acceptance criteria:**
  1. Controls reachable at any scroll position (sticky header or top-bar search).
  2. Deep-link jump, row indices and window mapping stay correct.
  3. UI test at a deep scroll offset.

---

## Tier 2 — genuine, but larger or needing an owner decision

| ID | Item | Decision / complexity | Evidence |
|---|---|---|---|
| G11 | DOCX accept ordinary `1.` numbering and uppercase `(A)` options | Medium; parser + writer escaping must stay in sync | `DocxParser.kt:1195-1247`, README:1339-1341 |
| G12 | Practice trend shows noise-aware delta; weakest-topic picks use sample-size bound | Low–low/med; reuse existing helpers | `TestReport.kt:807-830,1427-1443`, `QuestionSignals.kt:164-172,308-324` |
| G13 | Persist "flagged for review" into Results with a filter chip | Schema v31 + migration; owner call | `Entities.kt:572-585`, `TestViewModel.kt:1058-1060,1246-1259`, `ReviewFilters.kt:15-21` |
| G14 | Correct a mis-tapped grade within a sitting (append-only correction) | Medium; review-log/stats semantics | `StudyViewModel.kt:1463-1513`, README:833 |
| G15 | One Study sitting across papers (matches library-wide daily goal) | High; new queue/count paths | `Routes.kt:87-102`, `StudyStore.kt:225-297`, `DailyGoal.kt:60-74` |
| G16 | Anki round-trip preserves suspend/bury | Medium | `AnkiScheduling.kt:118-120,215-291`, `JsonDto.kt:261-266` |
| G17 | Confirm deletion of a memberless passage | Low–medium; owner call on undo | `PassagesScreen.kt:1306-1315`, `PassageStore.kt:120-129` |
| G18 | Whole-data JSON export uses temp-then-copy (no truncated file) | Low | `SettingsViewModel.kt:949-963` vs `ShareExport.kt:150-217` |
| G19 | Per-export ids for selection/bookmark exports (no merge on import) | Low–medium | `SelectionExport.kt:59-64`, `BookmarkExport.kt:14-15`, `ImportPaperMatch.kt:35-47` |
| G20 | Add-question action on the paper card/Browse (currently two-level menu) | Low | `LibraryPaperCard.kt:356-483,738-754`, `BrowseScreen.kt:510-519` |
| G21 | First-run chooser offers Restore; import entry survives a cancelled picker | Low–med; copy owner call | `LibraryScreen.kt:1010-1041,1031-1036,411-429` |
| G22 | In-app quick capture behind a labelled action | Low–medium | `McqNavHost.kt:137-148,425-438`, `MainActivity.kt:112` |
| G23 | Bulk tags can add/clear, not only replace | Low | `BrowseScreen.kt:1012-1018`, `BrowseViewModel.kt:1364-1371`, `QuestionStore.kt:702-724` |
| G24 | AI-schema screen: Copy schema / Copy all | Low | `AiSchemaScreen.kt:140-167,266-291` |
| G25 | Semicolon-delimited CSV detection | Low | `CsvTsvParser.kt:49-67` |
| G26 | Create a passage from the assign-picker / editor picker | Medium | `BrowseScreen.kt:1383-1399`, `QuestionEditorScreen.kt:311-331` |
| G27 | Topic-level improvement trend in Statistics across shifting targets | Medium | `TestsSection.kt:93-159`, `TestProgress.kt:47-54,123-159`, `Trends.kt:95-108` |

---

## Explicitly rejected (do not re-propose without new evidence)

More charts/heatmap polish, active-minutes metric, time-of-day study advice,
distractor analysis, caps/ladders/desired-retention/manual-due-date controls,
keyboard shortcuts, recent searches, relevance sorting, find-and-replace across
the bank, gamification/streaks, tests writing FSRS grades, Anki FSRS-state
import, per-paper JSON schedules (disclosed), replace-only restore (owner rule),
and anything timer/pause/sub-second-speed based.

Owner premises that disqualify a finding: an honest user, normal-speed learners,
and no clock games.
