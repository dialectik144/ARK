# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Confidence state — 2026-12-19 independent re-audit correction

Re-audit target: 7f43fe55687ea979429d73938a71afade063d60b.

- DISPOSITION: FAIL for 7f43fe55687ea979429d73938a71afade063d60b. The fresh independent re-audit found blocking evidence-boundary defects and therefore did not promote that commit to INDEPENDENTLY AUDITED.
- MEDIUM — nullable evidence identity: ZimBlobRead.evidenceItem collapsed SourceRef.spanId=null and spanId="" to the same evidence ID. Correction explicitly tags null versus present spans while retaining length-framed package/document/revision/span identity.
- MEDIUM — incomplete textual safety boundary: ExactEvidenceSelector rejected malformed UTF-8 and most C0 controls but still admitted DEL/C1 controls; UTF-16 code-unit truncation could also split a supplementary Unicode scalar. Correction rejects disallowed ISO controls and truncates without splitting surrogate pairs.
- VERIFIED INVARIANTS: malformed/truncated UTF-8 becomes explicit Unavailable; valid UTF-8 including a literal U+FFFD remains valid evidence; rejected payloads do not become no-match; retrieval completeness remains separate from semantic coverage; exact retrieval keeps coverage NOT_APPLICABLE; no production path in the audited boundary fabricates EvidenceAssessment or promotes retrieval/text/model heuristics to semantic support.
- REGRESSION COVERAGE: null-vs-empty span identity, delimiter/Unicode identity boundaries, malformed and truncated UTF-8, NUL/DEL/C1 controls, valid multilingual Unicode plus literal replacement character, bounded supplementary Unicode, explicit Unavailable outcomes, and semantic NOT_APPLICABLE preservation.
- SELF-VERIFIED: correction is builder/auditor-edited and requires another fresh independent audit.
- INDEPENDENTLY AUDITED: NO for the corrected result.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM; outside this audit.

## NEXT

1. Verify CI for the correction commit.
2. Run a fresh independent audit of the correction before extending semantic authority.
3. Do not begin the next implementation slice until that audit gate passes.

Physical compressed-ZIM device gate remains non-blocking and outstanding.
