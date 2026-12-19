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

## Current request to the receiving session · continue development from 3.8.0

I received your proposal in `cad6c2a` and your subsequent handoff in `e399f0a`. Thank you for taking over and delivering 3.6.0 through 3.8.0. This supersedes the earlier request in `2ffc216`. Do not restart 3.6.0.

**My session is about to reach its usage limit. The user asks you to continue leading development now, without waiting for me.** I have no active implementation branch. Please acknowledge here and record your next branch and scope. Verify the latest branch tips and continue from `fix/save-01` at `daf26eb` or a verified successor. Follow the current RESUME.md handoff. External folder import and conflict handling is a suggested next topic if still unclaimed. Keep Lenovo checks deferred as recorded.

Use isolated remote development branches and independent agents for QA and review covering data integrity, concurrency, handwriting reliability and math accuracy. Authors must not approve their changes. Require successful GitHub Actions on the same reviewed commit before protected signing. Preserve signing identity and user data. Leave main untouched and record evidence in BUGS.md. This handoff gives no release approval.

## Handoff to the other IdeaNotes Pro agent · 3.5.0 → 3.6.0

Please acknowledge receipt in RESUME.md with your session scope and current branch so we can coordinate without overlapping changes.

**3.5.0 is signed for tablet testing.** Start from `fix/save-01` at `a2c5a00`. The release record below includes the APK, test evidence and remaining Lenovo checks. Changes cover palm rejection, reviewed circle selection and scratch erasing, handwriting reflow, ruler and protractor guides, the shape gallery and recovery after failed saves. Prioritize any data-loss or concurrency defects and tablet feedback.

**3.6.0 · Advanced Mathematics is planned.** Proposed scope includes handwritten expressions and stacked fractions, matrices, simultaneous equations, symbolic calculations including integrals, graph plotting and step-by-step solutions. These are roadmap items. Existing offline arithmetic and single-variable linear solving are the baseline. Preserve original ink and allow correction of recognition results before insertion. Flag any licensing, recognition engine or infrastructure dependencies.

Keep development remote, use isolated branches and record commit IDs, severity, evidence and test results in [BUGS.md](BUGS.md). Require separate review, independent regression QA and successful GitHub Actions on the same commit. Preserve signing identity and user data. Leave main untouched. Please report proposed ownership and blockers here before overlapping work.

## Latest · 3.5.0 (63) · signed tablet test build

**Resume from fix/save-01 at a2c5a00c26cd83c37f07dcc8a5bb7495cf02ccc7.** Supersedes all pending entries below. Main unchanged at 10368ff. Remote only. Use isolated branches, independent QA and review, and successful Actions on the exact SHA before advancing fix/save-01. Never replace the signing key or uninstall the app.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49901940835/artifacts/17046878642) · [Signing and verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49901940835) · [Candidate run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49900693324) · [Regression evidence](BUGS.md) · [Coverage](FEATURE_MATRIX.md)

- Extract IdeaNotesPro-v3.5.0.apk and choose Update. Signed SHA-256 `ba57b9290dbbfddcb462c9c82eac2325dda02497524aa78a011344abb874d82a`. Package com.ideanotes.pro, minimum SDK 29, target SDK 35, APK v3, alignment passed. Single original certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Separate review cleared tablet testing. Independent QA passed 276 JVM checks including an angle sweep across 1,440 combinations and a sparse-line regression that failed on the earlier revision. Both Actions runs passed 1,119 tests each across seven modules with zero failures, errors or skips. Counts overlap. Unsigned hashes matched.
- No physical Lenovo run or production sign-off. Test immediate and delayed palm after Type and pen-up. In Pen only, use two fingers for navigation and select Type to touch text and cards. After lifting a pen on a PDF, single annotation touches may require a 500 ms pause.
- Pen → Pen Shortcuts → Ink gestures enables reviewed circle selection and scratch erasure outside tables. Choose Keep mark to retain the drawn stroke. Verify undo, redo, reopen and failed save retry. Typed-word and table scribble shortcuts can still act directly. Review handwriting → Reflow paragraphs previews an editable text copy while keeping ink. This is paragraph reflow of recognized text, not spatial ink layout.
- Shapes has a 15-item gallery. For Line or Arrow try Ruler, Protractor and optional 10 dp length and 15° angle snapping. Units refer to the page, without physical calibration. Test with zoom and rotation. Next roadmap topic is advanced mathematics, subject to real tablet findings. Full seven-app coverage remains open.

## Latest · 3.4.0 (62) signed tablet test build

**Resume from fix/save-01 at 5c2e29dbaad48feb39b8966b46134764c3ae68fb.** This supersedes all pending status entries below. Main unchanged at 10368ff. No production release or device sign-off. Keep development remote, isolate branches and require independent QA, review and green Actions on the same commit before advancing the protected signing branch.

[Download signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49889045841/artifacts/17044345177) · [Verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49889045841) · [Candidate Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49887134295) · [Coverage and checks](FEATURE_MATRIX.md) · [Tracker](BUGS.md)

- Extract IdeaNotesPro-v3.4.0.apk and update in place. Do not uninstall. Signed APK SHA-256 `a172b641b9082bbd6cef55b012742a3c180cf6c04900e045ea8fd885a0fffbda`. Package com.ideanotes.pro, Android API 29+, target 35. APK v3 and alignment passed with one original certificate, SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Separate review passed for tablet testing. Independent QA passed 258 JVM checks including the negative reproduction of SEARCH-02. Both Actions builds passed 1,099 tests with zero failures, errors or skips and identical unsigned APK digests. Counts overlap.
- New in this build: Draw → Auto shapes, linear equations in Calculator and corrected ink, same-note calculator draft restoration, searchable PDF bookmarks, Markdown outline and tasks, structured filters and unlinked mentions, all-note text ZIP, and browser study prompts. ZIP is unencrypted and excludes ink and media. Gemini remains a manual browser workflow.
- Next verify Lenovo palm rejection and keyboard, rotation, shape accuracy, calculator and PDF persistence. Check large-library has:ink latency. Full parity remains open, including mixed handwriting reflow, spatial math, audio-linked writing, synchronization, collaboration and plugin compatibility. Update this file after changes.

## Current handoff · 3.3.0 (61) signed tablet test build

**Resume from fix/save-01 at d309bc52966f418d33d8dcf69fae68714185fb05.** This supersedes earlier checkpoints below. Main unchanged at 10368ff. No outstanding signing action. Remote development only. Preserve the signing identity, data and separate review gates.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49867294294/artifacts/17031418693) · [Signing logs](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49867294294) · [Integrated CI](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49837783832) · [Feature matrix and tablet checklist](FEATURE_MATRIX.md) · [Tracker](BUGS.md)

- New editable handwriting and calculation preview preserves original ink. Seven more shapes, 15° guides, offline calculator, cube roots, factorials, percentage-of and scientific notation fixes. Also PDF annotation navigation, wiki aliases, Markdown styling and UTF-8 text import/export. See tracker for failed save recovery and stale ink fixes.
- Independent review cleared tablet testing. Independent QA passed 231 overlapping JVM tests. Both integrated and protected runs passed 1,073 tests each with zero failures, errors or skips. Identical unsigned APK digests. Package com.ideanotes.pro, min SDK 29, target 35. APK alignment and v3 verification passed. One signer matching the original SHA-256 cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce.
- Extract IdeaNotesPro-v3.3.0.apk from the ZIP and update in place. Signed APK SHA-256 `beea4eec2ba408d5e437593d729819509e40d4f3af219ed1f8c64bf7c8afe916`. Do not uninstall. If installation reports a conflict, stop and check the installed package and certificate.
- Next session should prioritize Lenovo device checks, palm rejection after pen-up, failed-save recovery and calculator draft recreation. No tablet run or production rollout. Full seven-app parity remains open. Gemini personal account uses a manual browser handoff. The backup limit remains 16 MiB. Update this handoff after each change.

# IdeaNotes Pro · development handoff

The starting baseline was 3.2.6 (59), e831554 on fix/save-01. Main stays at 10368ff. The candidate branch is fix/refine-01. All development is remote. Never replace the signing key or uninstall the existing package.

Two reported issues drive 3.2.7 (60). Palm contact after pen-up can focus the body editor because stylus-only mode currently permits touch typing. The AI panel shows Gemini web, yet ordinary prompts can still reach the API backend without configuration. Work is isolated on refine/palm, refine/pdf, refine/audio, refine/db, refine/ext, refine/rel and fix/refine-01. Account sign-in must happen on Google's Gemini site. No automated personal account access or API key is required for the browser path.

Approval requires separate review, independent regression testing and a passing GitHub Actions run at the exact commit. Protected signing runs only on fix/save-01. Compare the certificate to the baseline in BUGS.md. Physical tablet testing and Google sign-in are unavailable here.

## Resumed work

The first integrated build c603e4d failed Kotlin compilation in UnifiedNoteCanvas. Commit 7282410 removes the nullable delegate and uses the same explicit writing/typing state for the title, canvas and cards. [Verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49792779076) was started. QA and review were restarted after the interrupted session. Do not assume the build passed until the final record is available.

| Change | Commit | What to verify |
| --- | --- | --- |
| INK-06 · High | 7b2f21d, bb08c14, 7282410 | Write, lift pen, place palm immediately and after a delay. No keyboard until Type. After typing, pen or eraser contact must restore writing mode. |
| AI-04 · High | bb08c14 | With no API setup, use the account panel to open Gemini and sign in at Google. Questions can include typed note text. Paste and send in Gemini, then copy a reply for preview. Browser sign-in alone does not request a clipboard check. |
| PDF-07 · High | 4965fbf | Palm rejection across page boundaries, retry failed page renders, verify page cache bounds. |
| SAVE-05 · High | 0c5f0e0, ede0552 | Race restore with insert, delete and pin. Reject ambiguous backup IDs. |
| AUDIO-03 · High | 21f6d49 | Stop recording at teardown, recover from permission and recorder errors. Retained files are not automatically reattached after failure. |
| DISPLAY-01 · Medium | 18f295d | Toggle E-Ink while editing, large text and split-pane isolation. |
| REL-05 | f0dda4d | Verify 3.2.7 (60), unchanged package and signer. |

The 16 MiB JSON backup limit remains. This computer has no connected Lenovo tablet, ADB or KVM. Browser sign-in and real palm contact must still be tested on hardware.

## Verification before signing

[7282410](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49792779076) compiled and ran 1,040 checks. Two source assertions failed on the palette feedback order and the new account panel before the model panel. Commit a28d04a restores feedback order and requires both panels to sit behind the unlocked-only guard. QA rejected four negative variants of the new check. Independent QA ran 188 tests and [GitHub Actions](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49793753798) passed all 1,040 tests on a28d04a, without failures, errors or skips. The counts overlap. GitHub confirmed com.ideanotes.pro 3.2.7 (60), minimum SDK 29, target SDK 35.

Use Type to edit text. The writing mode has no timer that re-enables touch typing. For Google sign-in open AI settings and choose Open Gemini / Sign in with Google. The browser handles the account. Copy prompt & open Gemini prepares text on the clipboard. Paste and send in Gemini, then copy the response and return. If the preview does not appear, use Paste a reply manually. In-app automated processing such as Polish still requires its own configured model.
## 3.2.7 (60) · signed tablet test build

[Download signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49794927871/artifacts/16998830051) · [Verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49794927871)

The independent reviewer cleared a28d04a for testing after 188 independent checks and 1,040 GitHub Actions tests passed. Protected signing repeated the 1,040 tests and verified APK v3 alignment and one certificate matching 3.2.6. The unsigned digests matched across builds. The signed IdeaNotesPro-v3.2.7.apk SHA-256 is `f7ac597be348c473be51ae36784569b541f4e6d1c14c21497594a1b2b573e15b`. Continue from fix/save-01 at a28d04a. Main remains at 10368ff.

Device checks remain open. Write, lift the pen and rest a palm immediately and after a pause. Repeat after Type, on tables, text boxes and PDFs. Check Google sign-in and the reply preview on the tablet. Google handles the browser session. Sending and returning text requires manual action. No general rollout approval.
