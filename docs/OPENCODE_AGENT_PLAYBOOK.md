# OpenCode agent playbook

Status: canonical OpenCode operating guide, reconciled 2026-12-24.

This file explains how OpenCode should engage with ARK. It is intentionally simpler than the product
mechanics specification: the repository already contains the product context, so future prompts should
name the desired outcome and point OpenCode here rather than repeating the entire project history.

## One-line operating rule

Use the main model as orchestrator, use four bounded subagents sequentially, give every agent the same
small slice brief, let only the designated implementation worker edit production files, and make the
main model verify, integrate, test, checkpoint and report the result.

## What the main model owns

The main model is the senior ARK engineer and final integrator. It must:

1. Read `README.md`, `AGENTS.md`, the top current checkpoint in `CONTINUATION.md`,
   `docs/ARK_CONTEXT_INDEX.md`, `docs/ARK_MECHANICS_SPEC.md`,
   `docs/ARK_ROADMAP.md) and `docs/PHASE_1D_ACCEPTANCE.md) as relevant.
2. Verify the live branch and distinguish the current production-code baseline from later
   documentation-only commits.
3. Select exactly one high-value vertical slice with a user outcome and acceptance criteria.
4. Create one compact slice brief and pass the same brief to every subagent.
5. Protect existing work, trust boundaries, persistence and release gates.
6. Integrate only evidence-backed changes.
7. Run focused tests, the required full suite/build, `git diff --check), and the relevant smoke
   checks before committing.
8. Update `CONTINUATION.md), commit the smallest complete change and push normally when permitted.

The main model must not delegate final product decisions, trust-boundary decisions, commit/push
authority or claims about verification.

## Four-subagent pipeline

Attempt all four subagent roles when their tools/models are available, sequentially and never in parallel. Do not launch a child that would
duplicate a completed report. Skip a role only when the role cannot be launched or would add no value, and record that reason once. The default roles are:

| Order | Slot | Preferred model family | Permission | Job |
|---|---|---|---|---|
| 1 | Scout | free subscription; SubQ Savant 1.4 Free preferred | read-only | Map the selected journey, exact files/state, existing tests and the highest-value gap |
| 2 | Product/QA reviewer | free subscription; Hy4 Flash Free preferred | read-only | Review the same slice brief, identify acceptance gaps, regression risk and focused checks |
| 3 | Implementation worker | OpenCode Go; Muse Ember 1.1 preferred | bounded edit | Implement only the selected slice and directly required production/tests files |
| 4 | Technical reviewer | OpenCode Go; DeepSeek V4.1 Flash or a suitable MiniMax Go model preferred | read/test/report; no overlapping edits | Inspect the actual diff, run focused checks, diagnose failures and give exact integration advice |

The preferred names are not permanent requirements. Before launching any child, inspect the live
`/models` list and use the exact provider/model ID it exposes. Choose the cheapest model that is
reliably capable of the role:

- use a stronger Go model for non-trivial implementation, integration diagnosis or build failures;
- use Muse when the task is bounded UI/interaction implementation and Muse is available;
- use SubQ or Hy4 for narrow repository mapping, test inspection and product QA;
- use MiniMax, DeepSeek or another current Go model when its live availability, context, speed or
  token cost is a better fit;
- use newly released free models when they are genuinely adequate for the read-only role;
- never guess an ID, silently substitute a paid model for a free role, or spend the main model budget
  on work a cheaper adequate child can do.

If a preferred model is unavailable, record it once as unavailable and select the best live fallback
for that same role. The goal is four useful role contributions, not four specific brands. Do not loop on failed launches or repeatedly retry the same unavailable model.
The four roles are functional roles, not rigid brand assignments.

## Shared slice brief

Before the implementation worker starts, the main model writes one brief of no more than roughly
25 lines:

- **User problem:** one sentence.
- **Complete journey:** start state → user action → persisted/result state.
- **Scope:** exact files or bounded subsystems.
- **Protected invariants:** provenance, RULESET, verification, offline behaviour, persistence and
  any phase gate affected.
- **Acceptance criteria:** observable behaviour, including empty/loading/error/unavailable/recovery.
- **Focused commands:** exact tests or checks.
- **Out of scope:** explicitly named adjacent work.

Pass that same brief to all four roles. Subagents must not independently choose a different feature.

## Handoff contract

Every subagent returns a compact report, not a history dump:

- model/provider ID actually used;
- files and functions inspected or changed;
- findings;
- exact recommendation or implementation summary;
- focused test/build result;
- regression risk or blocker;
- maximum 30 lines and no raw logs.

The scout and QA roles do not edit, commit or push. The implementation worker may edit only the
agreed scope, preferably in an isolated worktree. The technical reviewer does not edit overlapping
files; if a repair is necessary, it reports the exact patch and leaves integration to the main model.
The main model verifies every report against the live repository and may reject any unsupported claim.

## Efficient execution sequence

1. **Orient:** verify branch, status, current HEAD and the top continuation checkpoint.
2. **Scout:** launch the free read-only mapper against the slice brief.
3. **Challenge:** launch the free QA reviewer against the same brief and scout findings.
4. **Brief:** freeze the scope and acceptance criteria; do not expand it mid-slice.
5. **Implement:** launch Muse or the best suitable Go worker with exact file boundaries.
6. **Review:** launch the second Go model to inspect the actual diff and focused checks.
7. **Integrate:** the main model fixes only verified issues, then runs focused tests.
8. **Verify:** run the full host suite and debug APK build required by the current phase, plus
   applicable smoke/device checks.
9. **Checkpoint:** update `CONTINUATION.md`, inspect the diff, commit and push.
10. **Continue:** select the next independent slice only after the checkpoint is safe.

Do not reread the whole repository between roles. Reuse the slice brief, inspect only cited files,
prefer `rg` and targeted commands, suppress raw logs, and reserve full-suite/build work for the
integration checkpoint.

## ARK-specific guardrails

- Phase 1D acceptance remains the immediate gate until its exact evidence says otherwise.
- After Phase 1D, prefer the grounded knowledge-to-action slice:
  `verified installed source → deterministic retrieval → bounded draft → citation/Reader →
  user-confirmed action → readiness state`.
- A catalogue entry is not an installed source.
- A downloaded file is not verified knowledge until integrity checks succeed.
- A model is not a source authority; local synthesis remains labelled and bounded.
- Candidate title/path/body-index retrieval is not semantic evidence unless the implementation and
  tests prove that promotion.
- Never invent source metadata, downloads, verification, citations, household facts, task completion,
  model compatibility or physical-device acceptance.
- Preserve Reader, Library, Search, RULESET, provenance, package verification, model verification,
  persistence and offline guarantees.
- Never use `git reset --hard`, destructive checkout, force-push or discard another agent's work.
- No agent may commit secrets, credentials, keystores or generated signing material.
- Do not start a broad audit, redesign unrelated screens or implement several partial features.
- Do not claim Phase 1D is green, release-ready or physically accepted without the acceptance evidence.

## Simple future prompt

Future prompts should be short because the repository now carries the durable context:

> Continue ARK from the repository context. Read the OpenCode playbook and current checkpoint. Choose
> one next vertical slice that advances the North Star, preserve the protected invariants, use the
> four-role sequential pipeline when available, implement it completely, test it, build the APK,
> update CONTINUATION.md, commit and push. Stop only at a genuine blocker and record the next exact
> slice.

For a specific task, add only:

> Focus slice: [one user problem and desired end state]. Out of scope: [adjacent work].

That is enough. Do not paste the entire ARK history into every OpenCode run.