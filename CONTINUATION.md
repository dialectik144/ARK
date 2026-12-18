# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Confidence state — 2026-12-19 fresh independent evidence-boundary audit

Independent audit target: 4777f3e6d2ba2531e0681e407037d2679fa47eb5.

- DISPOSITION: PASS. No trust-boundary defect was found in the scoped evidence/retrieval/coverage boundary.
- TESTED: CI #60 completed successfully on the exact audited commit.
- INDEPENDENTLY AUDITED: YES for 4777f3e6d2ba2531e0681e407037d2679fa47eb5. The fresh audit treated implementation, tests, comments and prior handover claims as untrusted and re-checked the governed invariants.
- EVIDENCE IDENTITY: ZimBlobRead.evidenceItem frames package/document/revision/span identity and explicitly distinguishes null from present spans, including empty strings and delimiter/Unicode-bearing values.
- TEXT EVIDENCE BOUNDARY: ExactEvidenceSelector uses strict UTF-8 decoding, rejects NUL and disallowed C0/DEL/C1 controls, accepts valid literal U+FFFD and multilingual/supplementary Unicode, and bounds excerpts without splitting a surrogate pair.
- FAILURE PRESERVATION: malformed/truncated UTF-8, unsafe controls, empty decoded payloads and archive read failures remain explicit Unavailable outcomes/uncertainty rather than no-match or semantic evidence.
- RETRIEVAL/COVERAGE SEPARATION: exact retrieval leaves coverage NOT_APPLICABLE; COMPLETE retrieval does not imply SUPPORT. EvidenceAssessment is not produced by the current production path.
- ASSESSMENT AUTHORITY: missing, foreign, duplicate, ambiguous and UNKNOWN assessments fail closed; contradictory assessments preserve CONFLICTED state and conflicting evidence IDs.
- GROUNDING AUTHORITY: PACKAGE claims must cite SourceRefs present in the supplied EvidenceBundle; MODEL_UNVERIFIED and USER_SAVED_SYNTHESIS remain ungrounded and cannot seed SYSTEM_DERIVED grounding; ambiguous claim/parameter identities fail closed.
- PRODUCTION WIRING: the audited production path selects provenance-bearing evidence but does not fabricate EvidenceAssessment records or derive semantic support from retrieval, text, keywords or model output.
- TEST QUALITY: focused regressions attack the trust-boundary failure classes directly, including delimiter/revision/nullability identity collisions, malformed/truncated UTF-8, controls, valid Unicode, surrogate-boundary truncation, explicit unavailable outcomes, retrieval/coverage separation, assessment ambiguity and grounding-chain ambiguity.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM; outside this audit and non-blocking for this disposition.

## NEXT

1. The evidence/retrieval/coverage boundary at 4777f3e6d2ba2531e0681e407037d2679fa47eb5 is safe to promote as the independently audited baseline.
2. Any later implementation that introduces an authoritative EvidenceAssessment producer or expands semantic authority must receive verification appropriate to that new trust-boundary change.
3. Do not treat this audit as physical compressed-ZIM device verification.

Physical compressed-ZIM device gate remains non-blocking and outstanding.


## Builder slice — authoritative assessment producer
Starting baseline: 387f622ef09fe5ec696c444982fad4996c30d87b.
- IMPLEMENTED: deterministic producer requires a valid AVAILABLE RULESET and explicit proposition/evidence/exact SourceRef binding.
- FAIL CLOSED: wrong lifecycle/type, invalid manifest, missing rules, duplicate rule/evidence authority, foreign evidence, provenance mismatch and UNKNOWN support produce no assessments.
- AUTHORITY: no article-text, keyword, retrieval-success or model inference.
- PRODUCTION LIMIT: package parsing/registration does not yet construct SemanticEvidenceRule records.
- TESTED: pending CI on this commit.
- SELF-VERIFIED: focused adversarial unit coverage added.
- INDEPENDENTLY AUDITED: NO for this new semantic-authority slice; fresh audit required after CI.
