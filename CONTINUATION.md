# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Confidence state — 2026-12-19 deterministic semantic coverage boundary

Starting HEAD: 22e8109991117b90d9b456cb2737c9f1ec4cf459. CI #56 SUCCESS for that exact SHA (unit tests + debug APK assembly).

- IMPLEMENTED: retrieval execution remains separate from semantic coverage. A new DeterministicCoverageEvaluator can derive SUPPORTED, CONFLICTED or MISSING only from explicit trusted EvidenceAssessment records bound one-to-one to unique selected evidence IDs.
- FAIL CLOSED: retrieval success/article text alone cannot promote semantic coverage. Missing, foreign, duplicate, ambiguous or UNKNOWN assessments return NOT_APPLICABLE with uncertainty. Duplicate evidence IDs also fail closed.
- PRODUCTION BOUNDARY: no production path currently creates EvidenceAssessment records. Exact archive retrieval therefore still emits NOT_APPLICABLE. This commit creates the deterministic semantic boundary without pretending ARK already has an authoritative semantic assessor.
- TESTED: CI #57 SUCCESS on exact SHA 5fad65cb37db74c9e8a881db70be4bc59e644f49 (unit tests + debug APK assembly).
- SELF-VERIFIED: focused tests cover retrieval-only refusal, support, conflict preservation, unknown/foreign/duplicate assessments, empty/irrelevant evidence and ambiguous evidence IDs.
- INDEPENDENTLY AUDITED: NO for accumulated post-af124671 delta. Builder context cannot audit itself independently.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM.

## NEXT

1. Verify CI for current HEAD.
2. Fresh-context independent audit of accumulated post-af124671 evidence/retrieval/coverage delta.
3. Only after that gate, define the first authoritative deterministic producer of EvidenceAssessment (for example package/ruleset metadata with explicit proposition semantics). Do not derive assessments by keyword matching or model judgment.
4. Keep model/synthesis disconnected until evidence selection + semantic assessment + grounding boundaries are independently reviewed.

Physical compressed-ZIM device gate remains non-blocking and outstanding.
