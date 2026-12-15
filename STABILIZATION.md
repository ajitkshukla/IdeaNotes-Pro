# IdeaNotes Pro stabilization

The baseline is v3.2.2 (55), commit `10368ff`. The table records Phase 0 findings from source review. Only SAVE-01 and the verification workflow are in progress. A reproduction in this table is a test plan unless execution evidence accompanies it.

## SAVE-01 · :app · Preserve edits across note changes

Reproduce by blocking a repository update after the debounce fires. Cancel the save, trigger the lifecycle flush, then reopen the note in a fresh coordinator. The title, body and ink must survive. Repeat while editing during a write, loading another note and creating a note. Check that the other note stays unchanged.

A failed write must leave the draft available for retry. A delayed restore must preserve the imported note and any conflicting late draft. After deleting a note, a stale tap must leave a valid editor. A valid tap on a different note must win.

## Remaining work in risk order

| Story | Owner | Reproduction and acceptance |
| --- | --- | --- |
| BACKUP-01 | `:app` | Restore a backup taken before adding an audio memo. Room must preserve the newer attachment when merging the parent note. Reject conflicting attachment ownership and roll back invalid references. Test on Room with foreign keys enabled. |
| PDF-01 | `:app` | Open a PDF with a damaged annotation sidecar and close it. The original bytes must survive. Block editing and export until a successful load. Reopen immediately after drawing and confirm that a delayed save cannot win over newer edits. |
| INK-01 | `:app` | Let stroke A produce a preview, add B, then immediately convert. Use a preview only for its original note and exact stroke instances. Preserve ink added during recognition, including equal-looking replacements. |
| INK-02 | `:app` | Convert a table with handwriting outside the grid and one failed cell. Canvas, Markdown and Polish must keep every unconverted stroke. |
| VOICE-01 | `:app` | Switch from A to B with an outstanding partial transcript. A retains the partial once. Late events cannot write to B. |
| AI-01 | `:app` | Apply a web AI reply to a new note with a delayed insert and switch notes. Store the reply as the initial body once. Report success after persistence. |
| AI-02 | `:app` | Return from web AI without copying a reply. Ignore old clipboard text, the outgoing prompt and unrelated later copies. Keep existing browser sessions and keyless operation. |
| VOICE-02 | `:feature:canvas-objects` | Repeated blank recognition results must reach the bounded silence fallback. Preserve real partials and long timeout extras. |
| AUDIO-01 | `:app` | Rapidly alternate recording and dictation, then background the app. At most one mic owner can start. Cancel delayed starts and retain the 300 ms handoff in both directions. |
| INK-03 | `:feature:ink` | Put down two fingers, then the pen. Stop pinch without fling and route the stroke to the pen through pen-up. Test palm-first and palm-resting paths. |
| PDF-02 | `:app` | Request a portrait page at the render limit twice. Reuse the cached result and enforce both page and thumbnail limits even on distant jumps. Never recycle displayed bitmaps. |
| PDF-03 | `:app` | Annotate while resting a palm before or after pen-down. Keep the full pen stroke, reserving pinch for touch-only gestures. |
| PDF-04 | `:app` | Exit during a slow render or snip. Keep renderer cleanup serialized and off the UI thread. |

## Verification

The Android verification workflow uses JDK 17, Gradle 8.11.1 and Android SDK 35. It runs the JVM tests for all seven modules and compiles an unsigned release variant for inspection. The original 938 tests include 40 JVM UAT cases and 23 JVM end-to-end cases. Some inspect source text. Hardware acceptance still needs the Lenovo tablet, especially for stylus input, browser behavior and mic handoff.

Before release, advance both version fields and update the matching exact expectations in UAT 40. Keep the package, SDK range, Room v4 and all three migrations intact. Require zero failures, errors and skips, independent UAT sign-off, the previous signing identity, signature verification and final package badging. Keep credentials and keystores outside Git. Never uninstall the existing app as a workaround for a signer mismatch.
