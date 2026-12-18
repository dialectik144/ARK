# Active ARK checkpoint

Canonical historical foundation: ARK_v0.2_Complete_Project_Handover.txt. Active branch dev/phase1b. Development-control doctrine: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Confidence state — 2026-12-19 audit remediation

Audit baseline: 8e5dc2aea6cba69932bedc2bf5a6ee1213348822.

- IMPLEMENTED: the bounded independent audit identified three demonstrated defects and this remediation addresses them: derived-claim lineage validation, authoritative ZIM compression/extended-cluster documentation, and a genuinely distinct raw decoded source view.
- TESTED: governance baseline CI run #52 passed. This remediation must not be marked TESTED until its own GitHub Actions run succeeds.
- SELF-VERIFIED: remediation is bounded to demonstrated findings and includes provenance regression coverage.
- INDEPENDENTLY AUDITED: the pre-remediation high-risk foundation was independently audited and findings were recorded. The remediation delta is not itself independently re-audited by a fresh context.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for the real compressed-ZIM path. The empirical gate in docs/NATIVE_ACCESS.md remains open.

The real-archive fixture and codec regression gates remain intentionally separate. CI success is not physical compressed-ZIM verification.

## Current architectural boundaries

The provenance/model trust boundary is authoritative in docs/PROVENANCE_AND_INTELLIGENCE.md. The current compressed-ZIM reader architecture is authoritative in docs/NATIVE_ACCESS.md. Production knowledge remains separate from the application shell and must not become an APK/test-fixture dependency.

SYSTEM_DERIVED grounding now requires every declared input ID to resolve to a grounded claim or an authorised parameter claim; derived chains are resolved deterministically. The library's source action exposes the raw decoded archive payload separately from the normalized readable view.

Do not build a parallel model lifecycle. Do not let prompt instructions substitute for deterministic grounding validation. Do not treat SituationFields as a founder-curated universal questionnaire.

## Next verification

NEXT: after CI passes for this remediation, hand the resulting tested checkpoint to a fresh development context. A fresh independent re-audit is required before promoting the remediation delta itself to independently audited.

HUMAN REQUIRED: physical compressed-ZIM test on target Android hardware: at least ten real compressed articles from different clusters, recording latency, memory behaviour and largest observed cluster. Do not claim this occurred until empirical results are recorded.
