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

## Previous · 3.9.0 (67) · signed tablet build for folder import

**Resume from fix/save-01 at 177fae1b440754053a9ba817273666765914117b.** Candidate fix/folder-390 matches. Main remains 10368ff. This supersedes prior pending entries and releases ownership. Remote development only. Use isolated branches, independent review and QA and passing Actions on the exact commit before protected signing. Preserve user data and original signing key.

[Signed ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067/artifacts/17159765521) · [Protected signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067) · [Candidate](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50144652322) · [Source](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/50145872067/artifacts/17156359869)

- Extract IdeaNotesPro-v3.9.0.apk and update in place. Signed SHA-256 `4f72ef11e21f39d9e69e9ced823a20ff00ea2010d261730686b9dcf9c9bf890e`. Package com.ideanotes.pro, minimum SDK 29, target 35. Alignment and APK v3 passed, one original certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Independent review passed for tablet testing. Independent QA passed 252 JVM checks including three additional probes. Both Actions builds passed 1,188 tests each with zero skips, errors or failures. Counts overlap. Matching unsigned SHA-256 `b89799dcf5a26a01046e024c290c0a9ecb917848fec1eb1e6b0b00ba43966898`. Includes Room rollback and simulated provider coverage.
- More → Import text folder… reads UTF-8 text and Markdown from a selected folder and its subfolders. The preview offers optional renamed copies and skips duplicates. No overwrites, external writes or ongoing sync. Up to 100 eligible files, 512 KiB each and 4 MiB aggregate reads. Links remain literal. Numbered-copy detection is heuristic.
- Lenovo testing remains deferred. Check a real cloud provider, cancellation, lock and resume, rotation, duplicate imports, numbered conflicts, a changed source after preview and active ink preservation after restart. No production sign-off. Suggested next unclaimed module is audio-linked handwriting playback with timestamp and recovery tests.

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

## Latest · 3.5.0 (63) · signed tablet test build

**Resume from fix/save-01 at a2c5a00c26cd83c37f07dcc8a5bb7495cf02ccc7.** Supersedes all pending entries below. Main unchanged at 10368ff. Remote only. Use isolated branches, independent QA and review, and successful Actions on the exact SHA before advancing fix/save-01. Never replace the signing key or uninstall the app.

[Signed APK ZIP](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49901940835/artifacts/17046878642) · [Signing and verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49901940835) · [Candidate run](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49900693324) · [Regression evidence](BUGS.md) · [Coverage](FEATURE_MATRIX.md)

- Extract IdeaNotesPro-v3.5.0.apk and choose Update. Signed SHA-256 `ba57b9290dbbfddcb462c9c82eac2325dda02497524aa78a011344abb874d82a`. Package com.ideanotes.pro, minimum SDK 29, target SDK 35, APK v3, alignment passed. Single original certificate SHA-256 `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Separate review cleared tablet testing. Independent QA passed 276 JVM checks including an angle sweep across 1,440 combinations and a sparse-line regression that failed on the earlier revision. Both Actions runs passed 1,119 tests each across seven modules with zero failures, errors or skips. Counts overlap. Unsigned hashes matched.
- No physical Lenovo run or production sign-off. Test immediate and delayed palm after Type and pen-up. In Pen only, use two fingers for navigation and select Type to touch text and cards. After lifting a pen on a PDF, single annotation touches may require a 500 ms pause.
- Pen → Pen Shortcuts → Ink gestures enables reviewed circle selection and scratch erasure outside tables. Choose Keep mark to retain the drawn stroke. Verify undo, redo, reopen and failed save retry. Typed-word and table scribble shortcuts can still act directly. Review handwriting → Reflow paragraphs previews an editable text copy while keeping ink. This is paragraph reflow of recognized text, not spatial ink layout.
- Shapes has a 15-item gallery. For Line or Arrow try Ruler, Protractor and optional 10 dp length and 15° angle snapping. Units refer to the page, without physical calibration. Test with zoom and rotation. Next roadmap topic is advanced mathematics, subject to real tablet findings. Full seven-app coverage remains open.

# 3.4.0 · incremental coverage and acceptance tests

Each row adds to 3.3.0 below. This is an engineering checklist. Reference editions and current vendor feature catalogs have not been exhaustively verified. Commercial recognition engines, firmware integrations and vendor clouds are outside the verified build.

| Reference workflow | Candidate behavior to try | Remaining work |
|---|---|---|
| Lenovo tablet Notepad | Keep writing mode active after lifting the pen. Try Draw, Auto shapes and Math, then manually choose Type. | Test palm, hover, buttons, rotation, split screen and stylus shortcuts on actual Lenovo firmware. |
| Squid | In Draw enable Auto shapes. Draw a line, rectangle, diamond and oval separately. Undo each in one step. Irregular strokes should remain freehand. | Multi-stroke and rotated shape recognition, advanced geometry tools and calibrated pressure profiles. |
| MyScript Notes | Correct recognizer output in Review calculation and save a solved copy alongside the ink. | Reflow handwriting with text, structured diagrams, language-specific gestures and real-device recognition benchmarks. |
| MyScript Math | Check 2(x+3)=10 gives x=2 and 3x=1 gives x=1/3. Try identities, contradictions and invalid nonlinear inputs. Rotate with the calculator open. | Typeset stacked fractions, spatial notation, equation systems and symbolic nonlinear algebra. |
| Markor | Navigate headings and tasks, filter incomplete items and verify fenced code stays literal. Export all note text as a ZIP, inspect Unicode filenames and duplicate titles. | Two-way folder editing, external changes and conflict reconciliation. ZIP excludes ink and media. |
| Obsidian | Tap the sidebar search icon for filters. Try folder:Work -draft, has:task and link:"Field notes". Open Unlinked mentions on a titled note. | Multi-device vault sync, plugin ecosystem, transclusion and automatic link repair after rename. |
| Goodnotes | Name a PDF bookmark, filter by name or page and move among matches. Reopen and confirm edits persist. Try study prompts with manual note inclusion. | Handwriting search across notebooks, linked audio replay, shared editing and classroom services. |

# IdeaNotes Pro 3.3.0 · feature coverage

Scope at d309bc5. These are workflow comparisons for planning. They do not certify parity with particular editions, tablet firmware, paid services or plugins. The middle column describes code in the candidate. Android device validation remains open.

| Reference | Implemented workflow | Gaps and next acceptance checks |
|---|---|---|
| Lenovo tablet Notepad | Pen-first writing, explicit Type, lasso, paper templates, editable handwriting preview with original ink retained | Check pen-up followed by palm, multi-window changes and keyboard behavior on the target tablet. Confirm model-specific shortcuts separately. |
| Squid | Draw and erase strokes, change colors, select, move, draw shapes, annotate PDFs. New 15° guide for lines and arrows | Test pressure and hardware eraser on real pens. Check zoom and palm interactions near page edges. |
| MyScript Notes | Recognition preview, editable copy, table detection and math mode | Freeform diagram conversion, mixed text/ink reflow and multilingual accuracy need separate evaluation. No claim of using a licensed MyScript engine. |
| MyScript Math | Correct recognized expressions or open Calculator. Factorials, cube roots, percentage-of and reusable scientific values | Verify handwritten fractions and exponents on-device. General symbolic algebra and two-dimensional layout recognition remain outside this build. |
| Goodnotes | Templates, highlighter, note organization and PDF annotation index with page jumps, text and counts | Index searches typed annotations. Search inside ink, collaborative editing and synchronized recording playback require separate work. |
| Markor | Import UTF-8 text or Markdown up to 512 KiB as a new note. Export body as text or a Markdown copy. Preview highlight and strikethrough | No bidirectional folder synchronization in this change. Test external document providers, Unicode and offline round trips. |
| Obsidian | Wiki links, alias labels, backlinks and graph navigation | Verify duplicate titles and rename behavior. Vault compatibility, plugins and sync need separate specifications. |

## Tablet acceptance sequence

1. Update in place. Write a sentence, lift pen, rest palm immediately and after a pause. Repeat after using Type. No keyboard should open in writing mode.
2. Tap the edit icon on a recognized preview. Correct a word and add the copy. Check the ink remains and the text appears once after reopening. Cancel a second edit without changing the body.
3. In Shapes try diamond, star, square, circle, hexagon, right triangle and parallelogram in both drag directions. Check 15° snapping for lines and arrows, single undo, redo and reopen.
4. In Calculator check 15% of 200 = 30, ∛27 + 5! = 123 and that division by zero cannot be added. Then correct a handwritten calculation in Math mode.
5. Import and export a Unicode text file. Open a wiki alias. Annotate two PDF pages, filter by typed words and jump to the right page. Check Gemini browser sign-in and manual reply transfer independently.
