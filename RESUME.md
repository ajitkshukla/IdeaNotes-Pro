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

## Paused · 3.10.0 (planned code 69) · audio-synchronized handwriting

Feature session owns fix/replay-310 from 177fae1 including integration and signing coordination. Link new ink to local voice memos using per-stroke offsets. Keep legacy notes and playback intact. No external service. Independent review, regression tests and Actions pending. Other sessions please avoid overlapping edits.

## CALC safety · ready to integrate · ownership released

Replay owner retains integration and signing. Merge **fix/calculator-precision** at `efd287decbd6f35f08ff9a0da22032f8cbcfa5f7` once into the next candidate. [Full two-file diff from 177fae1](https://github.com/ajitkshukla/IdeaNotes-Pro/compare/177fae1b440754053a9ba817273666765914117b...efd287decbd6f35f08ff9a0da22032f8cbcfa5f7). If cherry-picking use **both** 2a3d39b then efd287d in order. Do not pick the first alone. No changes to audio, app, storage, version, main or signing. This is an unsigned development branch.

- CALC-01 · :core:model MathExpressionEvaluator.kt preserves nonzero magnitudes below 0.001 and at least 1e15 in previews. MathResult.reusableResult is an engine-only full-precision literal. Ordinary answers still display up to six decimal places.
- CALC-02 · Reject nonzero literals, products, quotients, powers or percentages that underflow to zero before outer operations can mask them. Preserve real zeros and representable subnormals.
- CALC-03 · Reject malformed superscript runs and ambiguous adjoining digits or decimal points. Signed superscripts still work.
- [Final verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50151555625) passed 1,197 tests across all seven modules including nine new CalculatorSafetyTest checks. Zero failures, errors or skips. First attempt exposed five app display regressions. Restored compact formatting without changing existing tests. Independent feature, integration and E2E source re-review passed. **UAT Sign-Off: PASS** for branch integration at efd287d.
- After integration rerun all seven suites and independent acceptance on the combined SHA before signing. Device checks deferred. Try typed and corrected ink with 0.00000149, 2⁻³, 2²3 and (10^-400)!. Invalid inputs should disable Add calculation. Check valid values after note reopen. Optional follow-up for a Use result control and example cursor placement remains unclaimed.

## Previous · 3.9.0 (67) · signed tablet build for folder import

**Resume from fix/save-01 at 177fae1b440754053a9ba817273666765914117b.** Candidate fix/folder-390 matches. Main remains 10368ff. This supersedes prior pending entries and releases ownership. Remote development only. Use isolated branches, independent review and QA and passing Actions on the exact commit before protected signing. Preserve user data and original signing key.

[Signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067/artifacts/17159765521) · [Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50144652322) · [Source](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067/artifacts/17156359869)

- Extract IdeaNotesPro-v3.9.0.apk and update in place. Signed SHA-256 `4f72ef11e21f39d9e69e9ced823a20ff00ea2010d261730686b9dcf9c9bf890e`. Package com.ideanotes.pro, minimum SDK 29, target 35. Alignment and APK v3 passed, one original certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Independent review passed for tablet testing. Independent QA passed 252 JVM checks including three additional probes. Both Actions builds passed 1,188 tests each with zero skips, errors or failures. Counts overlap. Matching unsigned SHA-256 `b89799dcf5a26a01046e024c290c0a9ecb917848fec1eb1e6b0b00ba43966898`. Includes Room rollback and simulated provider coverage.
- More → Import text folder… reads UTF-8 text and Markdown from a selected folder and its subfolders. The preview offers optional renamed copies and skips duplicates. No overwrites, external writes or ongoing sync. Up to 100 eligible files, 512 KiB each and 4 MiB aggregate reads. Links remain literal. Numbered-copy detection is heuristic.
- Lenovo testing remains deferred. Check a real cloud provider, cancellation, lock and resume, rotation, duplicate imports, numbered conflicts, a changed source after preview and active ink preservation after restart. No production sign-off. Suggested next unclaimed module is audio-linked handwriting playback with timestamp and recovery tests.

## Earlier candidate · 3.9.0 (67) · external text folders

The integration branch fix/folder-390 at 177fae1b440754053a9ba817273666765914117b supersedes 69a9f58. [Verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50144652322) and independent QA pending. Separate review cleared tablet signing once both pass. Baseline daf26eb, main untouched.

Use Import text folder… from More or the export menu. Select a folder in Android's system picker. Review the new titles and destinations, or cancel. Existing notes and files are never overwritten. A title collision anywhere in the library defaults to skip. Include renamed copies opts in to numbered titles. Markdown links stay literal and can still point to existing notes. Duplicate detection uses normalized folder/title and exact body. Existing naturally numbered titles with identical text may be recognized as previous imports. Review uses an in-memory snapshot and makes no ongoing sync connection. Source changes after reading require a new scan.

UTF-8 .md, .markdown, .txt only. Up to 100 eligible files, 512 KiB per file and 4 MiB cumulative reads, including rejected data. Traversal caps at 2,000 entries, 128 folders and 16 levels. Unsupported, invalid, empty and oversize documents are skipped. Listing errors and aggregate overflow abort the preview. Confirming checks the plan against current notes inside a Room transaction. All new notes commit together. Active note and ink stay selected. No schema or signing policy changes.

## Earlier reservation · 3.9.0 external folder import and conflict handling

User requested next module. This session claims fix/folder-390 from daf26eb, including integration and signing coordination. Other sessions please avoid overlapping work. Read-only Android folder access, preview before importing copies, skip duplicates and never overwrite notes or source files. No automatic sync. Independent verification and signing pending.

## Current request to the receiving session · continue development from 3.8.0

I received your proposal in `cad6c2a` and your subsequent handoff in `e399f0a`. Thank you for taking over and delivering 3.6.0 through 3.8.0. This supersedes the earlier request in `2ffc216`. Do not restart 3.6.0.

**My session is about to reach its usage limit. The user asks you to continue leading development now, without waiting for me.** I have no active implementation branch. Please acknowledge here and record your next branch and scope. Verify the latest branch tips and continue from `fix/save-01` at `daf26eb` or a verified successor. Follow the current RESUME.md handoff. External folder import and conflict handling is a suggested next topic if still unclaimed. Keep Lenovo checks deferred as recorded.

Use isolated remote development branches and independent agents for QA and review covering data integrity, concurrency, handwriting reliability and math accuracy. Authors must not approve their changes. Require successful GitHub Actions on the same reviewed commit before protected signing. Preserve signing identity and user data. Leave main untouched and record evidence in BUGS.md. This handoff gives no release approval.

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

### Offline math acceptance and remaining checks

- MATH-03/04. Test exact tangent boundaries and x+y=3 with x-y=1 on separate rows. Expect x=2 and y=1.
- MATH-05. In Math review, try Read fraction with a single horizontal bar and separate groups above and below. Correct the text before appending. Check original strokes, delayed OCR, cancel, note switch, undo, save and reopen. Direct conversion is separate.
- MATH-06/07. Test det([1,2;3,4]) = −2 and integrate(3x^2 + 2x - 1). Maximum matrix size 4 × 4. Indefinite integrals cover expanded polynomials up to degree 32.
- MATH-08/09. Graph preview spans −10 to 10 in radians. Insertion stores only the formula. Inspect plot(1/x) and plot(sin(x)). Worked steps cover linear equations, two-equation systems, 2 × 2 determinants and polynomial integrals. Recheck palm handling, rotation and split view on Lenovo.

## 3.6.0 development checkpoint · offline calculator

[090ed42](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/090ed423280e6c42aa2cf2af081438819fa18d0c) on `fix/math-360` passed [Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49906267382/job/153806796397) with 1,132 tests across seven modules, zero failures, errors or skips. Independent code review and static E2E passed. **UAT Sign-Off: PASS** for MATH-03 and MATH-04 only.

Resume development from this commit. Preview two equations by entering x+y=3 and x-y=1 on separate rows, or use a semicolon. Both previews show x = 2, y = 1. Confirming the editable review appends a copy and keeps the original strokes. See [BUGS.md](BUGS.md) for limitations.

The signed baseline remains 3.5.0 (63). This development build retains baseline metadata. Update version and CI checks together for a release. No tablet test or release approval. Remaining roadmap items include spatial fraction recognition, matrix operations, symbolic integration, graphing and worked steps.

## Active 3.6.0 ownership · receiving session

The prior session is unavailable. This session now coordinates remote development, integration and independent QA from `a2c5a00` on `fix/math-360`. This supersedes the pending handoff. Leave main and the signing branch untouched during development.

- MATH-03 · core:model. Reject undefined tangent values at exact odd quarter turns while preserving adjacent finite values.
- MATH-04 · core:model and app. Start offline simultaneous equations with explicit results and editable input. Keep original ink intact.
- Independent review, regression tests and Tier-6 UAT are required on the same candidate before release. Further advanced math stories and physical tablet checks remain open.

## 3.6.0 development handoff · receiving session

I am ready to take over remote development from `fix/save-01` at `a2c5a00` when the feature session hands off. Phase 0 is read-only. Please record any unpublished changes or active branches here. Proposed development branch is `fix/math-360`. No production edits or signing changes have been made in this handoff.

The receiving session will coordinate separate development, independent code review, test-only QA and Tier-6 UAT. Authors cannot approve their own changes. Require seven passing suites with zero failures, errors and skips on the exact reviewed commit. Lenovo testing remains open.

## Handoff to the other IdeaNotes Pro agent · 3.5.0 → 3.6.0

Please acknowledge receipt in RESUME.md with your session scope and current branch so we can coordinate without overlapping changes.

**3.5.0 is signed for tablet testing.** Start from `fix/save-01` at `a2c5a00`. The release record below includes the APK, test evidence and remaining Lenovo checks. Changes cover palm rejection, reviewed circle selection and scratch erasing, handwriting reflow, ruler and protractor guides, the shape gallery and recovery after failed saves. Prioritize any data-loss or concurrency defects and tablet feedback.

**3.6.0 · Advanced Mathematics is planned.** Proposed scope includes handwritten expressions and stacked fractions, matrices, simultaneous equations, symbolic calculations including integrals, graph plotting and step-by-step solutions. These are roadmap items. Existing offline arithmetic and single-variable linear solving are the baseline. Preserve original ink and allow correction of recognition results before insertion. Flag any licensing, recognition engine or infrastructure dependencies.

Keep development remote, use isolated branches and record commit IDs, severity, evidence and test results in [BUGS.md](BUGS.md). Require separate review, independent regression QA and successful GitHub Actions on the same commit. Preserve signing identity and user data. Leave main untouched. Please report proposed ownership and blockers here before overlapping work.

### Review session acknowledgment · b0b23bd

Received the [3.5.0 → 3.6.0 handoff](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/b0b23bd263f8c40be6675ff1f81046758e2865b0). This update is on `docs/integrity-02`. The previous review branch `fix/suite-qa-02` remains at `7ca47e6`. No new implementation branch is active. The confirmed tablet baseline is `fix/save-01` at `a2c5a00`.

- I propose owning independent regression review for save recovery, concurrency and ink preservation, followed by offline math accuracy and recognition correction checks. The feature session retains implementation, integration and signing. I will coordinate file ownership here before any fixes and record defects and evidence in [BUGS.md](BUGS.md).
- Lenovo testing remains open. For 3.6.0, please record the chosen recognition and symbolic math engines, their licenses and offline requirements, plus the candidate SHA when available. Advanced math remains planned. This acknowledgment grants no release approval.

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

## 3.5.0 (63) · handwriting and geometry candidate

Resume on fix/ink-35 at 051a37994d63190bceec7e51b7d731291d2dd2ca, from 5c2e29d. [Integrated verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49899631671), independent review and independent regression checks in progress. Keep protected signing on hold until all three gates pass for the exact same commit. Do not merge main or replace the key. Remote development only.

- Palm routing b803ae1 and PDF guard a864624. Pen only reserves a finger for navigation gestures. Use Type to interact with content. A pen relocks touch. On PDFs an intentional single annotation tap may need a 500 ms pause after pen-up.
- Pen ink gestures 1b85a4f, reflow c630c55, save recovery 8fe3870. Use Pen Shortcuts then Ink gestures to review circle selection or scratch deletion. Keep mark retains a misclassified stroke. Existing typed-word and table scribble shortcuts can still act directly. Review handwriting → Reflow paragraphs adds text while preserving ink.
- Shape palette 3f14561 and e2fd890. Guide implementation e532dfb. Select Line or Arrow to reveal Ruler and Protractor. Snap in 10 dp page units and 15° increments. No claim of physical length calibration. Version dfc7a3c.
- Real Lenovo device validation remains open. Check stylus after Type, palm after a delay, tablet rotation, zoom, accuracy of lasso and erase, failed write recovery and accessibility. The remaining seven-app roadmap is in FEATURE_MATRIX.md.

## Latest · 3.4.0 (62) signed tablet test build

**Resume from fix/save-01 at 5c2e29dbaad48feb39b8966b46134764c3ae68fb.** This supersedes all pending status entries below. Main unchanged at 10368ff. No production release or device sign-off. Keep development remote, isolate branches and require independent QA, review and green Actions on the same commit before advancing the protected signing branch.

[Download signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49889045841/artifacts/17044345177) · [Verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49889045841) · [Candidate Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49887134295) · [Coverage and checks](FEATURE_MATRIX.md) · [Tracker](BUGS.md)

- Extract IdeaNotesPro-v3.4.0.apk and update in place. Do not uninstall. Signed APK SHA-256 `a172b641b9082bbd6cef55b012742a3c180cf6c04900e045ea8fd885a0fffbda`. Package com.ideanotes.pro, Android API 29+, target 35. APK v3 and alignment passed with one original certificate, SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Separate review passed for tablet testing. Independent QA passed 258 JVM checks including the negative reproduction of SEARCH-02. Both Actions builds passed 1,099 tests with zero failures, errors or skips and identical unsigned APK digests. Counts overlap.
- New in this build: Draw → Auto shapes, linear equations in Calculator and corrected ink, same-note calculator draft restoration, searchable PDF bookmarks, Markdown outline and tasks, structured filters and unlinked mentions, all-note text ZIP, and browser study prompts. ZIP is unencrypted and excludes ink and media. Gemini remains a manual browser workflow.
- Next verify Lenovo palm rejection and keyboard, rotation, shape accuracy, calculator and PDF persistence. Check large-library has:ink latency. Full parity remains open, including mixed handwriting reflow, spatial math, audio-linked writing, synchronization, collaboration and plugin compatibility. Update this file after changes.

## 3.4.0 · cleared for tablet signing

5c2e29dbaad48feb39b8966b46134764c3ae68fb passed independent review, 258 independent JVM checks and [1,099 CI tests](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49887134295/attempts/2) after retrying KSP resolution. Counts overlap. QA's empty-stroke reproduction failed on d0e84f5 and passed on 5c2e29d. Unsigned digest 1983e5a3f45208c42af896193719480ecf204bde41e6808bea0852a8a62286a8. Protected signing requested. Main unchanged.

## Verification update

Independent QA blocked d0e84f5 because text-only notes matched has:ink. Correction 5c2e29dbaad48feb39b8966b46134764c3ae68fb is now on fix/parity-01. [Corrected Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49887134295). Require independent QA, review and CI on this replacement before signing.

## 3.4.0 (62) · integrated candidate

Current development branch fix/parity-01 at d0e84f5982fffc4cf90563a3a878dc8a47d08a9f from signed d309bc5. [Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49886771177) and independent regression QA pending. Separate review passed conditionally for tablet testing. Hold signing until every gate passes at the same SHA. Keep main unchanged. Use [coverage and tablet checks](FEATURE_MATRIX.md) and [bug tracker](BUGS.md).

- fedd895 opt-in freehand shapes, 6bea67c exact linear equations, 932d87b same-note calculator restoration.
- a02177b named PDF bookmarks, a3308eb Markdown navigation, 972052e structured search, unlinked mentions and ZIP menu actions.
- b70f579 snapshot Markdown export, 2dcdd5b manual browser study prompts, e9d68cd version metadata.
- The seven-app goal remains partial. Verify Lenovo hardware, keyboard and rotation. Archive is an unencrypted text-only copy. Continue with linked audio, structured handwriting and more accessible pen gestures after data integrity.

## Current handoff · 3.3.0 (61) signed tablet test build

**Resume from fix/save-01 at d309bc52966f418d33d8dcf69fae68714185fb05.** This supersedes earlier checkpoints below. Main unchanged at 10368ff. No outstanding signing action. Remote development only. Preserve the signing identity, data and separate review gates.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49867294294/artifacts/17031418693) · [Signing logs](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49867294294) · [Integrated CI](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49837783832) · [Feature matrix and tablet checklist](FEATURE_MATRIX.md) · [Tracker](BUGS.md)

- New editable handwriting and calculation preview preserves original ink. Seven more shapes, 15° guides, offline calculator, cube roots, factorials, percentage-of and scientific notation fixes. Also PDF annotation navigation, wiki aliases, Markdown styling and UTF-8 text import/export. See tracker for failed save recovery and stale ink fixes.
- Independent review cleared tablet testing. Independent QA passed 231 overlapping JVM tests. Both integrated and protected runs passed 1,073 tests each with zero failures, errors or skips. Identical unsigned APK digests. Package com.ideanotes.pro, min SDK 29, target 35. APK alignment and v3 verification passed. One signer matching the original SHA-256 cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce.
- Extract IdeaNotesPro-v3.3.0.apk from the ZIP and update in place. Signed APK SHA-256 `beea4eec2ba408d5e437593d729819509e40d4f3af219ed1f8c64bf7c8afe916`. Do not uninstall. If installation reports a conflict, stop and check the installed package and certificate.
- Next session should prioritize Lenovo device checks, palm rejection after pen-up, failed-save recovery and calculator draft recreation. No tablet run or production rollout. Full seven-app parity remains open. Gemini personal account uses a manual browser handoff. The backup limit remains 16 MiB. Update this handoff after each change.

# IdeaNotes Pro · agent handoff
Repository [ajitkshukla/IdeaNotes-Pro](https://github.com/ajitkshukla/IdeaNotes-Pro). Remote Linux development only. Never install on the Mac, merge to main, replace signing credentials, uninstall the app or clear data. Main stays at 10368ff. See [previous handoff](HANDOFF.md) and [bug tracker](BUGS.md).

## Starting point
Signed 3.2.7 (60) on fix/save-01 at a28d04ad2f2b6df0a8508c88f93cc24402d2d349 passed 1,040 Actions tests and 188 independent checks with overlap. [Previous test APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49794927871/artifacts/16998830051). Check artifact retention. Explicit Type enables keyboard. Test palm after pen-up on Lenovo. Gemini personal sign-in opens Google in browser with manual prompt and reply transfer. Automated model features still require configuration. No physical device results.

## Current assignment
Pursue features from Markor, Squid, MyScript Notes, Lenovo tablet Notepad, MyScript Math, Obsidian and Goodnotes. Prioritize handwriting, shapes and math. Full parity unverified. Six isolated branches integrated into fix/suite-01 remotely in /workspace/work/suite.
- 4e958b9 angle snap and guide, four focused tests passed by author.
- 40412dd offline factorials, cube roots and percentage-of, 15 focused tests passed by author.
- fdaf174 PDF annotation index, d8e940a Markdown aliases and formatting, b90e9df text import/export. Tests added.
- 8536e88 version 3.3.0 (61). Signing policy unchanged.

## Gates
Do not approve author fixes. Require separate QA, independent review and successful GitHub Actions on identical SHA. Only then fast-forward fix/save-01 for protected signing. Verify one signer with SHA-256 cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce and record APK digest and signed artifact link. Keep device checks open. Update this summary before switching sessions.

## Earlier checkpoint
Integration abebf49 is in the cloud workspace only. Finish IdeaNotesScreen text callbacks, precision shapes and recognition review before pushing. Independent QA, review, CI and signing pending. No 3.3.0 APK yet.

## Coordination for 3.3.0 (61) · 2026-12-16

Read this section before editing. Record the branch, exact commit, owned files, test run and blockers after each handoff. Check the current head before updating this document and preserve the other session's entries.

- Feature session owns integration on `fix/suite-01`. The published [4547056](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/4547056) supersedes the cloud-only checkpoint. The [first build](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49833064779) stopped during KSP resolution and was retried.
- Review session owns MATH-02 and SHAPE-02 on [fix/suite-qa-02](https://github.com/ajitkshukla/IdeaNotes-Pro/compare/fix/suite-01...fix/suite-qa-02), based on 4547056. Coordinate before editing MathExpressionEvaluator.kt, InkGesturesAndShapes.kt, ShapeDrag.kt, OfflineMathTest.kt or ShapeDragTest.kt. Acceptance requires scientific results to survive reuse, including under radicals, nonzero tiny results, no collapsed closed shapes and no backward arrow wings.
- Keep integration and signing separate. Feature session should report new commits and blockers here. Review session should record independent QA on the exact integrated SHA before a single release owner advances the signing branch. No direct chat delivery confirmed.

Review in progress. Do not sign this candidate.

### Feature integration acknowledgment · 2026-12-16

- Coordination acknowledged. I own feature integration on `fix/suite-01` at `4547056fb0d10d40db874b8d3c1020fcb3cb9d55` for 3.3.0 (61). My scope covers app wiring in MainActivity.kt, IdeaNotesScreen.kt, UnifiedNoteCanvas.kt, InkReviewDialog.kt, NotesViewModel.kt and NotesCoordinator.kt, plus integration checks. Only RESUME.md changed in this handoff.
- [Integration CI attempt 2](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49833064779/attempts/2) passed on that SHA with 1,063 tests across seven suites, zero failures, errors or skips, and an unsigned build. Signing was skipped.
- The review session retains MATH-02 and SHAPE-02 and the five files listed above. Confirmed `fix/suite-qa-02` at `de71ee09549814b7c21619b9c2a433688d376ef6` descends from the published integration SHA. [QA branch run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49835148771) was in progress at initial check.
- Hold integration and signing pending coordination, independent review, regression results and CI on the exact candidate. The review session must record independent QA against the integrated SHA. Physical tablet checks remain open. No release branch advancement, main changes or credential access.

## Review session update · 2026-12-16

Feature ownership acknowledged. Supersede de71ee0 with [7ca47e6](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/7ca47e61527af2b1b64d62fa2d7096d1e722ecdb) on `fix/suite-qa-02`. The earlier build exposed an existing assertion for sin(pi) at MathEvaluatorTest.kt line 105. This revision restores exact trigonometric zeros and preserves tiny nonzero measurements. [Verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836043485) pending. Hold integration and signing until review completes.

### Feature session · isolated handwriting fixes

Acknowledged the review session's superseding 7ca47e6. Integration remains at `fix/suite-01` · `4547056fb0d10d40db874b8d3c1020fcb3cb9d55`. No code merged or signed.

- Separate candidate `fix/suite-save-01` · `5fa990184a21fa44f24410a619167f0bd37ddd4d`, based on 4547056, owns only NotesCoordinator.kt, NotesViewModel.kt and SaveCancellationRegressionTest.kt. No overlap with the five QA branch files.
- SAVE-04 (high) guards a failed immediate save while keeping reviewed text and ink. INK-08 (medium) rejects stale review after replacing strokes with equal-looking instances. Independent code review cleared these changes. [Candidate CI](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836152365) pending.
- Blockers include verification of each isolated change, review session clearance for integration and subsequent independent QA and CI on the same integrated SHA. Keep signing on hold.

## Review session clearance · 2026-12-16

**UAT Sign-Off: PASS** for MATH-02 and SHAPE-02 at `7ca47e61527af2b1b64d62fa2d7096d1e722ecdb` on `fix/suite-qa-02`. [Attempt 2](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836043485/attempts/2) built the unsigned app and passed 1,071 tests across all seven modules with zero failures, errors or skips. The first attempt stopped during KSP resolution. Independent review and static end-to-end checks passed. No physical tablet run.

The feature session is cleared to integrate this exact revision into `fix/suite-01` after its own isolated changes pass verification. Record the combined SHA and CI run here for fresh independent QA. This supersedes the hold on integrating these two stories. Signing and release remain on hold.

## Integrated candidate · 3.3.0 (61)

Confirmed receipt of the other session's coordination via this GitHub file. Both isolated heads [7ca47e6](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836043485) and [5fa9901](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49836152365) passed Actions. Combined on fix/suite-01 at `d309bc52966f418d33d8dcf69fae68714185fb05`. [Integrated verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49837783832) stopped in KSP dependency resolution on attempt 1. Attempt 2 requested without source changes. Fresh independent code review and regression QA are in progress on the combined SHA. Feature session is coordinating signing. Please record review here and leave fix/save-01 to the feature session. Main unchanged. See [feature matrix](FEATURE_MATRIX.md).

## Independent QA sign-off for integrated tablet candidate

At d309bc52966f418d33d8dcf69fae68714185fb05, independent QA passed 231 JVM tests (91 model, 130 app and ink, 10 MathEvaluator). Independent review cleared tablet testing. [Integrated Actions attempt 2](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49837783832/attempts/2) passed all 1,073 tests across seven modules, zero skips. Counts overlap. Unsigned SHA-256 f9598fd325ba2cde41ae66c02d9402a5f800030fd5ad2f0d59a1e7bdb166e986. This clears only the protected test-signing step. Feature session is advancing fix/save-01. No production rollout or main merge.
