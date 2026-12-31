# Project notes — MCQ app

App-specific facts for agents working on this repository. The portable process
and tooling rules live in `AGENTS.md`; read that first, then this file. Anything
here is either an owner rule for this product or a fact about this codebase
that is easy to get wrong.

- Repo: `git@github.com:npnpatidar/mcq.git`, branch `main`.
- Stack: Kotlin, Jetpack Compose (Material 3), Room, Navigation-Compose,
  DataStore, Coil, kotlinx.serialization. Single Gradle module `:app`
  (`rootProject.name = "MCQApp"`).
- Application id `com.mcqapp`; the debug variant adds `.debug` and therefore
  installs beside the release. Namespace and Room database class stay
  `com.mcqapp`.
- README documents the app for users; `BUILDING.md` documents a local ARM64
  build path. Neither is a working plan — keep plans out of the repository.

## Product premises (owner rule, set 2026-11-15)

Judge behaviour, find bugs, review and recommend under these premises. A finding
that only exists because one of them is false is not a defect and must not drive
code or copy changes.

- **The user is honest.** Nobody is gaming the app, farming Easy grades, or looking for a
  loophole. Do not design, test or review for adversarial use.
- **Normal-speed learners.** This is an everyday study app, not a speed test. A pace under
  one or two seconds per card is rare and not a population to design for; a rule whose only
  benefit goes to a sub-second speed-runner is not worth its complexity.
- **No clock games.** Do not assume a learner stops the clock, reads the question, then
  restarts it before answering. The pause control exists for interruptions. A scenario built
  on pausing to think *around* the timer is out of scope, so evidence stored as `0 s` should
  be read as a genuinely quick answer, not as a paused one.

## Room schema (version 30)

- The database is at **Room version 30** (`app/src/main/java/com/mcqapp/data/local/AppDatabase.kt`).
  Exported schemas live in `app/schemas/com.mcqapp.data.local.AppDatabase/`, one JSON per
  version; `30.json` is the current one.
- The live upgrade chain at the tail is **25 → 26 → 27 → 28 → 29 → 30**:
  - `MIGRATION_25_26` creates the adaptive ladder (`ladder_versions`, `ladder_blocks`).
  - `MIGRATION_26_27` is FSRS-7: it adds `card_state.stabilityFast`
    (`REAL NOT NULL DEFAULT 0.0`) and `review_log.stabilityFastAfter` (nullable).
  - `MIGRATION_27_28` replaces the ladder with the fixed grading rule
    (`grading_versions`) and drops both ladder tables.
  - `MIGRATION_28_29` adds the back-search columns (`questions.backText`,
    `backTextFolded`, default `''`) and fills them from each explanation, then converts
    every stored one-option question into a flashcard (answer into the back, option and key
    deleted, both `questions.contentHash` and every `card_state.contentHash` rewritten in
    the same transaction so the schedule survives). A flashcard is a zero-option question;
    no type column exists.
  - `MIGRATION_29_30` adds `card_state.suspended` (`INTEGER NOT NULL DEFAULT 0`) and
    `card_state.buriedUntil` (nullable epoch ms). Study pools and counts exclude suspended
    rows and rows buried past the current time; test sampling deliberately does not.
    Bury deadline is the next study-day boundary (04:00 by default). Cards hidden this way
    must stay recoverable from the Study menu. Backups written by v30 need not open on older
    app builds (owner ruling).
- **Owner decisions for the hidden-cards dialog, made after 0.0.82 and not yet implemented.**
  The row's delete action belongs on suspended cards only; a buried row shows restore only,
  because burying is a short, reversible "not today" and should not carry an irreversible
  action beside it. The delete path itself stays confirm-only — no Undo, unlike Browse's row
  delete. Implement both together, in one change, when the dialog is next touched.
- **Two incompatible shapes are both called 27**, because the two parents of the
  merge that renumbered Room to 28 each used that number. A `main` v27 has
  `ladder_versions` and already has the fast-trace columns; a v27 written by the
  pre-merge branch (head `ef2ffa5`) had already copied the ladder into
  `grading_versions`, dropped both ladder tables, and never had the fast traces.
  `MIGRATION_27_28` handles both: the copy runs only when `ladder_versions`
  exists (checked in Kotlin through `sqlite_master`), and each fast-trace column
  is added only when missing (checked with `PRAGMA table_info`). A SQL
  `WHERE EXISTS` guard cannot do this job — SQLite resolves the
  `FROM ladder_versions` reference when the statement is prepared, before any
  filter is evaluated.
- **What 27 → 28 discards:** `ladder_blocks` in full — the pair and card counters,
  the deltas, `outcome` and `decidedAt` behind a v26 automatic or proposal cut
  change have no successor. A version row keeps its `id`, the cut pair,
  `effectiveFrom` and `reason`; the `previousId` chain is discarded. `id`
  ordering reconstructs that chain only for ordinary edits, not after a
  rollback: the released v26 `LadderStore.rollback()` gave the rollback row the
  restored version's predecessor, so that row's parent skips the row it undid.
  `policyVersion` is not reconstructable at all.
- **`reason` is opaque history.** The live grading-rule writer emits only
  `prior`, `manual` or `rule`. Rows migrated or restored from an older build may
  carry `proposal`, `automatic` or `rollback`. Nothing may parse a stored
  `reason` against the current write vocabulary, and a migration must not
  normalise it.
- `review_log` is append-only and is not rebuilt. Its column keeps the name
  **`ladderVersion`** while the entity property is **`gradingVersion`** — the
  column name was deliberately left alone so the log never had to be rebuilt.
  The value now names a `grading_versions.id`; `0` means "written before the
  cuts were versioned".
- Room validates the schema after a migration chain completes, so a missing
  column or a wrong final schema fails the open rather than passing silently.

## Cross-paper moves (owner decision, 2026-11-17)

- A move to another paper **carries progress**: `card_state`, `review_log` and
  `question_stats` rows are re-keyed to the destination paper in the move
  transaction. The schedule (including due date and FSRS memory) and the review
  history survive; the destination paper's statistics include those reviews,
  which the owner explicitly accepted. A same-paper move changes only the
  category and leaves all progress rows alone.
- A question in a passage never moves alone: selecting one member re-homes the
  passage row and moves every member. Browse's dialog and completion toast use
  that passage-expanded count.
- On the rare collision where the destination paper already has a `card_state`
  row for that question, the **destination card and its own history win**, and
  the source paper's review history is **dropped, not merged**. `question_stats`
  keeps the destination counters but points at the destination paper/category.
- `review_log` content stays immutable; `paperId` is the single column a move
  may change (it is re-keyed for ordinary moves, deleted for collided sources).
- `StatsStore`'s calibration cache must be invalidated after rows are re-keyed
  or dropped: its key contains `scopePaperId` but no input moves when only
  `review_log.paperId` changes. The move returns a count of changed rows for
  that purpose.
- Cross-paper changes are confirmed in Browse's move dialog and in
  Library → Passages → edit (change Category). The editor's passage picker is
  same-paper only; it re-verifies cached passages and ignores a stale
  cross-paper pick rather than writing it silently.
- No backup/export format bump: scheduling keys already use the current
  `(paperId, questionId)`.

## Scheduling (FSRS-7)

- The study day starts at **04:00 local time** and is computed from calendar dates
  (`DayBoundary.studyDayIndex` / `boundaryOf`), not by adding fixed 24-hour ticks.
  This keeps due dates, exposure counts, Session day buckets and Anki day numbers
  correct across daylight-saving changes. Elapsed time in the FSRS formula stays
  fractional; only the resulting interval is whole days.
- The engine is FSRS-7: **34 weights**, two stability traces (`stability` slow,
  `stabilityFast` fast) and a difficulty-modulated *mixture* forgetting curve.
  It is a published upstream model, not ours: the constants and the parity vector
  track `open-spaced-repetition/fsrs-rs` tag `v7.0.0` (`model_v7.rs`,
  `parameter_initialization_fsrs7.rs`, `parameter_clipper_v7.rs`) and
  `ts-fsrs` `packages/fsrs/src/models/fsrs-7/`. Both are pinned in
  `FsrsSchedulerTest`; verify any change against those sources, not against an
  in-repo plan.
- **`stabilityFast == 0` means "unknown", not "zero".** Imported cards and rows
  the rebuild has not reached carry it; `FsrsScheduler.fastStabilityOf` collapses
  those onto `stability`. Never write a fabricated `Sf` — with three legitimate
  exceptions: a first exposure, an `Again`, and the Anki SM-2 import bridge,
  which mirrors upstream's `memory_state_from_sm2_scalar` (`Sf = 0.8·S`,
  `D = 5`, ease ignored). Those three are upstream behaviour; do not "fix" them.
- **Stability is not an interval.** `R(t = S)` is not the target retention, so
  every due date comes from `intervalForRetention`'s numerical solve. Do not
  render `S` with a `d` suffix, and do not set `S = interval` on import (the
  Anki path bisects the mixed curve instead).
- **No short-term branch.** Elapsed time stays fractional on purpose; rounding it
  to whole days changes the model. Only the resulting interval is whole days.
- **A failed card relearns in the sitting, but only three times a study day.**
  `FsrsScheduler.MAX_EXPOSURES_PER_STUDY_DAY` bounds the loop: from the third
  exposure a failure takes the model's interval (≥ 1 day) and is due on a day
  boundary. An in-progress card's third exposure is therefore `RELEARNING`
  **with** a positive `intervalDays` — deliberate, not a bug; a *new* card's
  third exposure is `LEARNING` instead. The exposure count comes from
  `review_log` for the `(paperId, questionId)` since `DayBoundary.startOfDay`
  (no counter column), and `FsrsReplay` counts the same way so the statistics
  reconstruct the stored schedule. `StudyStore.exposureInStudyDay` is the live
  source of that count and is covered by `ExposureInStudyDayTest`.
- **21 FSRS-6 weights cannot be converted** to 34 FSRS-7 weights. An upgraded
  install falls back to the defaults with `fsrs_fit_version = 0` and a one-shot
  Settings notice (`SettingsStore.ensureFsrs7`).
- **The card-state rebuild writes only `(stability, stabilityFast, difficulty)`.**
  `dueAt`, `intervalDays`, `reps`, `lapses`, `leech`, `lastReviewedAt` and
  `contentHash` must keep the values the learner already sees; the write is a
  compare-and-set on `lastReviewedAt` so a concurrent review wins.
- **A result that did not train is never stored.** `FsrsTuner.isStorableFit`
  requires `steps > 0` besides a strictly better, finite loss. At `fsrs_items == 0`
  this matches Anki's `compute_params`, which returns the current parameters; for
  `0 < items < 64` it is deliberately stricter, because `fsrs-rs` returns the
  *defaults* there and Anki would adopt them when they score better — which is how
  a thin-data fit could destroy a real one. Do not "fix" this toward Anki. The
  Optimize screen reports storage from the tuner's own flag, never by recomputing
  the loss comparison.
- **A restore does not wait for the rebuild.** `McqRepository.settingsRestore`
  fires it on the process scope, so the restore's success depends on the data and
  settings write alone; a rebuild failure is logged and resumes next launch. Until
  it finishes, un-reached cards schedule from `Sf = S`, and a card reviewed in
  that window keeps the review-derived value (the compare-and-set then skips it).
- `src/test` is split: pure-JVM tests (`FsrsSchedulerTest`, `FsrsOptimizerTest`,
  the parsers, statistics) run on the ARM64 host; anything touching Room or
  SQLite is Robolectric and only CI (x86_64) can run it.

## Anki interoperability

- Export writes a legacy schema-11 `.apkg` with no `meta`, which Anki upgrades on import.
  Deliberate: Anki 11 -> 18 upgrade is the officially supported path for old clients.
- The notetype has three fields: Front, Back, and `mcqapp` (a JSON copy of the question). The
  card template renders only Front and Back; the third field exists so importing a deck back
  recovers options and correct answers exactly, because a readable back field cannot represent
  option boundaries.
- Options go on the **front** of the card, the correct answer(s) and explanation on the back.
- Media in fields is referenced by **filename** (`mcqapp-0.png`), never by the numeric zip
  entry name. Anki keys its import media map by filename, so a numeric `src` never resolves.
- **Import accepts modern packages.** Anki 2.1.50+ writes `collection.anki21` or a
  zstd-compressed `collection.anki21b` (schema 18, `decks.name` using `\x1f` as the folder
  separator) beside a one-note `collection.anki2` compatibility stub. The collection is
  chosen from `meta`: v3 → `anki21b`, v2 → `anki21`, v1/absent → `anki21` else `anki2`,
  with `anki21`/`anki21b`/`anki2` as the fallback. The stub is never imported; the
  collection and the `media` manifest may be zstd frames, decoded by the app's vendored
  pure-Java decoder (`com.mcqapp.data.anki.zstd`; no dependency, no native code, no
  `Unsafe`/`VarHandle`/foreign API), and the manifest is JSON in legacy packages but
  protobuf `MediaEntries` in v3 ones. Both are parsed, and `\x1f` becomes `::` so the
  category tree survives. A stub-first package used to import zero questions and show an
  empty "Imported" dialog.
- **The SM-2 import bridge solves at Anki's historical retention, not the learner's target.**
  `AnkiScheduling.HISTORICAL_RETENTION = 0.9` feeds
  `FsrsScheduler.stateForInterval`, mirroring upstream's
  `memory_state_from_sm2_scalar(w, interval, sm2_retention)` and Anki's
  `historical_retention` deck option (default 0.9). The learner's desired retention
  deliberately does **not** influence an import: moving that slider must never reinterpret
  cards imported yesterday. `fromAnki` takes no retention argument and solves at
  `HISTORICAL_RETENTION` unconditionally.
- **Known limitation: an `.apkg` deck's stored FSRS state is ignored.** Importers do not read
  `cards.data` (`{"s","d","dr","decay","lrt"}`, `anki/rslib/src/storage/card/data.rs`), so a
  deck that itself uses FSRS is re-derived from the interval through the SM-2 bridge — always
  `D = 5`, and a stability the source deck already knew is lost. The column's key names are a
  serde detail rather than a documented format, which is why this is deferred, not done. If it
  is ever implemented, fall back to the bridge whenever `data` is absent or unparsable.

## Plain-JSON export format

- `version` is load-bearing, not decorative: it decides how `scheduling` keys resolve.
  This build writes **2**; a file without the field reads as **1**. Never change the key
  shape without bumping it, and never write a version the reader does not branch on.
- Version 2 keys `scheduling` `"<paperId>\u0000<questionId>"` and additionally writes the
  bare question id **only** when that id has a studied row in exactly one paper
  (`reps > 0 || dueAt > 0`, the exporter's own skip rule). The alias is what lets a build
  from before version 2 restore progress; without it an old install restores nothing and
  says nothing.
- Both readers resolve keys through `CardScheduleMapping.lookupCardSchedule` — one helper,
  because two orderings drifted apart once already. v2 tries composite then bare; v1 tries
  bare then composite. A future version keeps v2 precedence unless a bump says otherwise.
- Accepted costs: the alias roughly doubles the `scheduling` payload for a fully studied
  bank, and compatibility is one-directional — an old reader gets the unambiguous ids and
  silently gets *nothing* for a colliding id, never another card's schedule. The separator
  is a NUL and ids are not sanitised, so a hand-edited id containing a NUL could collapse
  that distinction; that is a crafted-file scenario, not an honest one.

## Local-folder snapshots (automatic backup)

- Settings → Backup & data is grouped into **Automatic backup** (local-folder
  snapshots), **Manual backup file** (Backup (zip), Share backup, Restore
  backup) and **Export and share** (Export all data, Share all data, Export
  logs), followed by storage and PDF export. The old `Data` heading string was
  removed. Manual backup/export behaviour is unchanged; old backup files still
  restore.
- Snapshot state lives in its own Preferences DataStore file `snapshot`
  (`snapshot.preferences_pb`), not `settings.preferences_pb`: folder URI,
  random device id, last snapshot/check metadata, hashes, last size and last
  error. It is deliberately excluded from Android cloud backup and
  device-to-device transfer because both `res/xml/backup_rules.xml` and
  `res/xml/data_extraction_rules.xml` are allow-lists containing only
  `sharedpref` and `datastore/settings.preferences_pb`; it is also never written
  into `settings.json`. The database/logs/external exclusion is unchanged;
  local-folder snapshots are user-driven files in the chosen folder, not
  Android cloud backup.
- Split format (version 1, `SnapshotFormat`): a reusable content blob
  `content-<hash16>.zip` (`manifest.json` + `content.json`, the bank export
  without scheduling/bookmarks/attempts) plus a
  `progress-<deviceId8>-<yyyyMMdd-HHmmss>.zip` progress snapshot carrying
  schedules, review log, attempts, bookmarks, settings and study sessions.
  The progress snapshot's entries are written and required in fixed order:
  `manifest.json` → `progress.json` (bookmarks only) → `settings.json` →
  `attempts.json` (a streamed JSON array of `AttemptDto` in pages of 25, its own
  entry, not inside `progress.json`) → `study.json` (streamed study rows). A
  missing, out-of-order or re-packed part is refused. The content blob is
  written only when the library changes; its hash is the SHA-256 of the
  `content.json` bytes (`<hash16>` = first 16 lowercase hex). The progress
  snapshot is written when progress changed; its change hash is the SHA-256 of
  the study, bookmarks, attempts and settings payloads (each prefixed with its
  entry name and a NUL separator) with the manifest deliberately excluded
  (`exportedAt` changes every run), so unchanged progress writes nothing. An
  existing content blob is trusted only if its manifest hash matches; a missing,
  truncated or garbage blob is rewritten and read back (one retry, then a clean
  failure). A write is refused before touching the folder if grading settings
  moved while it was being built (`GradingSettingsMovedException`), so the next
  hourly run retries. Progress filenames use UTC timestamps and an 8-character
  device id; no hard one-device-per-folder restriction is coded, only
  non-colliding progress names and hash-shared content blobs.
- Retention (`SnapshotRetention`): keep the union of the newest **48 hourly**
  progress snapshots and the newest snapshot of each **local calendar day in
  the last 14 days** (today inclusive); delete the rest. Clean up stale
  `<name-without-.zip>.tmp.zip` snapshot writes (plus legacy `.tmp` and
  provider-mangled `….tmp.zip` shapes) older than 24 hours (fresh temps belong
  to a write in flight).
  Keep every content blob referenced by a kept progress snapshot (plus the
  current one) and prune unreferenced `content-<hash16>.zip` blobs after
  re-listing the folder, so a failed progress delete still keeps its blob
  referenced while unreferenced blobs are still pruned. If any kept progress
  manifest is unreadable or its content hash is invalid, or the folder cannot be
  re-listed, skip content pruning for that round. Only exact managed names
  (`content-<16 hex>.zip`, `progress-<8 hex>-<yyyyMMdd-HHmmss>.zip` and their
  temp writes) are ever read, written or deleted; foreign files are untouched.
  Writes go via `<name-without-.zip>.tmp.zip` + rename with a direct-write
  fallback; the `.zip` ending keeps Android's SAF provider from appending one.
  Retention is folder-wide across devices: all progress snapshots in the folder
  share the 48-hourly / 14-daily budget, so one device per folder is recommended
  even though device ids keep file names from colliding.
- Scheduling (`SnapshotScheduler`): framework `JobScheduler` only — no
  WorkManager and no new dependencies (SAF + JobScheduler). Job id **7100**,
  1-hour periodic interval, persisted across reboots; manifest declares the
  normal `RECEIVE_BOOT_COMPLETED` permission and `SnapshotJobService` with
  `BIND_JOB_SERVICE`. No network/charging/idle constraint. **Best effort only**:
  JobScheduler is inexact and Doze/battery optimisations may delay a run; it is
  not an exact alarm. `McqApplication.onCreate` reconciles on startup via
  `SnapshotScheduler.syncFromPreferences` (reads only the snapshot DataStore on
  IO): schedule when a folder is configured and its persisted read/write tree
  permission is held (only if the pending job is absent or stale, so an existing
  period is not restarted), cancel when not. `SnapshotJobService.onStopJob`
  cancels its in-flight write and returns false (no immediate retry; the next
  period recurs). Choosing/Changing a folder takes persistable permission, sets
  the URI, schedules and runs a first snapshot. The hourly and manual runs share
  one `Mutex` so they cannot race.
- Restore (`SnapshotManager.restoreSnapshot` → `BackupRestorer.restoreSnapshot`):
  the picker lists readable progress snapshots newest first with counts and
  size; rows whose content blob is missing are disabled; foreign/unreadable
  snapshots are skipped. The confirmation shows snapshot and current-library
  counts and the settings-apply note. `Replace everything` validates the
  progress head (`manifest.json`, `progress.json`, `settings.json`), the content
  manifest and cross-manifest `contentHash` equality BEFORE any table is wiped;
  the streamed `content.json` payload's SHA-256 is then verified inside the
  restore transaction before commit (a mismatch throws and rolls the transaction
  back, leaving the DB unchanged). Wipe + replay happen in one Room transaction
  (content streamed through the importer, bookmarks from `progress.json`,
  attempts streamed page by page from `attempts.json`, study rows batched and
  card hashes reconciled). Settings and the in-progress test are applied after
  commit, and their failure is a **partial restore** with the same partial-note
  semantics as a full backup restore. The success report reuses the restore
  report flow (`Restore backup`). Restoring never deletes or edits existing
  folder files.
- Privacy/offline: the snapshot feature has no network code and snapshots are
  **unencrypted**. They stay on the device unless the user's own external sync
  app (for example Syncthing or FolderSync) syncs the chosen folder. Android
  11+ `ACTION_OPEN_DOCUMENT_TREE` cannot grant the root of internal storage,
  top-level Download, or `Android/data`/`Android/obb`; a regular subfolder is
  needed, and the Automatic backup help says so for Download/root. Lost/revoked
  tree permission, a missing folder and a failed write are clean state errors:
  the status line explains (`Folder access was lost…`, `The snapshot folder no
  longer exists…`, `The last snapshot could not be saved.`), the folder label
  becomes `Folder no longer exists` when the tree is gone, Back up now and
  Restore from snapshot are disabled while permission is lost/folder missing,
  and Change/Remove folder remain available. A failed `takePersistableUriPermission`
  reports `Could not keep access to that folder. Choose it again.` Remove folder
  confirms and stops automatic backups without deleting files already in the
  folder.

## Hosts and environment

Two hosts have been used. `. /sdcard/repo/apk-build/env.sh` exports `JAVA_HOME`,
`ANDROID_HOME` and `MCQ_AAPT2_OVERRIDE` (the `aapt2` the ARM64 host needs) and
`MCQ_REPO`.

### Termux / Android host (repo at `/sdcard/repo/mcq`)

```bash
. /sdcard/repo/apk-build/env.sh
cd "$MCQ_REPO" && sh gradlew :app:assembleDebug :app:testDebugUnitTest \
  $MCQ_AAPT2_OVERRIDE --no-daemon
```

- The `aapt2FromMavenOverride` is only needed on the Termux host (ARM64); `env.sh` exports it
  (`MCQ_AAPT2`, default `/opt/android-aapt2/aapt2`). GitHub Actions uses the bundled `aapt2`
  and passes no override. The old `/tmp/ncal-aapt2/aapt2` path no longer exists.
- `run-jvm-tests.sh` used to select classes by grepping the source for the **word**
  Robolectric, so a comment could hide a class: `NoDeadCodeTest`, `MistakesTest`,
  `BackupStreamingReadTest`, `ScaledRowStorageTest` and `DownscaledImagesTraversalTest` were
  silently skipped. It now selects on `^import org.robolectric`, so a full local pass covers
  them. If a future edit reintroduces a word-match, the symptom is a lower class count.
- The ARM64 hosts (Termux and the NixOS arm64 host) fail Robolectric tests that open a real
  SQLite database with "The Robolectric native runtime is not supported on Linux (aarch64)".
  CI (x86_64) is authoritative for those. Pure-JVM tests do run locally.
- Never add a test dependency without asking; the project deliberately uses no SQLite driver
  library and calls `android.database.sqlite` under Robolectric instead.
- APK artifacts download to `/sdcard/Download` (see "CI, artifacts and releases").

### NixOS arm64 host (repo at `/home/naresh/repo/mcq`)

There is no `env.sh` at `/sdcard` and no `/sdcard` here; use the repo's own
environment instead (verified 2026-10-23):

```bash
. apk-build/env.sh          # exports JAVA_HOME, ANDROID_HOME, MCQ_AAPT2_OVERRIDE;
                            # runs apk-build/setup-env.sh if pieces are missing
sh gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin \
  $MCQ_AAPT2_OVERRIDE --dependency-verification=lenient --no-daemon
```

- `env.sh`/`setup-env.sh` manage everything under `/tmp/mcq-apk-env` (jdk17, qemu, the
  x86-64 sysroot and the aapt2 wrapper at `/tmp/mcq-apk-env/aapt2/aapt2`). This replaces
  the old ad-hoc `/tmp/ncal-*` layout; a full rebuild after a reboot takes ~6s because the
  Nix store keeps the artifacts. The SDK itself is `/home/naresh/android-sdk` and persists.
- `/opt/android-aapt2/aapt2` does not exist here; the override the scripts produce is
  always `/tmp/mcq-apk-env/aapt2/aapt2`.
- `run-jvm-tests.sh` does not exist on the NixOS arm64 host. Pure-JVM selection: files without
  `^import org.robolectric` that contain `@Test` (helper files break the `--tests` list), with
  **unquoted** class names — zsh passes embedded quotes straight through and Gradle then
  matches nothing. The authoritative class count is the number printed by
  `:app:testPureJvm` on each run (it grows with new guards and features); do not
  hard-code it here. The
  `:app:testPureJvm` Gradle task now codifies this selection rule so it no longer
  depends on a shell recipe.
- Robolectric/SQLite tests still fail locally (aarch64); CI remains authoritative.
- APK artifacts download to `/home/naresh/Download`, not `/sdcard/Download`:

```bash
gh run download <run-id> --name app-debug   -D /home/naresh/Download   # -> app-debug.apk
gh run download <run-id> --name app-release -D /home/naresh/Download   # -> app-release.apk
```

## Localisation and user-facing copy

- English is the base locale (`res/values/strings*.xml`); a complete **Hindi**
  translation lives in `res/values-hi/strings*.xml`. Keep names and format
  specifiers identical across locales; plurals need both `one` and `other`.
- Users pick a language in **Settings → Appearance → Language**
  (`AppLanguage`: SYSTEM / ENGLISH / HINDI). SYSTEM follows the device. API 33+
  uses platform per-app locales (`LocaleManager`); older APIs wrap the Activity
  context. User-facing copy is resolved with the selected locale, not just the
  system one.
- All user-facing errors are string resources with plain, friendly wording; raw
  exception detail goes to `Logger` only. Data-layer fallback titles are stable
  **tokens** (stored values must not change because SQL/search compare titles by
  equality) and are resolved to localized display in the UI.

## CI, artifacts and releases

- **Every reported bug ships with a regression test in the same PR** — a unit
  test for logic/data, a UI test for layout/interaction — and it must fail on
  the old behaviour. Owner rule; the portable form is in `AGENTS.md`.
- The workflows are `.github/workflows/build.yml` (build, unit tests, lint, UI
  test) and `.github/workflows/release.yml` (publish on a tag). The release
  workflow signs with the real keystore from CI secrets and uploads
  **`mcq-<tag>-signed.apk`** plus **`mcq-<tag>-signed.apk.sha256`**; it creates
  the release with auto-generated notes. A supervisor caveat, when there is one,
  is prepended afterwards with `gh release edit --notes-file`.
- Every release also needs **user-facing notes** (AGENTS.md owner rule): plain
  language, what changed for the learner, how the UI/behaviour will feel, and a
  concrete before/after example or scenario. The auto-generated PR list is not
  a substitute. Say "nothing user-visible changed" when that is true.
- A release tags the **merge commit** on `main` as `0.0.N`; `0.0.84` is the
  published release (a patch to 0.0.83 after the owner reported four visible
  defects: the "In a correct option" pill could borrow another question's
  answer key when option ids repeat — every `correct_answers` join now
  correlates on the question as well; clearing bookmarks left filled row
  icons — bulk writes now refresh the row flags and Undo refills them; the
  Search match-in chips wrapped to three lines — they are one sideways
  strip on both surfaces and "All six" now toggles back to no fields; and
  Browse's four card filters wrapped to two lines while its search hint
  doubled — both are one-line chrome. A Browse snapshot written before
  0.0.83 restores with defaults instead of a null-check crash, and a tag
  deep link uses one escape to match Navigation 2.10.2's one decode.
  Review follow-ups: Hindi bulk row no longer clips, tag reads use the
  normaliser, Tags screen semantics speak their action and errors, and
  the Anki whitespace transform is shared. Release notes disclose that
  no fields ticked means no matches).
  `0.0.83` shipped search where the learner chooses where a word may
  match — Question, Any option, Correct option, Explanation, Tags, Passage —
  and each result carries a labelled, colour-coded location pill; a blank
  query labels nothing; "Bookmark all (N)" covers the whole result set with
  Undo, and a failed summary write no longer shows a stale count. Browse has
  the same six chips in a single horizontally scrolling strip above the list,
  an exact folded-tag filter wired through all five SQL paths with
  process-death and deep-link persistence, and an Add tag action over the
  selection; the editor suggests existing tags with counts as you type, and
  a new Tags screen in the drawer censuses every tag across all papers with
  per-paper Study / Test / Browse actions, disabling Test where a paper's
  tagged questions are all flashcards. Study names the tag being studied,
  and tags stay in step across imports, Anki round-trips, CSV writes, quick
  capture and JSON; tag-only edits no longer change the identity hash.
  Known asymmetries disclosed in the release notes: the result header can
  show a bounded `N+` while the bulk count is exact, the summary's `catch`
  emits an empty count but has no retry policy, and the two recorded hidden
  card decisions remain unimplemented.
  `0.0.82` shipped the Study hidden-cards dialog — the list under the paper
  name now says "hidden" because it holds suspended and buried cards, scrolls
  inside a height-bounded popup, shows each card with a status mark and two
  icon actions, restores instead of "Unsuspend", and deletes a question after
  a confirmation that names the card and states the schedule, review history,
  statistics and bookmark go with it; a failed delete is reported inside the
  popup; the row's icons sit on even 16 dp gaps in deliberate 40 dp boxes; a
  successful Retry on the Study load-error screen now clears the error.
  `0.0.81` shipped actionable findings on Statistics and History — one-tap
  paper/category/tag Study and Retest with a usable test length, and an
  unresolvable weakest row that says why; save-and-exit of a live test with a
  resume card on Library; all three Anki export paths — Library, Browse
  selection and Bookmarks — carry real FSRS schedules; passage resets keep
  suspended/buried flags with honest disclosure; bookmarks as a normal Study
  scope; token-bound Browse Undo; and Browse's search stays pinned while
  chips/category fold behind a toggle. The Library Mistakes shortcut also moves
  after Edit. Questions render exactly as stored). QA-04/05/06 and scheduling in
  JSON/ZIP/DOCX paper exports were considered and declined by the owner; the
  current behaviour is kept. `0.0.80` shipped theme import
  accepting one JSON file with per-mode light/dark accents and a single-palette
  file with a derived other mode, plus dependency-free Base16/Base24 scheme
  YAML from the tinted-theming corpus; `themes/proof.json` ships the upstream
  Proof palette as a ready-to-import single file with MIT attribution in
  `LICENSES/PROOF-MIT.txt`; existing themes and backups keep their exact
  behaviour. `0.0.79` shipped display-preserving
  performance work — conditional MathJax, width-aware measured-height cache,
  decoded data-URI image cache, Browse window parsing/publication off Main,
  isolated Test countdown, and batched import/restore work; nothing user-visible
  changed. `0.0.78` shipped the import/restore
  completion summary fitting on a small screen: a bounded scrollable report
  with the follow-up actions and OK always reachable, a clickable scrim
  restoring outside-tap dismissal for restore, and small-screen instrumentation
  coverage. `0.0.77` shipped the in-app rich
  passage editor — text/image/table/formula/chemistry blocks, editable rich
  cells, a pickable passage picture, live preview and Save/Cancel/Discard —
  with a Browse passage-header edit action, a sticky content-gated member-
  schedule reset notice read from a fresh count, structure captures that no
  longer dirty an untouched passage, the passage picture in Results, and
  JVM/Robolectric/instrumentation coverage including category-only schedule
  preservation. `0.0.76` shipped rich table cells —
  text, formulas, pictures and chemical structures in one cell — with a
  chip/popup editor, formulas typeset instead of raw MathML, fixed-layout
  wrapping, structure capture and export-time rendering in
  HTML/DOCX/PDF/Anki/ZIP, same-line reaction labels, a water question drawn as
  H–O–H, AI-schema cell objects and validated examples, and backup/import/
  round-trip coverage. `0.0.75` centred reaction schemes whose
  atom labels keep the standalone bond proportion, terminal CH₃ labels,
  molecular formulas in options as typeset MathML formula blocks, standalone
  structures sized by a common bond scale, a true content-height pin for
  inline formulas, and formula blocks in the Results TalkBack description.
  `0.0.74` shipped
  readable, theme-coloured chemistry diagrams with exports on light surfaces,
  a content-sized MathLive editor with a dark flat phone menu, and the two
  organic reaction questions in the sample bank. `0.0.73`
  fixed the chemistry preview refresh and the one-shot leech notice.
  `0.0.72` added chemical formulas and SMILES structural diagrams
  across editor, AI schema, on-screen content, TalkBack and exports, bundled
  offline SmilesDrawer with no Gradle dependency, plus a benzene question in
  the sample bank. `0.0.71` added the shared paper/category scope sheet on Search,
  Bookmarks and Passages; scoped Bookmarks count and export; a paperless-import
  fix; and a larger, sideways-scrolling review calendar. `0.0.70` was screenshot-driven
  UI polish: single-line paper titles, Browse row Delete replacing per-question
  Duplicate, a compact passage action, a reachable AI-schema Share button,
  optional schema containers with base64-only inline images, a fast-stop Study
  fix and a shard-script fix. `0.0.69` was the general-improvements programme:
  scoped search, undo,
  bulk actions, duplicate finder, first-run chooser, tag/mistake Study, CSV
  import, quick capture, keyboard shortcuts, honest statistics, test UX,
  accessibility and theme fixes. `0.0.68` added optional grade confirmation,
  the reporting-only daily goal, suspend/bury (schema 30), the AI schema
  generator and toned messages. `0.0.67` fixed modern Anki `.apkg` import;
  `0.0.66` added flashcards, keyless self-grading and the sample reload;
  `0.0.65` the scrollable import summary and non-text answers on reveal,
  `0.0.64` the bookmark-removal clarity and aligned Study clock, `0.0.63` the
  scrollable export dialogs, `0.0.62` the whole round-2 review pass.
  Room schema is **30**.
  Round-2 review reports are in `review-reports-2/` (PR #94, merged); the fix
  work is PR #95 (merged).
- **Flashcards.** A question with zero options is a flashcard: front = the stem
  elements/image, back = `explanationElements`/`explanationImage`. The type is
  derived, never stored. **Any question without an answer key** — a zero-option
  card or a keyless MCQ — is self-graded in Study (Show answer, then
  Again/Hard/Good/Easy; `wasCorrect`/`wasGuess` null, `gradeSource` CHOSEN),
  studied only (never sampled into tests), searchable by their back, and their
  back resets the schedule through `CardContent` while an MCQ explanation does
  not. One prompt = one answer: the identity hash is prompt-only, and a changed
  back is an answer update. One-option questions are invalid; importers convert
  them and schema 29 converts any stored ones. The bundled sample bank
  demonstrates each back kind: text, table, formula, image, bilingual and a
  passage-member card, plus the one-option conversion edge.
- `:app:testDebugUnitTest` has stalled at its 10-minute timeout at a **different
  class each run** (`BlueprintPreviewFreshTest`, `Fsrs7UpgradeTest`,
  `SignalQueryTest`). Cause (proven by a CI `jstack` sentinel): a DataStore write
  cancelled mid-flight — `withTimeout` around `dataStore.edit`, on a loaded
  runner — poisons the process-wide write actor (`updateData` runs the caller's
  transform under the caller's own context inside that one loop), so every later
  DataStore call parks forever with the whole JVM otherwise idle. **Never cancel
  a DataStore write**: bound the *wait* instead (`runOffMainWhilePumping` never
  cancels or interrupts its block). `DataStoreWriteCancellationGuardTest` pins
  this; the suite runs as a 4-way shard matrix, and the JVM is recycled every 40
  classes. Do not raise the task timeout to get past a stall — that hides the
  poison.
- CI uploads six artifacts (`if: always()`): `app-debug`, `app-release`,
  `lint-report`, `ui-test-results`, `test-durations`, and the unit-test results
  as a 4-way matrix `test-results-shard-0..3`. A `test-durations` probe job runs
  the unsharded suite **only on nightly and pushes to main** — never on a PR —
  writes `test-durations.tsv` with `:app:writeTestDurations`, and caches it under
  a run-scoped `actions/cache` key with the stable `test-durations-` restore
  prefix. PR shard jobs restore the newest cached manifest and pass it as the
  third argument to `apk-build/test-shards.sh`; when no cache exists yet they
  call it with two arguments (balanced by count), exactly as local runs do.
  `unit-test` has **no** `needs` edge on the probe, so a slow or failed unsharded
  pass can never skip the shards. A Robolectric lost-wakeup wedge in one shard
  reports alone and dumps its thread stacks instead of holding the branch. Gradle caches use a run-scoped
  `actions/cache` key, a `gradle-nightly-` restore prefix for the refreshed metadata, and (on the
  PR jobs, whose saves use `gradle-run-`) a `gradle-run-` fallback prefix so a cache saved by an
  earlier PR is restorable instead of orphaned. setup-java never saves on an exact-key hit, so
  the nightly `--refresh-dependencies` result would otherwise be thrown away. After every push,
  download both APKs and keep them under these exact names:

```bash
gh run download <run-id> --name app-debug   -D /sdcard/Download   # -> app-debug.apk
gh run download <run-id> --name app-release -D /sdcard/Download   # -> app-release.apk
# unit-test results: repeat --name test-results-shard-0 .. -3
```

- **Debug builds are signed with the committed `apk-build/debug.keystore`.** CI
  runners are ephemeral, so a freshly generated debug key each run changed the
  signer and a new CI debug APK could not install over the previous debug
  install ("App not installed"). The key is a *debug* key: deliberately public
  and non-secret (standard `android`/`androiddebugkey` credentials, cert
  SHA-256 `74:7D:D7:74:F5:EC:8E:4E:88:E0:C5:AB:65:6D:5D:95:2C:67:FA:06:22:BF:10:48:48:82:DC:E9:F5:A9:81:23`),
  which is why `.gitignore` carries a narrow exception for exactly that path
  while every other `*.keystore`/`*.jks` stays ignored. **Never add a similar
  exception for a release key.** Replacing the committed debug key changes the
  debug signer, so the already-installed debug app needs one uninstall first.
- `/sdcard/Download/app-debug.apk` and `/sdcard/Download/app-release.apk` are always the
  latest build. The debug variant has `applicationIdSuffix = ".debug"`, so it installs as
  `com.mcqapp.debug` **beside** the release (`com.mcqapp`) with its own data directory and
  FileProvider authority; the two can be installed at the same time and neither replaces
  the other. A release APK still only installs over a release with the same signing key,
  and the CI release is signed with a throwaway key.
- **The signed release asset from the tag is the genuinely signed one.** The CI
  `app-release` artifact is built with a throwaway key and will not install over
  a real release install; `mcq-<tag>-signed.apk` from the GitHub release uses the
  real keystore and does.
- `gh` here lacks `--clobber`: download to a scratch directory, then copy over
  the final files. Downloads are slow on this host — run them in the background.

## GitHub access

- **GitHub SSH is set up on this host** (`~/.ssh/id_ed25519`, `~/.ssh/config`, key
  `termux-mcq-20261115` on the account), so `origin` pushes over `git@github.com:npnpatidar/mcq.git`
  work from git and lazygit. `gh auth setup-git` is also configured, so HTTPS still works as a
  fallback. A new device only needs `sh github-ssh-bootstrap.sh` from the bundle in
  `/root/.config/github-auth/` (also on `/sdcard/repo/.github-auth/`): it generates a per-device key,
  logs `gh` in with the bundled token, and registers the key on GitHub with no browser step.
- **Never point a branch's upstream at a raw URL.** `branch.<name>.remote` must be `origin`;
  a URL there makes git treat the URL as a remote name and lazygit's push fails with
  "could not read Username for 'https://github.com'".
- On this ARM64 host, Robolectric/SQLite tests cannot run, so a green local compile is not
  a green CI: the first CI run is where the new Room-backed tests actually execute.
