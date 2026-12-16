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
