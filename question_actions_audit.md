# Question Actions Audit — copy, move, export, delete, import, create

> **Status update (2026-11-30, for 0.0.81):** this is the audit snapshot. The
> remediations below were followed by further fix rounds; line numbers and test counts
> are historical and were not re-synced with the working tree.
> **QA-01 is superseded by an owner decision:** a cross-paper move carries the card's
> schedule, review history and per-question statistics to the destination paper.
> Behavioural descriptions below are historical snapshots; the current warning copy says
> progress is carried over.
>
> **What changed since the last update:** every Anki `.apkg` export path — Library,
> Browse selection and Bookmarks — now carries real FSRS schedules; Browse's Undo is
> bound to its own deletion (a second snackbar can no longer restore the wrong batch);
> passage membership resets preserve suspended/buried flags and the disclosure says so;
> bookmarks can be studied as a normal FSRS scope; and Browse's search/filter controls
> are sticky but collapsed behind a toggle by default. Questions still render exactly
> as stored in Study, Test and Browse. The remaining findings (QA-04, QA-05, QA-06 and
> the JSON/ZIP/DOCX half of QA-08) are explicitly deferred to the next release by the
> owner.

**Date:** 2026-11-16
**Branch:** `feature/question-editor-audit` (uncommitted working tree)
**Scope:** every action that creates, duplicates, moves, exports, imports or deletes a
question, traced from its UI entry point through the ViewModel and repository to the
SQL/format writer, plus the existing automated coverage for each path.
**Method:** source reading of every path named below, execution of the pure-JVM test
suites that cover the format and bulk layers, and inspection of the Room-backed suites
that CI runs. No device or emulator was available, so UI behaviour is verified by code
and by compiled-but-unexecuted Compose tests.

---

## 1. Executive summary

All six actions are implemented and their core semantics are correct and covered by
tests: copy deep-copies the whole question and chains ids, move **carries schedules,
history and question statistics across papers** (owner decision, 2026-11-17), delete is
one transaction that sweeps every dependent row, export is a single streaming writer
shared by eight formats, import merges by id then content hash, and create saves through
the hardened editor.

Eight findings remain as originally written. None is a corrupted-data bug in the happy
path; the two that mattered were **QA-01** (a cross-paper move silently deleting review
history — now resolved differently: history is kept and moved, with warnings in Browse
and passage management; the editor picker is same-paper only) and **QA-07** (question actions in
Browse had no failure path, so an unexpected Room error crashed instead of showing the
screen's error dialogs). QA-01, QA-02, QA-03 and QA-07 are fixed; QA-06 is partially
closed; QA-04, QA-05 and QA-08 need an owner decision. Since the last update, QA-08 is
partially addressed: all APKG paths carry progress, but JSON/ZIP/DOCX paper exports
remain questions-only. The owner has deferred QA-04, QA-05, QA-06 and that remaining
QA-08 work to the next release. See §4a for the remediation status.

| Action | Verdict | Findings |
|---|---|---|
| Create | Proper | — |
| Copy | Proper | QA-03, QA-04 |
| Move | Carries progress/history across papers; warns before cross-paper changes | QA-01 (superseded), QA-02, QA-07 |
| Delete | Proper | QA-05, QA-07 |
| Export | Proper | QA-06, QA-08 |
| Import | Proper | QA-04 (shared dedupe), known Anki limits |

---

## 2. Evidence and test execution

### Run locally (this aarch64 host)

| Suite group | Classes | Tests | Result |
|---|---|---|---|
| Export / import / backup formats | 33 | 287 | 0 failures |
| PDF page-flow (injected sink) | `PdfOversizedBlockTest` | 2 | 0 failures |
| Editor (create path) | 6 | 90 | 0 failures |

The 33 format classes were: `AnkiHtmlTest`, `AnkiMediaPoolTest`, `AnkiSchedulingTest`,
`AnkiSchema11JsonTest`, `AnkiTempFilesTest`, `BackupRestoreTest`, `BackupRulesTest`,
`BackupStreamingReadTest`, `BackupStreamingScaleTest`, `BookmarkExportTest`,
`BulkOpsTest`, `DocxMultiAnswerTest`, `DocxPaperWriterTest`, `DocxParserTest`,
`DocxPassageTest`, `DocxRoundTripTest`, `DocxTrackedChangesTest`, `ExportWritersTest`,
`FsrsImportGuardTest`, `ImportBackupRestoreTest`, `ImportPreviewClassificationTest`,
`ImportPreviewScannerTest`, `ImportRowDiagnosticsTest`, `ImportSuggestionsTest`,
`ImportWarningsTest`, `McqBackupFormatTest`, `PassageJsonTest`, `ReportExportCsvTest`,
`SafeZipTest`, `SelectionExportTest`, `ShareExportTest`, `StoredQuestionHashTest`,
`StreamingImportTest`.

The editor suites were (90 tests at audit time; later fix rounds added more):
`EditorViewModelTest` (15), `EditorWorkspaceRulesTest` (16),
`EditorBatchFixesTest` (17), `EditorSessionCursorTest` (10), `MathLiveTest` (18),
`RoutesTest` (14).

### Cannot run locally (CI x86_64 is authoritative)

Robolectric cannot open SQLite on aarch64 ("native runtime is not supported on Linux
(aarch64)"), so every Room-backed suite below ran only by inspection in this pass:

- `BulkOpsDbTest` — copy/move semantics (deep-copy fidelity, id chaining, ordering,
  cross-paper schedule transfer, bulk-edit null-keeps and folding).
- `RepositoryTest` — delete cascades and review-log sweeps.
- `DeletePaperCascadeTest`, `ExamStatsDbTest`, `StatsRetentionStreamTest` —
  delete/paper/category and passage-move statistics.
- `BackupRestoreRoundTripTest` and other Room-backed round trips.
- `EditorMoveToQuestionTest`, `EditorSaveButtonUiTest` — editor + DB integration.
- `QuestionEditorUiTest` (added on this branch) — 11 Compose tests, compiled, and run by
  the workflow's emulator job (`:app:connectedDebugAndroidTest`).

### Verified-but-ignored

- `PdfPaperWriterTest` — class-level `@Ignore` (`PdfPaperWriterTest.kt:20`) because
  Robolectric's `PdfDocument` is closed at construction. Five byte-level PDF assertions
  never execute anywhere, including CI. See QA-06.

---

## 3. Action-by-action detail

### 3.1 Create

**Entry points**

- Library + button per category → `editorRoute("", paperId, categoryId)` →
  `QuestionEditorScreen` → `EditorViewModel` with `EditorSource.NEW`
  (`LibraryScreen.kt:405-414`).
- Import preview "edit" keeps an in-memory draft and writes it back on save
  (`EditorSource.IMPORT`).

**Path**

1. `EditorViewModel.save()` (`EditorViewModel.kt:957`) refuses when another operation
   is in flight or when an import draft is missing, builds the DTO
   (`buildDto`, `:913`), snapshots exactly what is saved, then persists.
2. A blank `questionId` mints `"q-" + System.currentTimeMillis().toString(36)`
   (`:922`). The id is written back into state only after the write succeeds
   (`:1002-1006`), so a retry updates the same row instead of minting a second one.
3. `QuestionStore.saveQuestion` (`QuestionStore.kt:254`) runs one transaction: row,
   options, answer key, tags, `sortOrder` at the category tail, `contentHash`; a schedule
   is dropped only when `CardContent` changed, so metadata-only edits keep the interval.
4. A passage assignment runs `enforcePassageCategory` + `placeWithGroup` so the new
   member sits with its group (`:330-340`).
5. New-question defaults (one empty body block, two empty options, option A correct) are
   invalid until filled; Save is gated and the reason is shown.

**Verdict: proper.** Validated by `EditorViewModelTest`, `EditorWorkspaceRulesTest`,
`EditorBatchFixesTest` and the Compose suites; the earlier editor audit fixed the
process-death import reinterpretation, dirty-state ambiguity and back/delete safety.

**Remaining known limit:** process death on a new question restores a blank form with no
warning (the ViewModel is not `SavedStateHandle`-backed). Reported in the editor audit;
not a question-action defect.

### 3.2 Copy

**Entry points**

- Single row: Copy icon in Browse (`BrowseScreen.kt:1154`) →
  `BrowseViewModel.duplicateQuestion` (`BrowseViewModel.kt:582`).
- Selection: Move/Copy dialog, Copy chip → `BrowseViewModel.copyQuestions`
  (`:636`).

**Path**

- `QuestionStore.duplicateQuestion` (`QuestionStore.kt:454`) reads the source, generates
  the next id in the `${id}-copy(-n)` namespace from the database's own probe set, then
  `saveQuestion(source.copy(id = newId))`. Consequences:
  - options, correct answers, explanation (+ explanation image), question image, marks,
    difficulty, tags and passage membership are all copied;
  - no schedule and no review history are copied (a new id has neither);
  - a passage member is placed with its group by `saveQuestion`.
- Bulk `copyQuestionsToCategory` (`:530`) mints all ids in one transaction, writes rows,
  options, keys and tags directly (`insertCopies`, `:352`), appends after the target
  category tail in selection order, keeps the page's `contentHash` equal to the source's,
  and keeps passage membership only when the target category is the passage's category.
  Cross-category copies start unassigned.

**Verdict: proper.** `BulkOpsDbTest.copyAppendsAfterTheTargetTailAndKeepsChildren`,
`copyQuestionsToCategoryChainsSuffixes` and `duplicateQuestionChainsSuffixes` pin the
field fidelity, suffix chaining across papers and ordering.

**Findings:** QA-03 (no feedback), QA-04 (copy collapses on export→re-import).

### 3.3 Move

**Entry points**

- Selection: Move/Copy dialog with Move chip → `BrowseViewModel.moveQuestions`
  (`BrowseViewModel.kt:597`).
- Passage assignment inside the editor also moves a question's category (via
  `saveQuestion`'s enforcement).

**Path** — `QuestionStore.moveQuestionsToCategory` (`QuestionStore.kt:475`), one
transaction:

1. Resolves the target paper from the target category.
2. If any selected question belongs to a passage, the passage row is re-homed to the
   target category and **every member of that passage joins the move** (group rule; the
   comment cites consolidated_bugs.md C1).
3. Rewrites `categoryId` in chunks; position is left alone (callers that need placement
   use `placeWithGroup`).
4. Same-paper move: schedules, review logs and stats are untouched.
5. Cross-paper move (current behaviour): `card_state`, `review_log` and `question_stats`
   rows are **re-keyed to the destination paper**; the schedule and history are carried
   over. The count of re-keyed/deleted rows is returned so the repository invalidates
   the calibration cache (`McqRepository.kt:1704-1709`). On the rare collision where the
   destination already owns a card, the destination card and its history win and the
   source paper's history is dropped.

**Verdict: correct and non-destructive.** `BulkOpsDbTest.moveTransfersScheduleHistoryAndStatsAcrossPapers`,
the passage-group and collision tests, and `StatsRetentionStreamTest` pin the transfer
and cache refresh.

**Findings:** QA-01 (superseded by owner decision), QA-02 (dialog undercounts a group),
QA-07 (no failure path).

**Post-audit fix (0.0.81):** passage membership resets — assigning/removing a member,
and re-importing a paper with a changed passage body — now use the flag-preserving
helper, so a suspended or buried card keeps its hidden state while its schedule is
reset. The disclosure copy was corrected to say the state is kept rather than claiming
the card "stays hidden" (an expired bury was never hidden). No schema change.

### 3.4 Delete

**Entry points**

- Editor toolbar Delete with confirmation (`QuestionEditorScreen.kt:521-559`) →
  `EditorViewModel.delete`.
- Browse row Delete, immediate (`BrowseScreen.kt:655`) — the owner decision is
  "confirmation in the question editor only".
- Browse selection Delete with a count confirmation.

**Path**

- `deleteQuestion` (`QuestionStore.kt:412`): one transaction — question row, card state,
  review log, `question_stats`, bookmark. Options, answers and tags cascade through
  their foreign keys; `panel_questions` members cascade with the question.
- `deleteQuestions` (`:430`): the same sweep chunked for a selection.
- Past test results (`question_results`) hold their own text/options snapshots, so
  history keeps rendering after a question is deleted.
- Repository invalidates the calibration cache on both paths.

**Verdict: proper.** `RepositoryTest.deletingAQuestionRemovesItsLoggedReviews`,
`bulkDeletingQuestionsRemovesTheirLoggedReviews`,
`deletingAQuestionClearsItsAnswerKeyAndBookmark`, `DeletePaperCascadeTest` and
`ExamStatsDbTest` cover the cascade.

**Post-audit fix (0.0.81):** Browse's Undo snackbar used one mutable "last deleted"
slot, so two quick deletes followed by Undo on the first message restored the second.
Each deletion now captures its own token-bound snapshot in the snackbar action, and a
stale or consumed token is refused. A "Restored N question(s)" message confirms the
result. Bulk delete keeps its one-token-for-the-whole-batch behaviour.

**Findings:** QA-05 (empty passage left behind), QA-07 (no failure path in Browse).

### 3.5 Export

**Entry points**

- Library: paper formats dialog → `PaperExporter.exportPaper` or
  `exportSelection`; full backup/`exportAllTo`; Anki import from the same screen.
- Browse: selection export / share → `BrowseViewModel.exportSelection` and
  `shareSelectionIntent` (`BrowseViewModel.kt:648`, `:706`).

**Formats** — `ExportFormat.kt`: JSON (images inline), ZIP (JSON + `images/`), HTML
(answers shown), HTML quiz (answers hidden), PDF (answers inline), PDF answer key,
Anki `.apkg`, DOCX. All go through `PaperExporter.render`
(`PaperExporter.kt:130-172`) writing into the caller's stream.

**Fidelity**

- Questions stream from `PaperStream`; JSON/ZIP/DOCX envelopes are
  `{version:1, papers:[…], passages:[…]}` (`PaperJsonWriter.kt:41-47`).
- DOCX carries headings per category, answers/explanations inline, and a hidden payload
  for re-import; ZIP repoints media to `images/` filenames.
- Anki: three-field notetype (Front/Back/`mcqapp`), options on the front, correct
  answers + explanation on the back, media referenced by filename, deck hierarchy from
  paper + category path, stable guid from `(paperId, questionId)`
  (`AnkiPackageWriter.kt:403`), and the full structured payload in the third field
  (`AnkiMcqPayload.kt`): elements, options, correct ids, explanation, images, difficulty,
  marks, tags, passage id/title/elements/image.
- Anki is the only format that carries review progress. As of 0.0.81 all three APKG
  entry points — Library paper export, Browse selection export, and Bookmarks export —
  pass the real scheduling loader into `PaperExporter.render`; JSON paper/ZIP/DOCX/HTML/PDF
  still do not, while the full JSON backup does
  (`Exporter.exportAllTo(withScheduling = true)`). This closes the APKG half of QA-08;
  the questions-only paper formats remain as documented.
- Selection export groups by category *title*, uses a title-hash category id, keeps
  question ids and includes only the referenced passages (`SelectionExport.kt`).

**Verdict: proper** for model fidelity; see QA-06 (PDF bytes untested) and QA-08
(no scheduling in per-paper exports).

### 3.6 Import

**Entry points**

- Library: JSON/ZIP/DOCX via Import (preview, edit, warnings), `.apkg` direct.
- Settings: full backup restore (data + settings, rebuild fired on the process scope).

**Path**

- `Importer.import` (JSON) and `StreamingImportSession` (large files): papers match by
  id then title; a category matches by id then title; questions match by id; a question
  whose id is new but whose content hash matches an existing row is a duplicate, unless
  "update answers on duplicate" is on, in which case the stored row's key/metadata is
  refreshed; each written hash is added to the in-memory set
  (`Importer.kt:573`), so a file containing two identical questions imports one.
- Anki: `AnkiPackageReader` rebuilds questions from the `mcqapp` payload when present,
  else parses the readable back field; passages are rebuilt from payload fields, first
  note wins; schedules come from Anki's own card data through the SM-2 bridge at
  `HISTORICAL_RETENTION = 0.9`; stored FSRS state in `cards.data` is deliberately
  ignored (documented limitation).
- JSON backup restores `scheduling` through `CardScheduleMapping` (v2 composite key then
  bare alias; v1 bare then composite). A 21-weight FSRS-6 file cannot be converted and
  falls back to defaults with a one-shot notice.

**Verdict: proper**, with the documented Anki approximations. `StreamingImportTest`,
`ImportBackupRestoreTest`, `ImportPreview*`, `ImportWarnings/Suggestions/Diagnostics`,
`McqBackupFormatTest`, `Backup*`, `SafeZipTest`, `FsrsImportGuardTest` pass.

**Finding:** QA-04 (identical copies collapse — dedupe contract).

---

## 4. Findings

### QA-01 — A cross-paper move deletes schedules and review history with no warning (superseded)

**Historical severity:** High (silent data loss under the old design).
**Outcome:** the owner decided on 2026-11-17 that a cross-paper move should **carry**
the schedule, review history and per-question statistics to the destination paper.
`QuestionStore.moveQuestionsToCategory` now re-keys those rows rather than deleting
them; the source paper loses them, the destination paper's statistics include those
reviews, and a cross-paper change must be confirmed in Browse or passage management;
the editor's passage picker is same-paper only and re-verifies stale entries. On a
collision the destination card/history wins and the
source history is dropped. The description below is kept only as the rationale record;
it no longer describes the code.

**Original behaviour:** when the selected questions' target category belonged to
another paper, every `card_state` row and every `review_log` row for them was deleted,
and only the calibration cache was invalidated. The dialog only said "Move N questions
to…". **Original impact:** loss of the FSRS schedule and the whole review history with
no confirmation and no undo.

### QA-02 — The move dialog's count undercounts a passage group

**Severity:** Medium (misleading confirmation)
**Where:** same dialog; `moveQuestionsToCategory` step 2 (`QuestionStore.kt:498-506`).
**Behaviour:** selecting one member of a passage moves the passage row and every member;
the dialog counts only the ticked ids.
**Impact:** more questions change category than the dialog announces, and the passage's
category changes too.
**Recommendation:** resolve the passage members for the selection before showing the
dialog and count them, or state "and the rest of their passages".

### QA-03 — Duplicate has no visible result

**Severity:** Medium (looks broken)
**Where:** `BrowseViewModel.duplicateQuestion` (`BrowseViewModel.kt:582-587`), Copy icon
(`BrowseScreen.kt:1154`).
**Behaviour:** the clone is appended at the end of the category. In a long list, or one
filtered so the clone sorts out of view, the tap produces no visible change and no
message.
**Impact:** learners tap again, producing `-copy-2`, `-copy-3`, or conclude that copy is
broken.
**Recommendation:** a short confirmation ("Question duplicated") and, where the new copy
is outside the current window, locating/scroll-to it. Copy change → owner's call.

### QA-04 — A duplicated question does not survive export → re-import as two questions

**Severity:** Low (dedupe contract, surprising)
**Where:** `Importer.kt:392-478` and `existingHashes.add(contentHash)` at `:573`.
**Behaviour:** a copy has the same content hash as its source. Exporting a paper that
contains both and importing it elsewhere imports one; with "update answers on duplicate"
on, the second occurrence only refreshes metadata. Anki export keeps both notes (guid is
derived from the question id), but a JSON/ZIP/DOCX re-import applies content dedupe.
**Impact:** a copy made as a template/variant can disappear when shared and re-imported,
which is easy to misread as export/import data loss.
**Recommendation:** document the constraint next to "Duplicate question", or (owner
decision) exempt same-paper copies from cross-file dedupe. Do not change the dedupe rule
casually: it is what makes repeated imports idempotent.

### QA-05 — Deleting a passage's last question leaves an empty passage

**Severity:** Low
**Where:** `QuestionStore.deleteQuestion`/`deleteQuestions` do not touch `passages`;
`PassageStore.deletePassage` refuses only when members remain (`PassageStore.kt:119`).
**Behaviour:** the passage row survives with 0 members and is listed in Passages as
"0 questions"; the user must delete it there.
**Impact:** clutter and a passage that no question can join.
**Recommendation:** either prune a passage when its last member is deleted (inside the
same transaction), or leave the manual cleanup and rely on the existing count display.
Product decision; the current behaviour is at least visible.

### QA-06 — PDF export's byte output has no executing test

**Severity:** Medium (coverage)
**Where:** `PdfPaperWriterTest.kt:20` (`@Ignore` on the class, 5 tests).
**Behaviour:** the page-flow logic is tested through an injected page sink
(`PdfOversizedBlockTest`, 2 tests, passing), so tall-block banding is covered. What is
not covered anywhere is the produced PDF itself: valid document structure, text presence,
answer placement, answer-key separation, two-column mode.
**Impact:** a regression in `PdfPaperWriter.writePdf`'s emitted bytes would pass every
suite.
**Recommendation:** run the ignored suite on a host/device where `PdfDocument` works
(the annotation says to remove `@Ignore` there), or assert on the writer's draw output
with a recorder as `PdfOversizedBlockTest` does.

### QA-07 — Browse question actions have no failure path

**Severity:** Medium (crash instead of a message)
**Where:** `BrowseViewModel.kt:574-587` (delete, duplicate), `:589-595` (bulk delete),
`:597-603` (move), `:636-641` (copy), `:776-800` (bulk edit).
**Behaviour:** each launches `repository…` inside `viewModelScope.launch` with no
`try/catch`. An unexpected Room failure (a target category deleted concurrently, an FK
violation, a restore swapping the database) throws out of the coroutine and crashes the
process. The screen already has error dialogs (`exportError`, `bulkError`) with titles
"Export" and "Edit", neither of which fits a failed duplicate or move.
**Impact:** a rare action failure takes the app down instead of explaining itself.
**Recommendation:** wrap these actions in `try/catch`, log, and surface through one
general "Action failed" dialog (new title string) rather than reusing the export/edit
titles. New user-facing copy → owner's call.

### QA-08 — Per-paper exports do not carry review progress

**Severity:** Informational
**Where:** `PaperExporter.render` (`PaperExporter.kt:130-172`) passes
`schedulingFor` only to the APKG branch; JSON_INLINE, ZIP and DOCX write the version-1
paper envelope with no `scheduling` map.
**Behaviour:** exporting one paper as JSON and importing it elsewhere restores questions
but not their schedules; the full-bank JSON backup and `.apkg` do carry progress.
**Impact:** a user expecting a paper export to be a portable backup loses progress.
**Recommendation:** either state this in the format description ("questions only; use
Backup for progress"), or add scheduling to the paper envelope (a format-version bump and
reader branch). Owner decision. **Status for 0.0.81:** resolved for all `.apkg` exports,
including Browse selections and Bookmarks; still open for JSON/ZIP/DOCX paper exports and
deferred to the next release by the owner.

---

## 4a. Remediation status (updated 2026-11-30 for 0.0.81)

| Finding | Status | Change |
|---|---|---|
| QA-01 | Superseded | Owner decision: cross-paper moves carry schedule, review history and question stats to the destination paper. Browse's move dialog and Library → Passages → edit Category warn before a cross-paper change; the editor's passage picker is same-paper only and re-verifies stale cached passages. On a destination-card collision the destination card/history wins and source history is dropped. |
| QA-02 | Fixed | `QuestionStore.moveGroupIds` (`QuestionStore.kt:537`) resolves passage siblings; `BrowseViewModel.prepareMove` (`:637`) runs it when the dialog opens; the dialog shows the real total (`move_includes_passage`). Pinned by `BulkOpsDbTest.moveScopeExpandsPassageMembers` (CI). |
| QA-03 | Fixed | Duplicate shows "Question duplicated" on success; bulk move/copy show a plural-aware "N question(s) moved/copied". The move toast uses the passage-expanded total the dialog warned about, not the ticked count. Callbacks come from `BrowseViewModel.duplicateQuestion`/`moveQuestions`/`copyQuestions`, which report success only after the write. |
| QA-04 | Deferred (owner) | Content-hash dedupe is the import idempotence contract; exempting copies would change merge semantics. Documented here instead of changed. |
| QA-05 | Deferred (owner) | Auto-pruning a passage would delete user-authored title/content. The 0-question row stays visible with a manual delete. |
| QA-06 | Partially fixed | `PdfAnswerKeyTest` extended from 5 to 7 tests: multiple correct answers in print order, and labels past Z (`AA`/`AB`). Byte-level PDF remains blocked by Robolectric's closed `PdfDocument`; `PdfPaperWriterTest` stays ignored and must run on a device/emulator. |
| QA-07 | Fixed | `deleteQuestion`, `deleteQuestions`, `duplicateQuestion`, `moveQuestions`, `copyQuestions` are wrapped in `try/catch` and report through a new "Action failed" dialog (`BrowseViewModel.reportActionFailure`, `:586`; `BrowseScreen.kt:795`). `bulkEdit` reports through the existing Edit dialog instead of throwing. |
| QA-08 | Partially fixed; remainder deferred | All three `.apkg` paths (Library, Browse selection, Bookmarks) now export real FSRS schedules with per-question regression tests. JSON/ZIP/DOCX paper exports remain questions-only; adding a `scheduling` envelope is a format-version bump plus reader branch, deferred by the owner to the next release. |
| Undo correctness | Fixed (0.0.81) | Browse Undo now binds each deletion's snapshot to its own snackbar token; stale/consumed tokens are refused and "Restored N question(s)" is published. Two quick deletes no longer cross-restore. |
| Passage hidden flags | Fixed (0.0.81) | Passage unassign and passage re-import use the flag-preserving reset; suspended/buried cards stay hidden while schedules reset. Copy now accurately says the state is kept. |
| Bookmarks study scope | Added (0.0.81) | Bookmarks can start a paper-scoped Study sitting using the existing id-based FSRS queue; a bookmark removed mid-sitting is skipped. The bookmarked practice test is unchanged. |
| Browse controls | Changed (0.0.81) | Search stays pinned; chips/category are collapsed behind a toggle by default and expand on demand. Deep-link offsets adapt to the measured header height; question rendering is unchanged. |

Verification for the remediation at audit time: `:app:compileDebugKotlin`,
`:app:compileDebugUnitTestKotlin`, `:app:compileDebugAndroidTestKotlin` green;
`PdfAnswerKeyTest` 7/7 green; the DB-backed `moveGroupIds` test compiles and runs in
CI with the rest of `BulkOpsDbTest`.

Verification for the 0.0.81 round: the combined local gate
(`:app:testPureJvm`, `:app:lintDebug`, `:app:assembleDebug`,
`:app:compileDebugAndroidTestKotlin`) passed, and CI run 46427014364 passed all jobs,
including 259 instrumentation tests and all four unit shards.

## 5. Coverage matrix

| Action | Local (this host) | CI-only (x86_64) |
|---|---|---|
| Create | `EditorViewModelTest`, `EditorWorkspaceRulesTest`, `EditorBatchFixesTest`, `EditorSessionCursorTest` | `EditorMoveToQuestionTest`, `EditorSaveButtonUiTest`, `QuestionEditorUiTest` (new) |
| Copy | `BulkOpsTest` (id maths only) | `BulkOpsDbTest` (fidelity, chaining, ordering) |
| Move | — | `BulkOpsDbTest.moveResetsOnlyCrossPaperSchedules`, `StatsRetentionStreamTest` |
| Delete | — | `RepositoryTest` (log, key, bookmark), `DeletePaperCascadeTest`, `ExamStatsDbTest` |
| Export | 33-class set above incl. `ExportWritersTest`, `Docx*`, `Anki*`; `PdfOversizedBlockTest` | `PdfPaperWriterTest` is `@Ignore`; `BackupRestoreRoundTripTest` |
| Import | `StreamingImportTest`, `ImportBackupRestoreTest`, `ImportPreview*`, `Backup*`, `SafeZipTest`, `FsrsImportGuardTest`, `AnkiSchema11JsonTest` | Room-backed backup/restore round trips |

---

## 6. Not verified

- At audit time no device/emulator was available, so the Compose UI suites were only
  compiled; they were later executed by the workflow's emulator job (259 tests in the
  0.0.81 CI run).
- No Room/SQLite locally: copy, move and delete were verified by reading the store code
  and the CI tests that pin them, not by executing them here.
- PDF byte output (QA-06).
- Real-world sharing: an exported file opened by Anki/Word/browser is not tested here;
  only the writers' output in the JVM suites.

---

## 7. Recommended next steps

1. Historical: add the cross-paper warning and resolve the passage count in the dialog
   (QA-01/QA-02). Current behaviour carries progress across papers and warns in Browse
   and passage management; no learner data is silently lost in the normal path.
2. Give question actions a failure path and a general error dialog (QA-07).
3. Add duplicate/move/copy completion feedback (QA-03).
4. Restore PDF byte coverage (QA-06).
5. **Next release (owner decision):** empty-passage pruning (QA-05), scheduling in
   JSON/ZIP/DOCX paper exports (the remaining QA-08), and whether copies should be
   dedupe-exempt on re-import (QA-04). PDF byte coverage (QA-06) also carries over.
   APKG scheduling, Undo token binding, passage hidden-flag preservation and the
   Bookmarks Study scope shipped in 0.0.81.

---

## Appendix — entry-point map

| Action | UI | ViewModel | Store |
|---|---|---|---|
| Create | `LibraryScreen.kt:405-414`, editor screen | `EditorViewModel.save` (`:957`) | `QuestionStore.saveQuestion` (`:254`) |
| Copy one | `BrowseScreen.kt:1154` | `BrowseViewModel.duplicateQuestion` (`:582`) | `QuestionStore.duplicateQuestion` (`:454`) |
| Copy selection | move dialog `BrowseScreen.kt:887` | `BrowseViewModel.copyQuestions` (`:636`) | `QuestionStore.copyQuestionsToCategory` (`:530`) |
| Move selection | move dialog | `BrowseViewModel.moveQuestions` (`:597`) | `QuestionStore.moveQuestionsToCategory` (`:475`) |
| Delete one | editor (confirmed), Browse row (immediate) | `EditorViewModel.delete`, `BrowseViewModel.deleteQuestion` | `QuestionStore.deleteQuestion` (`:412`) |
| Delete selection | Browse confirm dialog | `BrowseViewModel.deleteQuestions` (`:589`) | `QuestionStore.deleteQuestions` (`:430`) |
| Export | Library format dialog, Browse share/save | `LibraryViewModel.export*`, `BrowseViewModel.exportSelection`/`shareSelectionIntent` | `PaperExporter.render` (`PaperExporter.kt:130`) |
| Import | Import screen preview, Library `.apkg`, Settings restore | `ImportViewModel`, `LibraryViewModel.importAnkiPackage` | `Importer`, `StreamingImportSession`, `AnkiApkgImporter`, `Exporter`/backup restore |
