# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md. Historical foundation: ARK_v0.2_Complete_Project_Handover.txt (only if needed).

## Confidence state — 2026-12-19 retrieval completeness slice

Starting HEAD: 4aafd419ebc68d32ee0c010bb26deac3e3047bc0. CI #55 SUCCESS for that exact SHA (unit tests + debug APK assembly).

- IMPLEMENTED: exact deterministic matches flow through bounded blob reads into provenance-bearing EvidenceItem records and EvidenceBundle. This slice additionally classifies retrieval execution as COMPLETE, PARTIAL, EMPTY or UNAVAILABLE from per-archive outcomes.
- TRUST BOUNDARY: retrieval completeness is not semantic coverage. COMPLETE means the exact retrieval operation completed without archive failures; it does not mean selected evidence answers the question. EvidenceBundle.coverage remains NOT_APPLICABLE and no model/synthesis path is connected.
- TESTED: starting SHA 4aafd419 CI #55 passed. Current new HEAD requires its own CI result; do not promote until green.
- SELF-VERIFIED: cases cover complete match+miss, partial match+failure, all misses, all unavailable, provenance retention and bounded evidence.
- INDEPENDENTLY AUDITED: NO for the accumulated post-af124671 delta. This builder context cannot independently audit its own implementation.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM.

## Boundaries

Evidence/intelligence: docs/PROVENANCE_AND_INTELLIGENCE.md. ZIM: docs/NATIVE_ACCESS.md. Directory lookup: docs/DIRECTORY_READER.md. Retrieval execution state and semantic coverage are distinct. Archive storage bytes, extracted/decompressed blob bytes, decoded/normalized bounded evidence text, source previews and synthesis are distinct.

## NEXT

1. Verify CI for current HEAD.
2. Fresh-context independent audit of the accumulated post-af124671 evidence/retrieval delta, focusing on provenance identity, failure preservation, bounded text conversion and the retrieval-completeness/semantic-coverage separation.
3. After that gate, implement the smallest evidence-backed semantic coverage rule only where deterministic evidence supports it; otherwise preserve NOT_APPLICABLE/uncertainty. Do not introduce synthesis merely to fill the gap.

Physical compressed-ZIM device gate remains non-blocking and outstanding.
