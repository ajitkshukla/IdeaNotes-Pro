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

## Open findings and coverage gaps

| ID | Severity | Evidence and next check | Fix and test result |
| --- | --- | --- | --- |
| AI-02 | Medium | MainActivity.kt 323–340 can keep awaitingWebAiReturn set after a no-copy return. Resume again after copying unrelated text and check that no reply appears. | d3a05ab inspection only. Open |
| BACKUP-03 | Medium | DriveBackupManager.kt 65–71 reads a whole selected document into memory. Test oversized input, cancellation and unchanged database. | d3a05ab inspection only. Open |
| INK-02 | High | Exercise initial table conversion with outside handwriting and a failed cell. INK-04 covers existing interactive tables only. | Baseline test plan. Unverified |
| AUDIO-01 | High | Switch notes during permission and delayed microphone handoff, then background. Check the original target and single mic ownership. | Baseline test plan. Unverified |

[Earlier stabilization scenarios](STABILIZATION.md) remain the reference for INK-03, VOICE-02 and PDF-02 through PDF-04. They require triage. Earlier changes already in d3a05ab include SAVE-01 f9a7475, SAVE-02/03 73969d4 and 7dc335f, BACKUP-01 09eedc1, PDF-01 d9449b0, INK-01 4bb5df5 and AI-01 e9de762. A green baseline cannot establish exhaustive coverage.

## Verification record

- Independent review of efe6230 cleared BACKUP-02, PDF-05 and INK-04 within scope and blocked VOICE-01 on automatic fallback. QA exercised the conditional update against SQLite. Eight stale inputs and a replay were rejected, one matching update succeeded.
- The [backup reproduction](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49673949599) at 134dbbd initially could not resolve KSP. Zero tests ran on that attempt. The retry ran 968 tests. Exactly the three new regressions failed on the original code, covering pending edits, failed writes and split reads. All three passed on [efe6230](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49674116536) and cd8c97b.
- Review blocked 1d4d2b7 on lost fallback cursor. QA blocked 944f310 on UAT 4952. Both superseded runs were cancelled. The final revision retains the original target, restores the cursor when the text is unchanged, and appends after a manual edit. QA independently rechecked four source assertions and the full diff. Fallback after process death is discarded if ownership cannot be established.
- Unsigned APK SHA-256 is `9a0be86980e12ec664cf15f7a165b0f14a59a6402ae8ec47e4fc267163dbd52d`. Signing was skipped as intended. Before a release, advance 3.2.4 (57) and verify the single original signer fingerprint `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`.
- Approval requires independent review, regression passes and successful Android verification on the candidate SHA. Release separately requires tablet acceptance, in-place upgrade with representative data and the original signer. Room v4, migrations 1–4, package and signing configuration remain unchanged. Backups cover attachment references, not external media bytes.
