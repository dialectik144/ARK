# Active ARK checkpoint

Canonical foundation: ARK_v0.2_Complete_Project_Handover.txt. Active branch dev/phase1b.

Current reconciliation adds explicit provenance and model trust boundaries without restarting the architecture. The existing Charter already required provenance, disagreement visibility, optional AI, deterministic fallback, original archive preservation and no silent adaptation.

Mechanically enforced in this checkpoint:
- factual claim origin types including PACKAGE, USER, DEVICE, SYSTEM_DERIVED, MODEL_UNVERIFIED and USER_SAVED_SYNTHESIS;
- package claims cannot validate as grounded unless their SourceRef is present in the supplied deterministic EvidenceBundle;
- MODEL_UNVERIFIED claims cannot masquerade as sourced package claims;
- SYSTEM_DERIVED claims require a versioned rule and traceable input claim IDs;
- package payload typing reuses the existing lifecycle for knowledge/model/index/language/ruleset payloads; runtime/tool executable payloads remain blocked;
- model eligibility uses available RAM, storage margin, ABI and Android API, fails openly on unknown required facts, and is separate from explicit-preference ranking;
- recommendation remains non-acquiring.

Specification-level only at this phase:
- package-declared sensitivity aggregation and canonical parameter registry;
- full deterministic retrieval, conflict detection, coverage computation, prerequisites and span extraction;
- model runtime and structured generation;
- post-generation UI rendering and one-tap original-source navigation;
- explicit USER_SAVED_SYNTHESIS persistence;
- real model package metadata/benchmarks and thermal measurements.

Do not build a parallel model lifecycle. Do not let prompt instructions substitute for deterministic grounding validation. Do not treat SituationFields as a founder-curated universal questionnaire.

Next highest-leverage bounded task remains real offline article retrieval/search over registered ZIM content with stable package/document provenance. That work should emit EvidenceItems directly so later synthesis cannot bypass retrieval.

Manual device testing remains deferred by founder until a meaningful milestone. Preserve main and previous commits.
