# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md. Historical foundation: ARK_v0.2_Complete_Project_Handover.txt (only if needed).

## Confidence state — 2026-12-19 exact retrieval → evidence slice

Starting HEAD: af124671b9715b0c2cbc6c6d5fa4f0e8bf19cc01. CI #54 SUCCESS for that exact SHA (unit tests + debug APK assembly).

- IMPLEMENTED: one bounded slice carries exact deterministic local article matches through bounded blob reads into provenance-bearing EvidenceItem records and a structured EvidenceBundle. Per-archive no-match and unavailable/read-failure outcomes remain distinct. Evidence text is capped at 16,000 decoded/normalized characters with explicit truncation uncertainty. Cross-archive evidence IDs include package identity.
- COVERAGE BOUNDARY: exact index/read success does not establish semantic coverage. This slice emits CoverageState.NOT_APPLICABLE plus an explicit "Semantic coverage has not been evaluated" uncertainty flag. No model/synthesis path is connected.
- TESTED: new HEAD requires its own CI result. Previous starting SHA af124671 CI #54 passed. Do not promote the new delta to TESTED until its workflow succeeds.
- SELF-VERIFIED: bounded implementation review checks no-match vs read failure, provenance retention, evidence-size bounds, cross-archive identity and the no-semantic-coverage rule.
- INDEPENDENTLY AUDITED: NO for this new delta. The preceding correction/search delta also required fresh independent review; do not treat continuation in this context as independent audit.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM.

## Boundaries

Evidence/intelligence: docs/PROVENANCE_AND_INTELLIGENCE.md. ZIM: docs/NATIVE_ACCESS.md. Directory lookup: docs/DIRECTORY_READER.md. Archive storage bytes, extracted/decompressed blob bytes, decoded/normalized bounded evidence text, source previews and synthesis are distinct.

Grounding validation assumes trusted application construction of USER/DEVICE claims and external parameter IDs; it does not authenticate origin assertions or execute derivation rules. No model runtime is connected.

## NEXT

1. Verify CI for current HEAD and independently review the accumulated unaudited delta from af124671, focusing on provenance retention, bounded text conversion, failure/uncertainty preservation, evidence identity and the rule that exact hits do not imply semantic coverage.
2. After that gate, add the smallest deterministic coverage/selection evaluation over structured evidence, preserving conflict and uncertainty rather than introducing synthesis.

Physical gate remains non-blocking: on target Android hardware open at least ten real compressed articles from different clusters and record latency, memory behaviour, largest observed cluster and failures/anomalies.
