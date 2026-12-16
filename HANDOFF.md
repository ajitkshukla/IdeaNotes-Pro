# IdeaNotes Pro · development handoff

The last signed baseline was 3.2.6 (59), e831554 on fix/save-01. Main stays at 10368ff. Continue from fix/refine-01 once published. All development is remote. Never replace the signing key or uninstall the existing package.

Two reported issues drive 3.2.7 (60). Palm contact after pen-up can focus the body editor because stylus-only mode currently permits touch typing. The AI panel shows Gemini web, yet ordinary prompts can still reach the API backend without configuration. Work is isolated on refine/palm, refine/pdf, refine/audio, refine/db, refine/ext, refine/rel and fix/refine-01. Account sign-in must happen on Google's Gemini site. No automated personal account access or API key is required for the browser path.

Approval requires separate review, independent regression testing and a passing GitHub Actions run at the exact commit. Protected signing runs only on fix/save-01. Compare the certificate to the baseline in BUGS.md. Physical tablet testing and Google sign-in are unavailable here.
