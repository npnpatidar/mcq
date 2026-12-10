# Demo feature tracker

Tracks live in-app demo scenes for MCQ features (pilot pattern: hand-written Compose scene, DemoKit, no media, sample-paper content, en+hi strings, TalkBack description, parity/UI test).

**Status legend:** `[ ]` todo · `[~]` in progress · `[x]` done · `[-]` skipped/blocked

## Pilot
- [x] **Hidden cards (Bury/Suspend/Hidden-cards dialog)** — Study overflow → Suspend → hidden list (restore/delete). Sample: `q-sci-1`, `q-fc-table`, `q-math-3`. Branch `feature/whats-new-demo`. *Risk:* no long-press; delete is confirm-only; count == hidden-list size.

## Batch 2 — Study core (P1/P2)
- [x] **Answer + Check (Simplified)** — tap option → Check → verdict/“Next in …” → Next. Sample: `q-sci-1`. *Risk:* no 4-grade row in simplified; not “Show answer”. (demo: `study_check`, Wave 1)
- [x] **“I’m guessing”** — Guessing on → pick correct → Check → “Guessed right — marked Again”. Sample: `q-sci-1`. *Risk:* pre-reveal, keyed MCQ, simplified only. (demo: `guessing`, Wave 1)
- [x] **Study scope picker** — overflow → Study scope → Wrong answers / By tag / Bookmarked → Start studying. Sample: tag `states-of-matter`. *Risk:* By-tag needs selection; navigates to new route. (demo: `study_scope`, Wave 1)
- [x] **Bookmark in study** — header bookmark toggle (outline→filled). Sample: `q-sci-1`. *Risk:* shared per-question state; no toast. (demo: `study_bookmark`, Wave 1)
- [x] **Self-graded / flashcard reveal** — Show answer → Answer shown → grade Again/Hard/Good/Easy (one tap). Sample: real `q-fc-*`. *Risk:* no Correct/Incorrect verdict; no Guess/Check. (demo: `flashcard_reveal`, Wave 1)

## Batch 3 — Study follow-ups (P2/P3)
- [x] **4-button grading + intervals** — revealed card shows Again/Hard/Good/Easy with interval previews. *Risk:* intervals dynamic; theme grade palette. (demo: `grade_intervals`, Wave 2)
- [x] **Dwell clock pause/resume** — tap running clock → Paused → Resume. *Risk:* only unrevealed/not-on-break; band ≠ score; auto-pauses. (demo: `dwell_pause`, Wave 2)
- [x] **Session summary / stopped early** — Done for now → summary + Study again. *Risk:* recall % hidden when any self-graded card. (demo: `session_summary`, Wave 2)
- [x] **Break reminder / Take a break** — 10 reviewed → Take a break → Resume. *Risk:* hard to stage in 15s. (demo: `break_reminder`, Wave 2)
- [x] **Why-this-card labels (New / Likely to be forgotten soon / Tricky)** — reason/leech chips. *Risk:* state-driven; needs seeded state. (demo: `why_this_card`, Wave 2)
- [x] **Tricky-cards drill (leeches only)** — leeches-only route → one pass summary. *Risk:* route mode, needs leech data. (demo: `tricky_drill`, Wave 2)

## Batch 4 — Browse / Search / Bookmarks (P1/P2)
- [x] **Browse search + collapsible filters** — expand filters → type `water` (debounced) → narrow → clear. Sample: `q-sci-2`. *Risk:* 300ms debounce; search stays sticky. (demo: `browse_search`, Wave 3)
- [x] **“Match in” field ticks + match pill** — untick Tags → result changes → All six; pill shows field. Sample: `q-sci-1`. *Risk:* empty set matches nothing. (demo: `match_in_fields`, Wave 3)
- [x] **Global search → open in Browse** — type `molecule` → tap result → Browse focused/highlighted. Sample: `q-sci-2`. *Risk:* committed query drives snippets. (demo: `global_search`, Wave 3)
- [x] **Bookmark question (Browse) + Bookmarks screen** — bookmark row → Bookmarks list → open. Sample: `q-sci-1`. (demo: `bookmark_browse`, Wave 3)
- [x] **Category/scope filter (Browse & Search sheet)** — pick Chemistry / scope sheet paper→category. Sample: `cat-chemistry`. *Risk:* immediate-apply scope sheet. (demo: `category_scope`, Wave 3)
- [x] **Selection mode + bulk action** — Select → pick 2 → overflow action. *Risk:* selection clears on filter/scope change. (demo: `selection_bulk`, Wave 3)
- [x] **Bulk move/copy with disclosure** — Move → pick category → moved snackbar. *Risk:* cross-paper history collision warned. (demo: `bulk_move_copy`, Wave 3)
- [x] **Per-row delete with Undo** — delete → confirm → Undo. *Risk:* never one-tap. (demo: `delete_undo`, Wave 3)
- [x] **Export/share selection** — Export → format → Save/Share. *Risk:* format caveats; system picker. (demo: `export_share`, Wave 3)

## Batch 5 — Browse/Search follow-ups (P2/P3)
- [x] **Duplicate finder / merge** — always shows a duplicate group → choose keeper copy; no merge or delete is performed (the “No duplicate questions found” state is never shown). *Risk:* destructive/schedule meaning. (demo: `duplicate_merge`, Wave 4)
- [x] **Move to position / passage header reorder** — reachable range / move passage block. Sample: `passage-1`. *Risk:* clamped to passage-group edges. (demo: `move_position`, Wave 4)
- [x] **Study bookmarks (scoped)** — Study bookmarks → study opens. *Risk:* single-paper sitting. (demo: `study_bookmarks`, Wave 4)

## Batch 6 — Library / Import / Backup / Passages (P1/P2)
- [x] **Library home (Study/Test/Browse + due counts)** — paper card with due/new label → tap Study. *Risk:* count dynamic; Test opens setup sheet. (demo: `library_home`, Wave 4)
- [x] **Test setup sheet** — Test → sheet (type/count/options) → Start. *Risk:* controls must match real sheet. (demo: `test_setup`, Wave 4)
- [x] **Create paper / add-first-question nudge** — Add-paper button (FAB) → type name → Save; ends on the new empty paper card with its first-question action. The editor never opens. *Risk:* ensures category. (demo: `create_paper`, Wave 4)
- [x] **Import file → preview → report** — pick file → preview badges → Import → completion actions. *Risk:* backup ZIP rejected here; large-bank notice. (demo: `import_preview`, Wave 4)
- [x] **Export paper (format picker)** — Export → format list → Save. *Risk:* whole vs selection; content-only caveat. (demo: `export_paper`, Wave 4)
- [x] **Quick capture (share-to-app)** — share text → Save to bank dialog → Save. *Risk:* needs external share. Trim: the share entry itself is not enacted — the demo opens Quick capture via the Library menu. (demo: `quick_capture`, Wave 4)
- [x] **Passages manager** — Library menu → Passages drawer → Show questions → Add passage (opens the new-passage editor). No scope step and no Browse phase. Sample: `passage-1`. (demo: `passages_manager`, Wave 4)
- [x] **Backup & restore** — show backup/restore confirm guardrails (manifest/counts/back up first). *Risk:* restore destructive — do not demo actual destructive restore. (demo: `backup_restore`, Wave 5)

## Batch 7 — Library follow-ups (P3)
- [x] **First-run welcome chooser** — Try the sample / Create / Import. *Risk:* genuine first-run only. (demo: `welcome_chooser`, Wave 5)

## Batch 8 — Editor / AI schema (P1/P2)
- [x] **New question + Save (MCQ)** — type stem+options → tick correct → Save. *Risk:* save gated. (demo: `new_mcq`, Wave 5)
- [x] **Card type MCQ ↔ Flashcard (confirm)** — switch to Flashcard → confirm clears options. *Risk:* confirm only when options would be lost. (demo: `card_type_switch`, Wave 5)
- [x] **Tags + difficulty/marks** — add tag chip, set difficulty/marks. *Risk:* normalized/validated. (demo: `tags_difficulty`, Wave 5)
- [x] **Rich blocks (formula/chem/table)** — block menu offers all block types → demo chooses Table → inserts an empty 1×1 table. Sample question: “Compare the planets by their diameter.” (not `q-math-1`/`q-chem-5`/`q-chem-2`). *Risk:* WebView/assets; load time. (demo: `rich_blocks`, Wave 5)
- [x] **Unsaved-changes guard** — edit → Back → Save/Discard/Cancel. *Risk:* busy blocks leave. (demo: `unsaved_guard`, Wave 5)
- [x] **Prev/Next queue navigation** — edit → Next (saves/moves). *Risk:* dirty-invalid blocks move. (demo: `editor_queue`, Wave 5)
- [x] **AI schema generator** — toggle the Math option on the schema card → output size/schema updates → Copy schema. The prompt/example cards below it are described in the body copy, not demonstrated (disclosed trim). (demo: `ai_schema`, Wave 5)

## Batch 9 — Editor follow-ups (P3)
- [x] **Rich table-cell (formula/image/structure token)** — insert formula/structure into a cell. Sample: abridged Name/Structure table (Water/H₂O) with prompt “Complete the table for the compound.”, not `q-chem-6`'s water-forms table. *Risk:* intricate. (demo: `rich_table_cell`, Wave 6)
- [x] **Image pick / gallery** — Pick → preview. *Risk:* device/gallery dependent. (demo: `image_pick`, Wave 6)

## Batch 10 — Test / Results / Stats / History / Settings (P1/P2)
- [x] **Test navigation + flag/bookmark + submit summary** — answer → flag → palette/jump → Submit → summary. *Risk:* flag/palette hidden in strict mode. (demo: `test_nav_flag`, Wave 6)
- [x] **Result score + next step + review filters** — score/next-step/meaning in one scrolling list → tap Wrong chip → wrong card. The “Do it” next-step action and the Saved filter are drawn but never tapped. *Risk:* cards conditional. (demo: `result_review`, Wave 6)
- [x] **Daily goal (reporting-only) — Stats + Settings** — “x / y reviews today” + reporting-only; set count. *Risk:* no enforcement; global count. (demo: `daily_goal`, Wave 6)
- [x] **Practice reveal + explanation** — correct answer is marked instantly on pick and the explanation shows; there is no Show answer tap. *Risk:* not in strict exam mode. (demo: `practice_reveal`, Wave 6)
- [x] **Strict-mode neutral jump grid** — Jump to question → neutral grid. *Risk:* no feedback colours. (demo: `strict_jump_grid`, Wave 6)
- [x] **History: resume / weakest / hardest / trends** — weakest row → study scoped; tap attempt. *Risk:* hardest retests mistakes pool, not exact question. (demo: `history_trends`, Wave 6)
- [x] **Stats scope/tabs + card drill-down** — switch scope → Retention → tap weak card → sheet. *Risk:* sections conditional. (demo: `stats_drilldown`, Wave 6)
- [x] **Settings: appearance/language/theme** — Dark → theme → Hindi (recreates). *Risk:* language recreates activity. (demo: `appearance_settings`, Wave 6)

## Batch 11 — Test/Settings follow-ups (P3)
- [x] **Timed warning / auto-advance / keyboard shortcuts** — 5-min/60s warnings shown and each dismissed; the test carries on. No auto-advance/auto-submit is staged. *Risk:* timing hard to stage; keyboard needs hardware. (demo: `timed_warning`, Wave 7)
- [x] **Restore backup / FSRS reset destructive guardrails** — show confirm guardrails only. *Risk:* destructive — never demo the real action. (demo: `fsrs_reset_guard`, Wave 7)

## Cross-cutting guardrails
- No gesture/copy the app does not have (no long-press in Study, no swipe). 
- Use real `sample_paper.json` content for question cards.
- Every scene: TalkBack description + parity/UI test. No media, no new deps.
- Hindi strings mirror en 1:1. 
- Destructive actions: demo confirmation/guardrails, not the destructive outcome on real data.
- State-driven labels (tricky/leech/low-recall/break) need seeded state — don’t fake.
