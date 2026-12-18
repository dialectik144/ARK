# Active ARK checkpoint

Canonical historical foundation: ARK_v0.2_Complete_Project_Handover.txt. Active branch dev/phase1b. Development-control doctrine: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Confidence state at governance bootstrap — 2026-12-19

Baseline inspected: 024e0edc62424a1b55c213b2c594d38734e40445.

- IMPLEMENTED: Phase 1B archive/provenance/retrieval work is present in the branch, including modern compressed-cluster decoding paths, provenance-bearing article reads, original-source access, exact-path/title lookup, redirect handling and local multi-archive search foundations.
- TESTED: GitHub Actions push run #51 for baseline 024e0edc completed successfully. The workflow runs `:app:testDebugUnitTest` and `:app:assembleDebug`.
- SELF-VERIFIED: inherited implementation evidence indicates substantial builder verification, but this governance bootstrap does not promote it to independent review.
- INDEPENDENTLY AUDITED: NO for the separately planned post-implementation architectural audit. **INDEPENDENT AUDIT REQUIRED** before treating the high-risk archive/evidence foundation as independently audited.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for the real compressed-ZIM path. The explicit empirical gate in docs/NATIVE_ACCESS.md remains open.

The successful real-archive fixture and codec regression gates are intentionally separate; CI success must not be interpreted as physical compressed-ZIM verification.

## Current architectural boundaries

The provenance/model trust boundary is authoritative in `docs/PROVENANCE_AND_INTELLIGENCE.md`. The current compressed-ZIM reader architecture is authoritative in `docs/NATIVE_ACCESS.md`. Production knowledge remains separate from the application shell and must not become an APK/test-fixture dependency.

Do not build a parallel model lifecycle. Do not let prompt instructions substitute for deterministic grounding validation. Do not treat SituationFields as a founder-curated universal questionnaire.

## Deferred verification

NEXT: independent post-implementation architectural audit of the high-risk archive/evidence changes, using a fresh reasoning context and delta-first scope.

HUMAN REQUIRED: physical compressed-ZIM test on target Android hardware: at least ten real compressed articles from different clusters, recording latency, memory behaviour and largest observed cluster. Do not claim this occurred until empirical results are recorded.

LATER/RESEARCH items discovered during future work belong in bounded handovers; do not move the current completion gate merely because they are attractive.
