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

## Checkpoint
Integration abebf49 is in the cloud workspace only. Finish IdeaNotesScreen text callbacks, precision shapes and recognition review before pushing. Independent QA, review, CI and signing pending. No 3.3.0 APK yet.
