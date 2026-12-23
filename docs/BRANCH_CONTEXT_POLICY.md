# ARK branch context policy

Status: canonical cross-branch documentation policy, reconciled 2026-12-24.

## Why this exists

Git branches are separate snapshots. A document committed only to `dev/phase1d` is not automatically
available on `main`, `dev/phase1c` or a future branch created from an older commit. ARK therefore
separates durable context from phase evidence.

## Context layers

| Layer | Examples | Where it belongs | Rule |
|---|---|---|---|
| Universal contract | `ARK_UNIVERSAL_CONTEXT.md`, product bible, architecture north star, OpenCode playbook | `main` and every active development branch | Must travel with the branch and be synced before work |
| Cross-system mechanics | mechanics specification, product experience, provenance boundaries | integration branch and active development branches | Describes the product contract; implementation claims still require evidence |
| Phase-local evidence | `CONTINUATION.md`, `PHASE_*_ACCEPTANCE.md`, CI/APK/device notes | the active phase branch | Never treat it as universal proof |
| Historical context | old handovers, screenshots, superseded checkpoints | repository history | Use only when current documents cannot resolve intent |

## Branch workflow

When starting a new phase:

1. Branch from the latest accepted integration point, normally `main` after the previous phase is
   merged, or the latest phase branch when the phase is intentionally continuous.
2. Confirm the universal context files exist before writing code.
3. Read the new branch's `CONTINUATION.md) and create a phase-specific acceptance file if needed.
4. Reconcile the context index and roadmap with the new phase; do not copy old test/device claims as
   current evidence.
5. Keep production code, tests and phase evidence on the new branch.
6. At phase completion, merge the stable documentation updates with the code or explicitly sync them
   to the next integration branch.

## Current branch interpretation

- `main` is the repository's long-lived integration/documentation base and may lag active app code.
- `dev/phase1c` is an older consumer-experience branch and must not be treated as the current 1D
  implementation without verification.
- `dev/phase1d` is the active line represented by the latest detailed mechanics and continuation
  documents at the time of this policy.
- Future phases should inherit the universal layer from the accepted integration point; they should
  not start from the old 1C snapshot unless deliberately back-porting and re-verifying everything.

## Conflict rule

Use current production code/tests/device evidence for implementation truth, then the branch-local
continuation and acceptance files, then the universal product/mechanics documents for intent. A stale
phase document may explain history, but it cannot override live evidence.