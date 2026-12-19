## 3.9.4 (71) · signed Auto shapes tablet build

[APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50439599419/artifacts/17289753784) · [Source ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50439599419/artifacts/17290375755) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50439034596) · [Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50439599419)

**Continue from [07ec290](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/07ec290d4faf4c23799bba4104d253cb1d2dd314)** on fix/save-01 and fix/polygons-394. This supersedes older checkpoints. Main untouched. Ownership released. Use a version code above 71 next. Audio replay remains paused pending tablet feedback.

- POLY-394 · Lenovo feedback showed Auto shapes enabled in Pen. A tilted box could satisfy oval scoring, and automatic fitting had no triangle branch. PolygonFit now tests three or four straight sides, corners and winding before oval fitting in Pen and Draw. Handles a start along an edge and either direction. Keeps triangle apex and tilted box orientation. No changes to storage, scroll routing or the manual shape tool.
- QA found a noisy 12° box still became an oval in the first simulation. 07ec290 adjusts four-side tolerances with curvature and angle checks retained. Tests include two approximate triangle paths from the tablet screenshot, right triangles, tilted and rounded boxes, open strokes, retracing and ellipse controls. The first workflow failed resolving KSP before tests. Both independent reviewers passed the revised candidate. Simulations are separate from the JVM totals.
- Tablet checks outstanding. Use Auto shapes On, draw each shape in one continuous stroke closing near its start, then lift. Try both directions and an edge start, rounded and tilted boxes, both triangles, ovals, open arcs, undo, save and reopen. Repeat at 100% and 200% in Pen and Draw. Confirm small writing remains handwriting. Multi-stroke assembly and retrospective conversion are outside this change. Preserve the 3.9.3 navigation checks.

**UAT Sign-Off: PASS** for protected tablet testing. Both builds passed the same 1,244 tests across seven modules with zero failures, errors or skips. zipalign, apksigner v3 with one original signer and aapt2 verified com.ideanotes.pro 3.9.4 (71), minimum 29, target and compile 35. Room unchanged at v4.

- Both unsigned APKs SHA-256 `9c8588c9cbf4a3a544bc34ab18473dcf4a5e8bf67716daae1a58ac3ca6361515`
- Signed APK SHA-256 `87a372bec0d20d40d0e0217785595beaf97c527fe5e42555ee2bea7aab78f4b6`
- Certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`

---

## 3.9.3 (70) · signed navigation and Auto shapes tablet build

[APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50433323978/artifacts/17286814256) · [Source ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50433323978/artifacts/17286858068) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50432546750) · [Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50433323978)

**Resume from [8693e30](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/8693e306b35d0ce60dc410d2383a060883574b47)** on fix/save-01 and fix/navigation-393. Supersedes all previous checkpoints below. Includes 3.9.2 OCR and calculator repairs. Main untouched. Ownership released. Keep replay paused for tablet feedback. The next release needs a version code above 70.

- SCROLL-393 · In Pen only, one finger on paper pans after touch slop using the existing zoom-aware scroll path. A wide contact is ignored. Pen takeover or a second pointer ends the one-finger gesture until a new touch. Two-finger pan and zoom remain. In Draw with Touch one finger still draws. Type and eligible card controls retain their own input.
- SHAPE-393 · Pen and Draw previously had separate temporary switches. One preference now persists across tool switches and restarts, initially off. Enable Auto shapes once. Draw a new single-stroke closed loop, overlapping the start slightly. Zoom-aware fitting can trim an overlap at either end. Existing marks are unchanged. Open arcs, retracing, deep tails and small handwriting may stay freehand. No promise of recognizing every outline.
- Independent feature, integration and E2E source reviews passed. New tests exercise Android touch dispatch under Robolectric, wide contacts, remaining fingers after pen and pinch, and uneven, open and retraced strokes across zoom. A source-level approximation of three screenshot shapes fitted two and left an inward tail freehand. No physical Lenovo testing yet.

**Lenovo acceptance** · Use a disposable long note at 100% and 200%. Swipe up and back with a finger over blank paper in Pen only. Confirm no ink, keyboard or zoom change. Try palm-first writing, leave the palm down after lift, then pinch. Enable Auto shapes in Pen and switch to Draw. Reopen and confirm On. Try overlapping ovals, open arcs, handwriting, undo and save. Carry forward [previous tablet checks](TABLET-392.md).

**UAT Sign-Off: PASS** for protected tablet testing. Both builds passed the same 1,239 tests across seven modules with zero failures, errors or skips. zipalign, apksigner v3 with one original signer and aapt2 verified com.ideanotes.pro 3.9.3 (70), minimum 29, target and compile 35. Room unchanged at v4.

- Both unsigned APKs SHA-256 `cf231643eac873aa81204f87d41e52f68b3e387b6581f415667e8cd5aaf33adf`
- Signed APK SHA-256 `cbd11af4af0985bd17e856e4676e8291faad6f2d11d7cc369306256b035dc38e`
- Certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`

---

## 3.9.2 (69) · signed tablet test build

[APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50410983681/artifacts/17276718229) · [Source ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50410983681/artifacts/17277064850) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50410142097) · [Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50410983681)

**Continue from [47fddb1](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/47fddb19e3a1353441aa03b86235706698a4b297)** on fix/save-01 and fix/uat37-392. This supersedes all older status and reservations below. The tablet fixes through 5758fd3 and CALC-01–03 through efd287d are integrated. Do not cherry-pick them again or restart from fix/tablet-392. Main untouched. Release coordination is complete.

- UAT37 failed twice because the manual OCR guard rejected newly appended strokes. It now accepts an unchanged prefix by object identity, rejects aliasing and replacements, and keeps the automatic pen target strict. Three new tests cover these paths including persistence of a distinct equal-looking stroke. UAT37 itself is unchanged.
- Calculator previews preserve very small and large values. Ordinary answers keep compact formatting. Full precision reuse is engine-only. Underflows and malformed superscripts are rejected. Nine added calculator tests.
- Combined tablet scope includes Write-to-Text position, Move and numeric grouping, floating boxes, table dismissal, toolbar touch targets, lasso, opt-in Pen shapes, individual shape deletion and failed-save recovery. See [Lenovo checks](TABLET-392.md). Actual hardware behavior and production acceptance remain open.
- Keep audio replay paused pending tablet feedback. Its v310/* checkpoints are unfinished. Any future release needs a version code above 69. Do not reuse the old release metadata.

**UAT Sign-Off: PASS** for protected signing. Both builds passed the same 1,235 tests across seven modules with zero failures, errors or skips. zipalign, apksigner v3 with one original signer and aapt2 verified com.ideanotes.pro 3.9.2 (69), minimum 29, target and compile 35. Room stays at v4. Install as an update.

- Both unsigned APKs SHA-256 `7721813c284c077da1bfc47950efcab7b2fdb1bdcb1e44a36a0d292074ce178a`
- Signed APK SHA-256 `a38144fb347a5ab0ef0aea6e53146b9187d6434bb92215ed1cda7802265a6a62`
- Certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`

---

## Archived · initial 3.9.2 candidate

Candidate fix/tablet-392 at 50f33767ed5cbc98d9ed73887714dc355cc94201 from b758073. [Android checks](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50404594186). Pending combined review, QA and CI. No release or device sign-off yet. See [Lenovo checks](TABLET-392.md) for user workflows. Replay remains paused and must use a higher version code if resumed.

- CARET-01 · 50f3376 anchors each phrase to a pen tap or its first stroke. Checks owner, draft and ink before replacing recognized strokes. Body text flows in paragraphs. Use a floating text box for free positioning.
- MOVE-02 and MATH-03 · eff23a4 collapses moved selections and groups numeric expressions. Twelve focused checks passed. Arbitrary symbolic math grouping remains outside this numeric heuristic.
- BOX-04 and TABLE-07 · 02b8e7b places new boxes in the viewport, enables deliberate taps to edit, separates table dismissal and deletion. Four policy tests passed. TABLE-05 closed by Lenovo user in Pen mode.
- PEN-06 and HIGHLIGHT-09 · ef3387c makes shortcut state explicit and increases toolbar targets. Tool strips stop flinging after release. Eight focused checks passed. Intermittent misses remain unconfirmed on hardware.
- LASSO-08 · fb768c9 removes premature closure, dismisses selection on tap and filters jitter. Three focused tests and independent probes passed.
- SHAPE-10 and SHAPE-11 · a7a3053 adds opt-in Pen auto shapes and single shape deletion by tapping its outline in Move. Seven focused tests passed. Review caught a zoom issue fixed in 7eff44d with new zoom coverage. Large letter-like marks may still fit when enabled.
- SAVE-392 · 64443de protects added and moved strokes on failed saves. The partial integration passed 143 JVM tests including retry and reopen. Release metadata a11764e preserves the original pin. Test counts overlap.

## Open · combined tablet repair pass

Collect remaining reports before cutting a single candidate from fix/save-01 at b758073f4589c48d4001fec0834f1c8658a0da70. No per-issue APK. Keep replay paused. Group issues by shared cause, prioritize lost edits, wrong-note writes and concurrent changes. Assign isolated fixes, record each commit and regression result here. Require independent review, QA and all Actions suites on the integrated commit before protected signing. Preserve the original certificate and data. Leave main untouched.

### CARET-01 · high · wrong insertion point after Move · open

- Lenovo report on the 3.9.1 baseline. Move typed text, switch to Pen with Write-to-Text enabled, then write elsewhere. The app reports insertion at the cursor. No cursor is visible or repositionable and the recognized text lands unexpectedly.
- Source evidence at b758073 in UnifiedNoteCanvas.kt. Move retains a selection around the relocated text (1401). Idle conversion falls back to selection.end (1145). The custom drop caret draws only during dragging (3726). NotesCoordinator.kt inserts at that offset (1185). No hardware reproduction yet.
- Proposed behavior. Detach the old Move selection. Show a high-contrast insertion marker in Write-to-Text before conversion. A pen tap places it without opening the keyboard. Without an explicit target, use the first stroke position for each new phrase. Keep that target steady through pauses within a phrase, dots and double-taps. Make blank-space placement explicit, distinguishing flowing body text from free-positioned text boxes. Never silently insert at an old offset.
- Guard the note, draft and target during recognition. If stale, retain ink for retry. Test delayed recognition, changing notes, typing concurrently, undo, reopen, selection changes, zoom, scrolling, wrapped text, blank pages and attachments. Check ordinary ink, scratch, palm rejection, keyboard and frame stability together. Verify on Lenovo before production sign-off.
- Fix commit and test results pending. Planning only. Add subsequent reports here before finalizing the batch.

### Bug 2 · MOVE-02 · medium · selection toolbar stays visible

After moving a word the arrows and drag control remain until an unrelated tap. The user also reproduced Bug 1 after this action. UnifiedNoteCanvas.kt on b758073 retains the moved selection and displays controls for any noncollapsed selection. Test completed drops, cancelled drags, arrow nudges and switching to Pen. Dismiss finished actions without losing intentional text selection. Verify the next phrase lands at its visible target.

### Bug 3 · MATH-03 · high · moving a calculation breaks it

On Lenovo, entering 4 + 4 = in Math inserted the calculation. Moving it broke the equation. Inspect the stored result and whether Move selects only part of the expression. Test spaced and unspaced variants, drag from each term, operator and result, undo and reopen. Preserve the entire calculation and surrounding content.

### Bug 4 · BOX-04 · high · new text box hidden behind existing table

A new floating box shows “Type note here...” but neither stylus nor finger tap opens the keyboard. Inspect textEditingEnabled, keyboard focus and the Move overlay in AttachmentComponents.kt. Verify tap to edit, drag to reposition, visible cursor, input persistence and palm rejection after switching tools. Check that editing the box never changes the body.

Lenovo retest in Pen with Write-to-Text enabled. Tapping Text Box displays “Added floating text box.” The user then found the new box behind the table. Subsequent retest confirmed the input failure below. At b758073 NotesViewModel.addTextBox uses the last pointer position or (40, 140) without checking the viewport. NotesCoordinator reports insertion before confirming visibility. Check for offscreen and overlapping boxes after scrolling, zooming, switching notes and repeated adds. Prefer free space within the visible page and ensure the new box appears in front of existing objects. Bring the new box into view, visibly select it and verify it can be edited. Preserve existing boxes.

**BOX-04B · high · confirmed separately on Lenovo.** With the box visible in Pen mode, neither pen nor finger taps bring up the keyboard. Writing still fails after the table disappears. Investigate explicit focus and keyboard entry independently of z-order. Verify editing with and without overlapping objects, then switch to Move and back.

### Bug 5 · TABLE-05 · closed after Lenovo retest

The user confirmed that Move was selected and that switching to Pen restored writing in the 3×3 table. No table fix required for this report. Keyboard entry was not separately confirmed. Keep mode switching and keyboard input in regression coverage. Consider a clearer Move indicator. Bug 4 remains separate pending a text-box retest in Pen mode.

Bugs 2–4 remain open. PEN-391 received positive Lenovo feedback for scribble deletion. Keep regression coverage for it. One combined release remains planned.

### Bug 6 · PEN-06 · medium · unclear Pen Shortcuts toggle

User sees no obvious response when tapping Pen Shortcuts. The adjacent question mark opens the guide. At b758073 UnifiedNoteCanvas.kt uses a toggle with an unchanged label in both toolbars. Accidental disabling can stop scratch deletion. Plan explicit On/Off feedback and a distinct help action. Check both toolbar modes and e-ink contrast, guide opening without changing state, and scratch behavior before and after toggling. Fix and regression results pending.

### Bug 7 · TABLE-07 · high · persistent controls and ambiguous removal

In Pen mode the table still showed Move, row and column controls and ×. User reports table disappeared after tapping ×. At b758073 AttachmentComponents.kt maps × to a removal confirmation and NotesCoordinator.removeAttachment deletes the attachment. Whether confirmation appeared on the tablet is unknown. Distinguish dismissing controls from deleting content. Test deselection on tool or focus changes, explicit delete confirmation, cancel, persistence and recovery with disposable data. Prioritize any unconfirmed removal. This is separate from closed Bug 5. Fix and tests pending.

### Bug 8 · LASSO-08 · medium · premature closure and difficult deselection

Lenovo report. The loop closes while tracing around a word. At b758073 UnifiedNoteCanvas.kt draws a closed, filled preview during input and commits movement from a one-pixel delta. Show only the open dashed trace while drawing. Close the selection boundary on pen lift. A stationary pen tap elsewhere must clear the selection and toolbar without moving, editing or deleting content. Distinguish tap jitter from deliberate drags. Test small and large loops around handwriting and typed words, zoom, tap-away, cancellation and deliberate moves. Fix and test results pending for the combined release.

### Bug 9 · HIGHLIGHT-09 · medium · intermittent missed first taps across multiple controls

Lenovo user reports missed first taps on multiple icons and options. Highlight needed two taps in one example. Test toolbar icons and menu options across both layouts for shared input handling. Cause and reproducibility unknown. Repeat switches from Lasso with and without an active selection and from Pen, using stylus and finger. Check whether the first tap dismisses controls, whether the active indicator changes immediately and whether the next stroke actually highlights. Record frequency and results before deciding on a fix. Combined release investigation pending.

### Feature · SHAPE-10 · direct Pen shape recognition

Lenovo user found the Shapes dropdown and confirmed moving shapes works. Wants to draw a circle directly in Pen and have it recognized without choosing a preset. At b758073 the optional FreehandShape.tidy recognizer runs only in Draw and supports lines, rectangles, circles/ovals and diamonds. Extend to Pen with an optional automatic recognition setting, preserving the original stroke when uncertain and offering undo. Test freehand shapes, O/0, handwriting, equations, scratch gestures, circle selection, Write-to-Text, move and reopen. Planned for the combined pass. No implementation yet.

### SHAPE-11 · medium · single-shape deletion is hard to find

Lenovo user found image deletion and confirmed Draw touch options work. No obvious delete action when moving a shape. At b758073 the Lasso selection bar offers Delete selected strokes. Plan an explicit Delete shape action for a selected shape in Move with Undo. Test that adjacent or enclosed handwriting remains intact and that changes survive reopening. Pending combined pass.

## Latest · 3.9.1 (68) · signed Lenovo test build

Resume from **fix/save-01 at b758073f4589c48d4001fec0834f1c8658a0da70**. Main remains 10368ff. Remote development only. Preserve the signing key and user data. Keep audio replay paused until the pen changes have tablet feedback.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50231604699/artifacts/17198143802) · [Source](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50231604699/artifacts/17198352175) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50230899880) · [Protected verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50231604699)

- Independent review cleared this commit for tablet testing. Independent QA passed 263 checks including both TEXT-391 reproductions. A 63-test targeted rerun passed. Both Actions runs passed 1,202 tests across seven suites with zero skips, failures or errors. Counts overlap. Both unsigned builds hashed to 6d7817863420507aa474d9d5e25007e89cb9a9e02e8feaf42238caec0a8d284b.
- Extract IdeaNotesPro-v3.9.1.apk and update in place. Signed SHA-256 43ddcdb34bf6925b899e0cc33d209c10c48ce190e5a9a895374939c2a3c01b08. Package com.ideanotes.pro, min SDK 29, target 35. Verified APK v3, one original signing certificate SHA-256 cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce.
- PEN-391, TEXT-391, FRAME-391 and MOVE-391 are implemented and pending physical verification. On Lenovo write 32 rapid strokes with palm resting and sidebar visible. Watch for flashes at strokes 16 and 32 and keyboard activation. Scratch one handwritten word with Pen Shortcuts enabled and Ink gestures off, check adjacent ink and Undo, then enable confirmation. Test typed words near soft wraps. Drag image and text-box bodies in Move at two zoom levels. Move an inline word by pen, cancel a drag and reopen the note after saving. No production sign-off yet.

- PEN-391 (high) · User reports scratch no longer deletes a word. Pen saved scratch as fresh ink. 7c04ff7 restores Pen Shortcuts deletion with one Undo for handwriting, preserves optional Ink gestures confirmation and scores typed targets by glyph overlap. 755be38 guards against stale drafts. Eight focused tests passed before integration.
- TEXT-391 (high, potential data loss) · QA reproduced deletion and movement of two Chinese sentences when only part of one was touched on 755be38. b758073 declines automatic edits for wrapped tokens and seven scripts without reliable whitespace boundaries. Use explicit selection instead.
- FRAME-391 (high) · User sees a flash after every stroke. 6f92038 protects submitted bitmaps, batches committed ink and bridges pen-up. f33d56d keeps sidebar and recognition controls stable across autosaves. Three focused policy tests passed. Physical display behavior remains unverified.
- MOVE-391 (medium) · User reports image and text movement difficult. aa7dd39 replaces small card handles with full-body dragging in Move. e9bfc93 adds inline pen word and selection dragging with draft guards. Check zoom, palm rejection and cancellation on tablet.
- REL-391 · 5cbcc72 updates version and artifact names. No database or signing identity changes.

Replay 3.10.0 is paused. Unintegrated GitHub checkpoints v310/dialog 88f6308, v310/audio 9f4697c, v310/canvas b6d90cf, v310/codec 0d31856, v310/test a3f8e9f and v310/rel f700345 are unfinished. Start from updated fix/save-01 after tablet feedback. Reserve code 69, replace stale release metadata. Wire both menus, bind each stroke to its original note, prevent conversion during recording, handle failed saves and verify backup/reopen. Include queued calculator work efd287d as described below. Re-run independent gates.

## Previous · 3.9.0 (67) · signed tablet build for folder import

**Resume from fix/save-01 at 177fae1b440754053a9ba817273666765914117b.** Candidate fix/folder-390 matches. Main remains 10368ff. This supersedes prior pending entries and releases ownership. Remote development only. Use isolated branches, independent review and QA and passing Actions on the exact commit before protected signing. Preserve user data and original signing key.

[Signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067/artifacts/17159765521) · [Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50144652322) · [Source](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067/artifacts/17156359869)

- Extract IdeaNotesPro-v3.9.0.apk and update in place. Signed SHA-256 `4f72ef11e21f39d9e69e9ced823a20ff00ea2010d261730686b9dcf9c9bf890e`. Package com.ideanotes.pro, minimum SDK 29, target 35. Alignment and APK v3 passed, one original certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Independent review passed for tablet testing. Independent QA passed 252 JVM checks including three additional probes. Both Actions builds passed 1,188 tests each with zero skips, errors or failures. Counts overlap. Matching unsigned SHA-256 `b89799dcf5a26a01046e024c290c0a9ecb917848fec1eb1e6b0b00ba43966898`. Includes Room rollback and simulated provider coverage.
- More → Import text folder… reads UTF-8 text and Markdown from a selected folder and its subfolders. The preview offers optional renamed copies and skips duplicates. No overwrites, external writes or ongoing sync. Up to 100 eligible files, 512 KiB each and 4 MiB aggregate reads. Links remain literal. Numbered-copy detection is heuristic.
- Lenovo testing remains deferred. Check a real cloud provider, cancellation, lock and resume, rotation, duplicate imports, numbered conflicts, a changed source after preview and active ink preservation after restart. No production sign-off. Suggested next unclaimed module is audio-linked handwriting playback with timestamp and recovery tests.

## 3.9.0 · folder import verification

| ID | Risk | Evidence and change | Tests |
|---|---|---|---|
| FOLDER-01 | High | Unbounded, cyclic or malformed providers. 24666b5 scans a selected tree read-only with entry and byte limits. | FolderScannerTest covers malformed UTF-8, nesting, duplicate IDs, overflow, cancellation and provider errors. |
| FOLDER-02 | High | Duplicate or colliding titles could cause data loss or ambiguous links. 0116d77 reserves unique titles and never modifies originals. | FolderPlanTest covers Unicode, case, repeats, numbered names and exact bodies. |
| FOLDER-03 | High | Stale confirmations, cancellation or rapid taps. 70c4034 compares review identity and requires explicit opt-in for copies. | FolderImportTest exercises cancellation, failures and double submit. |
| FOLDER-04 | High | Save races or a failed insert could partially import a batch. 53b6319 rechecks the plan with fresh summaries and rejects preset IDs inside one Room transaction. | SaveCancellationRegressionTest and RoomRestoreTest include concurrent edits, rollback and preserved attachments. |
| FOLDER-05 | Medium | Locking during a scan could leave a hidden preview. 177fae1 rechecks on resume and adds a simulated Android tree provider. | FolderProviderTest checks nested queries. Device lock and cloud provider tests deferred. |
| REL-12 | Release | cac759b advances package metadata to 3.9.0 (67). | Verify original single signer before distributing. |

## 3.8.0 (66) · Knowledge management · signed tablet build

**Resume from [daf26eb](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/daf26eb1d609b3a55657d5f2b55d1bdbfc6e1a0e)** on `fix/knowledge-380` and `fix/save-01`. This supersedes the older checkpoints below. [All changes since 3.7.0](https://github.com/ajitkshukla/IdeaNotes-Pro/compare/5e66e1a53a11a5f57cf703fe8d6665cbbadf90d6...daf26eb1d609b3a55657d5f2b55d1bdbfc6e1a0e). Main untouched. This session releases ownership. No KM implementation, build or signing work remains for this revision.

### Completed in :app

- **KM-01** · KnowledgeGraphEngine, MarkdownPreviewView and KnowledgeDialogs. Duplicate wiki targets open a chooser. Backlinks count unique targets only and filtered graph degrees reflect visible edges. Aliases survive. Escaped, inline-code and fenced examples stay literal.
- **KM-02** · LibraryQuery and sidebar. Cancel stale searches. Test `folder:Work/* has:link -"field notes"` for Work plus descendants, linked notes and phrase exclusion. Also supports `has:tag` and `is:untitled`. Fenced tasks are ignored.
- **KM-03** · Use **Rename and update links** beside Unlinked mentions. Confirm the original title and backlink count. Direct title typing still leaves links alone. Duplicate or unsafe targets are rejected. WikiRename preserves aliases and updates self-links. NotesCoordinator flushes edits and serializes saves. NoteRepository and NoteDao commit title and body changes together under a Room transaction. Attachments, schema v4 and migrations unchanged.
- Independent review caught stale note snapshots and escape handling. Split View and daily notes now refresh by ID. The first build hit KSP resolution. Commit d825f8f then failed the Story02 detached selection regression. The final revision keeps the fallback only when a fresh lookup finds no stored row. Keep that regression test.

### Verification

[IdeaNotesPro-v3.8.0-APK.zip](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50139400666/artifacts/17157151053) · [IdeaNotesPro-v3.8.0-Source.zip](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50139400666/artifacts/17155467787)

**UAT Sign-Off: PASS** for protected signing after independent review. [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50137609610) and [protected run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50139400666) each passed the same 1,171 tests with zero failures, errors or skips. Model 122, design system 42, ink 50, canvas objects 37, AI 19, extensions 13, app 888. Both unsigned APKs matched. zipalign, apksigner v3 with one original signer, and aapt2 badging passed for com.ideanotes.pro 3.8.0 (66), min 29, target and compile 35.

- Unsigned SHA-256 `aa9fda5f84a46325cbb452fc70ea7679e295fd96eec2a33967b66e8d77716769`
- Signed APK SHA-256 `53d52ce91a8753d44fba9d6a9be244b861e5c33b8f953cc174798af2633d7bb7`
- Certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`

### Remaining work

1. Lenovo testing is deferred by the user. Install as an update with existing data. In disposable notes, check duplicate selection and blocked renames. Rename a unique target with a self-link and an aliased backlink while editing in Split View. Reopen after autosave and restart. Verify the alias, latest edits, literal code and attachments survive. Check sidebar responsiveness and rename scan latency on a large library.
2. Carry forward the 3.7 PDF and 3.6 math device checklists below. JVM suites and source review do not verify actual Android Room execution, touch, pen or tablet performance.
3. Next developer should re-read this header and check branch tips before claiming a new story here. Branch from the reviewed commit or a verified newer successor. Leave main and the signing branch alone until the next approved promotion. Optional unclaimed next topic is Markor-style external folder import and conflict handling. Start with parallel read-only audits and define conflict behavior before any writes. This release adds no automatic sync.

---

## Previous · 3.7.0 (65) · signed PDF tablet test build

Resume at `5e66e1a53a11a5f57cf703fe8d6665cbbadf90d6` on fix/save-01 and fix/pdf-370. Supersedes earlier checkpoints. Main untouched. Physical Lenovo checks deferred, including 3.6.0 math.

[APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49964261968/artifacts/17076100694) · [Source ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49964261968/artifacts/17074383803) · [Signed build](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49964261968) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49963366504)

**UAT Sign-Off: PASS** for protected tablet testing. Both runs passed the same 1,157 tests across seven modules with zero failures, errors or skips. Unsigned hashes matched. Signed APK SHA-256 d149dead5c8b330a7cbe6f65fd45be28c35bb7f25da6e5bac756c32aa3659431. One original v3 signer cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce. Alignment and com.ideanotes.pro SDK 29/35/35 verified. Keep existing app and data.

- PDF-01–03 · medium · fixed ambiguous annotation page lookup and stale results. Filter annotated pages by ink, highlights or notes. Compare #500 to 500 and check matching note counts after edits and undo.
- PDF-04 · high · fixed silent 200-hit cap, unreadable-page handling and indistinguishable matches. On Android 15+ check 201st result, back navigation, active highlight at zoom, new query after hit 401 and full screen cancellation. Window size 200, up to 32 highlight boxes per hit. Native search requires embedded text. Review found stale Previous button at bbafe3a, corrected at f3e0203. UAT38 call restored at 5e66e1a.

## Latest · 3.6.0 (64) · signed tablet test build

Resume from `fix/save-01` and `fix/math-360` at `77fffddfd33c7c0d59d89383bfd886c9a378a345`. This supersedes earlier checkpoints. Main unchanged. No physical Lenovo test or production rollout.

[APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49956018218/artifacts/17072467073) · [Source ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49956018218/artifacts/17071029506) · [Verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49956018218) · [Independent candidate run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49954842676)

**UAT Sign-Off: PASS** for tablet testing. Both runs passed the same 1,149 tests across seven modules, zero failures, errors and skips. Matching unsigned SHA-256 f8c30c6fa7669897b26e345d176b9c72ab2fe516658f65563d0a84561304546a. Signed APK SHA-256 bb8c821c9bbc6a7ec19917b906f25724a598e54ff109af2cb87aae5d5847023c. One original v3 signer cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce. Alignment, com.ideanotes.pro, SDK 29/35/35 verified. Use Update, preserve data and signing credentials.

MATH-08 · medium · 01eca68 sampled sin(40*pi*x) on zeros. 77fffdd increases sampling and checks peaks. Very high frequencies or narrow poles can still be missed. UAT40 · fixture corrected to pin 64 and 3.6.0 exactly. Preserve package and Room v4 checks. Recognition accuracy and physical stylus checks remain open.

## 3.6.0 development · MATH-03 and MATH-04

[090ed42](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/090ed423280e6c42aa2cf2af081438819fa18d0c) on `fix/math-360` passed [Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49906267382/job/153806796397) with 1,132 tests across seven modules, zero failures, errors or skips. Independent code review and static E2E passed. **UAT Sign-Off: PASS** for MATH-03 and MATH-04 only.

- MATH-03 · medium · fixed. At a2c5a00, tan(pi/2) returned a finite number. The evaluator rejects poles in the supported range, including nested use. Tests cover both sides, ±1025 quarter turns and large numeric literals. When adjacent doubles are over a microradian apart the calculator uses platform trigonometry. It does not track symbolic multiples of pi.
- MATH-04 · medium · fixed in live and editable previews. The two views previously used different evaluators. They now share exact two-variable linear solving with background work and stale result checks. LinearSystemTest and SaveCancellationRegressionTest cover fractions, singular cases, invalid systems and preserving note text and stroke identity.
- Follow-up · medium · direct conversion in NotesCoordinator still uses arithmetic-only handling for selections, whole pages and table cells. Test on Lenovo with a recognized system and compare to explicit review before changing conversion semantics. Physical recognition accuracy remains unverified.

## Latest · 3.5.0 (63) · signed tablet test build

**Resume from fix/save-01 at a2c5a00c26cd83c37f07dcc8a5bb7495cf02ccc7.** Supersedes all pending entries below. Main unchanged at 10368ff. Remote only. Use isolated branches, independent QA and review, and successful Actions on the exact SHA before advancing fix/save-01. Never replace the signing key or uninstall the app.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49901940835/artifacts/17046878642) · [Signing and verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49901940835) · [Candidate run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49900693324) · [Regression evidence](BUGS.md) · [Coverage](FEATURE_MATRIX.md)

- Extract IdeaNotesPro-v3.5.0.apk and choose Update. Signed SHA-256 `ba57b9290dbbfddcb462c9c82eac2325dda02497524aa78a011344abb874d82a`. Package com.ideanotes.pro, minimum SDK 29, target SDK 35, APK v3, alignment passed. Single original certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Separate review cleared tablet testing. Independent QA passed 276 JVM checks including an angle sweep across 1,440 combinations and a sparse-line regression that failed on the earlier revision. Both Actions runs passed 1,119 tests each across seven modules with zero failures, errors or skips. Counts overlap. Unsigned hashes matched.
- No physical Lenovo run or production sign-off. Test immediate and delayed palm after Type and pen-up. In Pen only, use two fingers for navigation and select Type to touch text and cards. After lifting a pen on a PDF, single annotation touches may require a 500 ms pause.
- Pen → Pen Shortcuts → Ink gestures enables reviewed circle selection and scratch erasure outside tables. Choose Keep mark to retain the drawn stroke. Verify undo, redo, reopen and failed save retry. Typed-word and table scribble shortcuts can still act directly. Review handwriting → Reflow paragraphs previews an editable text copy while keeping ink. This is paragraph reflow of recognized text, not spatial ink layout.
- Shapes has a 15-item gallery. For Line or Arrow try Ruler, Protractor and optional 10 dp length and 15° angle snapping. Units refer to the page, without physical calibration. Test with zoom and rotation. Next roadmap topic is advanced mathematics, subject to real tablet findings. Full seven-app coverage remains open.

## INK-11 · Medium · superseding 3.5.0 candidate

Independent QA identified missed scratch gestures across the middle of a line with only endpoints. Commit a2c5a00c26cd83c37f07dcc8a5bb7495cf02ccc7 uses the eraser's segment clipping to find crossing strokes. PenInkGestureTest covers horizontal, vertical and diagonal crossings and avoids false hits at empty bounding-box corners. [New verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49900693324) on fix/ink-35. Earlier 051a379 passed 275 independent checks and 1,118 Actions tests, but is superseded. Recheck all gates before signing.

## 3.5.0 regression tracker

| ID | Severity | Evidence and scope | Commits and tests |
|---|---|---|---|
| SAVE-05 | High | Immediate writes during deletion, undo and redo could throw. Preserve pending revisions and history for retry, surface save errors and propagate cancellation. | 8fe3870, SaveCancellationRegressionTest including failed retry and cancellation before switching. 36 focused checks passed. |
| PALM-04 | High | Single-finger events reached embedded controls while writing. Parent now consumes them in pen-only writing mode and locks on pen contact. | b803ae1, StylusTakeoverTest includes native child dispatch, delayed palm and two-finger takeover. Physical tablet still required. |
| PDF-10 | Medium | Delayed touches could annotate after pen lift. Ignore single annotation contacts starting within 500 ms through release. | a864624, PdfDelayedPalmTest, 3 focused checks passed. |
| INK-10 gestures | High impact | Pen scratch can remove whole strokes. Require opt-in, confirmation and identity check outside tables. | 1b85a4f, PenInkGestureTest, 3 focused checks passed. |
| INK-10 reflow | Medium | Joining lines can remove intentional structure. Preserve editable source, lists and paragraph breaks. | c630c55, HandwritingReflowTest, 4 focused checks passed. |
| GEO-01 | Medium | Ensure shape preview and commit agree when snapping. | e532dfb, ShapeDragTest, 10 focused checks passed. 3f14561 adds PrecisionShapeTest polygon checks. |

## Latest · 3.4.0 (62) signed tablet test build

**Resume from fix/save-01 at 5c2e29dbaad48feb39b8966b46134764c3ae68fb.** This supersedes all pending status entries below. Main unchanged at 10368ff. No production release or device sign-off. Keep development remote, isolate branches and require independent QA, review and green Actions on the same commit before advancing the protected signing branch.

[Download signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49889045841/artifacts/17044345177) · [Verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49889045841) · [Candidate Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49887134295) · [Coverage and checks](FEATURE_MATRIX.md) · [Tracker](BUGS.md)

- Extract IdeaNotesPro-v3.4.0.apk and update in place. Do not uninstall. Signed APK SHA-256 `a172b641b9082bbd6cef55b012742a3c180cf6c04900e045ea8fd885a0fffbda`. Package com.ideanotes.pro, Android API 29+, target 35. APK v3 and alignment passed with one original certificate, SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Separate review passed for tablet testing. Independent QA passed 258 JVM checks including the negative reproduction of SEARCH-02. Both Actions builds passed 1,099 tests with zero failures, errors or skips and identical unsigned APK digests. Counts overlap.
- New in this build: Draw → Auto shapes, linear equations in Calculator and corrected ink, same-note calculator draft restoration, searchable PDF bookmarks, Markdown outline and tasks, structured filters and unlinked mentions, all-note text ZIP, and browser study prompts. ZIP is unencrypted and excludes ink and media. Gemini remains a manual browser workflow.
- Next verify Lenovo palm rejection and keyboard, rotation, shape accuracy, calculator and PDF persistence. Check large-library has:ink latency. Full parity remains open, including mixed handwriting reflow, spatial math, audio-linked writing, synchronization, collaboration and plugin compatibility. Update this file after changes.

## 3.4.0 · review history

| ID | Severity | Evidence | Commit and regression |
|---|---|---|---|
| SEARCH-02 | Medium | Independent QA found that an empty encoded ink document still contains a JSON object. Candidate d0e84f5 could show plain notes for has:ink. | 5c2e29d checks decoded strokes on a background thread. LibraryQueryTest covers real ink, encoded empty ink, legacy empty arrays and malformed entries. |
| CALC-01 | Low | 3.3.0 held unsubmitted calculations only in composition memory. | 6bea67c and 932d87b restore a bounded standalone calculator draft on the same note. Review of ink deliberately stays transient. Verify on rotation. |
| TEXT-02 | High impact if a stale export is mistaken for backup | Bulk export needs a coherent copy independent of search filters. | b70f579 saves pending edits under the persistence mutex and checks for new edits during capture. MarkdownArchiveTest covers filenames, Unicode and collisions. ZIP is unencrypted and contains text only. |
| INK-09 | Medium | Automatic correction must leave uncertain drawings and handwriting alone. | fedd895 opts in only in Draw and samples the toggle at pen-down. FreehandShapeTest covers fitting and rejection. Real pen testing pending. |
| PDF-09 | Medium | Bookmark metadata must survive reopen without changing ink history. | a02177b adds label and page navigation. PdfBookmarkTest includes reopen and undo. |
| SEARCH-03 | Low, open | Results from the prior query may be visible briefly while filters run. | 932d87b. Review confirmed ViewModel reloads selected ID and deletion uses current items with confirmation. Check large libraries on tablet. |

## Current handoff · 3.3.0 (61) signed tablet test build

**Resume from fix/save-01 at d309bc52966f418d33d8dcf69fae68714185fb05.** This supersedes earlier checkpoints below. Main unchanged at 10368ff. No outstanding signing action. Remote development only. Preserve the signing identity, data and separate review gates.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49867294294/artifacts/17031418693) · [Signing logs](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49867294294) · [Integrated CI](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49837783832) · [Feature matrix and tablet checklist](FEATURE_MATRIX.md) · [Tracker](BUGS.md)

- New editable handwriting and calculation preview preserves original ink. Seven more shapes, 15° guides, offline calculator, cube roots, factorials, percentage-of and scientific notation fixes. Also PDF annotation navigation, wiki aliases, Markdown styling and UTF-8 text import/export. See tracker for failed save recovery and stale ink fixes.
- Independent review cleared tablet testing. Independent QA passed 231 overlapping JVM tests. Both integrated and protected runs passed 1,073 tests each with zero failures, errors or skips. Identical unsigned APK digests. Package com.ideanotes.pro, min SDK 29, target 35. APK alignment and v3 verification passed. One signer matching the original SHA-256 cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce.
- Extract IdeaNotesPro-v3.3.0.apk from the ZIP and update in place. Signed APK SHA-256 `beea4eec2ba408d5e437593d729819509e40d4f3af219ed1f8c64bf7c8afe916`. Do not uninstall. If installation reports a conflict, stop and check the installed package and certificate.
- Next session should prioritize Lenovo device checks, palm rejection after pen-up, failed-save recovery and calculator draft recreation. No tablet run or production rollout. Full seven-app parity remains open. Gemini personal account uses a manual browser handoff. The backup limit remains 16 MiB. Update this handoff after each change.

## 3.3.0 (61) · candidate d309bc5

[Integration run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49837783832) · [handoff](RESUME.md) · [feature checks](FEATURE_MATRIX.md)

| ID | Severity | Evidence and correction | Commits | Regression evidence |
|---|---|---|---|---|
| SAVE-04 | High | An immediate save error after adding a reviewed copy could interrupt the editor. Retain text and ink for retry. | 552e31d, f270fc8 | SaveCancellationRegressionTest exercises retry and reopening. [Isolated CI passed](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836152365). |
| INK-08 | Medium | A replacement stroke with identical coordinates could be mistaken for the reviewed one. Compare instance identities. | 5fa9901 | Same isolated run covers equal-looking replacement. |
| MATH-02 | High | Small measurements rounded to zero and radical expressions lost scientific exponents. Preserve measurements and exact trig zeros. | 98072f2, b025b9e, 7ca47e6 | MathEvaluatorTest caught sin(pi) regression. [Corrected run passed](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836043485). |
| SHAPE-02 | Medium | Very short arrows could point backward and flat drags created invisible polygons. Clamp wings and reject flat closed shapes. | 98072f2, de71ee0 | ShapeDragTest in corrected math and shape run. |
| TEXT-01 | Medium | Choosing another note while a picker was open could change export content. Capture immutable copy and support write-only providers. | b90e9df, fff254e, 4547056 | TextDocumentTest and save selection tests in [baseline CI](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49833064779). External providers need device checks. |
| REL-06 | Build | First combined run stopped resolving KSP before compilation. Same SHA retried. | 8536e88, d309bc5 | Independent review passed conditionally for tablet testing. |
| CALC-01 | Low, open | Unsubmitted calculator edits are held in Compose memory. Android recreation can discard them. | 4547056 | Device recreation test pending. Add a calculation before leaving the screen. |

## 3.2.7 (60) · signed tablet test build

[Download signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49794927871/artifacts/16998830051) · [Verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49794927871)

The independent reviewer cleared a28d04a for testing after 188 independent checks and 1,040 GitHub Actions tests passed. Protected signing repeated the 1,040 tests and verified APK v3 alignment and one certificate matching 3.2.6. The unsigned digests matched across builds. The signed IdeaNotesPro-v3.2.7.apk SHA-256 is `f7ac597be348c473be51ae36784569b541f4e6d1c14c21497594a1b2b573e15b`. Continue from fix/save-01 at a28d04a. Main remains at 10368ff.

Device checks remain open. Write, lift the pen and rest a palm immediately and after a pause. Repeat after Type, on tables, text boxes and PDFs. Check Google sign-in and the reply preview on the tablet. Google handles the browser session. Sending and returning text requires manual action. No general rollout approval.

[Change details, commit IDs, severity and regression checks](HANDOFF.md)

# IdeaNotes Pro | 3.2.6 tablet usability review

This pass starts from 79af160, version 3.2.5 (58). Severity describes the prior risk. Tests cover logic and selected source contracts. The device checks below remain open.

| ID | Severity | Evidence and change | Commit | Regression or device check |
| --- | --- | --- | --- | --- |
| LIB-01 | High | The sidebar trash button immediately deleted a note. Confirm the specific note, separate pin and delete, confirm PDF removal and reset pending replacements on note changes. Search now matches terms across title and body with contextual previews and filter reset. Settings keep provider key drafts separate. | 0ecc856, f612c4e | NoteSearchTest covers cross-field search, filters, long bodies and emoji. On tablet cancel deletion, rotate and switch providers. |
| BACKUP-04 | High | Two picker returns could start transfers while autosave was suspended. Reserve one transfer, show file limits and external media details, and ask before restoring. | 928562e | SaveCancellationRegressionTest covers overlap and recording. Cancel restore and confirm current notes stay unchanged. |
| AUDIO-02 | High | Review found a delayed memo could start during restore and target the wrong note. Reserve the active note before starting the recorder. | 594e43e | Delay memo startup during restore, then check the next start uses the restored ID. |
| INK-05 | High | Clear ink and populated table edges were one tap away. Confirm removal, honor Pen Shortcuts and prioritize ink before typed text. | 303eec9 | CanvasRemovalTest checks populated edges. Try a pen over text and cancel clear in each layout. |
| PDF-06 | High | Blank edits could remove notes and failed writes were easy to miss. Explicit deletion, retry, export copy and validated page navigation. | 540948f | PdfEditorInputTest covers page bounds and blank text. Test failed saves and search cancellation on tablet. |
| AI-03 | Medium | A failed copy could launch web AI with an old clipboard item. Stop the launch on copy failure, improve microphone recovery messages and expose AI states to accessibility services. | 5537769 | WebAiPromptTest checks copy outcomes. Check browser and microphone handoff on device. |
| EXT-01 | Medium | Destructive pack and model actions lacked confirmation. Add prompts, adaptive flashcards and task counts, template filtering and reset split-view scrolling. | 280051b | ProductivityUiTest checks adaptive sizing and search. Verify large font, repeated ratings and split view on tablet. |
| REL-04 | Release gate | Bump Gradle, UAT 40 and both package checks to 3.2.6 (59). | 13ebe11 | Verify certificate and package before sharing. |

Backups still have a 16 MiB import and export limit. Use a new backup filename and preserve linked files separately. Do not uninstall to update. No physical tablet upgrade or accessibility sign-off has been performed.

## Signed tablet test build

Independent review cleared e831554 for user testing after QA passed 167 JVM tests and [Actions verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49700112708) passed 1,020 tests across seven modules with zero skips. The counts overlap. Earlier [UAT failures](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49699160396) on 594e43e reflected outdated source assertions for the dictation label and PDF confirmation. e831554 requires both new behaviors. Independent QA rejected seven negative examples. The first attempt on e831554 failed resolving KSP and passed on retry.

[Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49701197875) repeated all 1,020 tests, matched the candidate unsigned digest and verified APK v3 with the original single signer. Package com.ideanotes.pro, Room v4 and migrations are unchanged. Main remains at 10368ff.

[Download the signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49701197875/artifacts/16954829182). The SHA-256 of IdeaNotesPro-v3.2.6.apk is `c7cc5d960a0196b69f0878286def5d2a2041a2c96ff8bef1faf0eab1d70da072`.

# IdeaNotes Pro | Integrity review 03

[Candidate branch](https://github.com/ajitkshukla/IdeaNotes-Pro/tree/fix/integrity-03) based on cd8c97b. This tracker is maintained separately to preserve the exact tested commit. Earlier results follow below.

## Automated verification passed

[Commit 8cf732f](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/8cf732f1f872ad0771a02c0132e7c2be94c1ebf2) passed independent code review, independent QA checks and [GitHub Actions 49676949146](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49676949146). Each row below passed its automated regression checks. All seven suites ran 1,003 tests including 24 new cases, with zero failures, errors or skips. The app suite ran 784 tests. The [intermediate run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49676748983) passed 1,002 tests before the additional Polish regression and delayed-focus changes.

The unsigned build passed package checks for com.ideanotes.pro 3.2.4 (57). Its SHA-256 is `459444cebf9718698ae731b185b526c65ff02e91b7ea6a554e43809a6810f213`. Signing was skipped by branch policy. No merge to main or release approval.

| ID | Severity | Evidence on cd8c97b and regression coverage | Commits |
| --- | --- | --- | --- |
| INK-02 | High | NotesCoordinator deleted all submitted ink after Markdown insertion and all table cells after partial OCR. Reopen after Canvas, Markdown and Polish with outside ink and blank or failed cells. Reject missing and replaced cells in AI output. | 3c6afc5, 2b99a3d, a76e25b |
| AUDIO-01 | High | MainActivity used independent delayed starts. Exercise opposing requests, stale permission and delay tokens, changed notes and backgrounding. Keep 300 ms handoff in both directions. | 85a6615 |
| INK-03 | High | StylusInterceptFrameLayout could retain an active pinch on pen takeover. Exercise moving pinch, palm lift, palm first, and no fling using synthetic MotionEvents. | 1134021 |
| PDF-03 | High | PdfDocumentAnnotatorScreen treated a second pointer as pinch during pen input. Test pen and eraser priority in both palm orders. Full pointer sequences need device UAT. | 5d7318a |
| AI-02 | Medium | MainActivity kept watching on subsequent resumes after no copy. Check a single browser return, original cutoff during delayed focus, stale requests, sensitive clips, timestamps and cancellation. | 624827e, 26aa7f1 |
| BACKUP-03 | Medium | DriveBackupManager read unbounded documents. Exercise exact UTF-8 boundary, one extra byte, unknown length, cancellation, malformed UTF-8 and redacted provider failures. | 36e18c2 |
| VOICE-02 | Medium | Blank recognition success could restart indefinitely. Drive the listener through empty results, partial retention, bounded fallback and late callbacks. | 85a6615 |
| PDF-02 | Medium | PdfPageRendererEngine missed reuse of capped portrait pages and could skip eviction of the newest page. Repeat wide requests and jump across 500 pages at both cache limits. | 5d7318a |
| PDF-04 | Medium | Renderer close waited synchronously on the render mutex. Hold the mutex and check cleanup runs after unlock on a different thread. | 5d7318a |
| UPGRADE-01 | High | Prior Room tests opened fresh databases. Independent QA created file-backed v1, v2 and v3 fixtures, migrated each with production migrations and reopened v4. Inspect Unicode text, ink, IDs, ownership, geometry, organization, integrity and foreign keys. | c14ce55 |

## Verification and release gates

- Review caught a syntax error before CI and blocked the original Polish logic because a header-only AI response could consume ink for an omitted row. The revised guard accepts only formatting changes. Independent QA checked 50 mapped source patterns and the Web AI assertions.
- Device acceptance remains open. This cloud workspace has no connected tablet. Prior Room schemas were reconstructed from the entities and migrations because historical exports were unavailable. Synthetic data cannot prove an installed APK upgrades successfully.
- Keep the original app installed. Before release, verify the pinned certificate, an increased version code, and an in-place update on a test tablet with representative data. Compare pre/post notes, ink, memo playback, PDF annotations and restored backups. Exercise both microphone directions across permission and background changes, stylus with a resting palm, browser return with and without a copy, and exit during a PDF render.
- Clipboard timestamps establish timing only. An unrelated non-sensitive copy made while the browser is open can still qualify for preview. No automatic insertion occurs. A missing timestamp or activity recreation discards the pending clipboard check.
- Backup transfers currently cap input and output at 16 MiB. Larger legacy files are left untouched but cannot be restored through this build. Parsing and export still materialize JSON. A provider write failure after opening an existing destination can damage that destination. Use a new destination and keep the previous backup.
- Microphone coordination covers one activity. Separate windows, physical microphone release and recording persistence during process termination remain unverified.

# IdeaNotes Pro | Integrity review 02

Work starts at [fix/save-01 · d3a05ab](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/d3a05ab). [Baseline verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49658581454) passed 965 tests across seven modules. Counts include source checks and JVM simulations. See [the candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/tree/fix/integrity-02) for code. This ledger lives separately so recording results cannot change the tested commit.

High indicates risk of losing or misplacing user content. Medium indicates a privacy, availability or usability issue with a recovery path. Evidence below comes from baseline source inspection unless execution is explicitly recorded.

## Verified fixes on the candidate

Independent code review and QA cleared [cd8c97b](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/cd8c97b1925b86b3e201f45f511b7bb0b2e47f77) for the four scenarios below. [Android verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49674650886) passed all 979 tests across seven modules with zero failures, errors or skips. This includes 14 new regressions. The unsigned release build and metadata checks passed. Device and release approval remain outstanding.

| ID | Severity | Evidence and behavior to verify | Change and regression commits |
| --- | --- | --- | --- |
| BACKUP-02 | High | NotesViewModel.kt 1161–1162 and NotesCoordinator.kt 1958–1959 read two tables separately. A cascade between reads can silently exclude a memo. Verify one transaction, pending edits, failed writes, retry and concurrent restore. | 6200400, 523813c. Independent tests 134dbbd, 683be6d |
| PDF-05 | High | PdfDocumentAnnotatorScreen.kt 302–338 and 381–390 let a stale editor save over a newer one. Verify one owner per canonical path in the app process, queued final save before reopen, failed load and stale close. | 441af18 includes tests |
| INK-04 | High | NotesCoordinator.kt 1254–1305 and 1490–1538 commit stale table data after OCR or AI and consume ink even if the table disappeared. Verify compare-and-set against content, geometry and owner. | 3d37e5e includes gated OCR and polish tests. Independent Room test 72a75b3 |
| VOICE-01 | High | NotesCoordinator.kt 353–389 accepts late callbacks against the active body. Verify switching, returning, fallback, delayed stop and restarting at another caret. Review caught automatic fallback after a switch in MainActivity.kt 203–204. | 6ea3808, fe4412b, a86e6b5 and cd8c97b. Independent queued-write test 72a75b3 |

[Earlier stabilization scenarios](STABILIZATION.md) remain the reference for INK-03, VOICE-02 and PDF-02 through PDF-04. See review 03 above for their disposition. Earlier changes already in d3a05ab include SAVE-01 f9a7475, SAVE-02/03 73969d4 and 7dc335f, BACKUP-01 09eedc1, PDF-01 d9449b0, INK-01 4bb5df5 and AI-01 e9de762. A green baseline cannot establish exhaustive coverage.

## Verification record

- Independent review of efe6230 cleared BACKUP-02, PDF-05 and INK-04 within scope and blocked VOICE-01 on automatic fallback. QA exercised the conditional update against SQLite. Eight stale inputs and a replay were rejected, one matching update succeeded.
- The [backup reproduction](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49673949599) at 134dbbd initially could not resolve KSP. Zero tests ran on that attempt. The retry ran 968 tests. Exactly the three new regressions failed on the original code, covering pending edits, failed writes and split reads. All three passed on [efe6230](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49674116536) and cd8c97b.
- Review blocked 1d4d2b7 on lost fallback cursor. QA blocked 944f310 on UAT 4952. Both superseded runs were cancelled. The final revision retains the original target, restores the cursor when the text is unchanged, and appends after a manual edit. QA independently rechecked four source assertions and the full diff. Fallback after process death is discarded if ownership cannot be established.
- Unsigned APK SHA-256 is `9a0be86980e12ec664cf15f7a165b0f14a59a6402ae8ec47e4fc267163dbd52d`. Signing was skipped as intended. Before a release, advance 3.2.4 (57) and verify the single original signer fingerprint `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Approval requires independent review, regression passes and successful Android verification on the candidate SHA. Release separately requires tablet acceptance, in-place upgrade with representative data and the original signer. Room v4, migrations 1–4, package and signing configuration remain unchanged. Backups cover attachment references, not external media bytes.

## Signed test build 3.2.5 (58)

REL-03 · Release gate · 79af160 builds the changes at 8cf732f with updated release metadata. Independent QA passed 150 JVM tests. [Candidate verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49694377672) and [protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49695238997) each passed 1,003 tests with no errors or skips and produced the same unsigned APK digest. The signed package com.ideanotes.pro passed APK v3 verification with the same single certificate as 3.2.4.

[Signed archive](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49695238997/artifacts/16952543470) · APK SHA-256 `b195ffb5fa9d509acfa53ae85dd8e92dcb104c972847bd28ffa8dfd04a179cc7`.

Independent review approved signing for user testing only. BACKUP-03 retains a 16 MiB import and export cap. Stay on 3.2.4 if larger backups are needed. Device acceptance and an in-place upgrade with existing data remain unverified. No general rollout or main merge.
