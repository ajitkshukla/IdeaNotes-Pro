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
