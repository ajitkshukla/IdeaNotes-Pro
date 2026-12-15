# IdeaNotes Pro · integrity review

The baseline is [fix/save-01 at 7b7ee4a](https://github.com/ajitkshukla/IdeaNotes-Pro/commit/7b7ee4a). [Baseline verification and signing](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49645943608) succeeded with 950 tests. The candidate branch is [fix/integrity-01](https://github.com/ajitkshukla/IdeaNotes-Pro/tree/fix/integrity-01). This log lives separately so recording evidence leaves the tested commit unchanged.

Critical denotes potential permanent loss of stored content. High denotes lost or misdirected edits, crashes or serious concurrency failures. Medium denotes input, performance or usability regressions. Source findings describe code paths. Regression results appear below.

## Candidate fixes

**Independent review decision** — Approved BACKUP-01, PDF-01, SAVE-02, SAVE-03, INK-01 and AI-01 at `8c220ad` after QA and Actions passed. This is an agent review recorded here. No GitHub PR approval, merge or release was performed.

| ID | Severity | Evidence on baseline | Commits | Regression coverage |
| --- | --- | --- | --- | --- |
| BACKUP-01 | Critical | NoteDao.restoreSnapshotAtomic replaced the parent. SQLite cascaded deletion to newer attachments omitted by an older backup. | 09eedc1, bc7681a | Story02PersistenceModuleTest checks retention and ownership. RoomRestoreTest checks a newer memo, owner conflict and orphan rollback with foreign keys enabled. |
| PDF-01 | Critical | PdfAnnotationStore.load treated unreadable data as empty. Disposal could then overwrite the sidecar. Independent jobs could also finish out of order. | 1f79daf, d9449b0 | V320PdfAnnotatorIntegrationTest covers corrupt data, coerced fields, queued reopen and failed encoding. Review caught bookmark coercion in the first patch. |
| SAVE-02 | High | NotesViewModel launched unhandled flushes. Even after an initial flush, selection and creation can trigger a second write while the destination loads. | 73969d4, 7dc335f | SaveCancellationRegressionTest checks failure and retry and a failed late write during both transitions. The latter case came from independent review. |
| SAVE-03 | High | importBackupFromUri reads after flushing. A second edit could reach storage before restore, leaving no pending draft to recover. | 73969d4 | delayedImport_cannotOverwriteAlreadyFlushedDraft checks that import stops and the editor and storage retain the new body. |
| INK-01 | High | NotesCoordinator could reuse preview A after stroke B and clear both strokes. | 4bb5df5 | SaveCancellationRegressionTest covers new ink, equal-looking replacement, stale recognition after switching, and in-flight edits. |
| AI-01 | High | MainActivity waited 150 ms before appending a reply to whichever note was active. | e9de762 | aiReply_isInsertedOnceEvenWhenSelectionChangesDuringInsert checks one initial body, status timing and untouched destination. |

## Gate evidence

- A synthetic in-memory SQLite 3.53.1 check reproduced BACKUP-01. Replacing note 1 removed attachment 10 through ON DELETE CASCADE. Insert with update on conflict preserved attachment 10.

- Independent review covered the six changes above and rechecked PDF validation and late saves through 8c220ad. No outstanding blockers identified in those scoped changes.
- Independent QA ran 115 JVM tests at 8c220ad with zero failures or skips. These comprised 79 model, 17 save and concurrency, 2 save/reopen, 8 persistence and 9 PDF cases. The direct Kotlin harness used JRE 21, target 17 and JUnit 4.13.2. It isolated Android-dependent interfaces and did not run the UI, ViewModel, Room or the full UAT suite.
- The signed baseline and each unsigned candidate have separate results. A passing older revision cannot clear a newer revision.

| Candidate | GitHub Actions | Result |
| --- | --- | --- |
| 6e307a4 | [49647971295](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49647971295) | 958 passed, zero errors or skips. Unsigned build verified. |
| 095345a | [49648148012](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49648148012) | 964 passed, zero errors or skips. Unsigned build verified. |
| 8c220ad | [Attempt 1](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49648334198/attempts/1) | Blocked before app tests. Maven Central returned HTTP 429 fetching Robolectric nativeruntime-dist-compat 1.0.16. Other modules passed 219 tests. |
| 8c220ad | [Attempt 2](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49648334198/attempts/2) | Passed all 965 tests across seven modules with zero failures, errors or skips. Unsigned APK verified. Signing skipped. |

[Final verification job](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49648334198/job/152917828233) for `8c220ad8907abb4695233b4cadfa000170b07944` ran 746 app tests and 219 other module tests. The total includes 40 JVM UAT, 23 JVM end-to-end, 17 save regression and 2 save/reopen cases. QA and CI overlap. Do not add the two totals.

The unsigned APK is version 3.2.3 (56), SHA-256 `2ab5b261f2616a68c3eafc5526fccc17ef3245748cff123745c35867df5c4b18`. This digest identifies the build only.

## Outstanding work

| ID | Severity | Evidence or next reproduction | Status |
| --- | --- | --- | --- |
| SAVE-04 | High | A successful insert followed by failed selection can leave a new row. Retry after an ambiguous AI save could duplicate it. Inject read-back failure after commit. | Open, source review |
| BACKUP-02 | High | SAVE-03 tracks editor saves and restores. Exercise independent insert, delete and attachment changes during import. | Open, coverage gap |
| PDF-05 | High | Serialized file operations cover close and reopen. Two simultaneous editors may still write different snapshots. | Open, coverage gap |
| VOICE-01 | High | Switch notes while a partial transcript is pending and check both notes after the final callback. | Open |
| INK-02 | High | Convert a table with one failed cell and handwriting outside the grid. Check every unconverted stroke. | Open |
| AUDIO-01 | High | Alternate dictation and recording, then background during the handoff. Check microphone ownership. | Open |
| AI-02 | High | Return from web AI with stale clipboard contents or an unrelated copy. | Open |
| PDF-04 | High | Exit while rendering or snipping. Verify serialized cleanup off the UI thread. | Open |
| VOICE-02, INK-03, PDF-02, PDF-03 | Medium | Check silence fallback, palm-first pen input, renderer cache limits and PDF pen continuity. | Open |

See [STABILIZATION.md](STABILIZATION.md) for the original acceptance scenarios. Open cases have no fix commit or passing regression claimed here.

## Original unsigned candidate at 8c220ad

Retain com.ideanotes.pro, Room v4 and existing migrations. No uninstall, data reset, replacement key or signing workflow change. The workflow expects a single SHA-256 certificate fingerprint of `cfc6282d5801e9356a2911cf14413efa95af4f0a1431e1f86eb2467d4c1323ce`. This candidate uses the unsigned verification path. A release needs a version check, independent UAT, tablet testing, a verified signer and an in-place update test with representative existing data.

## Release 3.2.4 (57)

| Item | Severity | Evidence | Outcome |
| --- | --- | --- | --- |
| REL-02 | Release gate | 02def77 updates the version, UAT 40 and manifest checks. [Release verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49651788388) | 965 passed on attempt 3 after two dependency resolution failures. |
| CI-04 | High | [Three signing workflow attempts](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49654264072) failed in MavenArtifactFetcher for all three RoomRestoreTest cases. Signing was skipped each time. | d3a05ab routes Robolectric runtime downloads through Google's Maven Central mirror. Independent review found no blockers. QA passed 115 tests. [Verification](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49657481588) passed all 965 tests with no skips. |

The independent reviewer cleared d3a05ab for signing after QA and CI passed. [Protected workflow 49658581454](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49658581454) repeated all 965 tests successfully. Both unsigned builds had identical SHA-256 digests. The signing job verified APK v3, alignment and one signer matching 3.2.3 and the certificate pin above. The package is com.ideanotes.pro 3.2.4 (57), minimum SDK 29 and target SDK 35.

[Signed APK archive](https://github.com/ajitkshukla/IdeaNotes-Pro/actions/runs/49658581454/artifacts/16936751749) contains IdeaNotesPro-v3.2.4.apk and SHA256SUMS. The APK SHA-256 is `9ee66d6f40528d6fb1a43f2e64ae6cf47afae3262a08124d2c117118dfc7c92d`.

An in-place upgrade and hardware UAT on the Lenovo tablet remain untested. No merge to main.
