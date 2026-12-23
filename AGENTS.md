# ARK agent instructions

This branch may be an older integration/specification snapshot. Start with:

1. `README.md`.
2. `docs/ARK_UNIVERSAL_CONTEXT.md`.
3. `docs/BRANCH_CONTEXT_POLICY.md`.
4. `docs/OPENCODE_AGENT_PLAYBOOK.md` when using OpenCode.
5. The current branch's `CONTINUATION.md`, acceptance file, code and tests when present.

Universal documents define ARK's durable North Star, product mechanics, trust boundaries and agent
workflow. Branch-local code, tests, CI, APK and device evidence determine what is actually implemented.
Never copy a phase's evidence claim into the universal context.

Preserve the offline-first, source-bounded, provenance-aware and persistence guarantees. Use one
bounded vertical slice, keep the main model responsible for integration, and never use destructive
Git operations or claim physical acceptance without physical evidence.