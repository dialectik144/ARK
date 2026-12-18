# Active ARK checkpoint

Active branch dev/phase1b. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md. Historical foundation: ARK_v0.2_Complete_Project_Handover.txt (only if needed).

## Confidence state — 2026-12-19 bounded re-audit and exact-search slice

Starting HEAD: f4e62b2e07adc0c2be0c71c0dbc48de481473ed4. CI #53 SUCCESS for that exact SHA (run 50367173700, unit tests + debug APK assembly). Reviewed remediation delta 8e5dc2aea6cba69932bedc2bf5a6ee1213348822 → f4e62b2e07adc0c2be0c71c0dbc48de481473ed4, not a repository-wide audit.

- Remediation re-audit: FINDINGS. Static counterexamples in the prior validator: a grounded PACKAGE claim and an unverified claim sharing ID x seeded x and grounded a dependent; external parameter ID x could seed a derived cycle containing claim x; saved model synthesis was treated as a grounded derivation input. Unique IDs with valid grounded/parameter inputs worked; genuinely missing/unresolved lineage and unseeded cycles did not ground. Compression codes, extended-cluster rejection and empirical limit in NATIVE_ACCESS agreed with the reader. Source actions were distinct, but the displayed UTF-8 payload was a truncated preview, not untouched original bytes.
- IMPLEMENTED: reject ambiguous claim/parameter IDs before grounding, keep saved synthesis unverified, clarify source preview and truncation, plus one bounded NEXT slice: distinguish exact-index misses from unavailable archives and non-content/redirect failures in the actual local search UI. No new model or evidence authority.
- TESTED: previous f4e62b2 CI #53 passed; new regression tests added for identity collision, cycles, missing/unresolved lineage, saved synthesis and real directory-reader fixture search outcomes. New HEAD requires its own CI result; local Kotlin/Gradle/Android build tooling unavailable in this environment. Do not promote based on tests merely existing.
- SELF-VERIFIED: source/delta review and explicit falsification cases; machine confirmation of new HEAD is separate.
- INDEPENDENTLY AUDITED: inherited pre-remediation audit with findings; bounded remediation review found defects, not PASS. This context inherited prior work history; do not treat the new correction or search delta as independently audited. INDEPENDENT AUDIT REQUIRED before relying on corrected grounding for high-consequence evidence/model work.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM.

## Boundaries

Evidence/intelligence: docs/PROVENANCE_AND_INTELLIGENCE.md. ZIM: docs/NATIVE_ACCESS.md. Directory lookup outcomes: docs/DIRECTORY_READER.md. Archive storage bytes, extracted/decompressed blob bytes, decoded UTF-8 source preview, normalized readable preview and synthesis are distinct. Preview is not a full original-document viewer. Exact index lookup is not a semantic coverage judgment. No production corpus bundled or assumed.

Grounding validation assumes trusted application construction of USER/DEVICE claims and external parameter IDs; it does not authenticate origin assertions or execute derivation rules. Do not connect untrusted model outputs to those origins. No model runtime is connected.

## NEXT

1. Verify CI for current HEAD and independently review only this correction/search delta, particularly ambiguous identities, trusted origin boundaries and the miss/unavailable distinction. If failing, reproduce and correct before relying on the delta.
2. Next development slice after that gate: carry exact content matches through bounded blob reads into structured provenance-bearing evidence, preserving per-archive lookup/read failures as uncertainty; do not infer semantic coverage from index hits. No synthesis/model integration yet.

Physical gate (not a blocker to ordinary repository work): on target Android hardware open at least ten real compressed articles from different clusters; record latency, memory behaviour, largest observed cluster, and failures/anomalies. No physical verification claimed. See docs/NATIVE_ACCESS.md.
