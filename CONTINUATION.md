# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Confidence state — 2026-12-19 evidence-boundary audit remediation

Audit baseline HEAD: 7d4d4e3dbb7e3f31f722d9a6701ab353aec4f1b0. Audit target implementation range: af124671b9715b0c2cbc6c6d5fa4f0e8bf19cc01..5fad65cb37db74c9e8a881db70be4bc59e644f49.

- IMPLEMENTED: retrieval execution remains separate from semantic coverage. DeterministicCoverageEvaluator derives semantic coverage only from explicit EvidenceAssessment records and fails closed on missing, foreign, duplicate, ambiguous or UNKNOWN assessments.
- AUDIT FINDING MEDIUM — evidence identity: ZimBlobRead.evidenceItem used delimiter concatenation and omitted revision, allowing distinct supported SourceRefs to produce the same evidence ID. Remediated with unambiguous length-prefixed identity over package, document, revision and span.
- AUDIT FINDING MEDIUM — bounded conversion: ExactEvidenceSelector used replacement-decoding for arbitrary matched bytes and normalized controls, allowing malformed/non-text payload bytes to be represented as semantic evidence text. Remediated with strict UTF-8 decoding and rejection of NUL/disallowed control characters.
- FAILURE PRESERVATION: no-match, unavailable/read failure, partial retrieval and semantic NOT_APPLICABLE remain distinct.
- GROUNDING BOUNDARY: MODEL_UNVERIFIED and USER_SAVED_SYNTHESIS remain ungrounded and cannot seed SYSTEM_DERIVED grounding; PACKAGE claims must cite SourceRefs present in the supplied EvidenceBundle.
- PRODUCTION BOUNDARY: no production path creates EvidenceAssessment records or promotes retrieval/text/model heuristics to semantic support.
- TESTED: previous target SHA 5fad65cb37db74c9e8a881db70be4bc59e644f49 had CI #57 SUCCESS. The remediation commit requires its own CI result.
- SELF-VERIFIED: remediation adds adversarial regression coverage for delimiter/revision identity collisions and malformed/control-bearing payload rejection, while retaining retrieval/coverage failure-mode tests.
- INDEPENDENTLY AUDITED: NO for the remediation. This fresh audit found defects and edited code; under governance the corrected result is SELF-VERIFIED and requires another fresh independent audit.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM; outside this audit.

## NEXT

1. Verify CI for the remediation commit.
2. Run another fresh independent audit of the remediation before extending semantic authority.
3. Only after that gate, define the first authoritative deterministic producer of EvidenceAssessment. Do not derive assessments by keyword matching or model judgment.
4. Keep model/synthesis disconnected until the corrected evidence selection + semantic assessment + grounding boundaries are independently reviewed.

Physical compressed-ZIM device gate remains non-blocking and outstanding.
